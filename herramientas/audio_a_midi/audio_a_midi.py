#!/usr/bin/env python3
"""
Audio -> MIDI con Basic Pitch (Spotify).

Carga un archivo de audio, ejecuta la inferencia de Basic Pitch y exporta las
notas detectadas a un archivo MIDI. Para archivos largos procesa el audio por
bloques (con solape) para no cargar todo en memoria.

Uso:
    python audio_a_midi.py cancion.mp3 -o cancion.mid
    python audio_a_midi.py cancion_larga.wav -o salida.mid --bloque 60 --solape 2

Requisitos:
    pip install basic-pitch pretty_midi soundfile numpy
    (opcional) ffmpeg en el PATH, para formatos que soundfile no lee (p. ej. m4a)
"""
from __future__ import annotations

import argparse
import logging
import math
import os
import shutil
import subprocess
import sys
import tempfile
from dataclasses import dataclass
from typing import Callable, Iterable, List, Optional, Sequence

import numpy as np
import pretty_midi
import soundfile as sf

log = logging.getLogger("audio_a_midi")

# Tupla que devuelve Basic Pitch: (inicio_s, fin_s, pitch_midi, amplitud_0_a_1, bends)
NoteEvent = tuple

SAMPLE_RATE_BASIC_PITCH = 22050
FORMATOS_SOUNDFILE = {".wav", ".flac", ".ogg", ".mp3", ".aiff", ".aif"}


class ErrorAudio(Exception):
    """Problema con el archivo de audio (no existe, formato no soportado, vacío)."""


class ErrorInferencia(Exception):
    """Basic Pitch no pudo procesar el audio."""


@dataclass
class Nota:
    inicio: float
    fin: float
    pitch: int
    amplitud: float


# ---------------------------------------------------------------------------
# 1. Carga del audio
# ---------------------------------------------------------------------------

def _convertir_con_ffmpeg(ruta: str) -> str:
    """Convierte cualquier audio a WAV mono 22050 Hz usando ffmpeg (si está instalado)."""
    if shutil.which("ffmpeg") is None:
        raise ErrorAudio(
            f"El formato de '{ruta}' no lo lee soundfile y no hay ffmpeg instalado. "
            "Convierte el archivo a WAV o instala ffmpeg."
        )
    fd, destino = tempfile.mkstemp(suffix=".wav", prefix="bp_")
    os.close(fd)
    cmd = ["ffmpeg", "-y", "-loglevel", "error", "-i", ruta, "-ac", "1", "-ar", str(SAMPLE_RATE_BASIC_PITCH), destino]
    res = subprocess.run(cmd, capture_output=True, text=True)
    if res.returncode != 0:
        os.remove(destino)
        raise ErrorAudio(f"ffmpeg no pudo convertir '{ruta}': {res.stderr.strip()[:300]}")
    return destino


def abrir_audio(ruta: str) -> tuple[str, bool]:
    """Devuelve (ruta_a_leer, es_temporal). Valida que exista y tenga contenido."""
    if not os.path.isfile(ruta):
        raise ErrorAudio(f"No existe el archivo: {ruta}")
    if os.path.getsize(ruta) == 0:
        raise ErrorAudio(f"El archivo está vacío: {ruta}")

    extension = os.path.splitext(ruta)[1].lower()
    if extension in FORMATOS_SOUNDFILE:
        try:
            with sf.SoundFile(ruta) as f:
                if f.frames == 0:
                    raise ErrorAudio(f"El audio no tiene muestras: {ruta}")
            return ruta, False
        except (RuntimeError, sf.LibsndfileError) as e:
            log.warning("soundfile no pudo leer %s (%s); pruebo con ffmpeg", ruta, e)

    return _convertir_con_ffmpeg(ruta), True


# ---------------------------------------------------------------------------
# 2. Inferencia con Basic Pitch
# ---------------------------------------------------------------------------

def cargar_predictor(umbral_inicio: float = 0.5, umbral_frame: float = 0.3,
                     largo_minimo_ms: float = 127.7) -> Callable[[str], Sequence[NoteEvent]]:
    """Carga Basic Pitch y devuelve una función: ruta_wav -> lista de eventos de nota."""
    try:
        from basic_pitch import ICASSP_2022_MODEL_PATH
        from basic_pitch.inference import predict
    except ImportError as e:
        raise ErrorInferencia(
            "No está instalado basic-pitch. Ejecuta: pip install basic-pitch"
        ) from e

    def predecir(ruta_wav: str) -> Sequence[NoteEvent]:
        try:
            _, _, eventos = predict(
                ruta_wav,
                ICASSP_2022_MODEL_PATH,
                onset_threshold=umbral_inicio,
                frame_threshold=umbral_frame,
                minimum_note_length=largo_minimo_ms,
            )
        except Exception as e:  # Basic Pitch puede fallar por memoria o por el audio
            raise ErrorInferencia(f"Basic Pitch falló en '{ruta_wav}': {e}") from e
        return eventos

    return predecir


# ---------------------------------------------------------------------------
# 3. Procesamiento por bloques
# ---------------------------------------------------------------------------

def _rangos_bloques(duracion: float, bloque: float, solape: float) -> List[tuple[float, float]]:
    """Lista de (inicio, fin) en segundos de cada bloque, con solape entre bloques."""
    if bloque <= 0 or bloque >= duracion:
        return [(0.0, duracion)]
    if not 0 <= solape < bloque:
        raise ValueError("El solape debe ser menor que el tamaño del bloque.")
    paso = bloque - solape
    rangos = []
    inicio = 0.0
    while True:
        fin = min(inicio + bloque, duracion)
        rangos.append((inicio, fin))
        if fin >= duracion:
            break
        inicio += paso
    return rangos


def _notas_de_bloque(eventos: Iterable[NoteEvent], desplazamiento: float) -> List[Nota]:
    notas = []
    for ev in eventos:
        inicio, fin, pitch, amp = float(ev[0]), float(ev[1]), int(ev[2]), float(ev[3])
        if fin <= inicio:
            continue
        notas.append(Nota(inicio + desplazamiento, fin + desplazamiento, pitch, max(0.0, min(1.0, amp))))
    return notas


def procesar_por_bloques(
    ruta: str,
    predictor: Callable[[str], Sequence[NoteEvent]],
    bloque: float = 60.0,
    solape: float = 2.0,
    progreso: Optional[Callable[[int, int], None]] = None,
) -> List[Nota]:
    """
    Lee el audio por trozos de `bloque` segundos (con `solape` entre trozos),
    corre la inferencia en cada uno y une las notas sin duplicarlas.

    Cada nota se queda con el bloque que la contiene en su parte "propia"
    (la mitad del solape de cada lado no cuenta), así las notas de la zona
    de solape no salen dos veces.
    """
    with sf.SoundFile(ruta) as f:
        sr = f.samplerate
        duracion = f.frames / sr
    if duracion <= 0:
        raise ErrorAudio("La duración del audio es cero.")

    rangos = _rangos_bloques(duracion, bloque, solape)
    total = len(rangos)
    notas: List[Nota] = []
    medio = solape / 2.0

    with sf.SoundFile(ruta) as f, tempfile.TemporaryDirectory(prefix="bp_bloques_") as tmp:
        for i, (inicio, fin) in enumerate(rangos):
            if progreso:
                progreso(i + 1, total)

            f.seek(int(round(inicio * sr)))
            datos = f.read(int(round((fin - inicio) * sr)), dtype="float32", always_2d=True)
            if datos.size == 0:
                continue
            mono = datos.mean(axis=1)

            ruta_bloque = os.path.join(tmp, f"bloque_{i:05d}.wav")
            sf.write(ruta_bloque, mono, sr, subtype="PCM_16")
            del datos, mono  # liberar memoria antes de la inferencia

            eventos = predictor(ruta_bloque)
            os.remove(ruta_bloque)

            propio_ini = inicio + (medio if i > 0 else 0.0)
            propio_fin = fin - (medio if i < total - 1 else 0.0)
            for nota in _notas_de_bloque(eventos, inicio):
                if propio_ini <= nota.inicio < propio_fin or (i == total - 1 and nota.inicio >= propio_ini):
                    notas.append(nota)

    notas.sort(key=lambda n: (n.inicio, n.pitch))
    return notas


# ---------------------------------------------------------------------------
# 4. Exportación a MIDI
# ---------------------------------------------------------------------------

def exportar_midi(
    notas: Sequence[Nota],
    ruta_salida: str,
    tempo: float = 120.0,
    programa: int = 24,              # 24 = guitarra de nylon (General MIDI)
    nombre_pista: str = "Basic Pitch",
) -> str:
    """Escribe las notas en un archivo .mid. Devuelve la ruta escrita."""
    if not notas:
        log.warning("No se detectaron notas; el MIDI quedará vacío.")
    try:
        midi = pretty_midi.PrettyMIDI(initial_tempo=tempo)
        pista = pretty_midi.Instrument(program=programa, name=nombre_pista)
        for n in notas:
            if not (0 <= n.pitch <= 127):
                continue
            velocidad = int(max(1, min(127, round(n.amplitud * 127))))
            pista.notes.append(pretty_midi.Note(
                velocity=velocidad, pitch=n.pitch, start=n.inicio, end=max(n.fin, n.inicio + 0.01)))
        midi.instruments.append(pista)
        carpeta = os.path.dirname(os.path.abspath(ruta_salida))
        os.makedirs(carpeta, exist_ok=True)
        midi.write(ruta_salida)
    except OSError as e:
        raise ErrorAudio(f"No se pudo escribir el MIDI en '{ruta_salida}': {e}") from e
    return ruta_salida


# ---------------------------------------------------------------------------
# 5. Punto de entrada
# ---------------------------------------------------------------------------

def audio_a_midi(
    ruta_audio: str,
    ruta_midi: str,
    bloque: float = 60.0,
    solape: float = 2.0,
    umbral_inicio: float = 0.5,
    umbral_frame: float = 0.3,
    predictor: Optional[Callable[[str], Sequence[NoteEvent]]] = None,
) -> int:
    """Convierte un audio en MIDI. Devuelve la cantidad de notas exportadas."""
    temporal = False
    try:
        ruta_lectura, temporal = abrir_audio(ruta_audio)
        if predictor is None:
            predictor = cargar_predictor(umbral_inicio, umbral_frame)
        notas = procesar_por_bloques(
            ruta_lectura, predictor, bloque, solape,
            progreso=lambda i, n: log.info("Bloque %d de %d", i, n),
        )
        exportar_midi(notas, ruta_midi)
        log.info("Listo: %d notas en %s", len(notas), ruta_midi)
        return len(notas)
    except MemoryError as e:
        raise ErrorInferencia("Sin memoria. Prueba con --bloque más corto (por ejemplo 30).") from e
    finally:
        if temporal and "ruta_lectura" in locals():
            try:
                os.remove(ruta_lectura)
            except OSError:
                pass


def main(argv: Optional[Sequence[str]] = None) -> int:
    p = argparse.ArgumentParser(description="Convierte audio a MIDI con Basic Pitch.")
    p.add_argument("audio", help="Archivo de audio de entrada")
    p.add_argument("-o", "--salida", help="Archivo MIDI de salida (por defecto, mismo nombre con .mid)")
    p.add_argument("--bloque", type=float, default=60.0, help="Segundos por bloque; 0 = todo de una vez")
    p.add_argument("--solape", type=float, default=2.0, help="Segundos de solape entre bloques")
    p.add_argument("--umbral-inicio", type=float, default=0.5, help="Umbral de inicio de nota (0-1)")
    p.add_argument("--umbral-frame", type=float, default=0.3, help="Umbral de sostenido de nota (0-1)")
    p.add_argument("-v", "--verbose", action="store_true", help="Muestra el avance")
    args = p.parse_args(argv)

    logging.basicConfig(level=logging.INFO if args.verbose else logging.WARNING,
                        format="%(levelname)s: %(message)s")
    salida = args.salida or os.path.splitext(args.audio)[0] + ".mid"
    try:
        n = audio_a_midi(args.audio, salida, args.bloque, args.solape,
                         args.umbral_inicio, args.umbral_frame)
    except (ErrorAudio, ErrorInferencia, ValueError) as e:
        print(f"Error: {e}", file=sys.stderr)
        return 1
    except KeyboardInterrupt:
        print("Cancelado.", file=sys.stderr)
        return 130
    print(f"{n} notas exportadas a {salida}")
    return 0


if __name__ == "__main__":
    sys.exit(main())

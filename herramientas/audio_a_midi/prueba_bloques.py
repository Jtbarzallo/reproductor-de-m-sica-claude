"""Prueba la lógica de bloques, la unión sin duplicados y la exportación MIDI con un predictor falso."""
import os, tempfile, numpy as np, soundfile as sf, pretty_midi
from audio_a_midi import procesar_por_bloques, exportar_midi, audio_a_midi, ErrorAudio, abrir_audio, _rangos_bloques

sr = 22050
dur = 200.0
tmp = tempfile.mkdtemp()
wav = os.path.join(tmp, "largo.wav")
sf.write(wav, np.zeros(int(dur * sr), dtype="float32"), sr)

def predictor_falso(ruta):
    # cada bloque: una nota cada 1 s (relativa al bloque), de 0.2 s
    d = sf.info(ruta).duration
    evs = []
    t = 0.5
    while t + 0.2 < d:
        evs.append((t, t + 0.2, 60, 0.8, []))
        t += 1.0
    return evs

notas = procesar_por_bloques(wav, predictor_falso, bloque=60, solape=2)
inicios = [round(n.inicio, 3) for n in notas]
print("notas:", len(notas), "| duplicadas:", len(inicios) - len(set(inicios)))
esperadas = [round(0.5 + k, 3) for k in range(int(dur)) if 0.5 + k + 0.2 < dur]
print("faltan:", len(set(esperadas) - set(inicios)), "| sobran:", len(set(inicios) - set(esperadas)))

for bloque, solape in [(0, 0), (30, 0), (60, 10), (7, 3)]:
    n = procesar_por_bloques(wav, predictor_falso, bloque=bloque, solape=solape)
    ini = [round(x.inicio, 3) for x in n]
    print(f"bloque={bloque} solape={solape}: notas={len(n)} dup={len(ini)-len(set(ini))} faltan={len(set(esperadas)-set(ini))}")

midi_path = os.path.join(tmp, "salida.mid")
exportar_midi(notas, midi_path)
m = pretty_midi.PrettyMIDI(midi_path)
print("MIDI notas:", len(m.instruments[0].notes), "| programa:", m.instruments[0].program)

# audio_a_midi completo con predictor falso
n = audio_a_midi(wav, os.path.join(tmp, "final.mid"), 60, 2, predictor=predictor_falso)
print("audio_a_midi exportó:", n)

# errores
for caso, ruta in [("no existe", "/no/existe.wav"), ("vacío", None)]:
    try:
        if ruta is None:
            v = os.path.join(tmp, "vacio.wav"); open(v, "wb").close(); ruta = v
        audio_a_midi(ruta, os.path.join(tmp, "x.mid"), predictor=predictor_falso)
        print("ERROR: no lanzó en", caso)
    except ErrorAudio as e:
        print("OK error", caso, "->", str(e)[:60])

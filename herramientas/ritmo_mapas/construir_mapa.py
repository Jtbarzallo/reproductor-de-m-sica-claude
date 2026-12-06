"""Convierte notas de Basic Pitch (guitarra separada) en un mapa jugable del Ritmo JAT.

Entrada : JSON [[inicio_s, fin_s, pitch_midi, amplitud], ...]
Salida  : JSON [[tiempo_s, carril 0..3, duracion_s], ...]

Reglas:
- Se juntan notas que empiezan casi al mismo tiempo (acordes): se queda la más fuerte.
- Separación mínima entre notas (densidad jugable). Gana la nota más fuerte.
- Carriles según el tono: cuartiles de los tonos elegidos (0 = graves, 3 = agudos).
- Barras largas solo si la nota dura bastante.
"""
import json, sys
import numpy as np

SEP_MIN = 0.32          # segundos mínimos entre notas elegidas
UNIR = 0.06             # notas que empiezan dentro de este margen se consideran un mismo golpe
LARGA_MIN = 0.7         # duración mínima para que sea barra larga
LARGA_MAX = 1.6         # tope de la barra larga

def construir(notas):
    notas = sorted(notas, key=lambda n: n[0])
    # 1) un golpe por instante (acordes): gana la de mayor amplitud
    golpes = []
    for n in notas:
        if golpes and n[0] - golpes[-1][0][0] < UNIR:
            if n[3] > golpes[-1][0][3]:
                golpes[-1] = (n, golpes[-1][1] + 1)
        else:
            golpes.append((n, 1))
    candidatos = [g[0] for g in golpes]
    # 2) separación mínima: se eligen primero las más fuertes
    elegidas = []
    for n in sorted(candidatos, key=lambda n: -n[3]):
        if all(abs(n[0] - m[0]) >= SEP_MIN for m in elegidas):
            elegidas.append(n)
    elegidas.sort(key=lambda n: n[0])
    # 3) carriles por cuartiles de tono
    pitches = np.array([n[2] for n in elegidas], dtype=float)
    cortes = np.quantile(pitches, [0.25, 0.5, 0.75]) if len(pitches) else [0, 0, 0]
    mapa = []
    for s, e, p, a in elegidas:
        carril = int(np.searchsorted(cortes, p, side="right"))
        dur = e - s
        dur = round(min(max(dur, 0.0), LARGA_MAX), 3) if dur >= LARGA_MIN else 0.0
        mapa.append([round(float(s), 3), carril, dur])
    return mapa

if __name__ == "__main__":
    entrada, salida = sys.argv[1], sys.argv[2]
    notas = json.load(open(entrada))
    mapa = construir(notas)
    json.dump(mapa, open(salida, "w"))
    dur = max((m[0] for m in mapa), default=0)
    por_carril = [sum(1 for m in mapa if m[1] == c) for c in range(4)]
    densidad = len(mapa) / max(dur, 1)
    print(f"{len(notas)} notas detectadas -> {len(mapa)} en el mapa | {densidad:.2f} por segundo | carriles {por_carril} | barras largas {sum(1 for m in mapa if m[2] > 0)}")

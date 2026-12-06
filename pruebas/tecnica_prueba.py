"""Prueba de 🎸 Rasgueo / 🎸 Punteo / 🎶 Arpegio (Acordes JAT).
Arma una guitarra de prueba con las grabaciones reales de muestras/ (FreePats), sabiendo qué técnica va en cada
segundo; la pasa por Basic Pitch (android/app/src/main/assets/nmp.onnx) igual que Notas.kt y guarda:
  salida/<nombre>.bin   → mismo formato que /notas/<clave> en el celular (nT + ataques 0–255)
  salida/<nombre>.json  → la verdad (técnica por tramo, acordes y dirección de cada rasgueo)
Uso: python3 pruebas/tecnica_prueba.py [semilla] [ruido(0-1)]
JanOceans · JAT – Jorge Andrés Toledo · Cuenca, Ecuador · Dic 2026"""
import numpy as np, onnxruntime as ort, subprocess, json, sys, os

AQUI = os.path.dirname(os.path.abspath(__file__)); RAIZ = os.path.dirname(AQUI)
SR = 22050; HOP = 256; N = 43844; OLAP = 30; OLEN = OLAP * HOP; PASO = N - OLEN
CUERDAS = [40, 45, 50, 55, 59, 64]
FORMAS = {'G': [3, 2, 0, 0, 0, 3], 'C': [-1, 3, 2, 0, 1, 0], 'D': [-1, -1, 0, 2, 3, 2], 'Em': [0, 2, 2, 0, 0, 0],
          'Am': [-1, 0, 2, 2, 1, 0], 'F': [1, 3, 3, 2, 1, 1], 'E': [0, 2, 2, 1, 0, 0], 'Dm': [-1, -1, 0, 2, 3, 1]}
semilla = int(sys.argv[1]) if len(sys.argv) > 1 else 1
ruido = float(sys.argv[2]) if len(sys.argv) > 2 else 0.0
rng = np.random.default_rng(semilla)

_cache = {}
def muestra(m):
    m = int(min(84, max(40, m)))
    if m not in _cache:
        raw = subprocess.run(['ffmpeg', '-loglevel', 'error', '-i', f'{RAIZ}/muestras/acero/{m}.ogg', '-f', 'f32le', '-ac', '1', '-ar', str(SR), '-'], capture_output=True).stdout
        _cache[m] = np.frombuffer(raw, np.float32).copy()
    return _cache[m]

DUR = 0
pista = np.zeros(SR * 200, np.float32)
def tocar(t, midi, f, cuerda=None, largo=None):
    global DUR
    s = muestra(midi) * f
    if largo: s = s[:int(largo * SR)] * np.linspace(1, 0, min(len(s), int(largo * SR))) ** 0.3
    i = int(t * SR)
    pista[i:i + len(s)] += s
    DUR = max(DUR, t + len(s) / SR)

verdad = {'tramos': [], 'acordes': [], 'rasgueos': []}
t = 0.5
def tramo(tipo, t0, t1): verdad['tramos'].append([round(t0, 3), round(t1, 3), tipo])
def acorde(n, t0): verdad['acordes'].append([round(t0, 3), n])

def rasgueo(prog, compases, bpm, patron):
    global t
    t0 = t; neg = 60 / bpm
    for k in range(compases):
        n = prog[k % len(prog)]; acorde(n, t); fo = FORMAS[n]
        usadas = [c for c in range(6) if fo[c] >= 0]
        for (pos, d) in patron:                      # pos en negras dentro del compás de 4
            ti = t + pos * neg + rng.normal(0, 0.008)
            orden = usadas if d == 'D' else [c for c in usadas if c >= 2][::-1]
            paso = rng.uniform(0.008, 0.022) if d == 'D' else rng.uniform(0.006, 0.015)
            fz = rng.uniform(0.7, 1.0) * (1 if d == 'D' else 0.75)
            for j, c in enumerate(orden): tocar(ti + j * paso, CUERDAS[c] + fo[c], fz * rng.uniform(0.85, 1.1), c, largo=neg * 2.2)
            verdad['rasgueos'].append([round(ti, 3), d])
        t += 4 * neg
    tramo('rasgueo', t0, t)

def arpegio(prog, compases, bpm, figura):
    global t
    t0 = t; neg = 60 / bpm
    for k in range(compases):
        n = prog[k % len(prog)]; acorde(n, t); fo = FORMAS[n]
        usadas = [c for c in range(6) if fo[c] >= 0]
        for j, idx in enumerate(figura):            # corcheas
            c = usadas[min(idx, len(usadas) - 1)] if idx >= 0 else usadas[0]
            tocar(t + j * neg / 2 + rng.normal(0, 0.006), CUERDAS[c] + fo[c], rng.uniform(0.55, 0.85), c)
        t += 4 * neg
    tramo('arpegio', t0, t)

def punteo(melodia, bpm, acordes_de):
    global t
    t0 = t; neg = 60 / bpm
    for k, (m, d) in enumerate(melodia):
        if k % 8 == 0: acorde(acordes_de[(k // 8) % len(acordes_de)], t)
        tocar(t + rng.normal(0, 0.006), m, rng.uniform(0.6, 0.9), None, largo=d * neg * 1.1)
        t += d * neg
    tramo('punteo', t0, t)

PAT_BALADA = [(0, 'D'), (1, 'D'), (1.5, 'U'), (2.5, 'U'), (3, 'D'), (3.5, 'U')]
PAT_ROCK = [(0, 'D'), (0.5, 'D'), (1, 'D'), (1.5, 'U'), (2, 'D'), (2.5, 'D'), (3, 'D'), (3.5, 'U')]
rasgueo(['G', 'C', 'D', 'G'], 6, 92, PAT_BALADA)
arpegio(['Am', 'F', 'C', 'G'], 6, 80, [0, 2, 3, 4, 5, 4, 3, 2])          # p i m a … (todas suenan juntas)
pent = [57, 60, 62, 64, 67, 69, 67, 64, 62, 60, 57, 60, 64, 62, 60, 57]
mel = [(m, rng.choice([0.5, 0.5, 1])) for m in pent * 2]
punteo(mel, 96, ['Am', 'Dm', 'Am', 'E'])
rasgueo(['Em', 'Am', 'D', 'G'], 6, 120, PAT_ROCK)
arpegio(['C', 'G', 'Am', 'F'], 4, 70, [0, 3, 4, 5, 2, 5, 4, 3])
punteo([(m, 0.5) for m in [64, 66, 67, 69, 71, 69, 67, 66, 64, 62, 64, 67, 71, 72, 71, 67]], 100, ['Em', 'D'])
rasgueo(['C', 'G', 'Am', 'F'], 4, 100, PAT_BALADA)

audio = pista[:int((DUR + 0.5) * SR)]
if ruido > 0:   # lo que se cuela de otros instrumentos cuando la separación no es perfecta
    tt = np.arange(len(audio)) / SR
    bajo = np.zeros_like(audio)
    for (t0, n) in verdad['acordes']:
        r = {'G': 43, 'C': 36, 'D': 38, 'Em': 40, 'Am': 45, 'F': 41, 'E': 40, 'Dm': 38}[n]
        i = int(t0 * SR); L = int(1.5 * SR); f = 440 * 2 ** ((r - 69) / 12)
        bajo[i:i + L] += 0.25 * np.sin(2 * np.pi * f * tt[:L]) * np.exp(-tt[:L] * 1.5)
    audio = audio + ruido * (bajo + 0.03 * rng.normal(size=len(audio)).astype(np.float32))
audio = audio / max(1e-9, np.abs(audio).max()) * 0.8

s = ort.InferenceSession(f'{RAIZ}/android/app/src/main/assets/nmp.onnx')
ent = s.get_inputs()[0].name
sal = [o.name for o in s.get_outputs() if o.name.endswith(':2')] or [s.get_outputs()[1].name]
a = np.concatenate([np.zeros(OLEN // 2, np.float32), audio.astype(np.float32)])
ons = []
for i in range(0, len(a), PASO):
    w = a[i:i + N]
    if len(w) < N: w = np.pad(w, (0, N - len(w)))
    ons.append(s.run(sal, {ent: w[None, :, None]})[0][0])
nT = len(audio) // HOP
on = np.stack(ons)[:, OLAP // 2:-OLAP // 2, :].reshape(-1, 88)[:nT]
os.makedirs(f'{AQUI}/salida', exist_ok=True)
nom = f'tecnica_s{semilla}_r{int(ruido * 100)}'
with open(f'{AQUI}/salida/{nom}.bin', 'wb') as fh:
    fh.write(np.int32(nT).tobytes()); fh.write(np.clip(on * 255, 0, 255).astype(np.uint8).tobytes())
verdad['dur'] = round(DUR, 2)
json.dump(verdad, open(f'{AQUI}/salida/{nom}.json', 'w'))
subprocess.run(['ffmpeg', '-loglevel', 'error', '-y', '-f', 'f32le', '-ar', str(SR), '-ac', '1', '-i', '-', f'{AQUI}/salida/{nom}.mp3'], input=audio.astype(np.float32).tobytes())
print(nom, 'listo:', round(DUR, 1), 's,', nT, 'cuadros,', len(verdad['rasgueos']), 'rasgueos')

"""Prepara las muestras de guitarra de FreePats para el rasgueo de Acordes JAT.
Uso: python3 preparar_muestras.py <carpeta con acero/ y nylon/ descomprimidos> <carpeta destino muestras/>
- Lee el .sfz, toma una grabación por nota (la más fuerte "HV" en la de acero).
- Corta el silencio del inicio (para que el rasgueo vaya a tiempo), deja ~3 s con final suave.
- Iguala el volumen entre notas y guarda en OGG Vorbis mono (chico) + mapa.json.
"""
import sys, os, re, glob, json, subprocess, numpy as np

SR = 44100

def leer(f):
    raw = subprocess.run(['ffmpeg', '-loglevel', 'error', '-i', f, '-f', 'f32le', '-ac', '1', '-ar', str(SR), '-'], capture_output=True).stdout
    return np.frombuffer(raw, np.float32).astype(np.float64)

def escribir(f, x):
    subprocess.run(['ffmpeg', '-loglevel', 'error', '-y', '-f', 'f32le', '-ac', '1', '-ar', str(SR), '-i', '-',
                    '-c:a', 'libvorbis', '-q:a', '4', f], input=x.astype(np.float32).tobytes(), check=True)

def regiones(sfz):
    txt = open(sfz, encoding='utf-8', errors='ignore').read()
    out = []
    for bloque in txt.split('<region>')[1:]:
        kv = dict(re.findall(r'(\w+)=(\S+)', bloque))
        if 'key' in kv: lo = hi = cen = int(kv['key'])
        else: lo, hi = int(kv['lokey']), int(kv['hikey']); cen = int(kv.get('pitch_keycenter', hi))
        out.append({'lo': lo, 'hi': hi, 'centro': cen, 'archivo': kv['sample'], 'lovel': int(kv.get('lovel', 0))})
    return out

def preparar(sfz, destino, nombre):
    base = os.path.dirname(sfz)
    os.makedirs(destino, exist_ok=True)
    # por cada nota central: la grabación más fuerte (lovel más alto)
    mejor = {}
    for r in regiones(sfz):
        if r['centro'] < 38 or r['centro'] > 88: continue
        if r['centro'] not in mejor or r['lovel'] > mejor[r['centro']]['lovel']: mejor[r['centro']] = r
    mapa, niveles = {}, {}
    datos = {}
    for cen, r in sorted(mejor.items()):
        x = leer(os.path.join(base, r['archivo']))
        pico = np.abs(x).max()
        on = int(np.argmax(np.abs(x) > 0.05 * pico))
        x = x[max(0, on - int(0.002 * SR)):]
        largo = int((3.2 if cen < 52 else 2.8 if cen < 64 else 2.4) * SR)
        x = x[:largo]
        n = len(x); fa = min(int(0.35 * SR), n // 3)
        x[n - fa:] *= np.linspace(1, 0, fa) ** 2
        x[:int(0.001 * SR)] *= np.linspace(0, 1, int(0.001 * SR))
        datos[cen] = x
        niveles[cen] = np.sqrt((x[:int(0.4 * SR)] ** 2).mean())
    ref = np.median(list(niveles.values()))
    for cen, x in datos.items():
        g = min(4.0, ref / niveles[cen]) * 0.5
        y = np.clip(x * g, -0.99, 0.99)
        escribir(os.path.join(destino, f'{cen}.ogg'), y)
        mapa[cen] = os.path.basename(mejor[cen]['archivo'])
    json.dump({'nombre': nombre, 'notas': sorted(mapa)}, open(os.path.join(destino, 'mapa.json'), 'w'))
    print(nombre, len(mapa), 'notas', min(mapa), '→', max(mapa))

if __name__ == '__main__':
    org, dst = sys.argv[1], sys.argv[2]
    preparar(glob.glob(os.path.join(org, 'acero', '*', '*.sfz'))[0], os.path.join(dst, 'acero'), 'Acero (FreePats FSS Steel-String Guitar)')
    preparar(glob.glob(os.path.join(org, 'nylon', '*', '*.sfz'))[0], os.path.join(dst, 'nylon'), 'Nylon (FreePats Spanish Classical Guitar)')

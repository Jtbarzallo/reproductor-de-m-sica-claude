"""Referencia en Python de la separación de voz (MDX-Net, Kim_Vocal_2).
La versión Kotlin de la app hace exactamente estos pasos."""
import numpy as np, onnxruntime as ort, sys, time, subprocess

NFFT, HOP, DIMF, DIMT = 7680, 1024, 3072, 256
CHUNK = HOP * (DIMT - 1)          # 261120 muestras (~5,9 s)
TRIM = NFFT // 2
GEN = CHUNK - 2 * TRIM
WIN = (0.5 - 0.5 * np.cos(2 * np.pi * np.arange(NFFT) / NFFT)).astype(np.float64)  # Hann periódica
COMP = 1.009

def stft(x):  # x: (CHUNK,) -> (DIMF, DIMT) complejo
    p = NFFT // 2
    xp = np.pad(x, (p, p), mode='reflect')
    fr = np.stack([xp[t*HOP:t*HOP+NFFT] * WIN for t in range(DIMT)], 1)
    return np.fft.rfft(fr, axis=0)[:DIMF]

def istft(S):  # (DIMF, DIMT) -> (CHUNK,)
    full = np.zeros((NFFT//2+1, DIMT), complex); full[:DIMF] = S
    fr = np.fft.irfft(full, n=NFFT, axis=0) * WIN[:, None]
    n = NFFT + HOP * (DIMT - 1)
    y = np.zeros(n); w = np.zeros(n)
    for t in range(DIMT):
        y[t*HOP:t*HOP+NFFT] += fr[:, t]; w[t*HOP:t*HOP+NFFT] += WIN**2
    p = NFFT // 2
    y = y[p:p+CHUNK]; w = w[p:p+CHUNK]
    return y / np.maximum(w, 1e-8)

def separar(mix, modelo):  # mix: (2, n) float
    s = ort.InferenceSession(modelo, providers=['CPUExecutionProvider'])
    n = mix.shape[1]; pad = GEN - n % GEN
    mp = np.concatenate([np.zeros((2, TRIM)), mix, np.zeros((2, pad + TRIM))], 1)
    out = []
    for i in range(0, n + pad, GEN):
        w = mp[:, i:i+CHUNK]
        L, R = stft(w[0]), stft(w[1])
        x = np.stack([L.real, L.imag, R.real, R.imag])[None].astype(np.float32)
        y = s.run(None, {'input': x})[0][0]
        vL = istft(y[0] + 1j*y[1]); vR = istft(y[2] + 1j*y[3])
        out.append(np.stack([vL, vR])[:, TRIM:-TRIM])
        print(f'{min(i+GEN, n)/n*100:.0f}%', end=' ', flush=True)
    return np.concatenate(out, 1)[:, :n] * COMP

def leer(f):
    raw = subprocess.run(['ffmpeg', '-loglevel', 'error', '-i', f, '-f', 'f32le', '-ac', '2', '-ar', '44100', '-'], capture_output=True).stdout
    return np.frombuffer(raw, np.float32).reshape(-1, 2).T.astype(np.float64)

def escribir(f, x):
    subprocess.run(['ffmpeg', '-loglevel', 'error', '-y', '-f', 'f32le', '-ac', '2', '-ar', '44100', '-i', '-', f],
                   input=np.clip(x.T, -1, 1).astype(np.float32).tobytes())

if __name__ == '__main__':
    mix = leer(sys.argv[1]); t = time.time()
    v = separar(mix, sys.argv[2]); print('\ntiempo', round(time.time() - t, 1), 's para', round(mix.shape[1] / 44100, 1), 's')
    escribir(sys.argv[3], v); escribir(sys.argv[3].replace('.wav', '_resto.wav'), mix - v)
    np.save(sys.argv[3].replace('.wav', '.npy'), v.astype(np.float32))

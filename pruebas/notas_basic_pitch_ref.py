"""Referencia en Python: notas de la guitarra con Basic Pitch (nmp.onnx) + extracción de notas
(igual que basic_pitch.note_creation.output_to_notes_polyphonic, con onset 0.5, frame 0.3, mínimo 11 cuadros)."""
import numpy as np, onnxruntime as ort, subprocess, sys, json

SR = 22050; HOP = 256; N = 43844; OLAP = 30; OLEN = OLAP * HOP; PASO = N - OLEN
FPS = SR / HOP

def leer(f):
    raw = subprocess.run(['ffmpeg', '-loglevel', 'error', '-i', f, '-f', 'f32le', '-ac', '1', '-ar', str(SR), '-'], capture_output=True).stdout
    return np.frombuffer(raw, np.float32).copy()

def modelo(audio, ruta='pkg/basic_pitch/saved_models/icassp_2022/nmp.onnx'):
    s = ort.InferenceSession(ruta)
    n0 = len(audio)
    a = np.concatenate([np.zeros(OLEN // 2, np.float32), audio])
    sal = {'note': [], 'onset': [], 'contour': []}
    for i in range(0, len(a), PASO):
        w = a[i:i + N]
        if len(w) < N: w = np.pad(w, (0, N - len(w)))
        r = s.run(['StatefulPartitionedCall:1', 'StatefulPartitionedCall:2'], {'serving_default_input_2:0': w[None, :, None]})
        sal['note'].append(r[0][0]); sal['onset'].append(r[1][0])
    nf = int(np.floor(n0 * FPS / SR))
    out = {}
    for k in ('note', 'onset'):
        x = np.stack(sal[k])[:, OLAP // 2:-OLAP // 2, :]
        out[k] = x.reshape(-1, 88)[:nf]
    return out

def tiempos(n):
    t = np.arange(n) * HOP / SR
    vent = np.floor(np.arange(n) / 172)
    off = (HOP / SR) * (172 - N / HOP) + 0.0018
    return t - off * vent

def notas(frames, onsets, onset_t=0.5, frame_t=0.3, min_len=11, energia=11):
    frames = frames.copy(); onsets = onsets.copy(); nT = frames.shape[0]
    # onsets deducidos de los saltos de energía
    difs = []
    for n in (1, 2):
        fa = np.concatenate([np.zeros((n, 88)), frames])
        difs.append(fa[n:] - fa[:-n])
    fd = np.min(difs, axis=0); fd[fd < 0] = 0; fd[:2] = 0
    fd = onsets.max() * fd / max(fd.max(), 1e-9)
    onsets = np.maximum(onsets, fd)
    # picos en el tiempo
    picos = np.zeros_like(onsets)
    pk = (onsets[1:-1] > onsets[:-2]) & (onsets[1:-1] > onsets[2:])
    picos[1:-1][pk] = onsets[1:-1][pk]
    ti, fi = np.where(picos >= onset_t)
    orden = np.lexsort((fi, ti))[::-1]
    resto = frames.copy(); ev = []
    for k in orden:
        t0, f = ti[k], fi[k]
        if t0 >= nT - 1: continue
        i = t0 + 1; c = 0
        while i < nT - 1 and c < energia:
            c = c + 1 if resto[i, f] < frame_t else 0
            i += 1
        i -= c
        if i - t0 <= min_len: continue
        resto[t0:i, f] = 0
        if f < 87: resto[t0:i, f + 1] = 0
        if f > 0: resto[t0:i, f - 1] = 0
        ev.append((int(t0), int(i), int(f + 21), float(frames[t0:i, f].mean())))
    # truco melodía: notas largas sin ataque claro
    while resto.max() > frame_t:
        im, f = np.unravel_index(np.argmax(resto), resto.shape)
        resto[im, f] = 0
        i = im + 1; c = 0
        while i < nT - 1 and c < energia:
            c = c + 1 if resto[i, f] < frame_t else 0
            resto[i, f] = 0
            if f < 87: resto[i, f + 1] = 0
            if f > 0: resto[i, f - 1] = 0
            i += 1
        ie = i - 1 - c
        i = im - 1; c = 0
        while i > 0 and c < energia:
            c = c + 1 if resto[i, f] < frame_t else 0
            resto[i, f] = 0
            if f < 87: resto[i, f + 1] = 0
            if f > 0: resto[i, f - 1] = 0
            i -= 1
        is_ = i + 1 + c
        if ie - is_ <= min_len: continue
        ev.append((int(is_), int(ie), int(f + 21), float(frames[is_:ie, f].mean())))
    return ev

if __name__ == '__main__':
    a = leer(sys.argv[1])
    o = modelo(a)
    np.save('frames.npy', o['note']); np.save('onsets.npy', o['onset'])
    ev = notas(o['note'], o['onset'])
    T = tiempos(o['note'].shape[0])
    res = sorted([(round(float(T[s]), 3), round(float(T[e]), 3), m, round(amp, 3)) for s, e, m, amp in ev])
    json.dump(res, open(sys.argv[2], 'w'))
    print(len(res), 'notas')

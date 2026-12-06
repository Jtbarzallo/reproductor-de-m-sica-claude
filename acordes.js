/* Acordes JAT — detecta los acordes de una canción escuchando el audio y dibuja cómo tocarlos en guitarra.
   Se usa en el Reproductor JAT (pantalla "Acordes") y en el ícono "Acordes JAT".
   JanOceans · JAT – Jorge Andrés Toledo · Cuenca, Ecuador · Dic 2026 */
(function(raiz){
'use strict';

const NOM = ['C','C#','D','Eb','E','F','F#','G','Ab','A','Bb','B'];
const TIPOS = [
  {suf: '',  int: [0, 4, 7],     w: [1, 0.85, 0.9]},
  {suf: 'm', int: [0, 3, 7],     w: [1, 0.85, 0.9]},
  {suf: '7', int: [0, 4, 7, 10], w: [1, 0.8, 0.8, 0.65]}
];

// ---------- FFT ----------
function fft(re, im){
  const n = re.length;
  for(let i = 1, j = 0; i < n; i++){
    let b = n >> 1; for(; j & b; b >>= 1) j ^= b; j ^= b;
    if(i < j){ let t = re[i]; re[i] = re[j]; re[j] = t; t = im[i]; im[i] = im[j]; im[j] = t; }
  }
  for(let len = 2; len <= n; len <<= 1){
    const a = -2 * Math.PI / len, wr = Math.cos(a), wi = Math.sin(a), h = len >> 1;
    for(let i = 0; i < n; i += len){
      let cr = 1, ci = 0;
      for(let k = 0; k < h; k++){
        const p = i + k, q = p + h;
        const tr = re[q] * cr - im[q] * ci, ti = re[q] * ci + im[q] * cr;
        re[q] = re[p] - tr; im[q] = im[p] - ti; re[p] += tr; im[p] += ti;
        const t = cr * wr - ci * wi; ci = cr * wi + ci * wr; cr = t;
      }
    }
  }
}

const M_MIN = 28, M_MAX = 96, NM = M_MAX - M_MIN;   // de Mi1 (41 Hz) a Do7

// ---------- Análisis ----------
// d: Float32Array mono, sr: muestras por segundo (mejor 11025). progreso(0..1) opcional.
async function analizar(d, sr, progreso, P){
  P = Object.assign({cambio: 3, siete: 0.08, bajo: 0.3, bajo35: 0.2, diat: 0.05, agudo: 0.3, suav: 4, lam: 10, desfase: 0.1}, P || {});
  const N = 8192, HOP = Math.round(sr * 0.1);          // un cuadro cada 0,1 s
  const nF = Math.max(0, Math.floor((d.length - N) / HOP) + 1);
  const win = new Float64Array(N); for(let i = 0; i < N; i++) win[i] = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / (N - 1));
  const re = new Float64Array(N), im = new Float64Array(N);
  const kMin = Math.max(1, Math.floor(midiHz(M_MIN - 0.5) * N / sr)), kMax = Math.min(N / 2 - 1, Math.ceil(midiHz(M_MAX + 0.5) * N / sr));
  const espec = new Array(nF), energia = new Float64Array(nF);
  // 1) espectro y afinación (las grabaciones no siempre están en La 440 exacto)
  let afS = 0, afC = 0;
  const kMidi = new Float64Array(kMax + 1);
  for(let k = kMin; k <= kMax; k++) kMidi[k] = 69 + 12 * Math.log2(k * sr / N / 440);
  for(let f = 0; f < nF; f++){
    const o = f * HOP; let e = 0;
    for(let i = 0; i < N; i++){ const v = d[o + i]; re[i] = v * win[i]; im[i] = 0; }
    for(let i = 0; i < N; i += 4){ const v = d[o + i]; e += v * v; }
    energia[f] = Math.sqrt(e / (N / 4));
    fft(re, im);
    const mag = new Float32Array(kMax + 1);
    for(let k = kMin; k <= kMax; k++) mag[k] = Math.sqrt(re[k] * re[k] + im[k] * im[k]);
    espec[f] = mag;
    if(f % 3 === 0){
      for(let k = kMin + 1; k < kMax; k++){
        const m = mag[k];
        if(m > mag[k - 1] && m >= mag[k + 1] && kMidi[k] > 45){
          const a = mag[k - 1], c = mag[k + 1], den = a - 2 * m + c;
          const p = den ? 0.5 * (a - c) / den : 0;
          const midi = 69 + 12 * Math.log2((k + p) * sr / N / 440);
          const ang = 2 * Math.PI * (midi - Math.round(midi));
          afS += m * Math.sin(ang); afC += m * Math.cos(ang);
        }
      }
    }
    if(progreso && f % 150 === 0){ progreso(0.6 * f / nF); await new Promise(r => setTimeout(r, 0)); }
  }
  const afinacion = Math.atan2(afS, afC) / (2 * Math.PI);   // en semitonos (-0,5..0,5)
  // 2) cada cuadro → fuerza de cada nota (semitono), quitando armónicos
  const pesoK = [];   // para cada k: [nota, peso] repartido en dos semitonos vecinos
  for(let k = kMin; k <= kMax; k++){
    pesoK[k] = Math.round(kMidi[k] - afinacion - M_MIN);
  }
  const tre = new Array(nF), baj = new Array(nF);
  const S = new Float64Array(NM + 1);
  const ARM = [[12, 0.5], [19, 0.35], [24, 0.25], [28, 0.2]];
  for(let f = 0; f < nF; f++){
    S.fill(0);
    const mag = espec[f];
    for(let k = kMin; k <= kMax; k++){        // cada semitono toma su pico más fuerte (una nota es un pico, el ruido se reparte)
      const a = pesoK[k], v = mag[k];
      if(a >= 0 && a <= NM && v > S[a]) S[a] = v;
    }
    // blanqueo: se resta el promedio de alrededor (quita el "colchón" de ruido y bombo)
    const W = new Float64Array(NM + 1);
    for(let m = 0; m <= NM; m++){
      let s = 0, c = 0; for(let j = m - 6; j <= m + 6; j++) if(j >= 0 && j <= NM){ s += S[j]; c++; }
      W[m] = Math.max(0, S[m] - s / c);
    }
    // quitar armónicos: lo que suena en una nota grave también "suena" en su octava, quinta…
    for(let m = 0; m <= NM; m++){
      const v = W[m]; if(v <= 0) continue;
      for(const [h, w] of ARM){ const j = m + h; if(j <= NM) W[j] = Math.max(0, W[j] - v * w); }
    }
    const t = new Float64Array(12), b = new Float64Array(12);
    for(let m = 0; m <= NM; m++){
      const midi = m + M_MIN, pc = midi % 12, v = W[m];
      if(midi >= 52 && midi <= 84) t[pc] += midi < 72 ? v : v * P.agudo;                              // acompañamiento (Mi3..Do6)
      if(midi >= 36 && midi < 55) b[pc] += v * (midi < 48 ? 1 : 0.5);      // bajo (Do2..Fa#3)
    }
    tre[f] = t; baj[f] = b;
    espec[f] = null;
    if(progreso && f % 300 === 0){ progreso(0.6 + 0.25 * f / nF); await new Promise(r => setTimeout(r, 0)); }
  }
  // suavizado (los acordes duran: se promedia ±0,3 s)
  const suave = (arr, r) => arr.map((_, f) => {
    const s = new Float64Array(12); let c = 0;
    for(let j = f - r; j <= f + r; j++) if(j >= 0 && j < nF){ for(let p = 0; p < 12; p++) s[p] += arr[j][p]; c++; }
    for(let p = 0; p < 12; p++) s[p] /= c || 1;
    return s;
  });
  const T = suave(tre, P.suav), B = suave(baj, P.suav);
  // 4) cada cuadro contra cada acorde
  const ACS = [];
  for(let r = 0; r < 12; r++) for(let ti = 0; ti < TIPOS.length; ti++) ACS.push({r, ti});
  const plant = ACS.map(({r, ti}) => {
    const v = new Float64Array(12), tp = TIPOS[ti];
    tp.int.forEach((x, i) => v[(r + x) % 12] = tp.w[i]);
    let n = 0; for(const x of v) n += x * x; n = Math.sqrt(n);
    return v.map(x => x / n);
  });
  const nA = ACS.length, NADA = nA;   // último estado = sin acorde
  const umbralE = percentil(Array.from(energia), 0.5) * 0.08;
  const resolver = diat => {
  const punt = new Array(nF);
  for(let f = 0; f < nF; f++){
    const c = T[f], b = B[f];
    let n = 0; const cl = new Float64Array(12);
    for(let p = 0; p < 12; p++){ cl[p] = Math.log(1 + 20 * c[p]); }
    let mx = 0; for(let p = 0; p < 12; p++) mx = Math.max(mx, cl[p]);
    for(let p = 0; p < 12; p++){ cl[p] /= mx || 1; n += cl[p] * cl[p]; } n = Math.sqrt(n) || 1;
    let bs = 0; for(let p = 0; p < 12; p++) bs += b[p];
    const sc = new Float64Array(nA + 1);
    for(let a = 0; a < nA; a++){
      let s = 0; const pl = plant[a]; for(let p = 0; p < 12; p++) s += pl[p] * cl[p];
      s /= n;
      const {r, ti} = ACS[a];
      if(bs > 0){
        const br = b[r] / bs, b3 = b[(r + TIPOS[ti].int[1]) % 12] / bs, b5 = b[(r + 7) % 12] / bs;
        s += P.bajo * br + P.bajo35 * Math.max(b3, b5);
      }
      if(diat.has(nombreAc(r, ti))) s += P.diat;
      if(ti === 2) s -= P.siete;            // el 7 solo si se oye claro
      sc[a] = s;
    }
    sc[NADA] = energia[f] < umbralE || mx < 0.05 ? 2 : 0.35;
    punt[f] = sc;
  }
  // 5) camino más probable (Viterbi): cambiar de acorde cuesta, así no "parpadea"
  const LAM = P.lam, CAMBIO = P.cambio;
  let prev = new Float64Array(nA + 1), cur = new Float64Array(nA + 1);
  const atras = new Array(nF);
  for(let a = 0; a <= nA; a++) prev[a] = LAM * (punt[0] ? punt[0][a] : 0);
  for(let f = 1; f < nF; f++){
    let mejor = -Infinity, mA = 0;
    for(let a = 0; a <= nA; a++) if(prev[a] > mejor){ mejor = prev[a]; mA = a; }
    const bk = new Uint8Array(nA + 1);
    for(let a = 0; a <= nA; a++){
      const quedarse = prev[a], saltar = mejor - CAMBIO;
      if(quedarse >= saltar){ cur[a] = quedarse; bk[a] = a; } else { cur[a] = saltar; bk[a] = mA; }
      cur[a] += LAM * punt[f][a];
    }
    atras[f] = bk; [prev, cur] = [cur, prev];
  }
  const camino = new Int16Array(nF);
  if(nF){
    let a = 0, mx = -Infinity; for(let x = 0; x <= nA; x++) if(prev[x] > mx){ mx = prev[x]; a = x; }
    for(let f = nF - 1; f >= 0; f--){ camino[f] = a; if(f) a = atras[f][a]; }
  }
  return camino;
  };
  // 3) primero sin saber el tono; con esos acordes se calcula el tono y se repite prefiriendo sus acordes
  let camino = resolver(new Set());
  const dur = {};
  for(let f = 0; f < nF; f++) if(camino[f] !== NADA){ const {r, ti} = ACS[camino[f]]; const k = NOM[r] + (ti === 1 ? 'm' : ''); dur[k] = (dur[k] || 0) + 1; }
  const nomF = f => { const {r, ti} = ACS[camino[f]]; return NOM[r] + (ti === 1 ? 'm' : ''); };
  let primero = null, ultimo = null;
  for(let f = 0; f < nF; f++) if(camino[f] !== NADA){ primero = nomF(f); break; }
  for(let f = nF - 1; f >= 0; f--) if(camino[f] !== NADA){ ultimo = nomF(f); break; }
  let tono = {r: 0, m: false, v: -1};
  for(let r = 0; r < 12; r++) for(const m of [false, true]){
    const t = {r, m}, set = new Set(diatonicos(t).map(x => x.replace('7', '')));
    let v = 0; for(const k in dur) if(set.has(k)) v += dur[k];
    const tonica = NOM[r] + (m ? 'm' : '');
    v += 0.6 * (dur[tonica] || 0);
    if(primero === tonica) v += 0.1 * nF;          // las canciones suelen empezar y terminar en su tono
    if(ultimo === tonica) v += 0.1 * nF;
    if(v > tono.v) tono = {r, m, v};
  }
  camino = resolver(new Set(diatonicos(tono)));
  // 6) tramos, con el bajo (D/F#, G/B…) cuando se oye claro
  const off = (N / 2) / sr;   // el cuadro mira hacia adelante: su centro está N/2 después
  const seg = [];
  for(let f = 0; f < nF;){
    let g = f; while(g < nF && camino[g] === camino[f]) g++;
    const a = camino[f];
    let nombre = 'N';
    if(a !== NADA){
      const {r, ti} = ACS[a];
      nombre = nombreAc(r, ti);
      const bb = new Float64Array(12); for(let j = f; j < g; j++) for(let p = 0; p < 12; p++) bb[p] += baj[j][p];
      let top = 0; for(let p = 1; p < 12; p++) if(bb[p] > bb[top]) top = p;
      let sb = 0; for(let p = 0; p < 12; p++) sb += bb[p];
      const tonos = TIPOS[ti].int.map(x => (r + x) % 12);
      if(top !== r && tonos.includes(top) && sb > 0 && bb[top] / sb > 0.35 && bb[top] > 1.8 * bb[r]) nombre += '/' + NOM[top];
    }
    const t0 = Math.max(0, f === 0 ? 0 : f * HOP / sr + off + P.desfase);
    seg.push([Math.round(t0 * 100) / 100, nombre]);
    f = g;
  }
  // tramos muy cortos (< 0,6 s) se juntan con el anterior
  const limpio = [];
  for(let i = 0; i < seg.length; i++){
    const fin = i + 1 < seg.length ? seg[i + 1][0] : d.length / sr;
    if(limpio.length && fin - seg[i][0] < 0.6){ continue; }
    if(limpio.length && limpio[limpio.length - 1][1] === seg[i][1]) continue;
    limpio.push(seg[i]);
  }
  const res = {v: 2, dur: Math.round(d.length / sr * 100) / 100, tono: NOM[tono.r] + (tono.m ? 'm' : ''), seg: limpio};
  if(progreso) progreso(0.9);
  await new Promise(r => setTimeout(r, 0));
  const gol = await analizarGolpes(d, sr);
  if(gol){
    // los cambios de acorde se acercan al golpe más cercano (en la música cambian en el golpe)
    const G = gol.golpes, per = 60 / gol.bpm;
    for(const sg of res.seg){
      if(sg[0] === 0) continue;
      const j = cercano(G, sg[0]);
      if(j >= 0 && Math.abs(G[j] - sg[0]) < 0.4 * per) sg[0] = G[j];
    }
    res.seg = res.seg.filter((sg, i, A) => i === 0 || sg[0] > A[i - 1][0] + 0.05);
    Object.assign(res, gol, compas(gol, res.seg));
  }
  if(progreso) progreso(1);
  return res;
}


// ---------- Golpes (beats) de la canción ----------
function cercano(G, t){
  let lo = 0, hi = G.length - 1; if(hi < 0) return -1;
  while(hi - lo > 1){ const m = (lo + hi) >> 1; if(G[m] < t) lo = m; else hi = m; }
  return Math.abs(G[lo] - t) <= Math.abs(G[hi] - t) ? lo : hi;
}
// Devuelve {bpm, golpes:[segundos...], _on: fuerza de cada momento (para sugerir el rasgueo)}
async function analizarGolpes(d, sr){
  const N = 512, H = 128, nF = Math.floor((d.length - N) / H);
  if(nF < 200) return null;
  const re = new Float64Array(N), im = new Float64Array(N), win = new Float64Array(N);
  for(let i = 0; i < N; i++) win[i] = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / (N - 1));
  const K = N / 2, prev = new Float64Array(K), on = new Float32Array(nF);
  for(let f = 0; f < nF; f++){
    const o = f * H;
    for(let i = 0; i < N; i++){ re[i] = d[o + i] * win[i]; im[i] = 0; }
    fft(re, im);
    let s = 0;
    for(let k = 1; k < K; k++){ const m = Math.log(1 + 100 * Math.sqrt(re[k] * re[k] + im[k] * im[k])); const df = m - prev[k]; if(df > 0) s += df; prev[k] = m; }
    on[f] = s;
    if(f % 4000 === 0) await new Promise(r => setTimeout(r, 0));
  }
  // quitar el promedio de alrededor (1 s) y normalizar
  const fps = sr / H, W = Math.round(fps * 0.5), o = new Float32Array(nF);
  let acc = 0; const pre = new Float64Array(nF + 1); for(let i = 0; i < nF; i++){ acc += on[i]; pre[i + 1] = acc; }
  let sd = 0;
  for(let i = 0; i < nF; i++){ const a = Math.max(0, i - W), b = Math.min(nF, i + W + 1); o[i] = Math.max(0, on[i] - (pre[b] - pre[a]) / (b - a)); sd += o[i] * o[i]; }
  sd = Math.sqrt(sd / nF) || 1; for(let i = 0; i < nF; i++) o[i] /= sd;
  // tempo: autocorrelación con preferencia por ~110 golpes por minuto
  let best = 0, lagB = 0;
  const lMin = Math.round(fps * 60 / 180), lMax = Math.round(fps * 60 / 60);
  for(let lag = lMin; lag <= lMax; lag++){
    let s = 0; for(let i = lag; i < nF; i++) s += o[i] * o[i - lag];
    s /= (nF - lag);
    const bpm = 60 * fps / lag; s *= Math.exp(-0.5 * Math.pow(Math.log2(bpm / 110) / 0.9, 2));
    if(s > best){ best = s; lagB = lag; }
  }
  if(!lagB) return null;
  // seguimiento de golpes (programación dinámica): golpes donde hay fuerza, separados más o menos un periodo
  const P = lagB, score = new Float32Array(nF), atras = new Int32Array(nF).fill(-1), ALFA = 100;
  for(let i = 0; i < nF; i++){
    let m = 0, mj = -1;
    for(let j = i - 2 * P; j <= i - Math.round(P / 2); j++){
      if(j < 0) continue;
      const v = score[j] - ALFA * Math.pow(Math.log((i - j) / P), 2);
      if(mj < 0 || v > m){ m = v; mj = j; }
    }
    score[i] = o[i] + (mj >= 0 ? Math.max(0, m) : 0); atras[i] = mj >= 0 && m > 0 ? mj : -1;
  }
  let i = nF - 1, mx = -Infinity; for(let k = Math.max(0, nF - P); k < nF; k++) if(score[k] > mx){ mx = score[k]; i = k; }
  const golpes = [];
  while(i >= 0){ golpes.push(Math.round(((i * H + N / 2) / sr) * 1000) / 1000); i = atras[i]; }
  golpes.reverse();
  if(golpes.length < 8) return null;
  // tempo real = mediana de las distancias
  const dist = golpes.slice(1).map((g, k) => g - golpes[k]).sort((a, b) => a - b);
  const bpm = Math.round(60 / dist[dist.length >> 1]);
  return {bpm, golpes: golpes.map(g => Math.round(g * 100) / 100), _on: o, _fps: fps};
}
// Dónde empieza el compás (los acordes suelen cambiar en el golpe 1) y forma de rasguear sugerida
function compas(gol, seg){
  const G = gol.golpes, cnt = [0, 0, 0, 0];
  for(const sg of seg){ const j = cercano(G, sg[0]); if(j >= 0 && Math.abs(G[j] - sg[0]) < 0.08) cnt[j % 4]++; }
  let fase = 0; for(let k = 1; k < 4; k++) if(cnt[k] > cnt[fase]) fase = k;
  let sug = 'balada';
  if(gol._on){
    const o = gol._on, fps = gol._fps, perfil = new Float64Array(8);
    const val = t => { const i = Math.round(t * fps - 2); let m = 0; for(let k = i - 2; k <= i + 2; k++) if(k >= 0 && k < o.length) m = Math.max(m, o[k]); return m; };
    for(let j = fase; j + 4 < G.length; j += 4) for(let b = 0; b < 4; b++){
      perfil[b * 2] += val(G[j + b]); perfil[b * 2 + 1] += val((G[j + b] + G[j + b + 1]) / 2);
    }
    let mx = 0; for(const v of perfil) mx = Math.max(mx, v);
    for(let k = 0; k < 8; k++) perfil[k] /= mx || 1;
    let mejor = -2;
    for(const [k, p] of Object.entries(PATRONES)){
      if(p.comp !== 4 || k === 'punteo' || p.sinSug) continue;
      const v = new Float64Array(8); for(const [b, , f] of p.g) v[Math.round(b * 2)] = f;
      let nu = 0, na = 0, nb = 0; for(let x = 0; x < 8; x++){ nu += v[x] * perfil[x]; na += v[x] * v[x]; nb += perfil[x] * perfil[x]; }
      const c = nu / Math.sqrt(na * nb || 1) - (k === 'lento' ? 0.1 : 0);
      if(c > mejor){ mejor = c; sug = k; }
    }
  }
  return {fase, sug, _on: undefined, _fps: undefined};
}

function midiHz(m){ return 440 * Math.pow(2, (m - 69) / 12); }
function percentil(a, q){ if(!a.length) return 0; const s = a.slice().sort((x, y) => x - y); return s[Math.min(s.length - 1, Math.floor(q * s.length))]; }
function nombreAc(r, ti){ return NOM[r] + TIPOS[ti].suf; }
function estimarTono(c){
  const MAY = [6.35,2.23,3.48,2.33,4.38,4.09,2.52,5.19,2.39,3.66,2.29,2.88], MEN = [6.33,2.68,3.52,5.38,2.60,3.53,2.54,4.75,3.98,2.69,3.34,3.17];
  const corr = (pf, t) => {
    let ma = 0, mb = 0; for(let i = 0; i < 12; i++){ ma += c[(i + t) % 12]; mb += pf[i]; } ma /= 12; mb /= 12;
    let nu = 0, da = 0, db = 0;
    for(let i = 0; i < 12; i++){ const x = c[(i + t) % 12] - ma, y = pf[i] - mb; nu += x * y; da += x * x; db += y * y; }
    return nu / Math.sqrt(da * db || 1);
  };
  let m = {v: -2, r: 0, m: false};
  for(let t = 0; t < 12; t++){ const a = corr(MAY, t), b = corr(MEN, t); if(a > m.v) m = {v: a, r: t, m: false}; if(b > m.v) m = {v: b, r: t, m: true}; }
  return m;
}
function diatonicos(t){
  const r = t.m ? (t.r + 3) % 12 : t.r;   // se usa la mayor relativa
  const ac = [[0,''],[2,'m'],[4,'m'],[5,''],[7,''],[9,'m'],[7,'7'],[4,''],[2,'']];
  return ac.map(([x, s]) => NOM[(r + x) % 12] + s);
}

// ---------- Nombres, transportar y cejilla ----------
const ALIAS = {'Db':'C#','D#':'Eb','Gb':'F#','G#':'Ab','A#':'Bb','Cb':'B','Fb':'E','E#':'F','B#':'C'};
function partes(n){
  const m = /^([A-G][#b]?)(m|7|m7|maj7)?(?:\/([A-G][#b]?))?$/.exec(n || '');
  if(!m) return null;
  const raizN = ALIAS[m[1]] || m[1], bajo = m[3] ? (ALIAS[m[3]] || m[3]) : null;
  return {r: NOM.indexOf(raizN), suf: m[2] || '', b: bajo ? NOM.indexOf(bajo) : -1};
}
function armar(p){ return NOM[p.r] + p.suf + (p.b >= 0 ? '/' + NOM[p.b] : ''); }
function transportar(n, s){
  const p = partes(n); if(!p) return n;
  p.r = ((p.r + s) % 12 + 12) % 12; if(p.b >= 0) p.b = ((p.b + s) % 12 + 12) % 12;
  return armar(p);
}
function simplificar(n){
  const p = partes(n); if(!p) return n;
  p.suf = p.suf === 'm7' ? 'm' : (p.suf === '7' || p.suf === 'maj7') ? '' : p.suf; p.b = -1;
  return armar(p);
}
// Cejilla que deja más acordes "abiertos" (fáciles, sin barra)
function mejorCejilla(nombres){
  const usados = [...new Set(nombres.filter(n => n && n !== 'N'))];
  if(!usados.length) return 0;
  let mejor = {c: 0, p: Infinity};
  for(let c = 0; c <= 7; c++){
    let p = c * 0.6;
    for(const n of usados){ const f = forma(transportar(n, -c)); p += !f ? 3 : f.barra ? 1.5 : 0; }
    if(p < mejor.p) mejor = {c, p};
  }
  return mejor.c;
}

// ---------- Formas de guitarra (cuerdas 6→1, -1 = no se toca) ----------
// [trastes, dedos, barra?]
const F = (t, dd, ba) => ({t: t.split(',').map(x => x === 'x' ? -1 : +x), d: dd ? dd.split(',').map(Number) : null, barra: ba || 0});
const FORMAS = {
  'C': F('x,3,2,0,1,0','0,3,2,0,1,0'),       'C#': F('x,4,6,6,6,4','0,1,2,3,4,1',4), 'D': F('x,x,0,2,3,2','0,0,0,1,3,2'),
  'Eb': F('x,6,8,8,8,6','0,1,2,3,4,1',6),     'E': F('0,2,2,1,0,0','0,2,3,1,0,0'),    'F': F('1,3,3,2,1,1','1,3,4,2,1,1',1),
  'F#': F('2,4,4,3,2,2','1,3,4,2,1,1',2),     'G': F('3,2,0,0,0,3','2,1,0,0,0,3'),    'Ab': F('4,6,6,5,4,4','1,3,4,2,1,1',4),
  'A': F('x,0,2,2,2,0','0,0,1,2,3,0'),        'Bb': F('x,1,3,3,3,1','0,1,2,3,4,1',1), 'B': F('x,2,4,4,4,2','0,1,2,3,4,1',2),
  'Cm': F('x,3,5,5,4,3','0,1,3,4,2,1',3),     'C#m': F('x,4,6,6,5,4','0,1,3,4,2,1',4),'Dm': F('x,x,0,2,3,1','0,0,0,2,3,1'),
  'Ebm': F('x,6,8,8,7,6','0,1,3,4,2,1',6),    'Em': F('0,2,2,0,0,0','0,2,3,0,0,0'),   'Fm': F('1,3,3,1,1,1','1,3,4,1,1,1',1),
  'F#m': F('2,4,4,2,2,2','1,3,4,1,1,1',2),    'Gm': F('3,5,5,3,3,3','1,3,4,1,1,1',3), 'Abm': F('4,6,6,4,4,4','1,3,4,1,1,1',4),
  'Am': F('x,0,2,2,1,0','0,0,2,3,1,0'),       'Bbm': F('x,1,3,3,2,1','0,1,3,4,2,1',1),'Bm': F('x,2,4,4,3,2','0,1,3,4,2,1',2),
  'C7': F('x,3,2,3,1,0','0,3,2,4,1,0'),       'C#7': F('x,4,6,4,6,4','0,1,3,1,4,1',4),'D7': F('x,x,0,2,1,2','0,0,0,2,1,3'),
  'Eb7': F('x,6,8,6,8,6','0,1,3,1,4,1',6),    'E7': F('0,2,0,1,0,0','0,2,0,1,0,0'),   'F7': F('1,3,1,2,1,1','1,3,1,2,1,1',1),
  'F#7': F('2,4,2,3,2,2','1,3,1,2,1,1',2),    'G7': F('3,2,0,0,0,1','3,2,0,0,0,1'),   'Ab7': F('4,6,4,5,4,4','1,3,1,2,1,1',4),
  'A7': F('x,0,2,0,2,0','0,0,2,0,3,0'),       'Bb7': F('x,1,3,1,3,1','0,1,3,1,4,1',1),'B7': F('x,2,1,2,0,2','0,2,1,3,0,4'),
  // con otro bajo
  'C/E': F('0,3,2,0,1,0','0,3,2,0,1,0'),      'C/G': F('3,3,2,0,1,0','3,4,2,0,1,0'),  'D/F#': F('2,x,0,2,3,2','1,0,0,2,4,3'),
  'D/A': F('x,0,0,2,3,2','0,0,0,1,3,2'),      'E/G#': F('4,x,2,1,0,0','4,0,2,1,0,0'), 'F/A': F('x,0,3,2,1,1','0,0,3,2,1,1'),
  'F/C': F('x,3,3,2,1,1','0,3,4,2,1,1'),      'G/B': F('x,2,0,0,0,3','0,1,0,0,0,3'),  'G/D': F('x,x,0,0,0,3','0,0,0,0,0,3'),
  'A/C#': F('x,4,2,2,2,0','0,4,1,2,3,0'),     'A/E': F('0,0,2,2,2,0','0,0,1,2,3,0'),  'Am/C': F('x,3,2,2,1,0','0,4,2,3,1,0'),
  'Am/E': F('0,0,2,2,1,0','0,0,2,3,1,0'),     'Em/G': F('3,x,2,0,0,0','3,0,2,0,0,0'), 'Em/B': F('x,2,2,0,0,0','0,2,3,0,0,0'),
  'Dm/F': F('1,x,0,2,3,1','1,0,0,2,3,1'),     'Dm/A': F('x,0,0,2,3,1','0,0,0,2,3,1'), 'B7/D#': F('x,6,4,4,4,5','0,4,1,1,1,2')
};
function forma(n){
  if(FORMAS[n]) return FORMAS[n];
  const p = partes(n); if(!p) return null;
  const sin = NOM[p.r] + p.suf;
  return FORMAS[sin] || FORMAS[NOM[p.r] + (p.suf.startsWith('m') ? 'm' : p.suf === '7' ? '7' : '')] || null;
}

// Dibujo grande del acorde (SVG). tam = ancho en px.
function diagrama(n, tam, oscuro){
  tam = tam || 160;
  const f = forma(n), tinta = oscuro ? '#fff' : '#111', suave = oscuro ? '#aab' : '#888';
  const W = 200, H = 250;
  let s = `<svg viewBox="0 0 ${W} ${H}" width="${tam}" height="${Math.round(tam * H / W)}" xmlns="http://www.w3.org/2000/svg" font-family="Arial,Helvetica,sans-serif">`;
  s += `<text x="${W / 2}" y="30" text-anchor="middle" font-size="32" font-weight="700" fill="${tinta}">${esc(n)}</text>`;
  if(!f){ s += `<text x="${W/2}" y="140" text-anchor="middle" font-size="18" fill="${suave}">sin dibujo</text></svg>`; return s; }
  const usados = f.t.filter(x => x > 0), mn = usados.length ? Math.min(...usados) : 1, mx = usados.length ? Math.max(...usados) : 1;
  const base = mx <= 4 ? 1 : mn;                  // primer traste que se dibuja
  const x0 = 35, x1 = 165, y0 = 70, dy = 34, nT = 5, dx = (x1 - x0) / 5;
  if(base === 1) s += `<rect x="${x0 - 1}" y="${y0 - 6}" width="${x1 - x0 + 2}" height="7" fill="${tinta}"/>`;
  else s += `<text x="${x0 - 10}" y="${y0 + dy * 0.68}" text-anchor="end" font-size="22" font-weight="700" fill="${tinta}">${base}</text>`;
  for(let i = 0; i <= nT; i++) s += `<line x1="${x0}" y1="${y0 + i * dy}" x2="${x1}" y2="${y0 + i * dy}" stroke="${tinta}" stroke-width="2"/>`;
  for(let c = 0; c < 6; c++) s += `<line x1="${x0 + c * dx}" y1="${y0}" x2="${x0 + c * dx}" y2="${y0 + nT * dy}" stroke="${tinta}" stroke-width="2"/>`;
  for(let c = 0; c < 6; c++){
    const x = x0 + c * dx, t = f.t[c];
    if(t < 0) s += `<text x="${x}" y="${y0 - 14}" text-anchor="middle" font-size="20" fill="${tinta}">×</text>`;
    else if(t === 0) s += `<circle cx="${x}" cy="${y0 - 21}" r="7" fill="none" stroke="${tinta}" stroke-width="2"/>`;
  }
  if(f.barra){
    const cs = f.t.map((t, i) => t === f.barra ? i : -1).filter(i => i >= 0);
    const a = Math.min(...cs), b = Math.max(...cs), y = y0 + (f.barra - base + 0.5) * dy;
    s += `<rect x="${x0 + a * dx - 11}" y="${y - 11}" width="${(b - a) * dx + 22}" height="22" rx="11" fill="${tinta}"/>`;
    s += `<text x="${x0 + (a + b) / 2 * dx}" y="${y + 6}" text-anchor="middle" font-size="17" font-weight="700" fill="${oscuro ? '#111' : '#fff'}">1</text>`;
  }
  for(let c = 0; c < 6; c++){
    const t = f.t[c]; if(t <= 0) continue;
    if(f.barra && t === f.barra && (!f.d || f.d[c] === 1)) continue;
    const x = x0 + c * dx, y = y0 + (t - base + 0.5) * dy;
    s += `<circle cx="${x}" cy="${y}" r="13" fill="${tinta}"/>`;
    if(f.d && f.d[c]) s += `<text x="${x}" y="${y + 6}" text-anchor="middle" font-size="17" font-weight="700" fill="${oscuro ? '#111' : '#fff'}">${f.d[c]}</text>`;
  }
  return s + '</svg>';
}
function esc(t){ return String(t).replace(/[&<>"]/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;'}[c])); }


// ---------- 🎸 Guitarra que suena (rasgueo) ----------
// Cada cuerda se arma con el método Karplus-Strong (una cuerda que vibra y se apaga sola).
const CUERDAS = [40, 45, 50, 55, 59, 64];   // Mi2 La2 Re3 Sol3 Si3 Mi4 al aire
const PATRONES = {
  balada:  {n: 'Balada (↓ ↓↑ ↑↓↑)', comp: 4, g: [[0,'D',1],[1,'D',.8],[1.5,'U',.6],[2.5,'U',.6],[3,'D',.8],[3.5,'U',.6]]},
  sencillo:{n: 'Sencillo (↓ ↓ ↓ ↓)',  comp: 4, g: [[0,'D',1],[1,'D',.8],[2,'D',.9],[3,'D',.8]]},
  rock:    {n: 'Rock (↓↑ ↓↑ ↓↑ ↓↑)',  comp: 4, g: [[0,'D',1],[.5,'U',.55],[1,'D',.8],[1.5,'U',.55],[2,'D',.9],[2.5,'U',.55],[3,'D',.8],[3.5,'U',.55]]},
  pop:     {n: 'Pop (↓ ↓↑ ↓↑)',       comp: 4, g: [[0,'D',1],[1,'D',.8],[1.5,'U',.6],[2,'D',.9],[3,'D',.8],[3.5,'U',.6]]},
  lento:   {n: 'Lento (un ↓ por compás)', comp: 4, g: [[0,'D',1]]},
  punteo:  {n: 'Punteo (nota por nota)', comp: 4, g: [[0,'B',1],[.5,'P3',.8],[1,'P2',.8],[1.5,'P1',.85],[2,'P2',.8],[2.5,'P3',.8],[3,'P2',.8],[3.5,'P1',.8]]},
  vals:    {n: 'Vals 3/4 (↓ ↓↑ ↓↑)',   comp: 3, g: [[0,'D',1],[1,'D',.7],[1.5,'U',.55],[2,'D',.7],[2.5,'U',.55]]},
  // golpes especiales: M = apagado seco (mano sobre las cuerdas), T = golpe en la tapa,
  // F = abajo con los dedos (cascada), A = abanico (pulgar arriba + dedos abajo)
  rockap:  {n: 'Rock con apagado (↓ ✕ ↓↑ ↓ ✕ ↓↑)', comp: 4, sinSug: true, g: [[0,'D',.95],[.5,'M',.65],[1,'D',.9],[1.5,'U',.72],[2,'D',.92],[2.5,'M',.65],[3,'D',.88],[3.5,'U',.75]]},
  rumba:   {n: 'Rumba flamenca (↓ tapa ↑ ↓ ✕ ↑ abanico)', comp: 4, sinSug: true, g: [[0,'F',.95],[.5,'T',.85],[1,'U',.68],[1.5,'F',.82],[2,'M',.75],[2.5,'U',.66],[3,'A',.92]]},
  // fingerstyle (punteo con los dedos): dir = lista de cuerdas (0 = la más grave, 5 = la más aguda) que suenan juntas;
  // el 4.º valor es el retraso en ms entre cuerdas (cada una cae un poco después, como con los dedos)
  fingerstyle_balada: {n: 'Fingerstyle balada (dedos, cuerda por cuerda)', comp: 4, sinSug: true, g: [[0,[0],.9],[.5,[2],.55],[1,[3,4],.65,14],[1.5,[2],.55],[2,[1],.85],[2.5,[3],.58],[3,[4],.68],[3.5,[2,3],.6,12]]}
};

// Una cuerda pulsada (Karplus-Strong mejorado): más brillante, afinada exacto y con su propio color por cuerda
function cuerdaPulsada(sr, midi, semilla){
  let sem = semilla || (midi * 7919 + 13); const azar = () => (sem = (sem * 16807) % 2147483647) / 2147483647;
  const f = 440 * Math.pow(2, (midi - 69) / 12);
  const dur = midi < 52 ? 3.2 : 2.4, L = Math.round(sr * dur), out = new Float32Array(L);
  const S = midi < 50 ? 0.42 : midi < 58 ? 0.34 : 0.28;           // pérdida de agudos (menor = más brillante)
  const T60 = midi < 50 ? 6 : midi < 58 ? 5 : 4.2;             // segundos hasta apagarse
  const g = Math.pow(10, -3 / (T60 * f));                           // pérdida por vuelta
  const D = sr / f - S, N = Math.floor(D - 0.2), fr = D - N;        // retardo exacto (afinación)
  const C = (1 - fr) / (1 + fr);
  // excitación: ruido + "punto de pulsación" cerca del puente (da el timbre de cuerda)
  const ex = new Float32Array(N); for(let i = 0; i < N; i++) ex[i] = azar() * 2 - 1;
  const pp = Math.max(1, Math.round(N * 0.14)), lin = new Float32Array(N);
  for(let i = 0; i < N; i++) lin[i] = ex[i] - 0.9 * ex[(i - pp + N) % N];
  let m = 0; for(let i = 0; i < N; i++) m += lin[i]; m /= N;
  for(let i = 0; i < N; i++) lin[i] -= m;
  let idx = 0, prev = 0, apX = 0, apY = 0;
  for(let i = 0; i < L; i++){
    const cur = lin[idx], nxt = lin[(idx + 1) % N];
    let y = g * ((1 - S) * cur + S * nxt);
    const a = C * y + apX - C * apY; apX = y; apY = a;               // ajuste fino de afinación
    out[i] = cur;
    lin[idx] = a; idx = (idx + 1) % N;
    prev = cur;
  }
  const atk = Math.round(sr * 0.002); for(let i = 0; i < atk; i++) out[i] *= i / atk;
  for(let i = 0; i < 400; i++) out[L - 1 - i] *= i / 400;
  return out;
}

// Sonidos de guitarra: grabaciones reales nota por nota (FreePats) o la cuerda sintética de respaldo
const SONIDOS = {
  acero: {n: 'Acero (brillante)', carpeta: 'muestras/acero/', g: 1.3},
  nylon: {n: 'Nylon (cálida)', carpeta: 'muestras/nylon/', g: 2.0},
  sintetica: {n: 'Sintética', carpeta: ''}
};

function Guitarra(ctx){
  const sr = ctx.sampleRate, cache = new Map();
  const salida = ctx.createGain(); salida.gain.value = 0.8;
  const comp = ctx.createDynamicsCompressor(); comp.threshold.value = -8; comp.ratio.value = 2.5; comp.attack.value = 0.005;
  comp.connect(salida); salida.connect(ctx.destination);
  // cadena de la cuerda sintética (cuerpo de madera + brillo)
  const cuerpo = ctx.createBiquadFilter(); cuerpo.type = 'peaking'; cuerpo.frequency.value = 200; cuerpo.Q.value = 0.8; cuerpo.gain.value = 2.5;
  const brillo = ctx.createBiquadFilter(); brillo.type = 'peaking'; brillo.frequency.value = 2500; brillo.Q.value = 0.7; brillo.gain.value = 2;
  cuerpo.connect(brillo); brillo.connect(comp);
  // cadena de las grabaciones: agudos +3 dB (3–6 kHz) y una sala de madera muy corta (12 %)
  const entradaM = ctx.createGain();
  const agudos = ctx.createBiquadFilter(); agudos.type = 'highshelf'; agudos.frequency.value = 4000; agudos.gain.value = 3;
  const sala = ctx.createConvolver(), salaG = ctx.createGain(); salaG.gain.value = 0.12;
  { const L = Math.floor(sr * 0.35), ir = ctx.createBuffer(2, L, sr); let sem = 3;
    const az = () => (sem = (sem * 16807) % 2147483647) / 2147483647 * 2 - 1;
    for(let c = 0; c < 2; c++){ const d = ir.getChannelData(c); for(let i = 0; i < L; i++) d[i] = az() * Math.exp(-i / (sr * 0.07)); }
    sala.buffer = ir; }
  entradaM.connect(agudos); agudos.connect(comp); agudos.connect(sala); sala.connect(salaG); salaG.connect(comp);
  const sonando = new Array(6).fill(null);
  let semilla = 7; const azar = () => (semilla = (semilla * 16807) % 2147483647) / 2147483647;
  let tipo = 'sintetica', muestras = null, cargando = null;
  // carga las grabaciones (una vez por sonido); mientras tanto suena la sintética
  function sonido(t, base){
    if(!SONIDOS[t]) t = 'acero';
    tipo = t;
    if(t === 'sintetica'){ muestras = null; return Promise.resolve(true); }
    const mios = cargando && cargando.t === t ? cargando : (cargando = {t, p: (async () => {
      const url = (base || '') + SONIDOS[t].carpeta;
      const mapa = await (await fetch(url + 'mapa.json')).json();
      const m = new Map();
      await Promise.all(mapa.notas.map(async k => {
        try{ const b = await (await fetch(url + k + '.ogg')).arrayBuffer(); m.set(k, await ctx.decodeAudioData(b)); }catch(e){}
      }));
      if(!m.size) throw new Error('sin muestras');
      return m;
    })()});
    return mios.p.then(m => { if(tipo === t) muestras = m; return true; }).catch(() => { if(tipo === t) muestras = null; cargando = null; return false; });
  }
  function nota(midi){
    if(cache.has(midi)) return cache.get(midi);
    const d = cuerdaPulsada(sr, midi), buf = ctx.createBuffer(1, d.length, sr);
    buf.getChannelData(0).set(d);
    cache.set(midi, buf); return buf;
  }
  // la grabación más cercana (sin estirar más de 3 semitonos)
  function grabacion(midi){
    if(!muestras) return null;
    let mejor = null, dist = 99;
    for(const k of muestras.keys()){ const d = Math.abs(k - midi); if(d < dist || (d === dist && k > midi)){ dist = d; mejor = k; } }
    return dist <= 3 ? {buf: muestras.get(mejor), vel: Math.pow(2, (midi - mejor) / 12)} : null;
  }
  function pulsar(cuerda, midi, t, fuerza, apagada){
    const prev = sonando[cuerda];
    if(prev){ try{ prev.g.gain.cancelScheduledValues(t); prev.g.gain.setTargetAtTime(0, t, 0.015); prev.s.stop(t + 0.1); }catch(e){} }
    const s = ctx.createBufferSource(), g = ctx.createGain();
    const gr = grabacion(midi);
    let fin = null;
    if(apagada){                                   // nota apagada: suena un instante, sin brillo
      fin = ctx.createBiquadFilter(); fin.type = 'lowpass'; fin.frequency.value = 900; fin.Q.value = 0.5;
    }
    if(gr){ s.buffer = gr.buf; s.playbackRate.value = gr.vel; g.gain.value = fuerza * (SONIDOS[tipo].g || 1.5); }
    else { s.buffer = nota(midi); g.gain.value = fuerza; }
    s.connect(g);
    const destino = gr ? entradaM : cuerpo;
    if(fin){ g.connect(fin); fin.connect(destino); g.gain.setValueAtTime(g.gain.value, t); g.gain.setTargetAtTime(0, t + 0.03, 0.025); }
    else g.connect(destino);
    s.start(t);
    if(fin) s.stop(t + 0.2);
    sonando[cuerda] = apagada ? null : {s, g};
  }
  // golpe con la mano en la tapa de la guitarra (madera grave + chasquido)
  function tapa(t, fuerza){
    const o = ctx.createOscillator(), g = ctx.createGain();
    o.type = 'triangle'; o.frequency.setValueAtTime(210, t); o.frequency.exponentialRampToValueAtTime(75, t + 0.045);
    g.gain.setValueAtTime(0.0001, t); g.gain.linearRampToValueAtTime(fuerza * 1.6, t + 0.002); g.gain.exponentialRampToValueAtTime(0.0001, t + 0.07);
    o.connect(g); g.connect(comp); o.start(t); o.stop(t + 0.08);
    const n = Math.floor(sr * 0.02), b = ctx.createBuffer(1, n, sr), d = b.getChannelData(0);
    for(let i = 0; i < n; i++) d[i] = (azar() * 2 - 1) * Math.exp(-i / (sr * 0.004));
    const ns = ctx.createBufferSource(), bp = ctx.createBiquadFilter(), ng = ctx.createGain();
    ns.buffer = b; bp.type = 'bandpass'; bp.frequency.value = 2200; bp.Q.value = 0.9; ng.gain.value = fuerza * 1.2;
    ns.connect(bp); bp.connect(ng); ng.connect(comp); ns.start(t);
  }
  // nombre (forma que se toca), dir: 'D' abajo, 'U' arriba, 'B' bajo, 'P1'..'P3' una cuerda aguda (punteo); lento = rasgueo despacio
  function rasguear(nombre, dir, t, fuerza, cej, lento, retraso){
    const fo = forma(nombre); if(!fo) return;
    t = Math.max(t, ctx.currentTime); fuerza = (fuerza == null ? 1 : fuerza) * 0.3;
    const usadas = [0, 1, 2, 3, 4, 5].filter(c => fo.t[c] >= 0);
    const toca = (c, cuando, f) => pulsar(c, CUERDAS[c] + fo.t[c] + (cej || 0), cuando, f);
    if(dir === 'B'){ toca(usadas[0], t, fuerza); return; }
    if(Array.isArray(dir)){ let k = 0; for(const i of dir){ const c = usadas[Math.min(i, usadas.length - 1)]; if(c != null) toca(c, t + k * (retraso || 0), fuerza * (0.95 + azar() * 0.1)); k++; } return; } // fingerstyle: cuerdas con los dedos
    const barrido = (cuerdas, cuando, paso, f, apagada) => { let dt = 0; for(const c of cuerdas){ pulsar(c, CUERDAS[c] + fo.t[c] + (cej || 0), cuando + dt, f * (0.9 + azar() * 0.2), apagada); dt += paso; } };
    const agudas = usadas.slice(-4);
    if(dir === 'M'){ callar(t, 0.01); barrido(usadas.slice(0, 3), t, 0.008, fuerza * 0.7, true); return; }       // apagado seco
    if(dir === 'T'){ tapa(t, fuerza); return; }                                                                    // golpe en la tapa
    if(dir === 'F'){ barrido(usadas, t, 0.013, fuerza); barrido(agudas, t + 0.025, 0.01, fuerza * 0.85); return; } // cascada de dedos
    if(dir === 'A'){ barrido(agudas.slice().reverse(), t, 0.011, fuerza * 0.7); barrido(usadas, t + 0.045, 0.01, fuerza); return; } // abanico
    if(dir[0] === 'P'){ const k = +dir.slice(1) || 1, c = usadas[Math.max(1, usadas.length - k)]; if(c != null) toca(c, t, fuerza * 0.9); return; }
    const orden = dir === 'U' ? usadas.filter(c => c >= 2).reverse() : usadas;
    let dt = 0;
    for(const c of orden){
      toca(c, t + dt, fuerza * (dir === 'U' ? 0.75 : 1) * (0.9 + azar() * 0.2));
      dt += lento ? 0.06 : dir === 'U' ? 0.009 : 0.014;
    }
  }
  function callar(t, rapido){ t = t || ctx.currentTime; const k = rapido || 0.03; for(let c = 0; c < 6; c++){ const p = sonando[c]; if(p){ try{ p.g.gain.cancelScheduledValues(t); p.g.gain.setTargetAtTime(0, t, k); p.s.stop(t + k * 10); }catch(e){} sonando[c] = null; } } }
  function preparar(nombres, cej){ for(const n of nombres){ const fo = forma(n); if(fo) fo.t.forEach((tr, c) => { if(tr >= 0) nota(CUERDAS[c] + tr + (cej || 0)); }); } }
  // una sola cuerda (para tocar tú en el mástil); muda = cuerda que no va en el acorde
  function cuerda(nombre, c, t, fuerza, cej){
    const fo = forma(nombre); if(!fo || fo.t[c] < 0) return false;
    pulsar(c, CUERDAS[c] + fo.t[c] + (cej || 0), Math.max(t, ctx.currentTime), (fuerza == null ? 1 : fuerza) * 0.3);
    return true;
  }
  return {nota: (midi, t, f, c) => pulsar(c == null ? 5 : c, midi, Math.max(t, ctx.currentTime), (f == null ? 1 : f) * 0.3), rasguear, cuerda, callar, preparar, salida, ctx, sonido, tipo: () => (muestras ? tipo : 'sintetica')};
}

// ---------- 🎼 Arpegios y escalas ----------
// Entrada: los "ataques" de cada nota que da el modelo Basic Pitch (Spotify), 86 cuadros por segundo × 88 notas (0–255).
// Salida: pasajes {t0, t1, tipo: 'escala'|'arpegio'|'punteo', nombre, notas: [[t, midi], …]}.
const NOTA_ES = ['Do', 'Do#', 'Re', 'Mib', 'Mi', 'Fa', 'Fa#', 'Sol', 'Lab', 'La', 'Sib', 'Si'];
const ESCALAS = [
  {n: 'pentatónica menor', i: [0, 3, 5, 7, 10]},
  {n: 'pentatónica mayor', i: [0, 2, 4, 7, 9]},
  {n: 'de blues', i: [0, 3, 5, 6, 7, 10]},
  {n: 'mayor', i: [0, 2, 4, 5, 7, 9, 11]},
  {n: 'menor', i: [0, 2, 3, 5, 7, 8, 10]},
  {n: 'menor armónica', i: [0, 2, 3, 5, 7, 8, 11]}
];
function tiempoCuadro(k){                     // igual que basic_pitch.note_creation.model_frames_to_time
  const off = (256 / 22050) * (172 - 43844 / 256) + 0.0018;
  return k * 256 / 22050 - off * Math.floor(k / 172);
}
// la línea de notas sueltas (una por ataque) y los rasgueos
function lineaNotas(on, nT){
  const ev = [];
  for(let t = 1; t < nT - 1; t++) for(let f = 0; f < 88; f++){
    const v = on[t * 88 + f];
    if(v >= 90 && v > on[(t - 1) * 88 + f] && v >= on[(t + 1) * 88 + f]) ev.push([t, f, v]);
  }
  const grupos = [];
  for(const e of ev){ const g = grupos[grupos.length - 1]; if(g && e[0] - g[g.length - 1][0] <= 4) g.push(e); else grupos.push([e]); }
  const notas = [], rasgueos = [];
  for(const g of grupos){
    let b = g[0]; for(const e of g) if(e[2] > b[2]) b = e;
    const fuertes = g.filter(e => e[2] >= 153).length;
    const t = tiempoCuadro(g[0][0]);
    if(fuertes >= 6) rasgueos.push(t);
    else if(b[2] >= 153) notas.push([t, b[1] + 21]);
  }
  return {notas, rasgueos};
}
function acordeEn(seg, t){ let k = -1; for(let i = 0; i < seg.length; i++){ if(seg[i][0] <= t + 0.05) k = i; else break; } return k >= 0 ? seg[k][1] : 'N'; }
function tonosAcorde(n){
  const p = partes(n); if(!p || p.r < 0) return null;
  const int = p.suf === 'm' || p.suf === 'm7' ? [0, 3, 7] : [0, 4, 7];
  if(p.suf === '7' || p.suf === 'm7') int.push(10); if(p.suf === 'maj7') int.push(11);
  return int.map(x => (p.r + x) % 12);
}
function nombreEscala(notas, seg){
  const pcs = [...new Set(notas.map(n => n[1] % 12))];
  const primera = notas[0][1] % 12;
  let baja = notas[0][1]; for(const n of notas) if(n[1] < baja) baja = n[1];
  const ac = partes(acordeEn(seg, notas[0][0]));
  let mejor = null;
  for(let r = 0; r < 12; r++) for(const e of ESCALAS){
    const set = e.i.map(x => (r + x) % 12), fuera = pcs.filter(p => !set.includes(p)).length;
    if(fuera > (pcs.length >= 6 ? 1 : 0)) continue;
    let pts = -fuera * 3 - e.i.length * 0.4;
    if(r === primera) pts += 2; if(r === baja % 12) pts += 2;
    if(ac && ac.r === r) pts += 1.5 + ((ac.suf === 'm') === (e.n.includes('menor')) ? 1 : 0);
    if(!mejor || pts > mejor.pts) mejor = {pts, r, e};
  }
  return mejor ? `Escala ${mejor.e.n} de ${NOTA_ES[mejor.r]}` : 'Escala';
}
function pasajes(on, nT, seg){
  seg = seg || [];
  const {notas, rasgueos} = lineaNotas(on, nT);
  // frases: notas seguidas, sin rasgueo en medio y sin silencios largos
  const frases = []; let fr = [], ir = 0;
  for(const n of notas){
    while(ir < rasgueos.length && rasgueos[ir] < n[0]) ir++;
    const hubo = fr.length && rasgueos.some(r => r > fr[fr.length - 1][0] && r < n[0]);
    if(fr.length && (n[0] - fr[fr.length - 1][0] > 1.2 || hubo)){ frases.push(fr); fr = []; }
    fr.push(n);
  }
  if(fr.length) frases.push(fr);
  const out = [];
  const pasos = ns => { let k = 0; for(let i = 1; i < ns.length; i++){ const d = Math.abs(ns[i][1] - ns[i - 1][1]); if(d >= 1 && d <= 2) k++; } return ns.length > 1 ? k / (ns.length - 1) : 0; };
  for(const f of frases){
    if(f.length < 4) continue;
    const pcs = new Set(f.map(n => n[1] % 12));
    const t1 = f[f.length - 1][0] + 0.3;
    if(pasos(f) >= 0.6 && pcs.size >= 4){
      const sube = f[f.length - 1][1] > f[0][1], mx = Math.max(...f.map(n => n[1])), mn = Math.min(...f.map(n => n[1]));
      const vuelta = f[0][1] === mn && f[f.length - 1][1] === mn ? ' (sube y baja)' : f[0][1] === mx && f[f.length - 1][1] === mx ? ' (baja y sube)' : sube ? ' (subiendo)' : ' (bajando)';
      out.push({t0: f[0][0], t1, tipo: 'escala', nombre: nombreEscala(f, seg) + vuelta, notas: f});
      continue;
    }
    // arpegios: por cada acorde, si casi todas las notas son del acorde y saltan (no van de a pasos)
    const trozos = []; let tr = null;
    for(const n of f){ const a = acordeEn(seg, n[0]); if(!tr || tr.a !== a){ tr = {a, ns: []}; trozos.push(tr); } tr.ns.push(n); }
    const nombres = []; let enAc = 0;
    for(const x of trozos){
      const tonos = tonosAcorde(x.a); if(!tonos) continue;
      const k = x.ns.filter(n => tonos.includes(n[1] % 12)).length;
      enAc += k; if(k >= Math.max(2, x.ns.length * 0.7) && !nombres.includes(x.a)) nombres.push(x.a);
    }
    if(enAc >= f.length * 0.75 && pasos(f) < 0.5 && nombres.length){
      out.push({t0: f[0][0], t1, tipo: 'arpegio', nombre: (nombres.length > 1 ? 'Arpegios: ' : 'Arpegio de ') + nombres.join(' – '), notas: f});
    } else {
      out.push({t0: f[0][0], t1, tipo: 'punteo', nombre: 'Punteo (melodía nota por nota)', notas: f});
    }
  }
  // juntar pedazos seguidos del mismo tipo (una escala que sube y luego baja, arpegios de varios acordes)
  const junto = [];
  for(const p of out){
    const u = junto[junto.length - 1];
    const base = x => x.nombre.replace(/ \(.*\)$/, '');
    if(u && u.tipo === p.tipo && p.t0 - u.t1 < 3 && (p.tipo !== 'escala' || base(u) === base(p))){
      u.notas = u.notas.concat(p.notas); u.t1 = p.t1;
      if(p.tipo === 'escala'){ const f = u.notas, mn = Math.min(...f.map(n => n[1])), mx = Math.max(...f.map(n => n[1]));
        u.nombre = base(u) + (f[0][1] === mn || f[0][1] === mx ? (f[0][1] === mn ? ' (sube y baja)' : ' (baja y sube)') : ''); }
      if(p.tipo === 'arpegio'){ const ns = [...new Set((u.nombre.replace(/^Arpegios?: |^Arpegio de /, '') + ' – ' + p.nombre.replace(/^Arpegios?: |^Arpegio de /, '')).split(' – '))];
        u.nombre = (ns.length > 1 ? 'Arpegios: ' : 'Arpegio de ') + ns.join(' – '); }
    } else junto.push(Object.assign({}, p));
  }
  return junto;
}
// ---------- 🎸 Técnica en toda la canción: rasgueo / punteo / arpegio (dic 2026) ----------
// Con los mismos ataques de Basic Pitch. Un rasgueo es un grupo de 3+ notas que empiezan casi juntas
// (en menos de ~0,1 s); su dirección sale del orden: si las graves suenan primero es ↓ (abajo), si las agudas, ↑.
// Notas sueltas: arpegio si casi todas son del acorde y saltan entre cuerdas; punteo si van de a pasos (melodía).
// Salida: {tramos: [[t0, t1, 'rasgueo'|'punteo'|'arpegio'], …], golpes: [[t, 'D'|'U'], …]}
function eventosTecnica(on, nT, suave){
  const ev = [];
  for(let t = 1; t < nT - 1; t++) for(let f = 0; f < 88; f++){
    const v = on[t * 88 + f];
    if(v >= 90 && v > on[(t - 1) * 88 + f] && v >= on[(t + 1) * 88 + f]) ev.push([t, f, v]);
  }
  const grupos = [];
  for(const e of ev){ const g = grupos[grupos.length - 1]; if(g && e[0] - g[0][0] <= 9 && e[0] - g[g.length - 1][0] <= 4) g.push(e); else grupos.push([e]); }
  const notas = [], golpes = [];
  for(const g of grupos){
    // una nota sola trae "ecos" (octava, quinta) en el mismo instante; un rasgueo reparte sus notas en varios instantes
    const fuertes = g.filter(e => e[2] >= 140);
    if(!fuertes.length) continue;
    const cuadros = new Set(fuertes.map(e => e[0]));
    const ancho = fuertes[fuertes.length - 1][0] - fuertes[0][0];
    const t = tiempoCuadro(g[0][0]);
    if(suave ? (cuadros.size >= 2 || fuertes.length >= 4) : (cuadros.size >= 3 && ancho >= 3)){
      // dirección: en cada instante, la nota más grave que entra; si van subiendo de tono es ↓ (de la 6.ª a la 1.ª)
      const pri = [...cuadros].sort((x, y) => x - y).map(k => Math.min(...fuertes.filter(e => e[0] === k).map(e => e[1])));
      let sube = 0, baja = 0; for(let k = 1; k < pri.length; k++){ if(pri[k] > pri[k - 1]) sube++; else if(pri[k] < pri[k - 1]) baja++; }
      // además, el ↓ casi siempre trae las cuerdas graves (6.ª y 5.ª) y el ↑ solo las agudas
      const grave = Math.min(...fuertes.map(e => e[1])) + 21;
      const pts = (sube - baja) + (grave <= 47 ? 1.5 : grave >= 52 ? -1.5 : 0);
      golpes.push([t, pts < 0 ? 'U' : 'D']);
    } else {
      let b = fuertes[0]; for(const e of fuertes) if(e[2] > b[2]) b = e;
      notas.push([tiempoCuadro(b[0]), b[1] + 21]);
    }
  }
  notas.sort((a, b) => a[0] - b[0]);
  return {notas, golpes};
}
function tecnicas(on, nT, seg){
  seg = seg || [];
  const {notas, golpes} = eventosTecnica(on, nT), suave = eventosTecnica(on, nT, true);
  const dur = tiempoCuadro(nT), PASO = 0.25, V = 1.5, et = [];
  const cuenta = (L, t) => { let k = 0; for(const x of L){ if(x[0] > t + V) break; if(x[0] >= t - V) k++; } return k; };
  let iN = 0, iG = 0;
  for(let t = 0; t < dur; t += PASO){
    while(iN < notas.length && notas[iN][0] < t - V) iN++;
    while(iG < golpes.length && golpes[iG][0] < t - V) iG++;
    const ns = []; for(let k = iN; k < notas.length && notas[k][0] <= t + V; k++) ns.push(notas[k]);
    let nG = 0; for(let k = iG; k < golpes.length && golpes[k][0] <= t + V; k++) nG++;
    let tipo = '';
    const gS = cuenta(suave.golpes, t), nS = cuenta(suave.notas, t);
    if(nG >= 2 && (nG >= ns.length * 0.4 || gS >= nS * 1.5)) tipo = 'rasgueo';
    else if(ns.length >= 3){
      let pasos = 0, saltos = 0, enAc = 0, conAc = 0;
      for(let k = 1; k < ns.length; k++){ const d0 = Math.abs(ns[k][1] - ns[k - 1][1]) % 12, d = Math.min(d0, 12 - d0); if(d >= 1 && d <= 2) pasos++; else if(d >= 3) saltos++; }
      for(const n of ns){ const to = tonosAcorde(acordeEn(seg, n[0])); if(to){ conAc++; if(to.includes(n[1] % 12)) enAc++; } }
      const pcs = new Set(ns.map(n => n[1] % 12)).size;
      const rP = pasos / Math.max(1, ns.length - 1), rS = saltos / Math.max(1, ns.length - 1);
      const delAc = conAc ? enAc / conAc : (pcs <= 4 ? 0.8 : 0.4);
      tipo = (rP < 0.45 && rS >= 0.45 && delAc >= 0.65) ? 'arpegio' : 'punteo';
    }
    et.push(tipo);
  }
  // suavizar: el tipo que más se repite alrededor (±1 s)
  const W = 4, liso = et.map((_, i) => {
    const c = {}; for(let k = Math.max(0, i - W); k <= Math.min(et.length - 1, i + W); k++) c[et[k]] = (c[et[k]] || 0) + 1;
    let m = et[i]; for(const k in c) if(c[k] > (c[m] || 0)) m = k; return m;
  });
  let tramos = [];
  for(let i = 0; i < liso.length; i++){
    const u = tramos[tramos.length - 1], t0 = i * PASO;
    if(u && u[2] === liso[i]) u[1] = t0 + PASO; else tramos.push([t0, t0 + PASO, liso[i]]);
  }
  // tramos muy cortos (menos de 2 s) se juntan con el vecino
  for(let pas = 0; pas < 3; pas++){
    const out = [];
    for(let i = 0; i < tramos.length; i++){
      const x = tramos[i];
      if(x[1] - x[0] < 2 && x[2] && out.length && i < tramos.length - 1 && out[out.length - 1][2] === tramos[i + 1][2]){ out[out.length - 1][1] = tramos[i + 1][1]; i++; continue; }
      const u = out[out.length - 1];
      if(u && u[2] === x[2]) u[1] = x[1]; else out.push(x.slice());
    }
    tramos = out;
  }
  tramos = tramos.filter(x => x[2]).map(x => [Math.round(x[0] * 100) / 100, Math.round(x[1] * 100) / 100, x[2]]);
  // dentro de las partes de rasgueo se buscan los golpes con una regla más suave (los ↑ tocan menos cuerdas y más rápido)
  const ras = tramos.filter(x => x[2] === 'rasgueo');
  const g2 = eventosTecnica(on, nT, true).golpes.filter(g => ras.some(x => g[0] >= x[0] - 0.2 && g[0] <= x[1] + 0.2));
  return {tramos, golpes: g2.map(g => [Math.round(g[0] * 100) / 100, g[1]])};
}
// dónde tocar cada nota en la guitarra (cuerda 0 = 6.ª grave … 5 = 1.ª aguda), cerca de donde va la mano
function digitar(notas){
  let mano = null; const res = [];
  for(const [, m] of notas){
    let mejor = null;
    for(let c = 0; c < 6; c++){
      const tr = m - CUERDAS[c]; if(tr < 0 || tr > 15) continue;
      const costo = mano == null ? tr * 0.3 : Math.abs(tr - mano) + (tr === 0 ? -0.5 : 0) + (tr > mano + 4 ? 3 : 0);
      if(!mejor || costo < mejor.costo) mejor = {c, tr, costo};
    }
    if(!mejor) mejor = {c: m < 40 ? 0 : 5, tr: -1};
    res.push([mejor.c, mejor.tr]);
    if(mejor.tr > 0) mano = mano == null ? mejor.tr : mano * 0.6 + mejor.tr * 0.4;
  }
  return res;
}
function nombreNota(m){ return NOTA_ES[((m % 12) + 12) % 12] + (Math.floor(m / 12) - 1); }

const LISTA = [];   // todos los acordes que se pueden elegir al corregir
for(const t of ['', 'm', '7']) for(const r of NOM) LISTA.push(r + t);

raiz.AcordesJAT = {pasajes, tecnicas, lineaNotas, digitar, nombreNota, tiempoCuadro, SONIDOS, analizarGolpes, compas, cercano, CUERDAS, cuerdaPulsada, Guitarra, PATRONES, analizar, diagrama, forma, transportar, simplificar, mejorCejilla, partes, NOM, LISTA, FORMAS};
if(typeof module !== 'undefined') module.exports = raiz.AcordesJAT;
})(typeof window !== 'undefined' ? window : globalThis);

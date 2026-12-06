// Mide 🎸 rasgueo / punteo / arpegio contra la verdad de tecnica_prueba.py. Uso: node pruebas/tecnica_medir.js salida/tecnica_s1_r0 [sinAcordes]
const fs = require('fs'), A = require('../acordes.js');
const base = process.argv[2], sinAc = process.argv[3] === 'sinAcordes';
const buf = fs.readFileSync(base + '.bin'), nT = buf.readInt32LE(0), on = new Uint8Array(buf.buffer, buf.byteOffset + 4, nT * 88);
const V = JSON.parse(fs.readFileSync(base + '.json'));
const seg = sinAc ? [] : V.acordes;
const R = A.tecnicas(on, nT, seg);
const en = (L, t) => { for(const x of L) if(t >= x[0] && t < x[1]) return x[2]; return ''; };
let ok = 0, tot = 0; const conf = {};
for(let t = 0; t < V.dur; t += 0.1){ const v = en(V.tramos, t); if(!v) continue; const d = en(R.tramos, t); tot++; if(d === v) ok++; const k = v + '→' + (d || 'nada'); conf[k] = (conf[k] || 0) + 1; }
let hal = 0, dir = 0;
for(const [t, d] of V.rasgueos){ const g = R.golpes.find(x => Math.abs(x[0] - t) < 0.07); if(g){ hal++; if(g[1] === d) dir++; } }
console.log(base.split('/').pop(), sinAc ? '(sin acordes)' : '', '| técnica correcta:', (100 * ok / tot).toFixed(1) + '%',
  '| rasgueos hallados:', hal + '/' + V.rasgueos.length, '| dirección ↓↑ correcta:', (100 * dir / Math.max(1, hal)).toFixed(1) + '%', '| golpes de más:', R.golpes.length - hal);
console.log('  tramos:', R.tramos.map(x => x[0].toFixed(1) + '-' + x[1].toFixed(1) + ' ' + x[2]).join(' | '));
console.log('  verdad:', V.tramos.map(x => x[0].toFixed(1) + '-' + x[1].toFixed(1) + ' ' + x[2]).join(' | '));
console.log('  confusión:', JSON.stringify(conf));

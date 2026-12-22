"""Prueba dura de cortes: usa el armarAudio() REAL de la página sobre un OfflineAudioContext.
Compara versión vieja y nueva: tiempo de cálculo y que el sonido salga igual.  uso: corte_bt.py viejo.html nuevo.html"""
import sys, re, math
from playwright.sync_api import sync_playwright
JS = """async ([est, ocho, eq]) => {
  const SEG = 40, off = new OfflineAudioContext(2, 44100*SEG, 44100);
  window.AudioContext = function(){ return off; };
  Math.random = (() => { let s = 7; return () => (s = s*16807 % 2147483647)/2147483647; })();
  const b = off.createBuffer(2, 44100*SEG, 44100);
  for(let ch=0; ch<2; ch++){ const d=b.getChannelData(ch); for(let i=0;i<d.length;i++) d[i]=0.3*Math.sin(i*0.031*(1+ch*0.3))+0.1*Math.sin(i*0.4)+0.05*(Math.random()-.5); }
  off.createMediaElementSource = () => { const s=off.createBufferSource(); s.buffer=b; if(!off.uno){ off.uno=1; s.start(); } return s; };
  modoEst = est; ochoSeg = ocho; eqVals = eq; armarAudio();
  if(audioRoto) return {roto: audioRoto};
  const t=performance.now(), r=await off.startRendering(), ms=performance.now()-t;
  const o=[]; for(let ch=0;ch<2;ch++){ const d=r.getChannelData(ch); for(let i=22050;i<d.length;i+=37) o.push(d[i]); }
  return {ms, o};
}"""
with sync_playwright() as p:
    b = p.chromium.launch()
    for caso in (['normal',0,[0]*5], ['maximo',0,[0]*5], ['normal',0,[7,4,0,0,0]], ['normal',9,[0]*5]):
        R = []
        for f in sys.argv[1:3]:
            m = []
            for _ in range(3):
                pg = b.new_page(); pg.goto('file://'+f); pg.wait_for_timeout(400)
                r = pg.evaluate(JS, caso); assert 'roto' not in r, r; m.append(r['ms']); pg.close()
            R.append((min(m), r['o']))
        dif = max(abs(x-y) for x, y in zip(R[0][1], R[1][1]))
        print(caso[0], '8D' if caso[1] else '', 'EQ' if any(caso[2]) else '', f'viejo {R[0][0]:.0f} ms  nuevo {R[1][0]:.0f} ms  diferencia máx {dif:.2e}')
    # prender y apagar en vivo muchas veces sin errores, y tamaño del colchón
    pg = b.new_page(); errs = []; pg.on('pageerror', lambda e: errs.append(str(e))); pg.goto('file://'+sys.argv[2])
    print(pg.evaluate("""async () => { armarAudio(); const s = ctxA.sampleRate;
      for(let i=0;i<60;i++){ poner8D([0,9][i%2]); ponerEstereo(['normal','maximo'][i%2]); ponerEQ([i%2*5,0,0,0,0]); await espera(20); }
      const on = [ochoGira.jatOff, gEfecto.jatOff, eqCon.jatOff]; poner8D(0); ponerEstereo('normal'); ponerEQ([0,0,0,0,0]); await espera(2300);
      const off = [ochoGira.jatOff, gEfecto.jatOff, eqCon.jatOff];
      const x = new AudioContext({latencyHint:0.17}), y = new AudioContext({latencyHint:'playback'});
      return {roto: audioRoto, prendidos_desenchufados: on, apagados_desenchufados: off, colchon_nuevo: x.baseLatency, colchon_viejo: y.baseLatency}; }"""), 'errores:', errs)

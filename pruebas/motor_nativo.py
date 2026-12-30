"""Prueba dura del motor nativo: la página REAL con un Android simulado (3 canciones de 12 s).  uso: motor_nativo.py"""
import io, math, struct, wave, pathlib, mimetypes
from playwright.sync_api import sync_playwright
raiz = pathlib.Path(__file__).resolve().parent.parent
def wav(hz):
    b = io.BytesIO(); w = wave.open(b, 'wb'); w.setnchannels(2); w.setsampwidth(2); w.setframerate(22050)
    w.writeframes(b''.join(struct.pack('<hh', *[int(6000*math.sin(i*hz*6.283/22050))]*2) for i in range(22050*12))); w.close(); return b.getvalue()
W = {str(k): wav(200+100*k) for k in (1,2,3)}
FALSO = """(() => { const S = window.SIM = {log:[], est:[], pos:0, on:false, n:0, mid:0, malo:0, cargado:false};
 const ev = e => setTimeout((n => () => window.natEv && natEv(e, n, S.pos, 12, S.on && S.cargado))(S.n), 0);
 setInterval(() => { if(S.on && S.cargado){ S.pos += .1; if(S.pos >= 12){ S.pos = 12; S.on = false; ev('fin'); } else ev('pos'); } }, 100);
 window.SIM.ev = ev;
 window.AndroidJAT = { canciones: () => JSON.stringify([1,2,3].map(i => ({id:i, ruta:'Music/c'+i+'.wav'}))), pendiente: () => '', letraCarro: () => false,
  estadoJSON: j => S.est.push(JSON.parse(j).s), sincronizar(){}, portada(){}, colorBarra(){}, ponerTema(){}, salidaAudio: () => '{"tipo":"celular","nombre":"x"}', pedirPermiso(){}, 
  pitidos(){ S.pit = (S.pit || 0) + 1; }, motor: j => { const o = JSON.parse(j); S.log.push(o);
   if(o.o === 'cruzar'){ S.n = o.n; S.mid = o.mid; S.pos = o.pos; S.on = true; S.cargado = false; setTimeout(() => { if(S.n !== o.n) return; if(S.malo === o.mid) return ev('error'); S.cargado = true; ev('lista'); }, 40); }
   if(o.o === 'cargar'){ S.on = false; S.n = o.n; S.mid = o.mid; S.pos = o.pos; S.cargado = false; setTimeout(() => { if(S.n !== o.n) return; if(S.malo === o.mid) return ev('error'); S.cargado = true; ev('lista'); }, 40); }
   if(o.o === 'tocar'){ S.on = true; ev('suena'); } if(o.o === 'pausa'){ S.on = false; ev('pausa'); }
   if(o.o === 'ir') S.pos = o.pos; if(o.o === 'quitar'){ S.on = false; S.n = -1; } } }; })()"""
def ok(b, t):
    print('OK ' if b else 'MAL', t); assert b, t
with sync_playwright() as p:
    b = p.chromium.launch(args=['--autoplay-policy=no-user-gesture-required']); pg = b.new_page(); errs = []
    pg.on('pageerror', lambda e: errs.append(str(e)))
    def ruta(r):
        u = r.request.url
        if not u.startswith('https://jat.test/'): return r.abort()
        q = u[17:].split('?')[0] or 'index.html'
        if q.startswith('musica/'): return r.fulfill(body=W[q[7:]], content_type='audio/wav')
        f = raiz/q
        return r.fulfill(body=f.read_bytes(), content_type=mimetypes.guess_type(q)[0] or 'text/plain') if f.is_file() else r.fulfill(status=404)
    pg.route('**/*', ruta); pg.add_init_script(FALSO); pg.goto('https://jat.test/index.html'); pg.wait_for_timeout(1500)
    J = pg.evaluate
    real = "decks.map(d => !Object.getOwnPropertyDescriptor(HTMLMediaElement.prototype,'paused').get.call(d))"
    ok(J('lista.length') == 3, 'lee 3 canciones'); J('cargar(0)'); pg.wait_for_timeout(1200)
    ok(J('SIM.on && !audio.paused && audio.currentTime > .6 && audio.duration === 12'), 'suena en Android y la página sigue el tiempo')
    ok(not any(J(real)) and J('ctxA === null'), 'la página no calcula nada de sonido')
    ok(J("$('barra').max === '12' && $('tTot').textContent === '0:12'"), 'barra y duración')
    J('play()'); pg.wait_for_timeout(200); t = J('audio.currentTime'); pg.wait_for_timeout(400); ok(J('audio.paused && !SIM.on') and J('audio.currentTime') == t, 'pausa')
    J("appOrden('reanudar')"); pg.wait_for_timeout(200); ok(J('SIM.on && !audio.paused'), 'seguir desde la notificación')
    J("ponerEstereo('maximo'); ponerEQ([5,0,0,0,5])"); pg.wait_for_timeout(100)
    ok(J("nat.d && SIM.log.filter(o => o.o==='efectos').pop().est[0] === 2.4 && SIM.log.filter(o => o.o==='efectos').pop().eq[0] === 5"), 'estéreo y ecualizador van a Android sin cortar')
    J("SIM.est.length = 0; appOrden('seek:11.3')"); a = J('actual'); pg.wait_for_timeout(1800)
    ok(J('actual') != a and J('SIM.on && audio.currentTime < 2'), 'al terminar pasa sola a la siguiente')
    ok(J('SIM.est.every(x => x)'), 'Android nunca ve una pausa entre canciones')
    J("cargar(0)"); pg.wait_for_timeout(700); q = J("SIM.log.filter(o => o.o==='alista').pop()"); ok(q and q['mid'] != J('SIM.mid'), 'la siguiente queda lista antes de acabar')
    J("appOrden('seek:11.3')"); pg.wait_for_timeout(1300); ok(J('SIM.mid') == q['mid'] and J('SIM.on'), 'al acabar suena justo la que estaba lista')
    J("$('bAleat').click()"); J('cargar(0)'); pg.wait_for_timeout(600); q = J("SIM.log.filter(o => o.o==='alista').pop().mid"); J("appOrden('seek:11.3')"); pg.wait_for_timeout(1300); ok(J('SIM.mid') == q, 'en aleatorio también'); J("$('bAleat').click()"); J('cargar(1)'); pg.wait_for_timeout(500)
    for _ in range(12): J('siguiente(false)'); pg.wait_for_timeout(15)
    pg.wait_for_timeout(500); ok(J('SIM.on && SIM.mid === lista[actual].mid && !audio.paused'), '12 cambios rápidos: suena la que dice la pantalla')
    J('audio.currentTime = 4'); J('poner8D(9)'); pg.wait_for_timeout(400)
    ok(J("!!nat.d && SIM.on && SIM.log.filter(o => o.o==='efectos').pop().ocho === 9") and not any(J(real)), '8D suena en Android')
    J("void $('bProbar').onclick()"); pg.wait_for_timeout(300); ok(J("SIM.pit === 1 && SIM.log.pop().vol === .08"), 'prueba izquierda/derecha por Android'); pg.wait_for_timeout(2900); ok(J("SIM.log.filter(o => o.o==='vol').pop().vol === +$('vol').value"), 'la música vuelve a su volumen')
    J('abrirMixer()'); pg.wait_for_timeout(2000); ok(J('!nat.d && !SIM.on && !audio.paused && enPlato[0] && enPlato[1] && enPlato[0] !== enPlato[1]'), 'Mixer con sus dos platos')
    J('playPlato(1 - decks.indexOf(audio))'); pg.wait_for_timeout(500); ok(sum(J(real)) == 2 and not J('SIM.on'), 'los dos platos suenan')
    J('cerrarMixer()'); pg.wait_for_timeout(2200); J('siguiente(false)'); pg.wait_for_timeout(500); ok(J('!!nat.d && SIM.on') and not any(J(real)), 'al cerrar el Mixer la próxima vuelve a Android')
    J('ponerDJ(4)'); a = J('actual'); J('SIM.est.length = 0'); J('siguiente(false)'); pg.wait_for_timeout(500)
    ok(J("nat.d && SIM.on && SIM.log.filter(o => 'cargar cruzar'.includes(o.o)).pop().o === 'cruzar' && SIM.mid === lista[actual].mid") and J('actual') != a and not any(J(real)), 'modo DJ: Android mezcla a mano')
    a = J('actual'); J('audio.currentTime = 7.4'); pg.wait_for_timeout(700); ok(J('actual') != a and J('SIM.on && audio.currentTime < 2 && SIM.est.every(x => x)'), 'modo DJ: mezcla sola antes de que termine, sin pausa')
    for _ in range(12): J('siguiente(false)'); pg.wait_for_timeout(15)
    pg.wait_for_timeout(400); ok(J('SIM.on && SIM.mid === lista[actual].mid && !audio.paused'), '12 mezclas rápidas: suena la que dice la pantalla')
    J('guardarEstado()'); pg.reload(); pg.wait_for_timeout(2000); J('siguiente(false)'); pg.wait_for_timeout(600)
    ok(J('djSeg === 4 && ochoSeg === 9 && !!nat.d && SIM.on') and not any(J(real)), 'LA FALLA DE JORGE: al reabrir con DJ y 8D guardados sigue en Android')
    J('abrirMixer()'); pg.wait_for_timeout(1500); J('cerrarMixer()'); pg.wait_for_timeout(2200); J('siguiente(false)'); pg.wait_for_timeout(600); ok(J('!!nat.d && SIM.on') and not any(J(real)), 'Mixer con DJ prendido: después vuelve a Android'); J('poner8D(0)')
    J('ponerDJ(0)'); J('SIM.malo = 2; cargar(lista.findIndex(c => c.mid === 2))'); pg.wait_for_timeout(1500); ok(J('!nat.d && !audio.paused && audio.currentTime > .2'), 'si Android no puede abrirla, la toca la página')
    J('SIM.malo = 0; cargar(0)'); pg.wait_for_timeout(1500); J('guardarPos()'); q = J('leerEstado().posicion'); ok(q > .8, 'guarda el segundo donde va')
    ok(not errs, f'sin errores {errs}')
    # navegador normal (sin Android)
    pg2 = b.new_page(); pg2.on('pageerror', lambda e: errs.append(str(e))); pg2.goto('file://'+str(raiz/'index.html')); pg2.wait_for_timeout(500); ok(not NATIVO if (NATIVO := pg2.evaluate('NATIVO')) else not errs, 'la versión web sigue igual')

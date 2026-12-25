"""Usa la app como una persona, en un Android simulado, y guarda capturas."""
import subprocess as sp, re, time, os, sys
import xml.etree.ElementTree as ET
os.makedirs('capturas', exist_ok=True); L = open('capturas/resultado.txt', 'w'); mal = 0
def adb(*a, t=90): return sp.run(['adb', *a], capture_output=True, timeout=t).stdout.decode('utf8', 'replace')
def sh(c, t=90): return adb('shell', c, t=t)
def ok(b, t):
    global mal; mal += not b; s = ('OK  ' if b else 'MAL ') + t; print(s, flush=True); L.write(s + '\n'); L.flush()
def foto(n): open(f'capturas/{n}.png', 'wb').write(sp.run(['adb', 'exec-out', 'screencap', '-p'], capture_output=True).stdout)
U = None
def nodos():
    global U
    import uiautomator2                      # lee la pantalla aunque el reloj de la canción se mueva
    for _ in range(4):
        try:
            U = U or uiautomator2.connect(); U.settings['wait_timeout'] = 1
            return list(ET.fromstring(U.dump_hierarchy().encode()).iter('node'))
        except Exception as e: print('pantalla:', e); U = None; time.sleep(2)
    return []
def halla(t):
    t = t.lower(); ns = [(n, (n.get('text', '') + '|' + n.get('content-desc', '')).lower()) for n in nodos()]
    ns = [n for n, x in ns if t in x.split('|')] or [n for n, x in ns if t in x and len(t) > 2]
    if ns: return list(map(int, re.findall(r'\d+', ns[-1 if t == 'más opciones' else 0].get('bounds'))))
def toca(t, baja=0):
    for _ in range(baja + 1):
        b = halla(t)
        if b and b[3] - b[1] > 40: sh(f'input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}'); time.sleep(1); return True
        sh('input swipe 100 1500 100 900 400'); time.sleep(.7)
    ok(False, 'no encontré el botón: ' + t); return False
def media():
    d = sh('dumpsys media_session'); d = d[d.find('ec.jat.ocho'):]
    m = re.search(r'state=PlaybackState \{state=(\w+)[^,]*, position=(\d+)', d); q = re.search(r'description=([^\n]*)', d)
    return (m.group(1) if m else '?', int(m.group(2)) if m else -1, q.group(1) if q else '')
suena = lambda: media()[0] in ('3', 'PLAYING')
P = 'ec.jat.ocho'
# canciones de prueba: dos carpetas y un audio de WhatsApp que NO debe salir
sp.run('ffmpeg -v error -y -f lavfi -i color=c=0xd08030:s=500x500 -frames:v 1 /tmp/tapa.jpg', shell=True)
for i, (n, f, d) in enumerate([('Canción uno', 440, 150), ('Balada dos', 330, 40), ('Zamba tres', 550, 20)]):
    sp.run(['ffmpeg', '-v', 'error', '-y', '-f', 'lavfi', '-i', f'sine=f={f}:d={d}', '-f', 'lavfi', '-i', f'anoisesrc=d={d}:a=0.05', '-filter_complex', 'amerge', '-ac', '2', '-metadata', f'title={n}', '-metadata', f'artist=Artista {i}', f'/tmp/c{i}.mp3'], check=True)
# Zamba tres: bajo + batería, para comprobar la separación
import numpy as np
R = 44100; tt = np.arange(R * 20) / R; bj = .2 * np.sign(np.sin(2 * np.pi * 55 * tt)) * .5 + .2 * np.sin(2 * np.pi * 55 * tt); bt = np.zeros(R * 20); g = np.random.default_rng(1)
for k in range(0, len(bt), R // 2): L_ = min(3000, len(bt) - k); bt[k:k+L_] += .5 * g.standard_normal(L_) * np.exp(-np.arange(L_) / 500)
np.clip((bj + bt) * 32767, -32767, 32767).astype('<i2').tofile('/tmp/z.raw')
sp.run('ffmpeg -v error -y -f s16le -ar 44100 -ac 1 -i /tmp/z.raw -ac 2 -b:a 192k -metadata title="Zamba tres" -metadata artist="Artista 2" /tmp/c2.mp3', shell=True, check=True)
sp.run('ffmpeg -v error -y -i /tmp/c0.mp3 -i /tmp/tapa.jpg -map 0 -map 1 -c copy -id3v2_version 3 -disposition:v attached_pic /tmp/c9.mp3 && mv /tmp/c9.mp3 /tmp/c0.mp3', shell=True)
for _ in range(40):                      # la memoria tarda en estar lista al prender
    if 'listo' in sh('touch /sdcard/Download/x && rm /sdcard/Download/x && echo listo'): break
    time.sleep(2)
time.sleep(8)
sh('mkdir -p /sdcard/Music /sdcard/Download/Telegram "/sdcard/Music/WhatsApp Audio"')
adb('push', '/tmp/c0.mp3', '/sdcard/Download/Telegram/uno.mp3'); adb('push', '/tmp/c1.mp3', '/sdcard/Music/dos.mp3'); adb('push', '/tmp/c2.mp3', '/sdcard/Music/tres.mp3')
adb('push', '/tmp/c2.mp3', '/sdcard/Music/WhatsApp Audio/AUD-20261201-WA0001.mp3'); open('/tmp/rota.mp3', 'wb').write(b'no soy musica' * 5000); adb('push', '/tmp/rota.mp3', '/sdcard/Music/rota.mp3')
sh('content call --uri content://media --method scan_volume --arg external_primary'); time.sleep(4)
for _ in range(15):
    q = sh('content query --uri content://media/external/audio/media --projection title:is_music')
    if q.count('is_music=1') >= 4: break
    sh('content call --uri content://media --method scan_volume --arg external_primary'); time.sleep(4)
print('en el celular:', q)
nodos(); print(adb('install', '-r', 'prueba.apk', t=180)); sh('svc wifi disable; svc data disable'); adb('logcat', '-c')      # TODO sin internet
sh(f'am start -W -n {P}/.MainActivity'); time.sleep(4); foto('0_permiso')
for _ in range(2):
    for n in nodos():
        if n.get('resource-id', '').endswith('permission_allow_button'):
            b = list(map(int, re.findall(r'\d+', n.get('bounds')))); sh(f'input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}'); time.sleep(2); break
time.sleep(2); foto('1_canciones')
ok(all(halla(t) for t in ('Canción uno', 'Balada dos', 'Zamba tres')), 'salen las canciones de las dos carpetas')
todo = ' '.join(n.get('text', '') for n in nodos()); ok(todo.count('Zamba tres') == 1, 'no sale el audio de WhatsApp')
toca('Favoritos'); toca('Búsqueda'); sh('input text zzzz'); time.sleep(1); sh('input keyevent 67 67 67 67'); sh('input keyevent 4'); toca('Favoritos'); toca('Inicio'); ok(bool(halla('Canción uno')) and f'Process: {P}' not in adb('logcat', '-d'), 'tocar listas vacías no cierra la app')
t0 = time.time(); toca('Canción uno'); time.sleep(3); a = media(); time.sleep(4); b = media(); ok(suena() and 'uno' in b[2], f'suena sin internet: {a} {b}')
toca('Abrir reproductor'); time.sleep(1.5); foto('2_reproduciendo'); toca('🌀 8D', 3)
for _ in range(1): sh('input swipe 100 1500 100 1000 500')
time.sleep(1); foto('3_8d_a'); time.sleep(2.2); foto('3_8d_b')
A, B = open('capturas/3_8d_a.png', 'rb').read(), open('capturas/3_8d_b.png', 'rb').read(); ok(A != B, 'el punto se mueve')
m = halla('Mapa del sonido'); cx, cy = (m[0]+m[2])//2, (m[1]+m[3])//2
sh(f'input swipe {cx} {cy+100} {cx+230} {cy} 900'); time.sleep(1.5); foto('4_dedo')
for t in ('Péndulo', 'Infinito', 'Espiral', 'Vuelo', 'Giro'): toca(t, 3)
for t in ('Rápido', 'Voz al centro', 'Máxima', 'Concierto'): toca(t, 4)
foto('5_opciones'); ok(suena(), 'sigue sonando después de cambiar todo')
for _ in range(4): sh('input swipe 100 700 100 1900 250')
toca('🎼 Escenario', 3); sh('input swipe 100 1500 100 900 500'); sh('input swipe 100 1500 100 1150 500'); time.sleep(1); foto('6_escenario'); ok(bool(halla('Offline listo')) and not halla('Mapa del sonido'), 'escenario: sale el semicírculo y se apaga el giro 8D')
m = halla('Escenario: arrastra'); d = 2.75; r = min((m[2]-m[0])/2 - 18*d, m[3]-m[1] - 52*d); x0, y0 = (m[0]+m[2])//2, m[3] - 34*d; rad = lambda a: r * (.29 + .142 * a)
sh(f'input swipe {x0} {int(y0-rad(0))} {int(x0+rad(5)*.7)} {int(y0-rad(5)*.7)} 1200'); time.sleep(1); foto('7_voz_movida')
ok(bool(halla('Der. · lejos')), 'arrastro la voz a la derecha y al arco más lejano'); ok(bool(halla('Batería\nCentro · cerca')), 'la batería tomó el arco de la voz')
toca('🎻 Otros', 2); toca('Acercar', 2); toca('⬅ Izquierda', 1); toca('🔇 Callar', 2); foto('7b_callado'); ok(bool(halla('Otros\ncallado')), 'callar un instrumento')
toca('Banda', 3); ok(bool(halla('Voz\nCentro · cerca')) and not halla('callado'), 'preset Banda'); ok(suena(), 'sigue sonando con el escenario')
r = sh('cat /sdcard/Download/JAT8D/respaldo_jat8d.json'); ok('"fuerza": 2' in r and '"voz": 1' in r and '"efecto": 2' in r and '"e10": 1' in r, 'respaldo en Descargas/JAT8D: ' + ' '.join(r.split()))
toca('Probar izquierda', 5); time.sleep(1); foto('7_prueba'); ok(not suena(), 'la prueba de lados pausa la música'); toca('Entendido')
for _ in range(4): sh('input swipe 100 1500 100 500 300')
time.sleep(1); foto('8_final'); toca('Más opciones'); foto('8b_menu'); print('menu:', [(n.get('text'), n.get('bounds')) for n in nodos() if n.get('text')]); toca('Buscar actualización'); time.sleep(3); ok(bool(halla('No se pudo buscar')), 'sin internet avisa y no se cae'); foto('9_sin_red'); toca('OK')
sh('input keyevent 4'); time.sleep(1); toca('Favorita'); toca('Favoritos'); foto('9b_favoritos'); ok(bool(halla('Canción uno')) and not halla('Zamba tres'), 'favoritos')
toca('Explorar'); foto('9c_explorar'); toca('Artistas'); time.sleep(1); foto('9d_artistas'); ok(bool(halla('Artista 1')), 'agrupa por artista'); toca('Todas')
toca('Búsqueda'); sh('input text cancion'); time.sleep(1); foto('9e_busqueda'); ok(bool(halla('Canción uno')) and not halla('Zamba tres'), 'búsqueda sin tilde'); sh('input keyevent 4'); toca('Inicio')
# ---------- IA de verdad: sin red avisa, con WiFi baja el modelo, y después separa SIN internet
logs = lambda t: [l for l in adb('logcat', '-d', '-s', 'JAT8D').splitlines() if t in l]
def espera(f, seg):
    t = time.time()
    while time.time() - t < seg:
        if f(): return True
        time.sleep(4)
    return False
toca('Zamba tres'); time.sleep(1); toca('Abrir reproductor'); time.sleep(1); [sh('input swipe 100 700 100 1900 250') for _ in range(6)]; time.sleep(1); toca('Repetir'); toca('Descargar modelo', 6); time.sleep(1); ok(bool(halla('Conéctate a WiFi')), 'sin WiFi no baja nada'); foto('12_ia_sin_red')
sh('svc wifi enable'); time.sleep(8); foto('12b_bajando'); ok(espera(lambda: halla('Separar esta canción'), 420), 'con WiFi y cargando baja sola el modelo, sin tocar nada'); ok('Modelo listo' in sh('dumpsys notification --noredact'), 'avisa que el modelo está listo'); sh('svc wifi disable; svc data disable')
toca('Separar esta canción', 2); time.sleep(25); foto('12c_separando'); ok(suena(), 'la música sigue mientras separa'); ok(espera(lambda: logs('SEPARADA Zamba'), 400), 'separa sin internet: ' + ' '.join(logs('SEPARADA Zamba')[-1:])[-90:])
time.sleep(4); foto('12d_lista'); ok(suena() and bool(logs('pistas de sonido: 6')) and bool(halla('ya está separada')), 'al terminar pasa sola a las seis pistas')
n0 = len(logs('CORTE')); sh('input swipe 100 700 100 1900 250'); 
for _ in range(3): sh('input swipe 100 700 100 1900 250')
toca('Original', 3); time.sleep(3); x1 = logs('pistas de sonido')[-1]; toca('🎼 Escenario', 2); time.sleep(3); x2 = logs('pistas de sonido')[-1]; ok(x1.endswith(': 2') and x2.endswith(': 6') and suena(), 'pasa de original a separada y vuelve')
b_ = halla('Avance de la canción')
for q in (.8, .1, .5, .3): b_ and sh(f'input tap {int(b_[0]+(b_[2]-b_[0])*q)} {(b_[1]+b_[3])//2}'); time.sleep(1.2)
ok(suena(), 'saltos dentro de la canción separada'); print('cortes con la separada:', len(logs('CORTE')) - n0)
f = sh('ls "/sdcard/Download/JAT8D/Grabaciones separadas/"').strip().splitlines(); ok(len(f) == 1 and f[0].startswith('Pistas '), f'archivo en Descargas: {f}')
adb('pull', '/sdcard/Download/JAT8D/Grabaciones separadas/' + f[0], '/tmp/p.m4a'); P6 = []
for k in range(3): P6.append(np.frombuffer(sp.run(['ffmpeg', '-v', 'error', '-i', '/tmp/p.m4a', '-map', f'0:a:{k}', '-f', 's16le', '-'], capture_output=True).stdout, '<i2').reshape(-1, 2) / 32768)
P6 = np.concatenate([q[:min(map(len, P6))] for q in P6], 1); rm = np.sqrt((P6 ** 2).mean(0)); print('fuerza de cada pista (voz bajo batería teclado guitarra otros):', rm.round(3)); L.write(f'pistas {rm.round(3)}\n')
ok(rm[1] > .1 and rm[2] > .02 and max(rm[0], *rm[3:]) < rm[2] / 2, 'el bajo y la batería quedan cada uno en su pista'); mz = (bj + bt)[:len(P6)]; su = P6.sum(1); w_ = np.fft.irfft(np.fft.rfft(su[:R*10], R*20) * np.conj(np.fft.rfft(mz[:R*10], R*20))); at = int(np.argmax(w_)); at -= R*20 if at > R*10 else 0
co = np.corrcoef(su[max(at,0)+R:max(at,0)+R*15], mz[R:R*15])[0, 1]; ok(co > .93, f'las seis juntas son la canción entera: parecido {co:.3f}, desfase {at} muestras')
sh('cmd media_session dispatch pause'); print(adb('root')); time.sleep(6); MO = f'/data/data/{P}/no_backup/modelos/seis_pistas.onnx'
sh(f'am force-stop {P}; mv {MO} {MO}.bajando; truncate -s 90000000 {MO}.bajando; svc wifi enable'); time.sleep(12); adb('logcat', '-c'); sh(f'am start -W -n {P}/.MainActivity'); time.sleep(3); sh(f'cmd jobscheduler run -f {P} 81')
ok(espera(lambda: logs('Modelo listo'), 240) and bool(logs('sigue desde 90000000')), 'una descarga cortada sigue desde donde quedó'); sh('svc wifi disable; svc data disable')
sh('settings put global auto_time 0; date 122415002026; dumpsys battery set ac 1; dumpsys battery set status 2'); time.sleep(2)
sh(f'am force-stop {P}'); sh(f'am start -W -n {P}/.MainActivity'); time.sleep(4); sh('input keyevent HOME'); adb('logcat', '-c'); sh(f'cmd jobscheduler run -f {P} 81'); time.sleep(25); ok(not logs('pedazo'), 'con la pantalla encendida no separa')
sh('input keyevent 223'); time.sleep(2); js = sh(f'cmd jobscheduler run -f {P} 81'); print(js)
ok(espera(lambda: logs('pedazo 3 de'), 200), 'a las 3 de la tarde, cargando y sin usar, separa sola: ' + js.strip()); sh(f'am force-stop {P}'); n3 = logs('pedazo')[-1]; time.sleep(2)
sh(f'am start -W -n {P}/.MainActivity'); time.sleep(3); sh('input keyevent HOME; input keyevent 223'); sh(f'cmd jobscheduler run -f {P} 81'); ok(espera(lambda: logs('pedazo')[-1] != n3, 120), 'se interrumpe y sigue: ' + n3.split('JAT8D')[-1] + ' →' + logs('pedazo')[-1].split('JAT8D')[-1]); ok('pedazo 1 de' not in logs('pedazo')[-1], 'no empezó de nuevo')
ok(espera(lambda: logs('SEPARADA') and logs('SEPARADA'), 700), 'termina la segunda: ' + ' '.join(logs('SEPARADA')[-1:])[-90:])
sh('input keyevent 224; wm dismiss-keyguard'); time.sleep(1); sh(f'am start -W -n {P}/.MainActivity'); time.sleep(3)
ok(sum('Pistas' in (n.get('text') or '') for n in nodos()) == 0, 'las pistas no salen como canciones'); foto('13_fin_ia'); toca('Canción uno'); toca('Abrir reproductor'); [sh('input swipe 100 700 100 1900 250') for _ in range(6)]; time.sleep(1); toca('Repetir'); sh('input keyevent 4'); time.sleep(2)
sh('input keyevent HOME'); time.sleep(2); a = media(); sh('input keyevent 26'); time.sleep(60); b = media()
ok(suena() and b[1] > a[1] + 50000, f'pantalla apagada 60 s: sigue ({a[1]} → {b[1]})'); sh('input keyevent 224; wm dismiss-keyguard'); time.sleep(1)
sh('cmd media_session dispatch next'); time.sleep(3); c = media(); ok(suena() and c[2] != b[2], 'siguiente desde los audífonos: ' + c[2]); 
sh('cmd media_session dispatch next'); time.sleep(4); d = media(); sh('cmd media_session dispatch next'); time.sleep(4); e = media(); ok(suena(), f'salta la canción dañada y sigue: {d[2]} → {e[2]}')
sh('cmd statusbar expand-notifications'); time.sleep(2); foto('10_notificacion'); sh('cmd statusbar collapse')
sh('cmd media_session dispatch pause'); time.sleep(1); u = media()[2]; sh(f'am force-stop {P}'); sh(f'am start -W -n {P}/.MainActivity'); time.sleep(5); foto('11_reabrir')
ok(any(u.split(',')[0].strip() in n.get('text', '') for n in nodos()), 'al reabrir recuerda la canción: ' + u)
sh(f'monkey -p {P} --throttle 60 --pct-syskeys 0 --pct-appswitch 0 -s 7 1500', t=300); time.sleep(2)
log = adb('logcat', '-d'); open('capturas/log.txt', 'w').write('\n'.join(l for l in log.splitlines() if 'JAT8D' in l or 'AndroidRuntime' in l or P in l)[-60000:])
ok(f'Process: {P}' not in log and f'ANR in {P}' not in log, '1500 toques al azar: no se cierra'); print('cortes:', log.count('CORTE')); L.write(f"cortes en el simulador: {log.count('CORTE ')}\n")
L.close(); sys.exit(1 if mal else 0)

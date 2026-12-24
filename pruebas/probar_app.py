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
for i, (n, f, d) in enumerate([('Canción uno', 440, 150), ('Balada dos', 330, 150), ('Zamba tres', 550, 20)]):
    sp.run(['ffmpeg', '-v', 'error', '-y', '-f', 'lavfi', '-i', f'sine=f={f}:d={d}', '-f', 'lavfi', '-i', f'anoisesrc=d={d}:a=0.05', '-filter_complex', 'amerge', '-ac', '2', '-metadata', f'title={n}', '-metadata', f'artist=Artista {i}', f'/tmp/c{i}.mp3'], check=True)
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
nodos(); print(adb('install', '-r', 'JAT8D.apk', t=180)); sh('svc wifi disable; svc data disable'); adb('logcat', '-c')      # TODO sin internet
sh(f'am start -W -n {P}/.MainActivity'); time.sleep(4); foto('0_permiso')
for _ in range(2):
    for n in nodos():
        if n.get('resource-id', '').endswith('permission_allow_button'):
            b = list(map(int, re.findall(r'\d+', n.get('bounds')))); sh(f'input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}'); time.sleep(2); break
time.sleep(2); foto('1_canciones')
ok(all(halla(t) for t in ('Canción uno', 'Balada dos', 'Zamba tres')), 'salen las canciones de las dos carpetas')
todo = ' '.join(n.get('text', '') for n in nodos()); ok(todo.count('Zamba tres') == 1, 'no sale el audio de WhatsApp')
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
m = halla('Escenario: arrastra'); d = 2.75; r = min((m[2]-m[0])/2 - 34*d, m[3]-m[1] - 74*d); x0, y0 = (m[0]+m[2])//2, m[3] - 50*d
sh(f'input swipe {x0} {int(y0-r)} {int(x0+r*.95)} {int(y0-r*.25)} 900'); time.sleep(1); foto('7_voz_movida'); ok(bool(halla('Voz: Der.')), 'arrastro la voz a la derecha')
toca('Banda', 3); ok(bool(halla('Voz: Centro')), 'preset Banda'); ok(suena(), 'sigue sonando con el escenario')
r = sh('cat /sdcard/Download/JAT8D/respaldo_jat8d.json'); ok('"fuerza": 2' in r and '"voz": 1' in r and '"efecto": 2' in r and '"lugar4": 70' in r, 'respaldo en Descargas/JAT8D: ' + ' '.join(r.split()))
toca('Probar izquierda', 5); time.sleep(1); foto('7_prueba'); ok(not suena(), 'la prueba de lados pausa la música'); toca('Entendido')
for _ in range(4): sh('input swipe 100 1500 100 500 300')
time.sleep(1); foto('8_final'); toca('Más opciones'); foto('8b_menu'); print('menu:', [(n.get('text'), n.get('bounds')) for n in nodos() if n.get('text')]); toca('Buscar actualización'); time.sleep(3); ok(bool(halla('No se pudo buscar')), 'sin internet avisa y no se cae'); foto('9_sin_red'); toca('OK')
sh('input keyevent 4'); time.sleep(1); toca('Favorita'); toca('Favoritos'); foto('9b_favoritos'); ok(bool(halla('Canción uno')) and not halla('Zamba tres'), 'favoritos')
toca('Explorar'); foto('9c_explorar'); toca('Artistas'); time.sleep(1); foto('9d_artistas'); ok(bool(halla('Artista 1')), 'agrupa por artista'); toca('Todas')
toca('Búsqueda'); sh('input text cancion'); time.sleep(1); foto('9e_busqueda'); ok(bool(halla('Canción uno')) and not halla('Zamba tres'), 'búsqueda sin tilde'); sh('input keyevent 4'); toca('Inicio')
toca('Tocar'); sh('input keyevent HOME'); time.sleep(2); a = media(); sh('input keyevent 26'); time.sleep(60); b = media()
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

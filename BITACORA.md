# Bitácora — Reproductor JAT

> 📌 **Regla fija de Jorge (24 dic 2026), para todas las aplicaciones:** estar siempre a la vanguardia.
> En cada cambio: hacer lluvia de ideas, buscar mejoras en cualquier aspecto (no solo las que pide Jorge), avisarle y proponerle innovaciones. Lo propuesto se anota en la lista de mejoras y lo hecho, aquí.

Aquí se anota cada cambio del reproductor (web y app Android), de lo más nuevo a lo más antiguo.
Antes de cada cambio se revisa esta bitácora y la lista [MEJORAS.md](MEJORAS.md).

---

## 30 dic 2026 (2) — 🛟 Las 6 ideas para que no se vuelva a colgar
**Pedido de Jorge:** aplicar todas las ideas de la lluvia de ideas.

**Checklist**
- [x] Vigilante (`Vigilante.kt`): 3 s parada → retoma en el mismo punto → la abre otra vez → pasa a la siguiente. Tras 5 canciones muertas para. En el carro y en el celular.
- [x] Modo liviano automático (`Liviano`): 2 cortes en 5 min apagan letra, fundido y efectos por 30 min desde el último corte. NO toca los ajustes guardados. Se apaga en Ajustes.
- [x] Siguiente canción lista: en el celular se abre 20 s antes. En el carro el motor ya lo hace solo con su lista.
- [x] Letras en casa (`LetrasCasa.kt`): solo WiFi sin límite de datos, se detiene mientras suena música, se guarda cada 20. Solas al abrir la app, o con botón que se puede detener.
- [x] Registro de cortes en Descargas/ReproductorJAT/registro_cortes.txt.
- [x] Botón «Se cortó»: en el carro, en Ajustes y en el menú del celular. Anota motor, segundo, reserva, memoria y ahorro de batería.
- [x] Respaldo: los dos ajustes nuevos y las letras van en el archivo de siempre.
- [x] Pruebas: `IdeasTest.kt` y `motor_nativo.py` (página real con Android simulado).
- [ ] Falta: probarlo en el carro (Jorge).

---

## 30 dic 2026 — 🚗 En el carro empieza bien y después se corta
**Reporte de Jorge:** en el carro se cortan las canciones; al principio funciona bien y después falla.

**Encontrado (reproducido en prueba):** en el motor del carro, si una canción no tenía letra guardada y no había internet, la app reintentaba 4 veces por segundo sin parar: releía todos los datos guardados y le mandaba la lista ENTERA de canciones a la radio. Con canciones ya buscadas o con internet no pasaba; por eso "a veces sí y a veces no". Además, con letra, cada frase reenviaba la lista entera. Que esto sea lo que corta el sonido es lo más probable, falta confirmarlo en el carro.

**Checklist**
- [x] La letra ya no toca la lista de canciones: a la radio solo viaja el texto (`PlayerConLetra`).
- [x] Sin internet: un aviso, y se reintenta al minuto, a los 2, a los 4… (`LetraEnCarro`).
- [x] Los datos de la letra se leen en otro hilo, con menos prioridad que la música.
- [x] Diario de cortes: ahora anota a los cuántos minutos pasó, si la letra estaba prendida y si había fundido.
- [x] Pruebas duras (`LetraEnCarroTest.kt`), lista de 1000 canciones, 4 min sin internet: antes 1920 envíos de la lista y 960 lecturas; ahora 0 envíos y 3 lecturas. 100 canciones seguidas: 0 envíos. La radio recibe la letra.
- [x] Las pruebas corren solas antes de publicar: si algo falla, no sale la actualización.
- [x] Respaldo: sin cambios (letras y ajustes siguen en el archivo de siempre).
- [ ] Falta: probarlo en el carro (Jorge). Si se corta, mandar el 🩺 diagnóstico.

---

## 23 dic 2026 (noche, 2) — 🌀 El 8D no se nota y la prueba izquierda/derecha suena igual
**Reporte de Jorge:** el 8D no funciona, tampoco con audífonos; la prueba de lados suena igual. En YouTube el 8D sí se oye (el celular NO está en mono).

**Encontrado:** (1) el 8D casi no movía la voz ni la guitarra: 4 a 5 dB entre oídos (la prueba vieja usaba ruido con muchos agudos y salía bien); (2) los pitidos salían por la página, no por la salida de Android. En PC la página los separa bien; no está confirmado por qué en el Redmi suenan iguales.

**Checklist**
- [x] 8D más marcado: 14 a 16 dB entre oídos en voz y guitarra (Android y página). Los graves siguen al centro.
- [x] Prueba izquierda/derecha por la salida de Android; anota en el diario canales y por dónde sale.
- [x] Prueba nueva con sonido parecido a voz y guitarra.
- [ ] Falta: que Jorge lo pruebe con audífonos.

---

## 23 dic 2026 (noche) — 🔁 Recién instalada va bien y después se traba
**Reporte de Jorge:** sigue el corte (6 o 7 arreglos); recién instalada funciona bien y después vuelve a fallar.

**Encontrado (reproducido):** con el modo DJ o el 8D prendidos la música volvía al motor viejo de la página. Esos ajustes quedan guardados, así que desde ese día fallaba siempre, aun al reabrir. Además, elegir un grupo "para mezclar" en la lista prende el modo DJ solo. Al reinstalar se borran los ajustes y por eso volvía a ir bien.

**Checklist**
- [x] Reproducir la falla antes de corregir (página real con Android simulado).
- [x] Modo DJ en Android (`MotorNativo.cruzar`): dos motores, una sube y la otra baja. Ya no se analiza nada mientras suena.
- [x] 8D en Android (`Ocho.java`).
- [x] REGLA: ningún ajuste guardado puede sacar la música de Android; solo el Mixer, mientras está abierto.
- [x] Reserva de 0,5 a 1 s también en el motor del carro.
- [x] Diario de cortes reales (`Diario.kt`) y botón 🩺 Copiar diagnóstico de sonido.
- [x] Pruebas duras: `motor_nativo.py` (con la falla de Jorge) y `ProbarEfectos.java`.
- Cambio a saber: el modo DJ automático hace fundido, ya no une los golpes (eso queda en el Mixer).
- [ ] Falta: probarlo en el celular y el carro (Jorge).

---

## 23 dic 2026 — 🎵 Motor de música nativo (la canción se traba)
**Reporte de Jorge:** la música se traba y no es continua; solo pasa con el Reproductor JAT, no con otras apps.

**Encontrado:** las demás apps tocan con el motor nativo de Android; la pantalla principal tocaba dentro de la página web, con poca reserva de sonido. Además, entre canción y canción la app avisaba "pausa" y soltaba el permiso de seguir en segundo plano, y cada minuto se guardaba la lista entera mientras sonaba. (Causa más probable según el código; falta confirmarla en el celular.)

**Checklist**
- [x] Revisar MEJORAS.md y esta bitácora antes de cambiar.
- [x] La música normal suena con el motor de Android (`MotorNativo.kt`): reserva de al menos 0,5 s; la página solo manda órdenes.
- [x] Estéreo ampliado y ecualizador pasados al motor nativo (`Efectos.java`).
- [x] El Mixer, el modo DJ y el 8D siguen en la página: al prenderlos la canción se pasa sola en el mismo segundo; al apagarlos, la próxima canción vuelve al motor nativo.
- [x] Entre canciones ya no se avisa "pausa"; al pausar se espera 8 s antes de soltar el segundo plano.
- [x] Mientras suena solo se guarda el segundo donde va; la lista entera, al pausar o cambiar de canción. El respaldo sigue igual.
- [x] Si Android no puede abrir una canción, la toca la página.
- [x] Pruebas duras: `pruebas/motor_nativo.py` (página real con Android simulado) y `pruebas/ProbarEfectos.java`.
- [ ] Falta: probarlo en el celular y por Bluetooth en el carro (Jorge).

---

## 21 dic 2026 — 🔵 Cortes de sonido por Bluetooth en el carro
**Reporte de Jorge:** sin Android Auto (desinstalado), por Bluetooth el sonido del Reproductor JAT se va por lapsos.

**Encontrado:** (1) el 8D, el estéreo ampliado y el ecualizador seguían calculando aunque estuvieran apagados; (2) el colchón real de audio era de solo 0,02 s; (3) la notificación entera se rehacía cada 5 s y en cada línea de la letra; (4) con la pantalla apagada nada mantenía despierto el procesador.

**Checklist**
- [x] Efectos apagados se desenchufan: 2549 → 153 ms para calcular 40 s de música (medido en PC). El sonido sale igual.
- [x] Colchón de audio de 0,02 a 0,17 s.
- [x] A la radio solo se le manda lo que cambió.
- [x] Procesador despierto solo mientras suena (se suelta al pausar).
- [x] Prueba dura: `pruebas/corte_bt.py` (4 combinaciones + 60 cambios seguidos de efectos, sin errores).
- [ ] Falta: probarlo en el carro (Jorge).

---

## 13 dic 2026 — 🎤 Botón de letra en el carro + avisos
**Reporte de Jorge:** en el carro no sale nada de la letra; pide un botón para encender y apagar la letra.

**Revisión:** al conectar el carro, la música pasa al motor de Android Auto (la sesión de la pantalla se apaga), así que la letra depende de ese motor. Ese motor solo muestra letra **con tiempos**; si la canción no tenía (o no había internet para buscarla) no mostraba nada y no avisaba, y los errores se callaban. Por eso no se podía saber qué pasaba.

**Checklist**
- [x] Revisar MEJORAS.md y esta bitácora antes de cambiar.
- [x] Botón 🎤 en la pantalla de reproducción del carro (primero, junto a Aleatorio y Repetir): "Letra: sí / no", con micrófono o micrófono tachado. Cambia el mismo ajuste de Ajustes → "Letra en el carro" (queda en el respaldo).
- [x] Avisos debajo del título, para saber qué pasa: "🎤 Letra encendida", "🎤 Buscando la letra…", "🎤 Esta canción no tiene letra con tiempos", "🎤 Sin internet: no pude buscar la letra", "🎤 No encuentro esta canción en el celular". Duran unos segundos y vuelve el artista.
- [x] Si algo falla, en lugar de callarse muestra "🎤 Error en la letra: …" para poder corregirlo.
- [x] Pruebas de la lógica de letra (Kotlin) OK; la app compila.
- [ ] Jorge: probar en el carro y decir qué aviso sale.

---

## 12 dic 2026 (noche, 2) — Palabra por palabra con humo
**Pedido de Jorge:** sincronizar **deslizando el dedo** por la barra: las palabras se van encendiendo según se cantan (palabra por palabra, no sílabas); si una sílaba se alarga, el dedo se queda quieto. Y un **efecto de humo** cuando se enciende cada palabra. Todo liviano.

**Checklist**
- [x] Revisar MEJORAS.md y esta bitácora antes de cambiar.
- [x] Barra ⏱: muestra las palabras de la línea (letra 24 px). Pones el dedo a la izquierda cuando empieza la línea y lo deslizas: cada palabra se enciende al pasar el dedo, en la barra y arriba en la letra. El largo de cada palabra en la barra cuenta según sus letras. Sueltas al terminar. Si sueltas antes, las palabras que faltan se reparten hasta el final.
- [x] Se guarda en .lrc "palabra por palabra" (formato estándar extendido): `[inicio]<t1>palabra <t2>palabra … <fin>`.
- [x] Al escuchar: la línea que se canta queda tenue y cada palabra se enciende sola a su tiempo con un humito blanco que sube y se desvanece (0,9 s, una sola vez). Liviano: un solo aviso programado para la próxima palabra, nada se dibuja entre palabras; el humo es un degradado que solo se mueve y se desvanece (sin desenfoque). Se apaga si el celular tiene "reducir movimiento".
- [x] Las letras viejas (solo por línea) siguen igual. En el carro sale la frase completa (sin los tiempos de palabra): arreglado también en el motor de Android Auto.
- [x] Corregido: la clase "on" ya la usaba el reproductor para botones (fondo de color); las palabras usan "luz".
- [x] **Respaldo (regla fija):** igual que antes (en la canción → respaldo de siempre + copia .lrc en Descargas/ReproductorJAT).
- [x] Pruebas duras: deslizar 3 líneas (una con sílaba sostenida 2 s → midió 2,21 s; una soltando a la mitad → completa con 4 palabras; una de una sola palabra), tiempos en orden, pintado 2 de 4 palabras al saltar a un punto, "noche" se enciende sola a tiempo al sonar, al regresar la canción se apagan, el carro recibe la frase limpia, sin errores: 12/12 OK. Prueba anterior de mantener presionado: OK. Kotlin: 18/18 OK.
- [ ] Probar en el celular con canciones reales.

---

## 12 dic 2026 (noche) — ⏱ Sincronizar la letra a mano
**Pedido de Jorge:** una forma de crear la letra con tiempos (.lrc) mientras suena la canción, dentro de la app. Su idea: **mantener presionado mientras se canta cada línea y soltar cuando termina**; si una sílaba se alarga, se sigue presionando y la letra no avanza. Y que sea **súper liviano** ("como una PC de los 80").

**Checklist**
- [x] Revisar MEJORAS.md y esta bitácora antes de cambiar.
- [x] Botón ⏱ en la pantalla de letra. Toma la letra que ya tiene la canción (con o sin tiempos); si no tiene, deja pegarla.
- [x] La canción empieza desde 0. Barra grande "Mantén presionado mientras se canta la línea": al presionar se marca el inicio (con 0,1 s de corrección por la reacción del dedo), al soltar se marca el final y pasa a la siguiente. La línea que toca va subrayada; mientras presionas, brilla.
- [x] ↶ Deshacer: vuelve a la línea anterior y regresa la canción 2 s antes de ella. ✕ Salir: no guarda nada.
- [x] Al soltar la última línea se guarda solo: inicio de cada línea + su final (línea vacía) cuando hay más de 1 s sin voz antes de la siguiente; en esos huecos el carro muestra ♪.
- [x] Liviano: sin relojes ni animaciones nuevas; solo responde a los toques y cambia el estilo de 2–3 líneas por toque. Sin librerías.
- [x] **Respaldo (regla fija):** la letra queda en la canción (entra en el respaldo de siempre y en la copia automática) y además se guarda una copia `.lrc` en Descargas/ReproductorJAT (en el navegador se descarga).
- [x] Pruebas duras en navegador con una canción de prueba: abre la herramienta, salta líneas vacías, suena desde 0, Deshacer, sílaba larga de 3,5 s (midió 3,71 s), dos líneas pegadas sin marca de final, marca de final tras un hueco, tiempos en orden, se cierra sola y la letra vuelve a brillar, sin errores. 13/13 OK.
- [ ] Probar en el celular con canciones reales.

---

## 12 dic 2026 — Letra que brilla + letra en el carro
**Pedido de Jorge:** que la línea que se canta brille (efecto de luz viva, como el código de Jetpack Compose que trajo) y que la letra salga también en el reproductor del auto.

**Decisión:** el código de Compose no se usó: la pantalla de letras de la app es una página web (WebView), no Compose; meterlo obligaba a rehacer esa pantalla y arriesgaba el Mixer. Ese código además no compilaba (un `import` vacío) y dejaba la línea activa borrosa. Se hizo el mismo efecto con estilos.

**Checklist**
- [x] Revisar MEJORAS.md y esta bitácora antes de cambiar.
- [x] Brillo: en la letra a pantalla completa la línea que se canta tiene un resplandor que sube y baja cada 1,5 s; el texto queda nítido (el brillo es una sombra de luz alrededor). Se detiene en pausa (ahorra batería) y respeta "reducir movimiento" del celular. En la ventanita, brillo suave del color del tema.
- [x] Carro, sonando desde la pantalla del celular: la línea que se canta se manda a la radio / Android Auto debajo del título (en lugar del artista), aunque la pantalla de letra esté cerrada.
- [x] Carro, sonando desde Android Auto: el motor del carro lee la letra con tiempos (la del reproductor o la que busca solo) y cambia el dato "artista" de la canción que suena en cada línea. No toca el audio (misma canción, mismo archivo). Durante el fundido entre canciones no cambia nada; al pasar de canción, la anterior vuelve a mostrar su artista.
- [x] Si la canción no tiene letra, se busca sola en lrclib.net en segundo plano (una vez por canción; sin internet se reintenta la próxima vez).
- [x] Ajustes → "🎤 Letra en el carro" (encendido por defecto) para apagarlo.
- [x] **Respaldo (regla fija):** las letras que busca la app para el carro se guardan en `letras_carro.json` y van dentro del respaldo (`letrasCarro`) y de la copia automática en Descargas/ReproductorJAT; el ajuste "Letra en el carro" también va en el respaldo. Al importar un respaldo vuelven.
- [x] Pruebas duras (lógica): 17 pruebas de la letra en Kotlin (tiempos, coro repetido, huecos ♪, saltos de línea de Windows, limpiar "(Video Oficial)", 400 líneas en una canción de 6 min = 1 cambio por línea, 1440 pasos en ~4 ms) y 8 pruebas del lado web (adelanto de 0,3 s, sin letra no manda nada, en el navegador no hace nada, pregunta el ajuste pocas veces). Todas OK. Vista previa del brillo revisada.
- [ ] Probar en el carro (Zlink / Android Auto) con canciones reales.

**Nota:** solo sale en el carro la letra con tiempos (sincronizada). Las canciones con letra sin tiempos no se muestran en el carro.

---

## 6 dic 2026 (noche) — VUELTA a la versión del 30 nov (reproductor + Mixer, nada más)
**Pedido de Jorge:** "Quita todos los otros programas que no son de música: acordes, el juego, todos esos que no pertenecen al programa original. Primero fue el reproductor y después se añadió el mixer. Nada más." Y luego: "Vuelve al programa que funcionaba, antes de aumentarle las otras cosas."

**Diagnóstico v2 que mandó (con la versión 1.0.67):** los cortes siguen cuando suenan los dos platos y se mueve el crossfader (se pierde ~30 % de cada segundo por tramos), aun con la descompresión en Android.

**Cambio:** todo el programa (index.html, android/, workflow) vuelve exactamente al commit `aff217e` (30 nov 2026, "Firma JanOceans en tarjeta blanca"): reproductor, Mixer DJ de dos platos, Android Auto, décadas, firma. Sale TODO lo agregado desde el 1 dic:
- Acordes JAT (pantalla, rasgueo, letra con acordes, mástil, técnica en vivo, ícono "Acordes JAT"), acordes.js, muestras de guitarra, modelo de notas (Notas.kt, nmp.onnx).
- Ritmo JAT (juego, ritmo.html, proyecto Unity, herramientas).
- Separación de voz/guitarra (Separador, MdxVoz, VozService, VocesWifi) — ahora vive en la app «Separador de Pistas JAT».
- Copias de Separador JAT y Descargar Pistas JAT dentro del repo, y sus compilaciones (los modelos ya publicados en Releases se quedan: los usa el Separador).
- También salen los arreglos del Mixer de hoy (diagnóstico 🩺, colchón de audio, Pcm.kt) y el botón ⬇ Actualizar (llegó el 5 dic): con esta versión, las APK nuevas se instalan con el enlace de Releases.
Todo queda en el historial de GitHub si algún día se quiere recuperar algo.

**Compatibilidad:** misma base de datos (reproductorJAT v2), misma llave de firma y versionCode = número de compilación (sube): se instala encima y conserva música, favoritas y ajustes.

**Prueba:** la página abre en Chrome sin errores; el Mixer existe y Acordes ya no.

**Checklist:** 1) MEJORAS.md ✔ 2) commit correcto encontrado (último antes de Acordes) ✔ 3) base de datos compatible ✔ 4) página sin errores ✔ 5) subir y compilar 6) Jorge instala con el enlace y prueba el Mixer

**Respaldo:** sin cambios en los datos (el Respaldo de esa versión sigue igual).

---

## 6 dic 2026 (tarde 2) — Mixer DJ: Android descomprime la canción; el audio no se queda dormido
**Reporte de Jorge:** diagnóstico v2 del Mixer. Además: "a los pocos segundos se va la voz, desaparece el audio".

**Lo que muestra el diagnóstico v2:** con solo el plato A sonando, cero cortes aunque hay tareas largas de JavaScript cada ~5 s (o sea: las tareas largas solas NO cortan el audio). Los cortes empiezan justo al arrancar el plato B (41,5 s) y duran ~7 s: los dos platos pierden ~30 % de cada segundo a la vez. Desde 49 s, con los dos sonando, ya no hay cortes. → No es tener dos canciones a la vez: es lo que se calcula al cargar B.

**Causa:** al cargar un plato, la página descomprimía la canción ENTERA 3–4 veces (bordes con 2 pedazos + respaldo, onda, tono, velocidad), con decodeAudioData, en el mismo proceso que hace sonar la música.

**Cambios:**
- `Pcm.kt` (nuevo): Android descomprime cada canción una sola vez, de una en una, en un hilo de prioridad baja, a mono 11 025 Hz 16 bits; guarda las últimas 12 en caché. La página la pide con `AndroidJAT.pcmPedir/pcmEstado` y la lee en `/pcm/<id>`.
- `audioCalculo(c, sr)` en index.html: onda, tono, velocidad (detectarBPM), acordes, golpes y bordes usan ese audio. Bordes: se recorta igual que antes (30 s del principio, 45 s del final). Si algo falla, vuelve al método anterior.
- Audio dormido: `onstatechange` solo despertaba el audio si sonaba el plato principal; en el Mixer, con el principal en pausa y el otro sonando, el sonido podía desaparecer. Ahora mira todos los platos.

**Checklist:** 1) MEJORAS.md ✔ 2) diagnóstico leído ✔ 3) Pcm.kt + puente ✔ 4) index.html (sintaxis revisada) ✔ 5) subir y compilar 6) Jorge prueba el Mixer y manda diagnóstico

**Respaldo:** sin datos nuevos (la caché de audio se puede borrar: se vuelve a hacer sola).

---

## 6 dic 2026 (tarde) — Mixer DJ: colchón de audio y cálculos en pedazos
**Reporte de Jorge:** diagnóstico del Mixer con solo el plato A sonando y B en pausa.

**Lo que mostró el diagnóstico:** entre 52,3 s y 57,5 s (5,2 s de reloj) la canción avanzó solo de 31,57 a 34,63 (3,1 s): el audio de verdad se cortó, no solo el dibujo. Al abrir el mixer hubo tareas de 355 a 621 ms (el plato B se carga solo y se le calcula la onda y el tono de una sola vez) y luego cuadros de 100 a 430 ms. Funciones mínimas (acProgramar, "Sonando en") tardaron 80 ms: el celular estaba ocupado en general.

**Cambios:**
- La música sale por un AudioContext con `latencyHint: 'playback'` (colchón grande): si el celular se ocupa un momento, el sonido sigue. Antes usaba el colchón mínimo ("interactive"), que se vacía con cualquier traba.
- La onda (graves/medios/agudos) y el tono del plato se calculan en pedazos de ~8 ms, dejando pasar al audio entre pedazo y pedazo. El cálculo de golpes (rejilla) también cede el paso entre sus partes.
- detectarBPM ya no crea un AudioContext real (abría otra salida de sonido en el celular); decodifica con OfflineAudioContext.
- "Sonando en" (pregunta a Android por Bluetooth cada 4 s) no corre con el mixer abierto.
- Acordes: el rasgueo se atrasa lo mismo que el colchón para seguir junto con la canción (no cuando suena solo voz/guitarra separada).
- Diagnóstico v2: muestra el tamaño del colchón y anota "CORTE DE AUDIO plato X" cuando la canción avanza menos que el reloj (cortes reales).

**Checklist:** 1) MEJORAS.md ✔ 2) cambios en index.html ✔ 3) sintaxis revisada y prueba del tono en navegador (La mayor ✔) ✔ 4) subir a GitHub ✔ 5) pendiente: Jorge actualiza, prueba el Mixer y manda el diagnóstico v2

**Respaldo:** sin datos nuevos.

---

## 6 dic 2026 (mediodía) — Separación apagada dentro del Reproductor
**Reporte de Jorge:** el Mixer mezclaba bien al principio; empezó a cortarse cuando comenzó a separar voces, guitarra, etc. Pidió pasar la separación a una app aparte y dejarla en el Reproductor pero apagada.

**Causa probable:** la separación (ONNX con 4 hilos) corre en el mismo proceso que la música; con "📶 Voces con WiFi" sigue separando canción tras canción en segundo plano y deja sin procesador al audio del WebView.

**Cambio:**
- `SEPARAR_AQUI = false` en MainActivity: `vozSeparar` ya no separa (abre la app aparte); `vozWifi` siempre apaga; al abrir la app se cancela cualquier separación con WiFi programada.
- En Acordes, los botones de voz y guitarra (cuando aún no están separadas) dicen «Separar … en Separador de Pistas JAT» y abren esa app (paquete `ec.jat.separadorpistas`). Si no está instalada, avisa.
- "📶 Voces con WiFi" se esconde (en Acordes y en Ajustes) y se pone en No.
- Lo ya separado sigue funcionando igual: se busca en Descargas/ReproductorJAT/Voces y /Guitarras.

**Checklist:** 1) MEJORAS.md ✔ 2) cambios en MainActivity, manifiesto e index.html ✔ 3) sintaxis JavaScript revisada ✔ 4) subir a GitHub ✔ 5) pendiente: Jorge prueba el Mixer con la versión nueva; crear la app aparte

**Respaldo:** sin datos nuevos.

---





















## 6 dic 2026 — 🎸 Rasgueo, punteo y arpegios en toda la canción (en vivo)
**Pedido de Jorge:** procesar la guitarra separada para clasificar en tiempo real rasgueos, punteos y arpegios (con Demucs/Moises, Basic Pitch y el análisis de audio de Spotify).

**Qué se hizo:**
- `acordes.js` → `tecnicas(on, nT, seg)`: con los ataques de Basic Pitch (los mismos de «Arpegios y escalas») marca cada parte de la canción como rasgueo, arpegio o punteo, y cada golpe del rasgueo como ↓ o ↑.
  - Rasgueo = grupo de notas que entran casi juntas pero en varios instantes seguidos (una nota sola trae "ecos" de octava/quinta en el mismo instante; por eso antes salía rasgueo en todo).
  - ↓/↑ = si las notas van entrando de grave a agudo (↓) o al revés (↑), más si el golpe trae las cuerdas graves (↓) o solo las agudas (↑).
  - Arpegio vs punteo = saltos entre notas del acorde (arpegio) o pasos de 1–2 semitonos (punteo). Las distancias se miden sin importar la octava porque el modelo a veces se equivoca de octava.
  - Se suaviza con ventanas de ±1,5 s y los tramos de menos de 2 s se juntan con el vecino.
- Pantalla de Acordes: cuadro nuevo debajo del acorde grande: cartel en vivo («🎸 Rasgueo ↓ ↓ ↑», «🎶 Arpegio», «🎵 Punteo», «Luego: … en N s») y franja de colores de toda la canción (tocarla lleva a esa parte).
- El botón del cuadro azul ahora dice «🔍 Reconocer rasgueo, punteo y arpegios» y saca las dos cosas (técnica + escalas/arpegios).
- Al terminar de separar la guitarra (HT-Demucs) se vuelve a reconocer solo, con la guitarra sola.
- Canciones reconocidas antes: la técnica se saca sola del archivo de notas que ya está en el celular, sin volver a escuchar.
- **Respaldo (regla fija):** la técnica queda en `acordes.tecnica` de cada canción, que ya va en el archivo de respaldo 💾 junto con los acordes.

**Prueba** (`pruebas/tecnica_prueba.py` + `pruebas/tecnica_medir.js`): guitarra de prueba de ~89 s con grabaciones reales (FreePats acero) — rasgueo balada y rock, arpegios p-i-m-a, punteo pentatónico — pasada por el mismo Basic Pitch (nmp.onnx). 4 pistas (2 limpias, 2 con bajo y ruido colado como una separación imperfecta):
- Técnica correcta: 94 %, 92 %, 88 %, 93 % del tiempo (promedio ~92 %).
- Rasgueos hallados: 97–102 de 108; dirección ↓↑ correcta: 78–83 %.
- Falta probar con canciones reales.

**Lo que no se usó y por qué:**
- Spotify «Audio Analysis/Audio Features»: Spotify los cerró para apps nuevas el 27 nov 2024 (responden 403).
- Moises: servicio de pago por internet (hay que subir cada canción). La app ya separa en el celular con HT-Demucs, gratis y sin subir nada.
- "Tiempo real" de verdad (separar mientras suena) no es posible en el Redmi: Demucs tarda minutos por canción. Se separa y reconoce una vez por canción (en segundo plano) y luego se muestra en vivo.

---
## 6 dic 2026 (mañana, 2) — Descargar Pistas JAT (app nueva)
**Pedido de Jorge:** una app nueva solo para descargar las pistas, no para probar el celular.

**Qué hace:** misma separación de 6 pistas que Separador JAT, con otro nombre y otro paquete (ec.jat.descargapistas) para que no choque con la app de prueba. Guarda en Descargas/ReproductorJAT/Pistas/<canción>.

**Checklist:** 1) MEJORAS.md ✔ 2) proyecto nuevo copiado y renombrado ✔ 3) workflow descarga-pistas.yml ✔ 4) subir a GitHub ✔ 5) pendiente: compilar y que Jorge instale y pruebe.

## 6 dic 2026 (mañana) — Separador JAT: separación real de pistas
**Problema:** la prueba anterior se cerraba a la mitad, sin informe. Causa probable: se guardaba la canción entera en memoria como lista de objetos.

**Cambio:** la app ahora separa la canción en 6 pistas (batería, bajo, otros, voces, guitarra, piano). Procesa por ventanas de ~7,8 s, escribe cada pista a disco y al final guarda los WAV en Descargas/ReproductorJAT/Separador/<canción>. Modelo: adowu/htdemucs-6s-onnx (fp16, 136 MB), entrada "mix" [1, 2, 343980].

**Checklist:** 1) MEJORAS.md ✔ 2) código de separación por ventanas ✔ 3) URL del modelo confirmada en la fuente ✔ 4) subir a GitHub (pendiente de compilar) 5) pendiente: Jorge prueba con una canción de 44,1 kHz y manda el informe.

**No verificado:** que la salida del modelo tenga forma [1, 6, 2, 343980]; si no, la app lo dice en pantalla.

## 6 dic 2026 — Separador JAT: prueba de velocidad (app nueva)
**Pedido de Jorge:** crear una app independiente que separe voces y guitarra con el celular (canciones descargadas en el celular). Primero, medir si el celular puede.

**Qué hace:** descarga una vez el modelo HT-Demucs 6 pistas (~136 MB), lo carga con ONNX Runtime y mide cuánto tarda un segmento de ~7,8 s. Escribe el informe en Descargas/ReproductorJAT (respaldo).

**Límites conocidos:** no separa todavía. No pude verificar desde el entorno de desarrollo que el modelo descargue ni cuáles son sus entradas; la app lo informa al correr. El nombre del archivo del modelo en Hugging Face (htdemucs_6s_fp16weights.onnx) aún no está confirmado; si falla, el error lo dirá.

**Checklist:** 1) MEJORAS.md ✔ 2) proyecto Gradle y código ✔ 3) workflow de compilación ✔ 4) subir a GitHub ✔ 5) pendiente: Jorge instala la app, corre la prueba y manda el informe

## 6 dic 2026 (madrugada, 4) — Revisión de posibles problemas futuros
**Pedido de Jorge:** antes de instalar, buscar problemas futuros y corregirlos.

**Encontrados y corregidos:**
1. La revisión de biblioteca se saltaba siempre que sonara música: las canciones nuevas no aparecían mientras se escuchaba. Ahora corre como mucho cada 15 min aunque suene música.
2. El botón del mixer decía "🩺 Copiar diagnóstico" y podía cortarse en pantallas chicas. Ahora dice "🩺 Diagnóstico".

**Revisados y sin cambio:** copia al portapapeles (tiene respaldo con execCommand); los datos del diagnóstico no se guardan ni se envían; la curva de volumen se cancela al mover el crossfader a mano.

**Riesgos que quedan (anotados):** la onda se ve algo menos nítida en celulares de alta densidad (resolución tope 1,5); las tareas largas sin identificar.

**Checklist:** 1) MEJORAS.md ✔ 2) cambios en sincronización y botón ✔ 3) carga sin errores en navegador de prueba ✔ 4) subir a GitHub ✔ 5) pendiente: probar en el teléfono

## 6 dic 2026 (madrugada, 3) — Mixer DJ: cambio de principal al final del fundido
**Diagnóstico de Jorge (v1.0.62):** el temporizador nuevo del fundido tardó hasta 328 ms justo cuando cambió el plato principal; cambiarlo a mitad del fundido era costoso.

**Cambio:** el plato principal se cambia solo al terminar el fundido. El temporizador solo mueve la barra.

**Checklist:** 1) MEJORAS.md ✔ 2) cambio en animarXF ✔ 3) carga y fundido sin errores en navegador de prueba ✔ 4) subir a GitHub ✔ 5) pendiente: probar en el teléfono y revisar las tareas largas sin identificar

## 6 dic 2026 (madrugada, 2) — Mixer DJ: fundido nativo
**Pedido de Jorge:** aplicar la mejora de transiciones (confía en el criterio de Claude).

**Cambio:** `animarXF` programa la curva de volumen en los dos platos con `setValueCurveAtTime` y el audio la ejecuta solo. Un temporizador de 250 ms solo mueve la barra del crossfader. `aplicarXF` cancela cualquier fundido programado antes de actuar, así que mover el crossfader a mano lo interrumpe.

**Límite de la prueba:** en el navegador de prueba no hay audio activo, así que no pude verificar los volúmenes; solo que la app carga y la animación mueve la barra. Falta probarlo en el teléfono.

**Checklist:** 1) MEJORAS.md ✔ 2) fundido nativo ✔ 3) carga sin errores ✔ 4) subir a GitHub ✔ 5) pendiente: probar el fundido en el teléfono (volumen, interrupción con el crossfader)

## 6 dic 2026 (madrugada) — Mixer DJ: revisión de biblioteca con los dos platos
**Diagnóstico de Jorge (v1.0.59):** `sincronizarApp` seguía corriendo (193 ms) con el plato B sonando, porque la condición solo miraba el plato principal. El fundido automático (`animarXF`, cada 40 ms) también aparece en tareas de 50 a 130 ms.

**Cambio:** la revisión de biblioteca se salta si cualquiera de los dos platos suena; el fundido avanza cada 80 ms.

**Checklist:** 1) MEJORAS.md ✔ 2) condición con los dos platos ✔ 3) fundido a 80 ms ✔ 4) carga sin errores en navegador de prueba ✔ 5) subir a GitHub ✔ 6) pendiente: las tareas largas que siguen sin temporizador

## 5 dic 2026 (noche, 9) — Mixer DJ: revisión de biblioteca fuera del mixer
**Diagnóstico de Jorge (v1.0.58):** el temporizador `sincronizarApp` tardó 88 ms y 464 ms (lee toda la música del celular cada minuto). Las demás tareas largas (50 a 250 ms, cada 0,3 a 1 s) no tienen temporizador responsable y siguen sin identificarse.

**Cambio:** la revisión de la música del celular se salta mientras el mixer está abierto o suena una canción; se hace en la siguiente vuelta.

**Checklist:** 1) MEJORAS.md ✔ 2) condición en el temporizador ✔ 3) carga sin errores en navegador de prueba ✔ 4) subir a GitHub ✔ 5) pendiente: identificar las tareas largas sin temporizador

## 5 dic 2026 (noche, 8) — Mixer DJ: medir temporizadores
**Diagnóstico de Jorge (v1.0.57):** muchas tareas largas (100 a 650 ms) con un plato sonando y también al cargar. La onda y el medidor ya no pasan de 20 ms, así que el cálculo que falta está en otro temporizador o evento.

**Cambio:** se envuelve setInterval para anotar cada temporizador que tarde más de 30 ms, con el inicio de su código. Sin cambio de comportamiento.

**Checklist:** 1) MEJORAS.md ✔ 2) envoltura de setInterval al inicio ✔ 3) prueba con temporizador lento detectado ✔ 4) subir a GitHub ✔ 5) pedirle a Jorge un diagnóstico nuevo

## 5 dic 2026 (noche, 7) — Mixer DJ: el diagnóstico ya no marca tareas largas
**Diagnóstico de Jorge (v1.0.56):** desaparecieron las "TAREA LARGA de JavaScript", así que el trazo por banda quitó el cálculo pesado. Quedan cuadros lentos de 100 a 550 ms sin tarea de JavaScript: el tiempo se pierde al repintar la pantalla. También aparecieron saltos de posición del SYNC de hasta 0,41 s (plato B).

**Cambio:** la onda se dibuja con resolución máxima 1,5 para repintar menos píxeles.

**Pendiente:** revisar los saltos del SYNC (alinear con más suavidad) si Jorge confirma que se escuchan.

**Checklist:** 1) MEJORAS.md ✔ 2) tope de resolución en tamCanvas ✔ 3) carga sin errores en navegador de prueba ✔ 4) subir a GitHub ✔ 5) pedirle a Jorge un nuevo diagnóstico

## 5 dic 2026 (noche, 6) — Mixer DJ: dibujo de la onda más rápido
**Diagnóstico de Jorge (v1.0.55):** aparecieron tareas de JavaScript de 50 a 200 ms, en pares, y "dibujar onda A tardó" 70 a 160 ms. El dibujo de la onda era la parte medible más pesada.

**Cambio:** la onda se dibuja con un trazo por banda (Path2D) en lugar de un fillRect por cada columna. En una prueba de escritorio bajó de unos 1,5 ms a 0,2 ms por cuadro (la medición en el celular puede variar).

**Pendiente:** queda otra tarea de JavaScript de 60 a 100 ms que todavía no identifico.

**Checklist:** 1) MEJORAS.md ✔ 2) cambio en dibujarOnda ✔ 3) prueba de velocidad y carga sin errores ✔ 4) subir a GitHub ✔ 5) pedirle a Jorge que pruebe y mande otro diagnóstico

## 5 dic 2026 (noche, 5) — Mixer DJ: onda y medidor descartados
**Diagnóstico de Jorge (v1.0.54):** siguen los cuadros lentos (hasta 1,3 s). No aparece ninguna medición de onda ni de medidor por encima de 20 ms, así que no son ellos.

**Cambio:** el diagnóstico registra las tareas de JavaScript de más de 50 ms (API Long Tasks del navegador). Si no aparecen, la traba es de dibujo en pantalla y no de cálculo.

**Checklist:** 1) MEJORAS.md ✔ 2) observador de tareas largas ✔ 3) carga sin errores en navegador de prueba ✔ 4) subir a GitHub ✔ 5) pedirle a Jorge un nuevo diagnóstico

## 5 dic 2026 (noche, 4) — Mixer DJ: medir qué traba
**Diagnóstico de Jorge (v1.0.53):** siguen los "CUADRO LENTO" de 115 a 465 ms, con un solo plato sonando. Bajar la onda a 20 cuadros/s no bastó: la traba viene de otro trabajo en el hilo principal.

**Cambio:** el diagnóstico anota cuánto tardan la onda y el medidor estéreo cuando pasan de 20 ms. Sin cambio de comportamiento.

**Checklist:** 1) MEJORAS.md ✔ 2) medición en dibujar onda y medidor ✔ 3) carga sin errores en navegador de prueba ✔ 4) subir a GitHub ✔ 5) pedirle a Jorge un nuevo diagnóstico

## 5 dic 2026 (noche, 3) — Mixer DJ: traba causada por dibujar la onda
**Diagnóstico de Jorge:** solo aparecieron "CUADRO LENTO" (105 a 412 ms) con un plato sonando; ningún salto del SYNC ni movimiento del crossfader. Causa: `dibujarOnda` se ejecutaba en los 60 cuadros por segundo de los dos platos, en el hilo principal.

**Cambio:** la onda se dibuja cada 3 cuadros (~20/s). Los demás cálculos siguen igual.

**Checklist:** 1) MEJORAS.md ✔ 2) cambio en cuadroMixer ✔ 3) carga sin errores en navegador de prueba ✔ 4) subir a GitHub ✔ 5) pedirle a Jorge que pruebe y, si sigue, pegue otro diagnóstico

## 5 dic 2026 (noche, 2) — Mixer DJ: registro de diagnóstico
**Pedido de Jorge:** copiar diagnóstico para encontrar la traba (la mejora de la traba anterior no bastó).

**Qué hace:** botón 🩺 en la cabecera del Mixer. Registra con hora: saltos de posición del SYNC (de qué a qué), cuadros de más de 100 ms y el crossfader con el estado de cada plato. Guarda los últimos 600 eventos en memoria (no se guarda en disco ni se envía a ningún lado; solo se copia al portapapeles cuando se pulsa).

**Checklist:** 1) MEJORAS.md ✔ 2) registro y botón en index.html ✔ 3) carga sin errores en navegador de prueba ✔ 4) subir a GitHub ✔ 5) pedirle a Jorge que mezcle, copie y pegue el diagnóstico

## 5 dic 2026 (noche) — Mixer DJ: audio que se traba
**Reporte de Jorge (por voz):** el volumen ya quedó bien; el problema es que el audio se traba.

**Causa probable:** `analizarOnda` renderizaba la canción completa 3 veces (filtros de graves, medios y agudos) y recorría todas las muestras en JavaScript, en el hilo principal. Pasaba al cargar un plato o al preparar la siguiente canción, mientras sonaba la música.

**Checklist seguido:** 1) MEJORAS.md ✔ 2) un solo recorrido en lugar de 3 renderizados ✔ 3) comparación con el método anterior: correlación 0,98 a 0,99, 13 ms en vez de 98 ms ✔ 4) pausa antes del análisis de tono ✔ 5) la página carga sin errores ✔ 6) MEJORAS y bitácora ✔ 7) GitHub ✔

**Pendiente:** confirmar en el celular que ya no se traba. No se pudo medir en un teléfono real. Otras causas posibles que no se tocaron: guardar el estado en cada movimiento del crossfader y redibujar la onda en cada cuadro.

**Respaldo:** no hay datos nuevos que guardar.

---

## 5 dic 2026 (noche) — Ritmo JAT con notas de la guitarra
**Pedido por Jorge (por voz):** rehacer el juego con las notas de la guitarra, usando «No te vayas nunca», y probarlo internamente.

**Lo que NO se pudo:** la canción «No te vayas nunca» no está en el entorno y no se puede acceder al celular. La prueba usó la guitarra separada de la pista de prueba que armamos (no es la canción de Perales).

**Checklist seguido:** 1) MEJORAS.md ✔ 2) guitarra separada de la pista de prueba ✔ 3) detección de notas con Basic Pitch sobre la guitarra: 743 notas ✔ 4) mapa jugable: 123 notas, 1,6 por segundo, carriles 18/37/18/50, 12 barras largas ✔ 5) el juego carga el mapa (botón nuevo) ✔ 6) prueba: perfecto 123/123; humano ±40 ms: 77 Perfect, 44 Good, 2 Miss, sin errores ✔ 7) MEJORAS y bitácora ✔ 8) GitHub ✔

**Pendiente:** generar el mapa de «No te vayas nunca» (hace falta el mp3). Dentro de la app en el celular todavía no se genera el mapa.

**Respaldo:** el mapa es un archivo .json; no hay datos del usuario que guardar todavía.

---

## 5 dic 2026 (noche) — Herramienta audio → MIDI con Basic Pitch
**Pedido (imagen con la especificación):** script en Python que cargue audio, haga la inferencia con Basic Pitch, exporte a MIDI, con manejo de errores y procesamiento por bloques para archivos largos.

**Checklist seguido:** 1) MEJORAS.md ✔ 2) script con carga, inferencia, MIDI y errores ✔ 3) procesamiento por bloques con solape sin notas duplicadas ✔ 4) prueba con predictor de prueba: 0 duplicadas, 0 faltantes en 4 combinaciones de bloque y solape; MIDI leído de vuelta; errores de archivo ✔ 5) MEJORAS y bitácora ✔ 6) GitHub ✔

**Límite:** no se pudo instalar basic-pitch en el entorno (falla al compilar numpy en Python 3.13), así que la llamada real a `predict()` no se probó. Hay que correrla una vez en una computadora con `pip install -r requirements.txt`.

**Respaldo:** no guarda datos del usuario; el MIDI se escribe donde se indique.

---

## 5 dic 2026 (tarde) — Ritmo JAT dentro del Reproductor
**Reporte de Jorge (por voz):** el juego no aparecía dentro de la app; le habíamos dicho que se abría en el navegador.

**Checklist seguido:** 1) MEJORAS.md ✔ 2) botón «🎮 Ritmo» en la pantalla principal ✔ 3) ritmo.html se incluye en el APK (android.yml) ✔ 4) botón ← Volver durante el juego y al inicio ✔ 5) prueba en navegador: el botón abre el juego y ← Volver regresa sin errores ✔ 6) MEJORAS y bitácora ✔ 7) GitHub ✔ (la app Android se compila sola)

**Respaldo:** el juego no guarda datos todavía.

---

## 5 dic 2026 (tarde) — Balance canción / rasgueo en Acordes
**Reporte de Jorge (por voz):** en Acordes, el sonido de la canción está muy bajo frente al rasgueo.

**Causa:** el volumen de la guitarra (rasgueo) estaba al 80 % y la canción sigue el volumen principal del reproductor. El ajuste guardado en el celular no cambia con un valor nuevo por defecto.

**Checklist seguido:** 1) MEJORAS.md ✔ 2) volumen de guitarra por defecto a 40 % ✔ 3) migración única para los celulares con el ajuste guardado ✔ 4) prueba en navegador: el valor baja a 40 y la migración corre una sola vez, sin errores ✔ 5) MEJORAS y bitácora ✔ 6) GitHub ✔ (la app Android se compila sola)

**Respaldo:** el ajuste sigue en el respaldo de Acordes (acordesAjustes); la migración lo vuelve a guardar.

---

## 5 dic 2026 (tarde) — Ritmo JAT: canción del celular
**Pedido por Jorge (por voz):** empezar con la canción «No te vayas nunca» de José Luis Perales. No tengo acceso a los archivos del celular, así que el juego carga la canción que él elija desde el teléfono.

**Checklist seguido:** 1) MEJORAS.md ✔ 2) botón para elegir un audio del celular ✔ 3) detección de golpes (bajo y resto) para armar las notas ✔ 4) prueba con un audio generado de 120 BPM: 45 de 48 golpes ✔ 5) se corrigió un doble registro de toques ✔ 6) MEJORAS y bitácora ✔ 7) GitHub ✔

**Límites:** la detección es aproximada y no reconoce tonos, así que todas las notas van en los carriles por energía. No se probó con la canción real: hace falta que Jorge la pruebe en su celular. Sin barras largas.

**Respaldo:** no guarda datos todavía.

---

## 5 dic 2026 (tarde) — 🎮 Ritmo JAT para el celular
**Pedido por Jorge (por voz):** "hazlo ahora para ver cómo funciona", una versión del juego de ritmo que se pueda usar en el celular sin Unity.

**Checklist seguido:** 1) MEJORAS.md ✔ 2) juego en una sola página web (ritmo.html) ✔ 3) prueba con navegador: sin errores y las 15 notas en Perfect al tocarlas a tiempo ✔ 4) MEJORAS y bitácora ✔ 5) GitHub ✔

**Cómo funciona:** carriles D F J K (en el celular, toca la columna). Las barras largas se mantienen hasta el final. Puntaje, combo y multiplicador igual que en el proyecto de Unity. El ritmo sale de un metrónomo generado, sin archivos de audio.

**Límites:** es una página aparte (ritmo.html), no está dentro del Reproductor JAT todavía. Solo tiene la canción de prueba. Falta calibrar la latencia del celular.

**Respaldo:** no guarda datos todavía.

---

## 5 dic 2026 (tarde) — 🎸 Patrón fingerstyle
**Pedido por Jorge:** agregar el patrón fingerstyle que propuso Gémini para la balada (ejemplo: "No te vayas nunca").

**Checklist seguido:** 1) revisar MEJORAS.md ✔ 2) ver cómo se toca el rasgueo ✔ 3) agregar el patrón y soportar cuerdas por separado con retraso ✔ 4) prueba en navegador: el patrón suena (sin errores) ✔ 5) MEJORAS + bitácora ✔ 6) GitHub + APK

**Cambios**
- acordes.js: nuevo patrón `fingerstyle_balada` (8 pasos por compás). Cada paso dice qué cuerdas tocar (0 = la más grave), la fuerza y, si son varias, el retraso entre ellas.
- acordes.js y index.html: el rasgueo acepta una lista de cuerdas y el retraso (cambio compatible: los patrones de antes no cambian).
- Pendiente: la duración de cada nota (`dur`) no se usa todavía.

**Respaldo (regla fija):** el patrón está en el código; no guarda datos nuevos.

---

## 5 dic 2026 (tarde) — 🎼 Arpegios y escalas
**Pedido por Jorge (por voz):** una parte de la app que reconozca los arpegios y escalas de una canción; ejemplo: Hotel California.

**Checklist seguido:** 1) modelo de notas Basic Pitch (Spotify, Apache 2.0, 230 KB, viene en la app) ✔ 2) prueba con la pista de prueba (escala de Do, arpegios C-G-Am-F) ✔ 3) reconocer escalas / arpegios / punteos ✔ 4) pantalla y prueba en navegador ✔ 5) mejoras + bitácora ✔ 6) GitHub + APK

**Cómo funciona**
- En 🎸 Acordes, cuadro azul **"🎼 Arpegios y escalas"** → **"🔍 Reconocer arpegios y escalas"**. El celular escucha las notas (unos segundos; sin internet). Si la guitarra ya está separada usa esa (más exacto); si no, la canción completa.
- Muestra cada parte nota por nota con su tiempo: **🎼 Escala** (mayor, menor, pentatónica mayor/menor, blues o menor armónica, y si sube o baja), **🎶 Arpegio de …** (según los acordes que suenan) o **🎸 Punteo**.
- Debajo: las notas (Do, Re, Mi…), un **mástil** con dónde tocar cada una (verde = la primera, números = orden) y botones **▶ Ir a esta parte** y **🐢 Escuchar despacio** (las toca la guitarra de la app a la mitad de velocidad).
- La parte que está sonando se marca en azul.
- Prueba: en la pista de prueba encontró la escala de Do mayor (sube y baja) y los arpegios C – G – Am – F; los apagados con la palma los toma como notas sueltas. Falta probar con Hotel California real.

**Respaldo (regla fija):** lo reconocido se guarda con los acordes de la canción, que van en el archivo de respaldo.

---

## 5 dic 2026 (tarde) — 🎸 Guitarra original separada
**Pedido por Jorge (por voz, manejando):** agregar a la app la separación de la guitarra que probamos.

**Checklist seguido:** 1) copia del modelo en GitHub (descarga "modelo-guitarra", workflow modelo-guitarra.yml) ✔ 2) probar el modelo ONNX: con optimizaciones pedía más de 6 GB de memoria; sin optimizaciones usa ~1,1 GB y da lo mismo que Demucs original (13,2 dB en la canción de prueba) ✔ 3) separación por pedazos en la app, comprobada igual que la referencia ✔ 4) botones y prueba en navegador ✔ 5) mejoras + bitácora ✔ 6) GitHub + APK

**Cómo funciona**
- En 🎸 Acordes, cuadro verde, parte nueva **"🎸 Guitarra original"** → **"Separar la guitarra de esta canción"**. La primera vez baja el modelo (136 MB); después, sin internet. Notificación de avance y ✕ Cancelar.
- Al terminar: **"🎸 Solo la guitarra original"** y **"🎸🎤 Guitarra original + voz"**, con **volumen de la guitarra**. Mientras suenan, el rasgueo de la app se apaga para oír la guitarra real.
- Si esa canción todavía no tenía la voz separada, la saca en la misma pasada (sirve para "Solo voz + guitarra").
- Tarda más que la voz y puede traer un poco de piano u otros sonidos; los apagados con la palma salen mal (prueba del 5 dic).

**Respaldo (regla fija):** cada guitarra queda en **Descargas/ReproductorJAT/Guitarras** (.m4a) y la app la vuelve a encontrar si se reinstala; el modo elegido y el volumen van en el respaldo.

---

## 5 dic 2026 (tarde) — 🥁 Rock con apagado y Rumba flamenca
**Pedido por Jorge:** usar las ideas del motor de rasgueos de Gemini (balada, rock y flamenco con dedos, abanico, golpe en tapa y apagado seco).

**Checklist seguido:** 1) golpes nuevos en el motor de acordes.js ✔ 2) formas nuevas ✔ 3) grabar rasgueos de prueba ✔ 4) prueba de la pantalla ✔ 5) mejoras + bitácora ✔ 6) GitHub + APK

**Novedades**
- Golpes nuevos: **✕ apagado seco** (la mano calla las cuerdas y suenan cortas y opacas), **golpe en la tapa** (madera grave + chasquido), **abajo con los dedos** (cascada doble) y **abanico** (pulgar arriba y dedos abajo).
- Formas nuevas en "Forma de rasguear": **Rock con apagado (↓ ✕ ↓↑ ↓ ✕ ↓↑)** y **Rumba flamenca (↓ tapa ↑ ↓ ✕ ↑ abanico)**, con los tiempos del ejemplo de Gemini.
- Suenan con la guitarra real elegida (acero o nylon). No entran en la "⭐ sugerida" automática.
- Se aprovechó el motor que ya tenía la app (grabaciones reales, golpes de la canción, cejilla) en vez de la síntesis del ejemplo.

**Respaldo (regla fija):** la forma elegida ya iba en el respaldo con los ajustes de Acordes.

---

## 5 dic 2026 (tarde) — 🎸 Rasgueo con guitarra real
**Pedido por Jorge:** usar muestras reales nota por nota (FreePats, recomendadas por Gemini) para el motor de rasgueo.

**Checklist seguido:** 1) traer las muestras a GitHub (descarga "muestras-guitarra", workflow muestras.yml) ✔ 2) prepararlas (una por nota, recortadas, volumen igual, OGG; 1,6 MB en total) ✔ 3) motor de rasgueo con grabaciones ✔ 4) grabar un rasgueo de prueba con cada sonido y comparar volumen ✔ 5) mejoras + bitácora ✔ 6) GitHub + APK

**Novedades**
- En 🎸 Acordes → "Escuchar la guitarra", nuevo **"Sonido de la guitarra"**: **🎸 Acero (brillante)** (Seagull de cuerdas de acero, FreePats, nueva por defecto), **🎶 Nylon (cálida)** (guitarra clásica española, FreePats, CC0) y **🎛 Sintética** (la de antes).
- Cada cuerda usa la grabación de su misma nota (sin estirar el tono; si falta una, la más cercana a máximo 3 semitonos).
- Como recomendó Gemini: agudos **+3 dB** desde 4 kHz y una **sala de madera muy corta** (12 %).
- Sirve para todo: rasgueo con la canción, practicar, tocar un dibujo, el mástil y "Solo voz + guitarra".
- Si las grabaciones no cargan, suena la sintética.
- Licencias en muestras/LEEME.txt (acero: GPL con excepción para sonidos; nylon: dominio público).

**Respaldo (regla fija):** el sonido elegido va en el respaldo con los ajustes de Acordes.

---

## 5 dic 2026 (tarde) — 📶 Voces con WiFi
**Pedido por Jorge:** que las voces se vayan sacando en segundo plano mientras tenga WiFi.

**Checklist seguido:** 1) separador reutilizable (Separador.kt) ✔ 2) tarea de fondo con WorkManager (VocesWifi.kt) ✔ 3) interruptor y avance en pantalla ✔ 4) prueba en navegador con la app simulada ✔ 5) mejoras + bitácora ✔ 6) GitHub + APK

**Cómo funciona**
- Botón **"📶 Separar todas con WiFi: Sí/No"** en el cuadro 🎤 Solo voz de Acordes y en Ajustes → "📶 Voces con WiFi".
- Separa la voz de todas las canciones del celular, **favoritas primero**, una por una, con notificación de avance.
- **Solo con WiFi** y con batería no baja (Android lo controla). Si se va el WiFi, para la canción a medias y sigue sola cuando vuelve el WiFi, aunque la app esté cerrada.
- Salta las canciones que ya tienen voz. Si separas una voz a mano en Acordes, espera a que termine. Si cancelas una canción en Acordes, ya no la intenta.
- Canciones nuevas que entran al celular se agregan solas a la lista.
- Muestra "Van X de Y canciones" y cuál está separando.

**Respaldo (regla fija):** las voces quedan en Descargas/ReproductorJAT/Voces; "Voces con WiFi sí/no" va en el respaldo con los ajustes de Acordes.

---

## 5 dic 2026 (mediodía) — ⬇ Botón de actualizar y botón 🎸 Acordes JAT
**Pedido por Jorge:** no encontraba botón para actualizar; pidió uno (como en sus otras apps) y un botón en el Reproductor que lleve a Acordes JAT.

**Checklist seguido:** 1) actualizador en la app ✔ 2) botones ✔ 3) prueba en navegador con la app simulada ✔ 4) mejoras + bitácora ✔ 5) GitHub + APK

**Novedades**
- **⬇ Buscar actualización**: en ⋮ (Más opciones) y en Ajustes → "Actualizaciones". Muestra la versión instalada y, si hay nueva, botón verde **"Actualizar ahora"**: descarga con avance y abre el instalador de Android. La primera vez Android pide permitir instalar desde el Reproductor.
- Al abrir la app revisa sola si hay versión nueva (máximo 2 veces al día) y muestra el aviso. Se puede apagar en Ajustes.
- **Botón verde "🎸 Acordes JAT"** arriba, al lado de ⋮: abre Acordes con la canción que está sonando; si no suena ninguna, para elegir una.
- Esta versión todavía se instala a mano una vez; desde aquí las siguientes se actualizan con el botón.

**Respaldo (regla fija):** "buscar versión nueva al abrir sí/no" va en el archivo de respaldo.

---

## 5 dic 2026 — 🎤 Solo voz + guitarra
**Pedido por Jorge:** que la app quite la melodía (la música) y deje solo la voz del artista, para escuchar cómo suena la guitarra con la voz.

**Checklist seguido:** 1) probar el separador con una canción de prueba ✔ 2) separador en la app Android ✔ 3) botón en Acordes ✔ 4) pruebas ✔ 5) mejoras + bitácora ✔ 6) GitHub + APK

**Cómo funciona**
- En la pantalla 🎸 Acordes, cuadro verde **"🎤 Solo voz + guitarra"** → **"Separar la voz de esta canción"**.
- El celular separa la voz con un modelo de inteligencia artificial (MDX-Net "Kim Vocal 2", del programa Ultimate Vocal Remover). La primera vez baja el modelo (67 MB) de GitHub; después todo es sin internet.
- Trabaja en segundo plano con notificación ("Separando la voz: 35 % · faltan unos 5 min") y botón ✕ Cancelar. Se hace **una sola vez por canción**.
- Al terminar, el botón cambia a **"Solo voz + guitarra: Sí/No"**: la música de fondo se calla, suena la voz del artista al mismo tiempo que la canción (se corrige sola si se adelanta o atrasa) y se prende el rasgueo de la guitarra. **Volumen de la voz** −/+.
- Al salir de Acordes, practicar o apagarlo, vuelve la canción completa.
- Solo en la app del celular (en la página web dice "Funciona en la app del celular"). La app ahora es solo para celulares de 64 bits (el Redmi Note 11 lo es).

**Prueba:** con una canción de prueba con voz y guitarra (40 s): en las partes sin canto la voz separada queda en silencio y en las partes cantadas trae la voz. En una computadora tardó lo mismo que dura la canción; en el celular puede tardar 2 a 4 veces lo que dura. El cálculo de la app (Java) da igual que la referencia en Python (error 0,0000001).

**Respaldo (regla fija):** cada voz separada se guarda como archivo .m4a en **Descargas/ReproductorJAT/Voces** (queda aunque se desinstale la app y la app la vuelve a encontrar sola). "Solo voz sí/no" y el volumen de la voz van en el respaldo con los ajustes de Acordes.

---

## 2 dic 2026 (noche) — 🔉 Volumen de la canción, 🥁 golpes y 🖐 mástil para tocar tú
**Pedido por Jorge:** bajar la canción mientras rasgueas, usar los beats para el rasgueo, y un mástil para rasguear él. Se le dio opinión y orden (1, 2, 3) y aprobó.

**Checklist seguido:** 1) volumen ✔ 2) golpes ✔ 3) mástil ✔ 4) pruebas en navegador ✔ 5) mejoras + bitácora ✔ 6) GitHub + APK ✔

**Novedades** (pantalla 🎸 Acordes → cuadro "🎸 Escuchar la guitarra")
1. **Volumen de la canción** (− / +): baja la canción solo mientras estás en Acordes; al salir vuelve a su volumen.
2. **Golpes de la canción**: al sacar los acordes también se sacan los golpes (beats). El rasgueo automático cae **justo en cada golpe** y arranca en el inicio del compás. Los cambios de acorde se ajustan al golpe más cercano (la detección mejoró de 84 % a 86 % en las pruebas). Se muestra "🥁 Golpes de la canción: N por minuto · ⭐ sugerida: …" y la forma sugerida lleva ⭐ (es una sugerencia: no se puede saber si el guitarrista va arriba o abajo). **Ajuste del golpe** ± 10 ms por toque si se oye adelantado/atrasado. Las canciones que ya tenían acordes sacan sus golpes solas al abrirlas.
3. **🖐 Toca tú (mástil en la pantalla)**: abajo aparecen 6 cuerdas grandes (la gruesa arriba, así deslizar hacia abajo = rasgueo hacia abajo). La app pone sola el acorde que suena (o uno fijo tocando su nombre). Cada cuerda dice su nota y "traste N" / "al aire" / "✕ no se toca". Deslizar = rasguear (más rápido = más fuerte); tocar una cuerda = puntearla. Arriba dice **✔ ¡A tiempo!**, **Adelantado** o **Atrasado** según el golpe. Mientras está abierto, la guitarra automática se calla.

**Respaldo (regla fija):** volumen de la canción va en el respaldo con los ajustes; golpes, compás, forma sugerida y ajuste del golpe van con los acordes de cada canción.

---

## 2 dic 2026 (noche) — 🎸 Sonido de guitarra nuevo
**Reporte de Jorge:** "las notas no se distinguen en el rasgueo, todo suena similar". Se le mandó una muestra nueva y la aprobó.

**Cambios**
- Cada cuerda se arma de nuevo: **más brillante** (antes se le quitaban los agudos), **afinada exacto** (La 220 Hz medido 220,5) y **dura más** (las graves ~6 s, las agudas ~4 s). El cuerpo de la guitarra ya no tapa los agudos.
- **Tocar un dibujo** = rasgueo **despacio**, cuerda por cuerda, para oír cada nota.
- Nueva forma de tocar **"Punteo (nota por nota)"**: bajo y luego las cuerdas agudas una por una.

**Respaldo:** no cambia (la forma elegida ya iba en el respaldo).

---

## 2 dic 2026 (noche) — 🎤 Letra con los acordes encima
**Pedido por Jorge:** que salga la letra mientras salen los acordes, como una pantallita que vaya mostrando las estrofas.

**Novedades**
- En la pantalla 🎸 Acordes, debajo del dibujo grande, cuadro blanco **"🎤 LETRA CON ACORDES"**: cada línea de la letra con los **acordes en verde encima de la palabra donde cambian** (como en las páginas de acordes).
- Avanza solo: la línea que se canta va en negrita negra, las ya cantadas en gris claro; una raya punteada separa las **estrofas**. Tocar una línea lleva la canción a esa parte.
- **A− / A+** para el tamaño de la letra. Botón **"🎤 Letra con acordes: Sí/No"** en el cuadro de la guitarra para quitarla.
- La letra es la misma del botón 🎤 Letra (se busca sola en lrclib.net la primera vez; necesita internet solo esa vez). Si la letra no trae tiempos, se muestra sin acordes encima.
- En **Practicar** la letra sigue la velocidad de la práctica.

**Respaldo (regla fija):** la letra ya iba en el respaldo con cada canción; ahora también van "letra sí/no" y el tamaño de la letra.

---

## 2 dic 2026 — 🎸 Escuchar cómo suena la guitarra
**Pedido por Jorge:** poder escuchar el rasgueo de los acordes. Escuchó una muestra (Am → D/F# → G → C) y le pareció bien. Pidió las 4 opciones.

**Novedades** (en la pantalla 🎸 Acordes, cuadro "🎸 Escuchar la guitarra")
1. **Tocar un dibujo** (el grande, el que sigue o los de "Acordes de la canción") → suena ese acorde rasgueado.
2. **Al corregir**: cada acorde que tocas suena; luego el botón verde **✔ Poner …** lo deja. También "🔊 Escuchar el que dice ahora".
3. **🔈 Rasgueo con la canción**: mientras suena la canción, la guitarra rasguea los acordes a su ritmo. **Formas de rasguear**: Balada (↓ ↓↑ ↑↓↑), Sencillo (↓ ↓ ↓ ↓), Rock, Pop, Lento (un ↓ por compás) y Vals 3/4; al elegir una se escucha un compás de muestra. **Volumen guitarra** y **Golpes por minuto** (se miden solos de la canción; se pueden corregir con −/+).
4. **🎯 Practicar**: pausa la canción y suena solo la guitarra con los acordes, a la **velocidad** elegida (40–100 %); el dibujo grande y la cuenta regresiva siguen la práctica. Al terminar, la canción sigue desde ahí.

**Cómo suena:** no es grabación; la app arma cada cuerda según el dibujo del acorde (con la cejilla puesta, suena en el tono correcto).

**Respaldo (regla fija):** forma de rasguear, volumen, velocidad, tamaño y simplificar van en el respaldo (💾) y en la copia automática; los golpes por minuto corregidos van con los acordes de cada canción.

---

## 1 dic 2026 — 🎸 Acordes para tocar guitarra (y app "Acordes JAT")
**Pedido por Jorge:** una app de música que muestre los acordes como Ultimate Guitar, y lo mismo dentro del Reproductor JAT. Eligió que los acordes salgan **escuchando el audio** y que sirvan para **tocar guitarra**.

**Novedades**
- **Detecta los acordes de cualquier canción del celular escuchándola**, sin internet: mayores, menores, séptimas (7) y con otro bajo (D/F#, G/B…). También calcula el **tono** de la canción.
- Pantalla **oscura con letra grande**: dibujo grande del acorde que suena ahora (dedos numerados, cejilla, cuerdas al aire ○ y que no se tocan ×) y, al lado, **el que sigue** con los segundos que faltan y una barrita amarilla.
- Barra de tiempo, ⏪ 5 s, ▶/⏸, 5 s ⏩.
- **Transportar** (−/+), **Cejilla (capo)** automática (la que deja más acordes fáciles, sin barra) o a mano, **Simplificar** (quita 7 y bajos) y **Tamaño** A−/A+.
- **Acordes de la canción**: todos los dibujos en fila. **Toda la canción**: cada acorde con su minuto; tocar uno salta a esa parte; el que suena va en verde.
- **✏️ Corregir un acorde**: como es por oído, puede fallar; se toca el acorde y se elige el correcto (o "sin acorde", o juntar con el anterior). **🔄 Volver a detectar** (avisa si hay correcciones a mano).
- Dónde está: botón **🎸 Acordes** en el reproductor completo, **⋮ de cada canción → Ver acordes**, **⋮ de arriba → Acordes**.
- **Ícono nuevo "Acordes JAT"** en el celular (uñeta verde): abre directo los acordes y pregunta qué canción vas a tocar (🎸 = ya sacados, salen al instante).

**Respaldo (regla fija):** los acordes de cada canción, las correcciones a mano, el transporte y la cejilla se guardan en el archivo de respaldo (💾) y en la copia automática de Descargas/ReproductorJAT. Al cargar el respaldo vuelven sin volver a escuchar la canción.

**Prueba:** con canciones de prueba de acordes conocidos (guitarra, bajo, batería y melodía, algunas desafinadas) acierta ~89 % del tiempo el acorde (sin contar 7 y bajo). Falta probar con canciones reales.

---

## 22 nov 2026 — Décadas: 70s, 80s, 90s…
**Pedido por Jorge:** carpetas que digan 70s, 80s, 90s y clasificar así la música.

**Novedades**
- Nuevo grupo **📅 Décadas** en Inicio y en Explorar: **70s, 80s, 90s, 2000s, 2010s…** (de la más antigua a la más nueva), y "Sin año" para las que no se sepa.
- **Año original:** el año de la etiqueta a veces es el del disco recopilatorio (ej. 2005 para una canción de 1994). Por eso la app **busca sola en internet el año en que salió la canción por primera vez** (MusicBrainz, y si no, iTunes) y usa el más antiguo. Lo hace en segundo plano, una canción por segundo, y el avance se ve en Explorar. También en ⋮ → "📅 Buscar años".
- Si escribes el año a mano en "Editar datos", manda el tuyo.
- **Android Auto:** "📅 Décadas" en la pestaña Inicio y en Más; cada década es una carpeta que se puede reproducir o mezclar.
- No se mueven los archivos del celular: las décadas son carpetas dentro de la app y del carro.
- Probado: "Lamento Boliviano" (etiqueta 2005) quedó en los **90s** (1994).

**Respaldo (regla fija):** el año original encontrado de cada canción va en el respaldo (💾) y pasa al carro.

---

## 22 nov 2026 — Android Auto como Amazon Music: Inicio, Carpetas, Artistas y Más
**Pedido por Jorge:** al abrir la app en Android Auto solo preguntaba si quería reproducir; debe funcionar como Amazon Music, con un inicio y poder escoger entre carpetas, etc. (Antes se activó "Fuentes desconocidas" en Android Auto para que apareciera la app.)

**Novedades en el carro**
- Pestañas de arriba nuevas: **Inicio · Carpetas · Artistas · Más**.
  - **Inicio:** 🔀 Mezclar toda mi música, **❤ Favoritas** (las que marcaste en el celular), 🎵 Todas las canciones, 💿 Álbumes, 🎸 Géneros, 🥁 Ritmo y 🎚 Mezcla DJ.
  - **Carpetas:** cada carpeta con su nombre corto (📁 Salsa) y debajo cuántas canciones tiene y dónde está.
  - **Artistas** y **Más** (todas, álbumes, géneros, ritmo, Mezcla DJ, años).
- Se pide a Android Auto mostrar todo **como lista con carátulas**, y que se pueda **buscar**.
- La tarjeta de **"seguir escuchando"** de Android Auto ahora recibe solo la última canción que sonó (antes recibía todo el menú, y por eso solo preguntaba si reproducir).
- Las **favoritas** del celular pasan solas al carro.

**Respaldo (regla fija):** las favoritas ya iban en el respaldo; ahora también se guardan en la copia interna que usa Android Auto.

---

## 22 nov 2026 — Android Auto: volver a poder escoger música
**Problema que vio Jorge:** Android Auto ya funcionaba, pero no dejaba escoger música.

**Causa probable:** desde el cambio anterior la app tenía **dos sesiones multimedia**: la nueva de la pantalla principal (para el centro de control), que **no tiene lista de música**, y la del carro, que sí la tiene. Android Auto se quedaba con la primera, que solo trae ⏯ ⏮ ⏭.

**Arreglo**
- Al conectar Android Auto, la sesión de la pantalla principal **se apaga**. Así el carro usa la sesión que sí tiene la lista de música (Todas, Géneros, Ritmo, Más…).
- Cuando suena música desde el carro, también se apaga la de la pantalla principal.
- Al desconectar el carro, todo vuelve a como estaba: la música del celular sigue saliendo en el centro de control.

**Respaldo:** no guarda datos nuevos.

---

## 22 nov 2026 — Páginas de artista y álbum (estilo Deezer)
**Pedido por Jorge:** que al ver por artista o por álbum aparezca como en Deezer (foto grande, título grande, lista numerada).

**Novedades**
- **Inicio → Artista / Álbum** ya no muestra botoncitos: muestra **tarjetas con foto** (artistas en círculo, álbumes en cuadrado) con el número de canciones.
- Al tocar una tarjeta se abre su **página**:
  - **imagen grande arriba** (la carátula del álbum o la **foto del artista**, que se busca sola en internet), con ← para volver y ⋮;
  - **título grande en mayúsculas** y, en los álbumes, **"De ARTISTA"** con su fotito (al tocarlo, va a la página del artista); en los artistas, cuántas canciones y álbumes tiene;
  - **❤** (todas a favoritas), **🔀** aleatorio y el **▶ grande** para reproducir todo;
  - **lista numerada** ("1. Canción…") con carátula, bpm, ❤ y ⋮. Los álbumes salen en el orden de sus pistas.
- En el **⋮ de cada canción**: "👤 Ver artista" y "💿 Ver álbum".
- En el ⋮ de la página: ver el artista del álbum, mezclar en el **Mixer DJ** o ver en la lista de Inicio.
- Al reproducir desde una página, siguiente/anterior se quedan en ese artista o álbum.

**Respaldo (regla fija):** las fotos de los artistas encontradas van en el respaldo (💾).

---

## 22 nov 2026 — Reproductor principal: centro de control, pantalla bloqueada y Android Auto
**Pedido por Jorge:** que sea su reproductor principal; no aparecía en el centro de control del celular, y debe aparecer también en Android Auto.

**Causa:** la música de la pantalla principal suena dentro de la app, y Android no se enteraba de qué sonaba (no había "sesión multimedia" del sistema).

**Novedades**
- La app ahora publica una **sesión multimedia** del sistema. Por eso la canción aparece con **carátula, título y artista** en:
  - el **centro de control** (como en la captura de Jorge),
  - la **pantalla bloqueada** y la notificación,
  - el **radio del carro por Bluetooth** (título y artista).
- Desde ahí funcionan **⏯ ⏮ ⏭** y **mover la barra de tiempo**. También responden los **botones de los audífonos** (Bluetooth o con cable).
- **Android Auto:** al conectar el carro mientras suena música en el celular, **sigue en Android Auto con la misma canción y en el mismo punto**. Si le das ▶ en el carro, también continúa donde ibas.

**Para que la app aparezca en Android Auto** (si no está en la lista del carro): Android Auto la esconde porque no viene de la Play Store. Pasos en **⋮ → Ajustes → "Activar en Android Auto"** (modo desarrollador de Android Auto → "Fuentes desconocidas").

**Respaldo:** la última canción y el punto donde ibas ya se guardaban para Android Auto. No hay datos nuevos.

---

## 22 nov 2026 — Igualar tiempos y ver la velocidad (opciones A, B, C, D y E)
**Pedido por Jorge:** igualar los tiempos de las canciones y mostrar la velocidad para elegir canciones de tiempo parecido. Eligió hacer todas las opciones.

**Novedades**
- **A · Velocidad a la vista:** cada canción muestra sus **bpm** y su **tono** junto al artista (ej. "Prueba · 🥁 120 bpm · 🎼 8A") en Inicio, Favoritos, Búsqueda y en el mixer.
- **B · Medición automática:** al abrir la app mide sola, en segundo plano y de una en una, la **velocidad y el tono de toda la música** que falte. Se detiene mientras usas el mixer o mezclas, para no estorbar. El avance se ve en Explorar.
- **C · Por velocidad:** nuevo grupo "**🥁 Velocidad**" (en Inicio y en Explorar → "Por velocidad"), con grupos de 10 en 10 bpm (ej. "120–129 bpm"), de la más lenta a la más rápida. Las canciones del mismo grupo se mezclan fácil.
- **D · Elegir con tiempo parecido (🎯 del mixer):** por defecto muestra **solo las de tiempo parecido (±6 %)**. En cada una dice **cuánto hay que acelerarla o frenarla** (ej. "hay que frenarla 1,6 % ✔") y si el tono combina. Con un toque se ven todas.
- **E · Igualar solo:** botón **🔗 Auto** en el mixer (prendido de fábrica). Cada canción que se carga en un plato **toma sola el tiempo del otro** y queda con SYNC: al darle ▶ entra justo en el golpe. Si el tiempo es muy distinto, avisa.

**Respaldo (regla fija):** las velocidades y tonos medidos van en el respaldo (💾), igual que el ajuste "Igualar solo".

---

## 22 nov 2026 — Mixer: mover las pistas a mano
**Pedido por Jorge:** poder mover las pistas en el mixer.

**Novedades** (en cada plato, A y B)
- **Arrastrar la onda con el dedo** para mover la pista hacia adelante o atrás (como girar el disco). La onda sigue al dedo al instante y la canción salta a ese punto.
- **−1 / +1**: mueve la pista exactamente **un golpe** atrás o adelante.
- **⏪ / ⏩ mantenidos**: mientras los presionas la canción va un 6 % más lenta o más rápida, y al soltar vuelve a su velocidad. Sirve para acomodar los golpes a oído, como empujar el disco.
- **Barra de Velocidad** (±10 %) con el porcentaje a la vista, para igualar la velocidad a mano.
- Si mueves una pista a mano, su **SYNC se apaga** (si no, la devolvería a su sitio).

**Respaldo:** no guarda datos nuevos.

---

## 22 nov 2026 — Mixer DJ: las dos canciones a la vez, igualadas
**Pedido por Jorge:** que el mixer iguale las canciones y suenen al mismo tiempo, para ir quitando el volumen de una y que suene la otra, como un DJ.

**Novedades**
- El Mixer ahora es una **consola DJ de dos platos**: **Plato A** (arriba) y **Plato B** (abajo) pueden **sonar al mismo tiempo**.
- Cada plato tiene: **▶/⏸**, **CUE** (volver al punto de entrada), **SYNC**, **🔁 repetir compases**, **🎯 cargar otra canción** (primero las que mejor se mezclan), **Vol** y **Bajos**.
- **SYNC**: iguala la velocidad con el otro plato **y une los golpes y los compases**. Queda prendido (verde) y **se corrige solo** poco a poco para que no se separen. Si le das ▶ con el SYNC prendido, entra justo en el golpe.
- **Crossfader A ↔ B** en el centro: llevarlo a un lado o al otro, **Centro** (suenan las dos a la vez) y **⇄ Pasar al otro (8 s)** (mueve el crossfader solo; si hace falta, hace SYNC antes).
- Las dos ondas usan la misma escala de tiempo: cuando están igualadas, **las líneas de los golpes quedan una encima de la otra**. La onda se ve más apagada mientras menos suena ese plato.
- Cuando un plato termina y está callado, se le **carga sola la siguiente sugerida** (velocidad parecida), para seguir mezclando.
- Al cerrar el mixer queda sonando solo el plato que más se oye y vuelve a su velocidad normal poco a poco.
- Probado: con dos canciones de 120 y 122 bpm, el SYNC dejó el plato B a 120,1 bpm con los golpes desfasados solo 0,002 golpes.

**Respaldo:** no guarda datos nuevos (el tono ya va en el respaldo).

---

## 22 nov 2026 — Mixer (estilo DJ)
**Pedido por Jorge:** crear la función mixer, como la de la captura (ondas de las dos canciones, BPM, tono "10A", "8 bars").

**Novedades**
- **🎛 Mixer**: en ⋮ → "Mixer", o en la tarjeta DJ de "Reproduciendo". Pantalla oscura con:
  - **Arriba la canción que suena y abajo la siguiente**, cada una con carátula, título, artista, **BPM**, **tono** (rueda Camelot de los DJ, ej. "8A" = La menor) y tiempo.
  - **Ondas de colores** que avanzan: **azul = graves** (bombo, bajo), **naranja = medios** (voz, guitarra), **blanco = agudos** (platillos). Líneas de **golpes** (más fuertes cada compás) y **línea verde** = lo que suena.
  - **⟲5 / ▶ / 5⟳** y **🔁 Repetir** 1, 2, 4, 8 o 16 compases (loop unido a los golpes).
  - **🔍− / 🔍+** para ver más o menos tiempo. **Arrastrar la onda** de arriba para moverse; **tocar el resumen** de abajo para saltar.
  - Aviso de si **los tonos combinan** y si **la velocidad es parecida** (se unen los golpes).
  - **⇄ Mezclar ahora**: pasa a la siguiente con mezcla DJ (golpes unidos), con los segundos del Modo DJ (o 8 s).
  - **🎯 Elegir la siguiente**: lista ordenada por las que mejor se mezclan (velocidad y tono parecidos ✔). La elegida también la usa el modo DJ automático.
- El **tono** de cada canción se calcula solo la primera vez que se ve en el mixer.

**Respaldo (regla fija):** el tono calculado de cada canción va en el respaldo (💾). Las ondas no hace falta guardarlas: se vuelven a calcular solas.

---

## 22 nov 2026 — Transmitir a otro aparato (Bluetooth)
**Pedido por Jorge:** poder mandar la música a otro aparato Bluetooth, como el botón de transmitir de Deezer.

**Novedades**
- En "Reproduciendo", arriba, el botón **📡 transmitir** (también en ⋮ → "Transmitir a otro aparato").
  - **🔊 Elegir dónde suena:** abre la ventanita del propio Android para pasar la música al celular, a un parlante o a unos audífonos Bluetooth. Si el celular no tiene esa ventanita, abre los ajustes de Bluetooth.
  - **🔵 Conectar otro aparato Bluetooth:** abre los ajustes de Bluetooth para emparejar uno nuevo.
- Debajo de la barra de tiempo se ve **dónde está sonando** ("🔵 Sonando en: JBL Flip 5", "📱 Este celular", "🎧 Audífonos con cable"). Se actualiza solo; tocarlo abre el mismo menú.
- En la web: Chromecast si el navegador lo permite, o elegir parlante en computadoras.

**Respaldo:** no guarda datos nuevos (el aparato lo recuerda Android).

---

## 22 nov 2026 — Abrir canciones desde otras apps
**Pedido de Jorge:** al tocar una canción en Archivos JAT, en "Abrir con" no salía el Reproductor JAT.

- La app Android ahora se anuncia como reproductor de audio: aparece en "Abrir con" para cualquier canción.
- Busca esa canción en la música del celular (por nombre y tamaño) y la pone a sonar dentro de la lista normal, así siguiente/anterior, letra y carátula funcionan igual.
- Si la canción no está en la música del celular, avisa "No encontré esa canción en tu música".

**Respaldo (regla fija):** no se guarda nada nuevo.

---

## 22 nov 2026 — Adiós al morado: azul marino o rojo
**Pedido por Jorge:** cambiar todo lo morado de la interfaz por azul marino o rojo.

**Novedades**
- Todo lo que era morado ahora es **azul marino** (botón redondo de aleatorio, canción que suena, botón ▶, barras, botones activos, menú de abajo, ❤, cuadro sin carátula, fondo de la letra sin carátula, mosaico "Géneros", pantalla de Ajustes de Android Auto).
- Los grises claros que tenían un toque lila ahora son grises neutros.
- **⋮ → Ajustes → "🎨 Color de la app"**: elegir **🔵 Azul marino** o **🔴 Rojo**. Cambia al instante.
- El fondo con el color de la carátula (reproductor y letra) sigue igual.

**Respaldo (regla fija):** el color elegido va en el respaldo (💾).

---

## 22 nov 2026 — Letra a pantalla completa (estilo Deezer)
**Pedido por Jorge:** que la letra se vea como en Deezer, con el color de la carátula o la carátula de fondo.

**Novedades**
- 🎤 **Letra** se abre ahora **a pantalla completa**: letras grandes, en negrita y centradas; arriba el título y el artista.
- Las líneas **ya cantadas y la que suena quedan en blanco**; las que vienen salen más tenues. La letra sube sola y deja la línea actual cerca del centro. Tocar una línea salta a esa parte de la canción.
- **Fondo del color de la carátula** (un tono más oscuro para que el blanco se lea bien). Con el botón **🖼** cambia a **la carátula difuminada de fondo**, y otra vez para volver al color.
- **A− / A+** cambian el tamaño de la letra. El botón **⧉** cambia a la ventanita flotante de antes (y **⛶** vuelve a pantalla completa).
- En la app, la barra de arriba del celular toma el mismo color, y el botón **atrás** cierra la letra.

**Respaldo (regla fija):** el modo de la letra (pantalla completa o ventanita, fondo color o carátula, tamaño) va en el respaldo (💾).

---

## 21 nov 2026 (noche) — Editar datos (TAG) y mejores carátulas
**Pedido por Jorge:** mejorar las carátulas y poder cambiar el TAG (título, artista…) para encontrar la carátula verdadera. Ejemplo: "Track 04" de Enanitos Verdes, álbum "Enanitos Verdes (Variadas)", salía sin carátula.

**Novedades**
- **✏️ Editar datos:** ⋮ de la canción → "Editar datos", o **tocar el título** en "Reproduciendo". Se puede cambiar título, artista, álbum, año y género. Al guardar:
  - busca la carátula con los datos nuevos; si no la encuentra sola, abre "Cambiar carátula" para elegirla;
  - vuelve a buscar la letra si cambió el título o el artista;
  - los datos nuevos salen también en Android Auto.
- **🔍 Reconocer por el sonido** una sola canción (⋮ de la canción, o dentro de "Editar datos"): escucha la canción y llena título, artista y álbum solos (necesita la clave AcoustID de Ajustes). El botón "Reconocer sin etiqueta" ahora también reconoce las que se llaman "Track 04", "Pista 4", "04", "Unknown"…
- **Carátulas mejores:**
  - si no encuentra la canción (por ejemplo "Track 04"), busca la carátula del **álbum** por artista + nombre del álbum;
  - no se deja engañar por álbumes genéricos como "(Variadas)", "Éxitos" o "Vol. 2": en esos casos no pone una al azar;
  - en "Cambiar carátula" ahora salen también **los álbumes del artista** (marcados con 💿) para elegir el correcto.

**Respaldo (regla fija):** los datos editados a mano van en el respaldo (💾) marcados como "a mano": al cargar el respaldo en una instalación nueva **mandan sobre lo que dice el archivo**. Lo mismo la carátula elegida a mano. Los datos se guardan en la app y en el respaldo; **el archivo de música no se modifica**.

---

## 21 nov 2026 (noche) — Carátulas: arreglo y cambiar a mano
**Problema que vio Jorge:** canciones de Tamara ("Canta Roberto Carlos") salían con la carátula de Roberto Carlos, y no había forma de cambiarla.

**Causa:** la búsqueda aceptaba un resultado si el artista aparecía en *cualquier* dato de la canción, incluido el álbum. Como el álbum dice "Roberto Carlos", aceptaba los discos de Roberto Carlos.

**Arreglos y novedades**
- Ahora el **artista del resultado tiene que coincidir con el artista de la canción** (no con el álbum).
- Las carátulas que se pusieron solas con la búsqueda anterior **se revisan otra vez solas**: si había una mejor, se cambia; si la de antes no era, se quita.
- **⋮ de la canción → "🖼 Cambiar carátula"**: muestra varias carátulas posibles (con artista y álbum debajo, la más probable primero) para tocar la correcta. También:
  - **📷 Elegir una imagen del celular** (una foto o una imagen descargada).
  - **🚫 Dejar sin carátula.**
- Lo que eliges a mano **ya no se cambia solo**.

**Respaldo (regla fija):** la carátula elegida va en el respaldo (💾). Si eliges una imagen del celular, se guarda achicada dentro del respaldo, así que vuelve aunque se borre la app.

---

## 21 nov 2026 (noche) — Carátula grande y fondo del color de la carátula
**Pedido por Jorge:** carátula grande y que el fondo del reproductor cambie al color de la carátula (como en Deezer).

**Novedades**
- En "Reproduciendo" la **carátula es grande** (casi todo el ancho de la pantalla), con sombra.
- **El fondo toma un color de la carátula** de cada canción: el reproductor saca el color más vivo y que más se ve en la portada y pinta todo el fondo con él. Cambia suave al pasar de canción.
- Las letras, botones y barras se ponen **negras o blancas solas** según el color, para que siempre se lean bien.
- En la app, la **barra de arriba del celular** (hora y batería) también toma ese color mientras el reproductor está abierto.
- Si la canción no tiene carátula, queda el fondo claro con el cuadro morado de siempre.

---

## 21 nov 2026 (noche) — Fuera los mensajes de voz de WhatsApp
**Pedido por Jorge:** que los mensajes de voz de WhatsApp no salgan en el reproductor.

**Novedades**
- Los mensajes de voz de WhatsApp (carpeta "WhatsApp Voice Notes", archivos "PTT-…") **ya no entran a la lista** del reproductor, ni en la app, ni en la web, ni en el carro (Android Auto).
- Los que ya estaban en la lista se quitan solos al abrir la app.
- **No se borra nada del celular:** los mensajes siguen en WhatsApp; solo dejan de aparecer en el reproductor.
- Los audios que te mandan por WhatsApp que no son notas de voz (carpeta "WhatsApp Audio", archivos "AUD-…", que a veces son canciones) sí se siguen mostrando.

---

## 21 nov 2026 (noche) — Carátulas automáticas
**Pedido por Jorge:** que el reproductor encuentre las carátulas de las canciones que salen sin portada (cuadro morado con la nota).

**Novedades**
- Las canciones que **no traen portada** buscan su carátula **solas en internet** (iTunes; si no está, Deezer; y si tampoco, MusicBrainz). Se hace en segundo plano, una por una, sin molestar.
- Solo acepta la carátula si **el título y el artista coinciden** con la canción, para no poner una portada equivocada. Si hay varias versiones, prefiere la del artista de la etiqueta (por ejemplo la versión de Tamara y no la original de Roberto Carlos).
- **⋮ de arriba → "🖼 Buscar carátulas que faltan"**: vuelve a intentar todas las que no se encontraron, mostrando el avance.
- **⋮ de cada canción → "🖼 Buscar carátula"** (o "Buscar otra vez la carátula" si salió una que no te gusta).
- La carátula se guarda dentro de la app para verla **sin internet**.
- **Android Auto:** en la pantalla del carro también sale la carátula encontrada.
- Si no hay internet, no se marca nada: se vuelve a intentar sola la próxima vez.

**Respaldo (regla fija):** la dirección de cada carátula encontrada va en el archivo de respaldo (💾) y en la copia automática de Descargas/ReproductorJAT. Al cargar el respaldo vuelven todas sin buscarlas otra vez.

---

## 21 nov 2026 — Nueva pantalla estilo "Canciones favoritas"
**Pedido por Jorge:** que el reproductor (web y app) se vea como la captura que le gustó (lista con portadas, barra oscura abajo y menú de 4 botones).

**Novedades**
- Pantalla clara nueva, con color morado de acento.
- Menú de abajo con 4 secciones: **Inicio · Explorar · Favoritos · Búsqueda**.
- **Lista de canciones con portada** a la izquierda, título en negrita (más fácil de leer), artista debajo y botón **⋮** a la derecha. La canción que suena sale en **morado**. Las que tienen letra muestran un micrófono 🎤.
- **Mini reproductor oscuro** fijo abajo: ▶/⏸, título y artista, ❤ favorita y ⏭, con una barrita morada que avanza con la canción. Al tocar el título se abre el reproductor completo.
- **Reproductor a pantalla completa** ("Reproduciendo"): portada grande, barra de tiempo, controles grandes, y debajo las tarjetas de **Sonido** (volumen, estéreo, 8D, ecualizador) y **DJ** (modo DJ y mesa DJ). Se cierra con la flecha ˅.
- **Favoritos (nuevo):** marcar canciones con ❤ (desde el mini reproductor, el reproductor completo o el ⋮ de cada canción). La sección Favoritos tiene "Agregar canciones" para marcar varias de una vez con buscador. Al tocar una favorita, siguiente/anterior/aleatorio se quedan dentro de las favoritas.
- **Búsqueda (nuevo):** busca por título, artista, álbum o género mientras escribes (no importan tildes ni mayúsculas).
- **Explorar:** mosaicos de colores para Géneros, Ritmo, Mezcla DJ, Artistas, Álbumes, Años y Carpetas, y el botón "Clasificar música".
- **Botón morado redondo** arriba: reproduce en aleatorio lo que estás viendo (toda la música, un grupo o tus favoritas).
- **⋮ de arriba:** elegir carpeta / buscar canciones nuevas, clasificar, sonido y DJ, guardar respaldo y **Ajustes** (carpeta, Android Auto, clave AcoustID y respaldo).
- **⋮ de cada canción:** reproducir, agregar/quitar de favoritas, reproducir y ver letra, subir en la lista, quitar.
- **Botón atrás:** en la app el botón "atrás" del celular primero cierra lo que esté abierto (menú, reproductor, ajustes, grupo) antes de mandar la app al fondo.
- App Android: barra de estado y pantalla de "Ajustes de Android Auto" en el mismo estilo claro y morado.

**Respaldo (regla fija):** las favoritas se guardan en el archivo de respaldo (💾) y en la copia automática de Descargas/ReproductorJAT de la app. Al cargar un respaldo vuelven a quedar marcadas.

**Se mantiene igual:** todo lo de antes (estéreo, 8D, ecualizador, modo DJ, mesa DJ, letras, reconocer, clasificar, carpeta, respaldo). La pantalla de Android Auto en el carro la dibuja el propio Android Auto, así que esa no cambia de diseño.

---

## 18 nov 2026
- Modo DJ: fundido cruzado durante toda la mezcla (4, 8 o 12 s).
- Fundido entre canciones también en el carro / Android Auto (Ajustes: Apagado, 4, 8 o 12 s).
- Audio 8D rehecho: retraso entre oídos, sombra de la cabeza, profundidad atrás; el volumen ya no hace vaivén.
- Mesa DJ a mano: plato A y B, crossfader, Sync de BPM y "Pasar al otro plato".

## 13 nov 2026
- Modo DJ "de verdad": une los golpes, iguala velocidad y volumen, y en aleatorio elige la siguiente con velocidad parecida.
- Ecualizador de 5 barras con ajustes listos.
- Clasificación "Mezcla DJ".
- Estéreo rehecho con medidor izquierda/derecha y prueba de parlantes.
- Audio 8D.
- Letras: búsqueda mejorada y verificación por título/artista/duración.

## 30 nov 2026
- Firma JanOceans · JAT – Jorge Andrés Toledo · Cuenca, Ecuador · Nov 2026 al final de la página.

## 20 dic 2026
- Arreglado el "Source error" en Android Auto: si una canción no abre, pasa sola a la siguiente (antes se quedaba parado con el aviso).
- Nuevo botón "⬆ Buscar actualizaciones" y aviso al abrir la app cuando hay versión nueva.
- Ícono nuevo: sello de cera roja con nota musical.
- Arreglados los cortes de voz en el celular (colchón de audio grande; la medición de ritmo espera a que pauses).
- Solo música: fuera audios de WhatsApp, notas de voz y grabaciones.
- Letra del carro más grande (va en el renglón del título).
- Estéreo ampliado en el carro con interruptor en Ajustes (queda en el respaldo).
- Carátula del carro: ya se manda la del archivo; el tamaño en pantalla lo decide Android Auto.
- Ícono: sello de cera con ondas de estéreo.
- Arreglo: volvió la música de Telegram (el filtro de voz la había quitado). Nuevo botón para elegir la carpeta de música (queda en el respaldo). Ícono con anillo dorado.
- Cortes de sonido: la app guardaba toda la lista cada 5 s mientras sonaba (con la música de Telegram de vuelta pesaba más y empeoró). Ahora guarda cada 60 s y al pausar (respaldo intacto), no revisa canciones mientras suena y entrega la canción por pedazos. Ícono con ondas doradas.

## 20 dic 2026 — 🔴 Ícono nuevo: sello de cera
- Ícono cambiado al sello de cera de JAT (dibujado por código, liviano): cera gruesa con relieve, brillo y burbujas; símbolo de la app en metal cromado. Colores por tipo: rojo = música, verde oscuro = estudio, azul = trabajo, negro = herramientas.
- Archivos: res/drawable/jat_sello_bg.xml, jat_sello_fg.xml, mipmap-anydpi-v26/jat_sello.xml y PNG por densidad (si es Android); .ico / favicon / sello.png según el programa. Los íconos viejos quedan sin usar.

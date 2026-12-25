# Bitácora — JAT 8D

> 📌 **Regla fija de Jorge (24 dic 2026), para todas las aplicaciones:** estar siempre a la vanguardia.
> En cada cambio: hacer lluvia de ideas, buscar mejoras en cualquier aspecto (no solo las que pide Jorge), avisarle y proponerle innovaciones. Lo propuesto se anota en la lista de mejoras y lo hecho, aquí.

## 25 dic 2026 — 🌀 8D de verdad: los dos oídos suenan siempre
**Pedido de Jorge (por voz):** el 8D solo se sentía ir de izquierda a derecha. Quiere que un lado mantenga la melodía y el otro la resalte, turnándose arriba, abajo, izquierda y derecha, sin que un lado deje de sonar.

**Causa (medida):** toda la canción se iba a un solo punto y el otro oído quedaba 20 a 25 dB más bajo; adelante y atrás casi iguales; no había altura.

**Lluvia de ideas → elegido:** la melodía (centro) gira y el acompañamiento (lados) va siempre enfrente; piso para el oído contrario; altura con el hueco que hace la oreja; color más fuerte adelante/atrás; las dos partes a 90° para que no se borren. **Descartado:** rebote fuerte de pared (borraba notas largas) y copiar la canción entera de fondo (sonaba hueca).

**Checklist**
- [x] Oído contrario: máximo unos 10 dB menos (antes 25).
- [x] Giro: una vuelta por arriba y otra por abajo. Los demás movimientos también suben y bajan.
- [x] Velocidades 16, 11 y 7 s por vuelta (antes 14, 9 y 5): muy rápido, el oído no distingue adelante y atrás.
- [x] El dibujo muestra la melodía (punto lleno, crece al subir), el acompañamiento (círculo vacío) y "Arriba / Abajo".
- [x] Pruebas nuevas en `Probar8D.java`: lados contrarios, ningún oído se apaga, adelante/atrás, arriba/abajo, nada se pierde.
- [x] Ícono: ya tenía el sello de cera. El Escenario no cambió.
- [x] Error viejo que salió en la prueba de 1500 toques: la app se cerraba al cambiar a una lista vacía (por ejemplo, Favoritos sin canciones). Corregido y con prueba propia.
- [ ] Falta: que Jorge lo oiga con audífonos en el Redmi. La altura es aproximada: cada oreja la percibe distinto.

## 24 dic 2026 — 🔌 Separa a cualquier hora, no solo de noche
**Pedido de Jorge (por voz):** revisó y en la noche no se separó nada: faltaba bajar el modelo con el botón. Pidió que sea automático y a cualquier hora, mientras el celular carga y no lo usa.

**Decisiones:** "sin usar" = pantalla apagada y sin música. El modelo se baja solo, una vez, por WiFi y cargando (cambia la regla anterior de "solo con botón"; el botón sigue). Si Jorge cancela la descarga, no insiste en 12 horas. Nunca datos móviles.

**Checklist**
- [x] `Noche.kt`: sin horario; se detiene al encender la pantalla y sigue después donde quedó. Con todo hecho, vuelve a mirar cada 3 horas.
- [x] Descarga automática, con aviso al terminar; si se corta, sigue desde donde iba.
- [x] El turno nocturno de la versión anterior se borra solo al abrir la app.
- [x] Pruebas nuevas: descarga sola, descarga cortada, pantalla encendida no separa, a las 3 de la tarde sí.
- [ ] Falta: ver en el Redmi si Xiaomi lo deja trabajar por detrás.

## 23 dic 2026 (3) — 🤖 Un arco por instrumento y separación limpia con IA
**Pedido de Jorge (por voz):** cada instrumento en su propia línea; poder acercar o alejar la voz y los instrumentos; que quede limpio; separar de 12 de la noche a 7 con el celular cargando.

**Lluvia de ideas → elegido:** 6 instrumentos (los que la IA separa de verdad) en vez de 8 aproximados; al cambiar de arco intercambian lugares; botones grandes y "Callar"; trabajo nocturno por turnos de 8 min con avance anotado. **Descartado:** separar de noche mientras suena música (la trababa), y optimizar el modelo (pide más de 6 GB de memoria).

**Checklist**
- [x] Motor: distancia por arco (volumen, brillo y eco), callar, seis pistas reales (`procesarPistas`).
- [x] Modelo HT-Demucs 6 (el del Separador de Pistas): botón manual, 136 MB, solo WiFi, cancelable.
- [x] Las pistas se guardan en Descargas/JAT8D/Grabaciones separadas (respaldo: quedan aunque se desinstale). Límite 3 GB.
- [x] De noche: `Noche.kt`. Para a las 7, si se desconecta, si suena música o si la batería pasa de 43 °C.
- [x] Pruebas nuevas: descarga real, separación sin internet, corte a la mitad y seguir, hora de mañana.
- [ ] Falta: medir en el Redmi cuánto tarda cada canción.

## 23 dic 2026 (2) — 🎶 Interfaz del Reproductor JAT + Separación por Instrumentos
**Pedido de Jorge:** la misma interfaz del Reproductor JAT, con los cambios que pidió (semicírculo de instrumentos, offline, estados, 8D apagado al usar el escenario).

**Checklist**
- [x] Interfaz igual (lista con portadas, mini reproductor oscuro, menú de abajo, "Reproduciendo" con el color de la carátula), nativa.
- [x] Escenario: 8 instrumentos que se arrastran, presets y nombres con su lado. Con el escenario el giro 8D se apaga.
- [x] Modo rápido: centro/lados + bandas de frecuencia. Es aproximado, no separa de verdad. 100 % offline.
- [x] Favoritas y lugares también quedan en el respaldo.
- [ ] Separación con IA (stems reales, caché por hash con límite LRU, modelo con botón manual): pendiente.

## 23 dic 2026 — 🎧 Primera versión
**Pedido de Jorge:** otro reproductor, especializado en 8D.

**Decisiones**
- App aparte y 100 % nativa, sin página web por dentro (eso causaba los cortes en el Reproductor JAT). Reserva fija de 0,5 s.
- Regla JAT de respaldo: los ajustes quedan en `Descargas/JAT8D/respaldo_jat8d.json` y se recuperan con un botón.
- Internet solo para el botón "Buscar actualización", y la descarga solo por WiFi.
- Vive en la rama `jat-8d` porque desde la sesión no se pueden crear repositorios.

**Checklist**
- [x] Motor 8D nuevo (`Motor8D.java`): 6 movimientos, fuerza, velocidad, lugar y voz al centro.
- [x] Prueba dura del sonido (`pruebas/Probar8D.java`). Encontró un chasquido al apagar el 8D; corregido.
- [x] Prueba dura de la app en Android simulado (`pruebas/probar_app.py`), en cada compilación.
- [ ] Falta: probar en el Redmi con audífonos (Jorge).

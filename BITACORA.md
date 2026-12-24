# Bitácora — JAT 8D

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

# Bitácora — JAT 8D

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

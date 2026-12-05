# Mejoras — Ritmo JAT

## Pendientes
- [ ] Sostenidas: encoger la cola mientras se mantiene la tecla.
- [ ] Entrada con el Input System y su timestamp de evento (menos error de frame en la calibración).
- [ ] Cargar el audio y el chart desde Addressables o carpeta externa, sin asignarlos a mano.
- [ ] Soporte de notas forzadas (lane 5), tap (lane 6) y open (lane 7) de `.chart`.
- [ ] Pantalla de resultados y menú de canciones.
- [ ] Afinar las ventanas de juicio con pruebas reales.
- [ ] Compensar el retraso de salida de audio respecto a lo visual (hoy solo se compensa la entrada).

## Hechas
- [x] Reloj único desde `AudioSettings.dspTime` (`SongClock`).
- [x] Carriles sin colliders: juicio por tiempo (`LaneController`, `Judge`).
- [x] Sostenidas: el juicio se da al soltar o al completar la duración.
- [x] Puntaje, combo y multiplicador por eventos (`ScoreSystem`, `GameEvents`).
- [x] Calibración de latencia con clics y mediana (`LatencyCalibrator`).
- [x] Lector de `.chart` de Clone Hero con tempos cambiantes, offset y sostenidas (`ChartParser`).
- [x] Pruebas de lector y de juicio (`Assets/Tests/EditMode`), verificadas fuera de Unity.

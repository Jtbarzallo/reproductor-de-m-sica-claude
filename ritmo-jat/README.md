# Ritmo JAT — juego de ritmo estilo Guitar Hero / Clone Hero (Unity, C#)

Proyecto base con tres módulos:

| Módulo | Archivos | Qué hace |
|---|---|---|
| Tiempo | `Assets/Scripts/Time/SongClock.cs` | Reloj único desde el audio (`AudioSettings.dspTime`), con calibración de entrada |
| Carriles | `Assets/Scripts/Gameplay/LaneController.cs`, `NoteView.cs`, `ScoreSystem.cs` | Crea, mueve y juzga las notas por tiempo, sin colliders |
| Canciones | `Assets/Scripts/Core/ChartData.cs`, `Assets/Scripts/Charts/ChartParser.cs` | Datos de la canción y lector de `.chart` (Clone Hero / Moonscraper) |

Extras: `Judge.cs` (ventanas de juicio puras), `LatencyCalibrator.cs` (medición con clics), `GameBootstrap.cs` (arranque y fin de canción), pruebas en `Assets/Tests/EditMode`.

## Cómo probar en Unity

1. Abre la carpeta con **Unity 2022.3 LTS**. Unity crea los `.meta` y `Library/` solo.
2. En una escena nueva:
   - Objeto `Conductor` con `AudioSource` (con el clip de la canción) y `SongClock`.
   - Objeto `Carriles` con `LaneController`: asigna `clock`, `notePrefab` (un `NoteView` con un cubo), 5 `hitPoints` y las teclas `D F J K L`.
   - Objeto `Juez` con `ScoreSystem`.
   - Objeto `Juego` con `GameBootstrap`: asigna `clock`, `lanes`, `score` y `chartFile` = `Assets/Charts/demo.chart.txt`.
   - Opcional: objeto `Calibracion` con `LatencyCalibrator` y un clip de clic.
3. Pulsa Play. El resultado aparece en la consola.

El chart de ejemplo se guarda con extensión `.txt` porque Unity no importa `.chart` como texto. Para tus propios charts, cambia la extensión al importarlos.

## Pruebas

- En Unity: **Window → General → Test Runner → EditMode**.
- Fuera de Unity (sin Unity instalado): `./tools/pruebas/verificar.sh` compila todos los scripts contra stubs de `UnityEngine` y ejecuta las pruebas puras (requiere `mcs` y `mono`).

## Decisiones de diseño

- **El audio manda.** Todo el tiempo sale de `SongClock`. Las notas se colocan con `tiempoNota − tiempoCancion`, así que un frame lento no las desfasa.
- **Juicio por tiempo, no por física.** `Judge.TryClassify` decide por diferencia de tiempo.
- **Calibración en un solo lugar.** `CalibrationOffset` compensa el retraso de entrada del jugador. Solo afecta al juicio (`JudgeTime`), no a lo que se ve. Si el audio sale con retraso respecto a lo visual, hay que sumar ese retraso también a `SongTime`.
- **Offset del chart.** `[Song] Offset` se suma al tiempo de cada nota.
- **Carriles.** Se leen los carriles 0 a 4 de `.chart`. Forzadas, tap y open se ignoran por ahora.

## Limitaciones conocidas

- Las sostenidas no encogen su cola mientras se mantienen.
- `Input.GetKeyDown` se lee en `Update`, así que cada pulsación puede tener hasta un frame de error. Para mayor precisión, usar el Input System y su timestamp de evento.
- Las ventanas de juicio (45 / 100 / 150 ms) son un punto de partida; hay que afinarlas con pruebas reales.
- El audio no se carga desde el chart: el clip se asigna en el Inspector.

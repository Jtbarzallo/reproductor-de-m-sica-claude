# Reproductor de Música JAT

Reproductor de música sencillo en una sola página HTML.

📒 Cambios y novedades: [BITACORA.md](BITACORA.md) · Lista de mejoras: [MEJORAS.md](MEJORAS.md)

- Pantalla estilo app de música: menú de abajo (Inicio, Explorar, Favoritos, Búsqueda), lista con portadas, mini reproductor oscuro abajo y reproductor a pantalla completa
- Colores: azul marino o rojo (Ajustes → Color de la app)
- Favoritas con ❤ y búsqueda por título, artista, álbum o género
- 🎸 **Acordes (también como app aparte "Acordes JAT")**: saca los acordes escuchando la canción (sin internet) y los muestra para tocar guitarra: dibujo grande del acorde que suena, el que sigue con cuenta regresiva, todos los acordes de la canción, transportar, cejilla automática, simplificar, corregir a mano; van en el respaldo. **Guitarra que suena**: tocar un dibujo lo rasguea, al corregir se escucha cada acorde, rasgueo junto con la canción (6 formas de rasguear, volumen y golpes por minuto) y modo Practicar (solo guitarra, más lento)
- Carátulas automáticas: las canciones sin portada la buscan solas en internet (iTunes, Deezer, MusicBrainz); también salen en Android Auto

- Reproducir/pausar, anterior/siguiente, barra de tiempo y volumen
- Modos aleatorio y repetir
- Audio 8D: el sonido gira alrededor de la cabeza (Lento / Normal / Rápido), para audífonos: retraso entre oídos, sombra de la cabeza en los agudos, detrás más opaco y con eco de sala; los graves quedan al centro y el volumen no sube y baja
- Ecualizador de 5 barras (Graves, Bajos, Voces, Claridad, Agudos) con ajustes listos: Más bajos, Rock, Pop, Salsa, Voz clara, Más brillo, Parlante de celular
- Mezcla DJ: clasifica qué canciones se pueden mezclar (golpe marcado) y las agrupa por velocidad parecida; también en Android Auto (Más → Mezcla DJ)
- Modo DJ: mezcla una canción con la siguiente (4, 8 o 12 s) como un DJ: une los golpes de las dos canciones (iguala la velocidad sin cambiar el tono y entra justo en el golpe), baja poco a poco la que termina mientras sube la nueva (fundido cruzado), termina la mezcla antes de que la canción se apague sola, iguala el volumen y, en aleatorio, elige una siguiente con velocidad parecida. Salta los silencios del inicio y del final
- Mesa DJ (mezclar a mano): plato A y plato B con volumen, bajos, velocidad y Sync de BPM, crossfader y botón para pasar al otro plato en 8 s
- Sonido estéreo: Normal, Ampliado, Máximo y Mono→Estéreo. Se ajusta solo a cada canción (crea estéreo si es mono, no exagera si ya es abierta), con medidor izquierda/derecha y prueba de parlantes
- Elegir la carpeta de música: carga todo y revisa sola cada minuto si hay canciones nuevas (o borradas)
- Ver por género, ritmo (lento / moderado / rápido según BPM), artista, álbum, año y carpeta
- Clasificar: género desde la etiqueta o MusicBrainz y ritmo analizado del audio
- Lista de canciones (ordenar y quitar)
- Lee etiquetas de los archivos: título, artista, álbum y portada (si no tiene, usa el nombre del archivo)
- Reconoce canciones sin etiqueta por el sonido (AcoustID + MusicBrainz, portada de Cover Art Archive). Necesita una clave gratis de acoustid.org
- Letra en ventana flotante que se puede mover, sincronizada con la canción cuando hay (lrclib.net)
- Controles desde la pantalla de bloqueo del celular
- Recuerda canciones, posición y volumen al cerrar
- **Respaldo en archivo** (💾 Guardar / 📂 Cargar): lista, orden, posición, volumen, modos, etiquetas, letras y clave

## App Android (Android Auto)
👉 [Descargar ReproductorJAT.apk](https://github.com/Jtbarzallo/reproductor-de-m-sica-claude/releases/latest/download/ReproductorJAT.apk) — detalles en [android/README.md](android/README.md)

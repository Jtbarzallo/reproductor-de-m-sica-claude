# Separador JAT

App Android independiente. Separa una canción del celular en 6 pistas
(batería, bajo, otros, voces, guitarra, piano) con HT-Demucs 6s (ONNX Runtime).

- Descarga el modelo la primera vez (~136 MB, mejor con WiFi).
- Procesa la canción en ventanas de ~7,8 s para no saturar la memoria.
- Requiere canciones a 44,1 kHz.
- Guarda las pistas como WAV en Descargas/ReproductorJAT/Separador/<nombre de la canción>.
- Guarda el informe de cada corrida en Descargas/ReproductorJAT.

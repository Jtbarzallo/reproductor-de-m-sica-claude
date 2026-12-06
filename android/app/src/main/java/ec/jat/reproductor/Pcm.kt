package ec.jat.reproductor

import android.content.ContentUris
import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.Process
import android.provider.MediaStore
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteOrder
import java.util.concurrent.Executors

/**
 * Descomprime una canción UNA sola vez, en Android, con prioridad baja, a mono 11 025 Hz (16 bits).
 * Antes la página descomprimía la canción entera 3–4 veces (bordes, onda, tono, velocidad) en el mismo
 * proceso que hace sonar la música: al cargar un plato del Mixer la música se cortaba ~7 s.
 * La página lee el resultado en /pcm/<id> (ver MainActivity) y lo usa para todos sus cálculos.
 * JanOceans · JAT – Jorge Andrés Toledo · Cuenca, Ecuador · Dic 2026
 */
object Pcm {
    const val SR = 11025
    private val cola = Executors.newSingleThreadExecutor { r -> Thread(r, "pcm").apply { priority = Thread.MIN_PRIORITY } }
    private val pedidos = HashSet<Long>()

    private fun carpeta(ctx: Context) = File(ctx.cacheDir, "pcm").apply { mkdirs() }
    fun archivo(ctx: Context, id: Long) = File(carpeta(ctx), "$id.pcm")

    /** Pide preparar la canción (si ya está, no hace nada). Se hacen de una en una. */
    fun pedir(ctx: Context, id: Long) {
        if (archivo(ctx, id).exists()) return
        synchronized(pedidos) { if (!pedidos.add(id)) return }
        cola.execute {
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            try { decodificar(ctx, id) } catch (e: Throwable) {
                File(carpeta(ctx), "$id.error").writeText(e.message ?: "error")
            } finally { synchronized(pedidos) { pedidos.remove(id) } }
            limpiar(ctx)
        }
    }

    /** "listo" | "trabajando" | "error" | "nada" */
    fun estado(ctx: Context, id: Long): String = when {
        archivo(ctx, id).exists() -> "listo"
        synchronized(pedidos) { id in pedidos } -> "trabajando"
        File(carpeta(ctx), "$id.error").exists() -> "error"
        else -> "nada"
    }

    /** Guarda solo las últimas 12 canciones (cada una ~5 MB por 4 min). */
    private fun limpiar(ctx: Context) {
        val fs = carpeta(ctx).listFiles()?.filter { it.name.endsWith(".pcm") }?.sortedByDescending { it.lastModified() } ?: return
        fs.drop(12).forEach { it.delete() }
    }

    private fun decodificar(ctx: Context, id: Long) {
        val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
        val ex = MediaExtractor()
        ex.setDataSource(ctx, uri, null)
        var pista = -1
        for (i in 0 until ex.trackCount) if (ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) { pista = i; break }
        if (pista < 0) { ex.release(); throw Exception("sin audio") }
        ex.selectTrack(pista)
        val fmt = ex.getTrackFormat(pista)
        val dec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME)!!)
        dec.configure(fmt, null, null, 0); dec.start()
        var sr = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var ch = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        var flotante = false
        val tmp = File(carpeta(ctx), "$id.tmp")
        val out = BufferedOutputStream(FileOutputStream(tmp), 1 shl 16)
        val info = MediaCodec.BufferInfo()
        var finEntrada = false
        // remuestreo simple: promedio de las muestras que caen en cada punto de salida
        var pos = 0.0; var suma = 0.0; var cuenta = 0
        val bytes = ByteArray(2)
        try {
            while (true) {
                if (!finEntrada) {
                    val ii = dec.dequeueInputBuffer(10000)
                    if (ii >= 0) {
                        val n = ex.readSampleData(dec.getInputBuffer(ii)!!, 0)
                        if (n < 0) { dec.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); finEntrada = true }
                        else { dec.queueInputBuffer(ii, 0, n, ex.sampleTime, 0); ex.advance() }
                    }
                }
                val oi = dec.dequeueOutputBuffer(info, 10000)
                if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val f = dec.outputFormat
                    sr = f.getInteger(MediaFormat.KEY_SAMPLE_RATE); ch = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    flotante = f.containsKey(MediaFormat.KEY_PCM_ENCODING) && f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                } else if (oi >= 0) {
                    val buf = dec.getOutputBuffer(oi)!!.order(ByteOrder.LITTLE_ENDIAN)
                    buf.position(info.offset); buf.limit(info.offset + info.size)
                    val cuadros = info.size / (if (flotante) 4 else 2) / ch
                    val paso = SR.toDouble() / sr
                    for (i in 0 until cuadros) {
                        var s = 0.0
                        for (c in 0 until ch) s += if (flotante) buf.getFloat().toDouble() else buf.getShort() / 32768.0
                        suma += s / ch; cuenta++
                        pos += paso
                        if (pos >= 1.0) {
                            pos -= 1.0
                            val v = (suma / cuenta * 32767).toInt().coerceIn(-32768, 32767)
                            bytes[0] = (v and 0xff).toByte(); bytes[1] = ((v shr 8) and 0xff).toByte()
                            out.write(bytes); suma = 0.0; cuenta = 0
                        }
                    }
                    dec.releaseOutputBuffer(oi, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
        } finally {
            try { out.close() } catch (e: Exception) {}
            try { dec.stop() } catch (e: Exception) {}
            dec.release(); ex.release()
        }
        if (!tmp.renameTo(archivo(ctx, id))) throw Exception("no se pudo guardar")
    }
}

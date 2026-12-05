package ec.jat.reproductor

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.Process
import android.provider.MediaStore
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.channels.FileChannel
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.LinkedBlockingQueue

/**
 * El separador de voz (lo usan el botón de Acordes y la separación con WiFi en segundo plano).
 * JanOceans · JAT – Jorge Andrés Toledo · Cuenca, Ecuador · Dic 2026
 */
class Separador(private val ctx: Context) {

    companion object {
        // El modelo se baja una sola vez (67 MB). Primero de la copia en GitHub de Jorge, si no del original (UVR).
        private val URLS_MODELO = listOf(
            "https://github.com/Jtbarzallo/reproductor-de-m-sica-claude/releases/download/modelo-voz/voz_kim2.onnx",
            "https://github.com/TRvlvr/model_repo/releases/download/all_public_uvr_models/Kim_Vocal_2.onnx"
        )
        private const val TAM_MODELO = 66759214L
        private const val SHA_MODELO = "ce74ef3b6a6024ce44211a07be9cf8bc6d87728cc852a68ab34eb8e58cde9c8b"
    }

    private var cancelado: () -> Boolean = { false }

    /** Separa la voz de una canción. paso() muestra el avance; cancelado() = true para parar. */
    fun separar(p: VozService.Pedido, avance: (Double, String) -> Unit, cancelado: () -> Boolean) {
        this.cancelado = cancelado
        fun paso(v: Double, txt: String) {
            if (cancelado()) throw InterruptedException("cancelado")
            avance(v, txt)
        }
        val modelo = asegurarModelo { f -> paso(0.0, "Bajando el separador de voz (67 MB, solo esta vez): ${(f * 100).toInt()} %") }

        paso(0.01, "Leyendo la canción…")
        val crudo = File(ctx.cacheDir, "voz_crudo_${p.clave}.f32")
        val (frames, sr) = decodificar(ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, p.mid), crudo)
        if (frames < 1000) throw Exception("La canción está vacía o no se pudo leer.")

        paso(0.03, "Preparando…")
        val env = OrtEnvironment.getEnvironment()
        val op = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(4)
            setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
        }
        val ses = env.createSession(modelo.path, op)
        val tmp = File(ctx.cacheDir, "voz_salida_${p.clave}.m4a")
        try {
            val raf = RandomAccessFile(crudo, "r")
            val mapa = raf.channel.map(FileChannel.MapMode.READ_ONLY, 0, crudo.length()).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
            val n44 = if (sr == MdxVoz.SR) frames else frames * MdxVoz.SR / sr
            val fuente = MdxVoz.Fuente { desde, l, r ->
                for (i in l.indices) {
                    val k = desde + i
                    if (k < 0 || k >= n44) { l[i] = 0f; r[i] = 0f; continue }
                    if (sr == MdxVoz.SR) {
                        l[i] = mapa.get((2 * k).toInt()); r[i] = mapa.get((2 * k + 1).toInt())
                    } else {                                   // cambiar a 44100 por interpolación
                        val pos = k.toDouble() * sr / MdxVoz.SR
                        val a = pos.toLong().coerceAtMost(frames - 1); val b = (a + 1).coerceAtMost(frames - 1)
                        val f = (pos - a).toFloat()
                        l[i] = mapa.get((2 * a).toInt()) * (1 - f) + mapa.get((2 * b).toInt()) * f
                        r[i] = mapa.get((2 * a + 1).toInt()) * (1 - f) + mapa.get((2 * b + 1).toInt()) * f
                    }
                }
            }
            val nombreEntrada = ses.inputNames.first()
            val forma = longArrayOf(1, 4, MdxVoz.DIMF.toLong(), MdxVoz.DIMT.toLong())
            val y = FloatArray(MdxVoz.TAM_ENTRADA)
            val mod = MdxVoz.Modelo { x ->
                OnnxTensor.createTensor(env, FloatBuffer.wrap(x), forma).use { t ->
                    ses.run(mapOf(nombreEntrada to t)).use { r -> (r[0] as OnnxTensor).floatBuffer.get(y) }
                }
                y
            }
            val enc = CodificadorAac(tmp)
            val t0 = System.currentTimeMillis()
            val durSeg = n44.toDouble() / MdxVoz.SR
            try {
                MdxVoz().procesar(fuente, n44, mod, { l, r, k -> enc.escribir(l, r, k) }) { f ->
                    val pasado = (System.currentTimeMillis() - t0) / 1000.0
                    val falta = if (f > 0.02) pasado / f * (1 - f) else -1.0
                    val txtFalta = if (falta < 0) "" else if (falta < 60) " · falta menos de 1 min" else " · faltan unos ${Math.ceil(falta / 60).toInt()} min"
                    paso(0.04 + 0.94 * f, "Separando la voz: ${(f * 100).toInt()} %$txtFalta")
                    !cancelado()
                }
            } finally { enc.cerrar() }
            raf.close()
            paso(0.99, "Guardando en Descargas/ReproductorJAT/Voces…")
            guardar(p, tmp)
            android.util.Log.i("VozJAT", "listo ${p.titulo}: ${durSeg}s de canción en ${(System.currentTimeMillis() - t0) / 1000}s")
        } finally {
            try { ses.close() } catch (e: Exception) {}
            crudo.delete(); tmp.delete()
        }
    }

    /** Baja el modelo la primera vez (y revisa que llegó completo). */
    fun asegurarModelo(prog: (Double) -> Unit): File = synchronized(Separador::class.java) { bajarModelo(prog) }

    private fun bajarModelo(prog: (Double) -> Unit): File {
        val dir = File(ctx.filesDir, "modelos").apply { mkdirs() }
        val f = File(dir, "voz_kim2.onnx")
        if (f.length() == TAM_MODELO) return f
        var ultimo: Exception? = null
        for (u in URLS_MODELO) {
            try {
                val tmp = File(dir, "voz_kim2.onnx.bajando")
                val c = URL(u).openConnection() as HttpURLConnection
                c.connectTimeout = 15000; c.readTimeout = 30000; c.instanceFollowRedirects = true
                if (c.responseCode != 200) throw java.io.IOException("servidor ${c.responseCode}")
                val md = MessageDigest.getInstance("SHA-256")
                var bajado = 0L; var ult = 0L
                c.inputStream.use { inp ->
                    FileOutputStream(tmp).use { out ->
                        val b = ByteArray(1 shl 16)
                        while (true) {
                            val k = inp.read(b); if (k < 0) break
                            out.write(b, 0, k); md.update(b, 0, k); bajado += k
                            if (bajado - ult > 1_000_000) { ult = bajado; prog(bajado.toDouble() / TAM_MODELO) }
                        }
                    }
                }
                val sha = md.digest().joinToString("") { "%02x".format(it) }
                if (bajado != TAM_MODELO || sha != SHA_MODELO) { tmp.delete(); throw java.io.IOException("el archivo llegó incompleto") }
                tmp.renameTo(f)
                return f
            } catch (e: Exception) {
                if (e is InterruptedException) throw e
                ultimo = e
            }
        }
        throw ultimo ?: java.io.IOException("sin internet")
    }

    /** Pasa la canción a muestras estéreo (float) en un archivo temporal. Devuelve (cuadros, muestras por segundo). */
    fun decodificar(uri: Uri, salida: File): Pair<Long, Int> {
        val ex = MediaExtractor()
        ex.setDataSource(ctx, uri, null)
        var pista = -1
        for (i in 0 until ex.trackCount) if (ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) { pista = i; break }
        if (pista < 0) throw Exception("No encontré el sonido de esta canción.")
        ex.selectTrack(pista)
        val fmt = ex.getTrackFormat(pista)
        val dec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME)!!)
        dec.configure(fmt, null, null, 0)
        dec.start()
        var sr = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var ch = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        var flotante = false
        val info = MediaCodec.BufferInfo()
        var finEntrada = false
        var frames = 0L
        val out = BufferedOutputStream(FileOutputStream(salida), 1 shl 20)
        val bb = ByteBuffer.allocate(8 * 8192).order(ByteOrder.LITTLE_ENDIAN)
        try {
            while (true) {
                if (!finEntrada) {
                    val ii = dec.dequeueInputBuffer(10000)
                    if (ii >= 0) {
                        val buf = dec.getInputBuffer(ii)!!
                        val k = ex.readSampleData(buf, 0)
                        if (k < 0) { dec.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); finEntrada = true }
                        else { dec.queueInputBuffer(ii, 0, k, ex.sampleTime, 0); ex.advance() }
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
                    val muestras = info.size / (if (flotante) 4 else 2)
                    val n = muestras / ch
                    for (i in 0 until n) {
                        val l: Float; val r: Float
                        if (flotante) {
                            l = buf.getFloat(); r = if (ch > 1) buf.getFloat() else l
                            for (c in 2 until ch) buf.getFloat()
                        } else {
                            l = buf.getShort() / 32768f; r = if (ch > 1) buf.getShort() / 32768f else l
                            for (c in 2 until ch) buf.getShort()
                        }
                        bb.putFloat(l); bb.putFloat(r)
                        if (!bb.hasRemaining()) { out.write(bb.array(), 0, bb.position()); bb.clear() }
                    }
                    frames += n
                    dec.releaseOutputBuffer(oi, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
                if (cancelado()) throw InterruptedException("cancelado")
            }
            out.write(bb.array(), 0, bb.position())
        } finally {
            out.close()
            try { dec.stop() } catch (e: Exception) {}
            dec.release(); ex.release()
        }
        return Pair(frames, sr)
    }

    /** Copia la voz a Descargas/ReproductorJAT/Voces (queda aunque se desinstale la app). */
    fun guardar(p: VozService.Pedido, tmp: File) {
        val limpio = p.titulo.replace(Regex("[^\\p{L}\\p{N} ._-]"), " ").replace(Regex("\\s+"), " ").trim().take(60)
        val nombre = "Voz ${p.clave} - $limpio.m4a"
        val uri: Uri
        if (Build.VERSION.SDK_INT >= 29) {
            VozService.buscar(ctx, p.clave)?.let { try { ctx.contentResolver.delete(it, null, null) } catch (e: Exception) {} }
            val v = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, nombre)
                put(MediaStore.Downloads.MIME_TYPE, "audio/mp4")
                put(MediaStore.Downloads.RELATIVE_PATH, VozService.CARPETA)
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: throw java.io.IOException("no se pudo crear el archivo")
            ctx.contentResolver.openOutputStream(uri, "w")!!.use { o -> tmp.inputStream().use { it.copyTo(o) } }
            ctx.contentResolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
        } else {
            val dir = File(ctx.getExternalFilesDir(null), "Voces").apply { mkdirs() }
            val f = File(dir, nombre); tmp.copyTo(f, true); uri = Uri.fromFile(f)
        }
        ctx.getSharedPreferences("voces", Context.MODE_PRIVATE).edit().putString(p.clave, uri.toString()).apply()
    }

    /** Guarda la voz en .m4a (AAC 160 kbps estéreo). */
    class CodificadorAac(archivo: File) {
        private val enc: MediaCodec
        private val mux = MediaMuxer(archivo.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        private var pista = -1
        private var iniciado = false
        private var cuadros = 0L
        private val info = MediaCodec.BufferInfo()

        init {
            val f = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, MdxVoz.SR, 2).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 160000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 1 shl 16)
            }
            enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            enc.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            enc.start()
        }

        fun escribir(l: FloatArray, r: FloatArray, n: Int) {
            var i = 0
            while (i < n) {
                val ii = enc.dequeueInputBuffer(10000)
                if (ii < 0) { sacar(false); continue }
                val buf = enc.getInputBuffer(ii)!!.order(ByteOrder.LITTLE_ENDIAN)
                buf.clear()
                val k = minOf(n - i, buf.capacity() / 4)
                for (j in 0 until k) {
                    buf.putShort((l[i + j].coerceIn(-1f, 1f) * 32767f).toInt().toShort())
                    buf.putShort((r[i + j].coerceIn(-1f, 1f) * 32767f).toInt().toShort())
                }
                enc.queueInputBuffer(ii, 0, k * 4, cuadros * 1_000_000L / MdxVoz.SR, 0)
                cuadros += k; i += k
                sacar(false)
            }
        }

        private fun sacar(fin: Boolean) {
            while (true) {
                val oi = enc.dequeueOutputBuffer(info, if (fin) 10000 else 0)
                if (oi == MediaCodec.INFO_TRY_AGAIN_LATER) { if (!fin) return else continue }
                if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { pista = mux.addTrack(enc.outputFormat); mux.start(); iniciado = true; continue }
                if (oi < 0) continue
                val buf = enc.getOutputBuffer(oi)!!
                if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                if (info.size > 0 && iniciado) { buf.position(info.offset); buf.limit(info.offset + info.size); mux.writeSampleData(pista, buf, info) }
                enc.releaseOutputBuffer(oi, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
            }
        }

        fun cerrar() {
            try {
                var ii: Int
                do { ii = enc.dequeueInputBuffer(10000); if (ii < 0) sacar(false) } while (ii < 0)
                enc.queueInputBuffer(ii, 0, 0, cuadros * 1_000_000L / MdxVoz.SR, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                sacar(true)
            } catch (e: Exception) {}
            try { enc.stop() } catch (e: Exception) {}
            enc.release()
            try { if (iniciado) mux.stop() } catch (e: Exception) {}
            mux.release()
        }
    }
}

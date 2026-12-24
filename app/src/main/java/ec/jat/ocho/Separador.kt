package ec.jat.ocho

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.ContentUris
import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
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

/**
 * Separa cada canción en seis pistas dentro del celular, sin internet (HT-Demucs 6, el mismo modelo del Separador de Pistas JAT).
 * Trabaja de a una canción y por pedazos de 7,8 s, y anota dónde va: si se interrumpe, sigue desde ahí.
 */
object Separador {
    private const val URL_MODELO = "https://github.com/Jtbarzallo/reproductor-de-m-sica-claude/releases/download/modelo-guitarra/guitarra_htdemucs6s_fp16.onnx"
    private const val TAM = 136428532L
    private const val SHA = "7ce55792e2231c93fbf92de95f5fd5b3a5e6c89f7db690dfd693e8f1dce56869"
    private const val N = 343980; private const val ENCIMA = N / 4; private const val PASO = N - ENCIMA
    /** Orden del modelo (batería, bajo, otros, voz, guitarra, piano) → el nuestro (voz, bajo, batería, teclado, guitarra, otros). */
    private val DE = intArrayOf(3, 1, 0, 5, 4, 2)

    @Volatile var estado = ""; private set            // lo que se muestra
    @Volatile var trabajando = false; private set
    @Volatile var bajando = false; private set
    @Volatile var cancelar = false
    @Volatile var alCambiar: (() -> Unit)? = null
    private fun decir(t: String) { estado = t; alCambiar?.invoke() }

    private fun modelo(ctx: Context) = File(File(ctx.noBackupFilesDir, "modelos").apply { mkdirs() }, "seis_pistas.onnx")
    fun hayModelo(ctx: Context) = modelo(ctx).length() == TAM
    private fun taller(ctx: Context) = File(ctx.noBackupFilesDir, "taller").apply { mkdirs() }
    fun minutosUltima(ctx: Context) = ctx.getSharedPreferences("separador", Context.MODE_PRIVATE).getInt("minutos", 0)
    fun falladas(ctx: Context): Set<String> = ctx.getSharedPreferences("separador", Context.MODE_PRIVATE).getStringSet("falladas", null) ?: emptySet()

    fun hayWifi(ctx: Context): Boolean {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        return cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true
    }

    @Volatile var cancelada = false; private set
    /** Solo por WiFi: con el botón, o sola al cargar (Noche.kt). Si el WiFi se va a la mitad, se detiene y después sigue desde ahí. */
    fun bajar(ctx: Context, listo: () -> Unit) {
        if (bajando || hayModelo(ctx)) return
        if (!hayWifi(ctx)) { decir("Conéctate a WiFi para descargar el modelo. Nunca uso tus datos móviles."); return }
        bajando = true; cancelar = false; cancelada = false; decir("Descargando el modelo: 0 %")
        Thread {
            val tmp = File(modelo(ctx).path + ".bajando")
            try {
                val c = URL(URL_MODELO).openConnection() as HttpURLConnection; c.connectTimeout = 15000; c.readTimeout = 30000
                if (tmp.length() >= TAM) tmp.delete()
                val ya = tmp.length(); if (ya > 0) c.setRequestProperty("Range", "bytes=$ya-")
                val sigue = ya > 0 && c.responseCode == 206
                if (!sigue && c.responseCode != 200) throw java.io.IOException("servidor ${c.responseCode}")
                val md = MessageDigest.getInstance("SHA-256"); var van = 0L; var ult = 0L
                if (sigue) { tmp.inputStream().use { e -> val b = ByteArray(1 shl 16); while (true) { val k = e.read(b); if (k < 0) break; md.update(b, 0, k) } }; van = ya; android.util.Log.i("JAT8D", "Modelo: sigue desde $ya") }
                c.inputStream.use { e -> FileOutputStream(tmp, sigue).use { s ->
                    val b = ByteArray(1 shl 16)
                    while (true) {
                        if (cancelar) throw InterruptedException()
                        val k = e.read(b); if (k < 0) break
                        s.write(b, 0, k); md.update(b, 0, k); van += k
                        if (van - ult > 1_500_000) { ult = van; if (!hayWifi(ctx)) throw java.io.IOException("sin WiFi"); decir("Descargando el modelo: ${van * 100 / TAM} % de 136 MB") }
                    }
                } }
                if (van < TAM) throw java.io.IOException("cortado en $van")
                if (van != TAM || md.digest().joinToString("") { "%02x".format(it) } != SHA) { tmp.delete(); throw java.io.IOException("incompleto") }
                tmp.renameTo(modelo(ctx)); android.util.Log.i("JAT8D", "Modelo listo"); decir("✔ Modelo listo. Ya puedes separar sin internet."); listo()
            } catch (e: InterruptedException) { tmp.delete(); cancelada = true; decir("Descarga cancelada.") }
            catch (e: Exception) { android.util.Log.w("JAT8D", "Modelo", e); decir("No se pudo descargar. Revisa el WiFi e intenta otra vez.") }
            finally { bajando = false; cancelar = false; alCambiar?.invoke() }
        }.start()
    }

    /** Avance guardado de la canción a medias (0 si no es esa). */
    private fun avance(ctx: Context): JSONObject = try { JSONObject(File(taller(ctx), "avance.json").readText()) } catch (e: Exception) { JSONObject() }
    fun aMedias(ctx: Context): String = avance(ctx).optString("clave")
    private fun limpiar(ctx: Context) { taller(ctx).listFiles()?.forEach { it.delete() } }

    /**
     * Separa una canción. sigue() se pregunta en cada pedazo; si dice que no, queda anotado el avance.
     * Devuelve true si terminó. Se llama desde un hilo propio.
     */
    fun separar(ctx: Context, s: Cancion, hilos: Int, sigue: () -> Boolean): Boolean {
        synchronized(this) { if (trabajando) return false; trabajando = true }
        cancelar = false
        Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
        val luz = (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "jat8d:separar").apply { acquire(3 * 3600_000L) }
        val dir = taller(ctx); val crudo = File(dir, "crudo.f32"); val seis = File(dir, "seis.s16"); val cola = File(dir, "cola.f32")
        var ses: OrtSession? = null
        try {
            if (ctx.filesDir.usableSpace < 1_000_000_000L) { decir("Falta espacio: deja al menos 1 GB libre."); return false }
            var a = avance(ctx)
            if (a.optString("clave") != s.clave || !crudo.exists()) {
                limpiar(ctx); decir("Leyendo \"${s.titulo}\"…")
                val (cuadros, sr) = decodificar(ctx, ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, s.id), crudo)
                if (cuadros < 1000) throw Exception("canción vacía")
                a = JSONObject().put("clave", s.clave).put("cuadros", cuadros).put("sr", sr).put("pedazo", 0).put("ms", 0)
                File(dir, "avance.json").writeText(a.toString())
            }
            val cuadros = a.getLong("cuadros"); val sr = a.getInt("sr"); val n = cuadros * Pistas.SR / sr
            val pedazos = maxOf(1L, (n - ENCIMA + PASO - 1) / PASO)
            var i = a.getLong("pedazo"); var ms = a.getLong("ms")
            RandomAccessFile(crudo, "r").use { raf ->
                val mapa = raf.channel.map(FileChannel.MapMode.READ_ONLY, 0, crudo.length()).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
                fun muestra(k: Long, c: Int): Float {
                    if (k < 0 || k >= n) return 0f
                    if (sr == Pistas.SR) return mapa.get((2 * k + c).toInt())
                    val p = k.toDouble() * sr / Pistas.SR; val q = p.toLong().coerceAtMost(cuadros - 1); val b = (q + 1).coerceAtMost(cuadros - 1); val f = (p - q).toFloat()
                    return mapa.get((2 * q + c).toInt()) * (1 - f) + mapa.get((2 * b + c).toInt()) * f
                }
                val junta = Array(6) { FloatArray(ENCIMA) }                         // el final del pedazo anterior, para unir sin saltos
                if (i > 0) cola.readBytes().let { ByteBuffer.wrap(it).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer() }.let { fb -> junta.forEach { fb.get(it) } }
                val x = FloatArray(2 * N); val y = FloatArray(12 * N); val sal = ByteBuffer.allocate(N * 12).order(ByteOrder.LITTLE_ENDIAN)
                RandomAccessFile(seis, "rw").use { out ->
                    out.setLength(i * PASO * 12)
                    while (i < pedazos) {
                        if (cancelar || !sigue()) { decir(if (cancelar) "Detenido. Sigue después desde donde quedó." else ""); return false }
                        val env = OrtEnvironment.getEnvironment()
                        if (ses == null) {
                            decir("Preparando el modelo…")
                            // sin optimizaciones ni reserva: así usa ~1,1 GB (optimizado pide más de 6)
                            ses = env.createSession(modelo(ctx).path, OrtSession.SessionOptions().apply {
                                setIntraOpNumThreads(hilos); setOptimizationLevel(OrtSession.SessionOptions.OptLevel.NO_OPT); setCPUArenaAllocator(false); setMemoryPatternOptimization(false) })
                        }
                        val falta = if (i - a.getLong("pedazo") > 0) Math.ceil(ms / 60000.0 / i * (pedazos - i)).toInt().let { if (it <= 1) " · falta 1 min o menos" else " · faltan unos $it min" } else ""
                        decir("Separando \"${s.titulo}\": ${i * 100 / pedazos} %$falta")
                        val t0 = System.currentTimeMillis(); val ini = i * PASO; val ultimo = i == pedazos - 1
                        for (j in 0 until N) { x[j] = muestra(ini + j, 0); x[N + j] = muestra(ini + j, 1) }
                        OnnxTensor.createTensor(env, FloatBuffer.wrap(x), longArrayOf(1, 2, N.toLong())).use { t -> ses!!.run(mapOf(ses!!.inputNames.first() to t)).use { r -> (r[0] as OnnxTensor).floatBuffer.get(y) } }
                        val largo = if (ultimo) minOf(N.toLong(), n - ini).toInt() else PASO
                        sal.clear()
                        for (j in 0 until largo) for (m in 0 until 6) {
                            val o = DE[m] * 2 * N + j; var v = (y[o] + y[o + N]) / 2
                            if (i > 0 && j < ENCIMA) { val f = j.toFloat() / ENCIMA; v = v * f + junta[m][j] * (1 - f) }
                            sal.putShort((v.coerceIn(-1f, 1f) * 32767f).toInt().toShort())
                        }
                        out.seek(i * PASO * 12); out.write(sal.array(), 0, largo * 12)
                        if (!ultimo) {
                            val cb = ByteBuffer.allocate(6 * ENCIMA * 4).order(ByteOrder.LITTLE_ENDIAN)
                            for (m in 0 until 6) for (j in 0 until ENCIMA) { val o = DE[m] * 2 * N + PASO + j; junta[m][j] = (y[o] + y[o + N]) / 2; cb.putFloat(junta[m][j]) }
                            cola.writeBytes(cb.array())
                        }
                        android.util.Log.i("JAT8D", "pedazo ${i + 1} de $pedazos en ${System.currentTimeMillis() - t0} ms")
                        i++; ms += System.currentTimeMillis() - t0
                        val av = JSONObject(a.toString()).put("pedazo", i).put("ms", ms)
                        File(dir, "avance.tmp").apply { writeText(av.toString()); renameTo(File(dir, "avance.json")) }
                    }
                }
            }
            try { ses?.close() } catch (e: Exception) {}; ses = null
            decir("Guardando \"${s.titulo}\"…")
            val m4a = File(dir, "listo.m4a"); escribir(seis, m4a)
            Pistas.hacerLugar(ctx, m4a.length()); Pistas.guardar(ctx, s.clave, s.titulo, m4a)
            ctx.getSharedPreferences("separador", Context.MODE_PRIVATE).edit().putInt("minutos", Math.ceil(ms / 60000.0).toInt()).apply()
            android.util.Log.i("JAT8D", "SEPARADA ${s.titulo}: ${n / Pistas.SR} s de música en ${ms / 1000} s, ${m4a.length() / 1000} KB")
            limpiar(ctx); decir("✔ Lista: \"${s.titulo}\""); return true
        } catch (e: InterruptedException) { limpiar(ctx); decir("Detenido."); return false
        } catch (e: Throwable) {
            android.util.Log.w("JAT8D", "Separar ${s.titulo}", e); limpiar(ctx)
            val sp = ctx.getSharedPreferences("separador", Context.MODE_PRIVATE); sp.edit().putStringSet("falladas", falladas(ctx) + s.clave).apply()
            decir(if (e is OutOfMemoryError) "Faltó memoria. Cierra otras apps e intenta otra vez." else "No se pudo separar \"${s.titulo}\". Sigue sonando en modo rápido."); return false
        } finally {
            try { ses?.close() } catch (e: Exception) {}
            luz.release(); trabajando = false; cancelar = false; alCambiar?.invoke()
        }
    }

    /** Pasa la canción a números (estéreo) en un archivo. Devuelve (cuadros, muestras por segundo). */
    private fun decodificar(ctx: Context, uri: Uri, salida: File): Pair<Long, Int> {
        val ex = MediaExtractor(); ex.setDataSource(ctx, uri, null)
        val pista = (0 until ex.trackCount).firstOrNull { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: throw Exception("sin sonido")
        ex.selectTrack(pista)
        val fmt = ex.getTrackFormat(pista); val dec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME)!!)
        dec.configure(fmt, null, null, 0); dec.start()
        var sr = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE); var ch = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT); var flot = false
        val info = MediaCodec.BufferInfo(); var finE = false; var cuadros = 0L
        val out = BufferedOutputStream(FileOutputStream(salida), 1 shl 20); val bb = ByteBuffer.allocate(65536).order(ByteOrder.LITTLE_ENDIAN)
        try {
            while (true) {
                if (cancelar) throw InterruptedException()
                if (!finE) {
                    val i = dec.dequeueInputBuffer(10000)
                    if (i >= 0) { val k = ex.readSampleData(dec.getInputBuffer(i)!!, 0)
                        if (k < 0) { dec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); finE = true } else { dec.queueInputBuffer(i, 0, k, ex.sampleTime, 0); ex.advance() } }
                }
                val o = dec.dequeueOutputBuffer(info, 10000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) dec.outputFormat.let { sr = it.getInteger(MediaFormat.KEY_SAMPLE_RATE); ch = it.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    flot = it.containsKey(MediaFormat.KEY_PCM_ENCODING) && it.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT }
                else if (o >= 0) {
                    val b = dec.getOutputBuffer(o)!!.order(ByteOrder.LITTLE_ENDIAN); b.position(info.offset); b.limit(info.offset + info.size)
                    val n = info.size / (if (flot) 4 else 2) / ch
                    for (i in 0 until n) {
                        var l = 0f; var r = 0f
                        for (c in 0 until ch) { val v = if (flot) b.getFloat() else b.getShort() / 32768f; if (c == 0) { l = v; r = v } else if (c == 1) r = v }
                        bb.putFloat(l); bb.putFloat(r); if (!bb.hasRemaining()) { out.write(bb.array()); bb.clear() }
                    }
                    cuadros += n; dec.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
            out.write(bb.array(), 0, bb.position())
        } finally { out.close(); try { dec.stop() } catch (e: Exception) {}; dec.release(); ex.release() }
        return cuadros to sr
    }

    /** Seis pistas → un .m4a con tres pares AAC. */
    private fun escribir(seis: File, salida: File) {
        class Guardado(val b: ByteBuffer, val pts: Long, val flags: Int)
        class Cod { val e: MediaCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC); var pista = -1; var fin = false; val espera = ArrayList<Guardado>(); var van = 0L }
        val cod = List(3) { Cod().apply { e.configure(MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, Pistas.SR, 2).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC); setInteger(MediaFormat.KEY_BIT_RATE, 160000); setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384) }, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE); e.start() } }
        val mux = MediaMuxer(salida.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4); var arranco = false; val info = MediaCodec.BufferInfo()
        fun sacar(c: Cod, espera: Long) {
            while (!c.fin) {
                val o = c.e.dequeueOutputBuffer(info, espera)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    c.pista = mux.addTrack(c.e.outputFormat)
                    if (cod.all { it.pista >= 0 }) { mux.start(); arranco = true; cod.forEach { k -> k.espera.forEach { g -> mux.writeSampleData(k.pista, g.b, MediaCodec.BufferInfo().apply { set(0, g.b.limit(), g.pts, g.flags) }) }; k.espera.clear() } }
                    continue
                }
                if (o < 0) return
                val b = c.e.getOutputBuffer(o)!!
                if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                    b.position(info.offset); b.limit(info.offset + info.size)
                    if (arranco) mux.writeSampleData(c.pista, b, info) else c.espera.add(Guardado(ByteBuffer.allocate(info.size).apply { put(b); flip() }, info.presentationTimeUs, info.flags))
                }
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) c.fin = true
                c.e.releaseOutputBuffer(o, false)
            }
        }
        try {
            java.io.DataInputStream(java.io.BufferedInputStream(seis.inputStream(), 1 shl 18)).use { e ->
                val M = 1024; val b = ByteArray(M * 12); var quedan = seis.length() / 12
                while (quedan > 0) {
                    val n = minOf(M.toLong(), quedan).toInt(); e.readFully(b, 0, n * 12); quedan -= n
                    for ((p, c) in cod.withIndex()) {
                        var i = c.e.dequeueInputBuffer(5000); while (i < 0) { sacar(c, 0); i = c.e.dequeueInputBuffer(5000) }
                        val q = c.e.getInputBuffer(i)!!; q.clear(); for (k in 0 until n) q.put(b, k * 12 + p * 4, 4)
                        c.e.queueInputBuffer(i, 0, n * 4, c.van * 1_000_000 / Pistas.SR, 0); c.van += n; sacar(c, 0)
                    }
                }
            }
            for (c in cod) { var i = c.e.dequeueInputBuffer(5000); while (i < 0) { sacar(c, 0); i = c.e.dequeueInputBuffer(5000) }
                c.e.queueInputBuffer(i, 0, 0, c.van * 1_000_000 / Pistas.SR, MediaCodec.BUFFER_FLAG_END_OF_STREAM) }
            var vueltas = 0; while (cod.any { !it.fin } && vueltas++ < 5000) cod.forEach { sacar(it, 5000) }
            if (cod.any { !it.fin }) throw java.io.IOException("no terminó de guardar")
            mux.stop()
        } finally { cod.forEach { try { it.e.stop() } catch (e: Exception) {}; it.e.release() }; mux.release() }
    }
}

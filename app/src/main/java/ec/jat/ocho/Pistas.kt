package ec.jat.ocho

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.media3.common.C
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.TransferListener
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Las canciones ya separadas. Cada una es un .m4a con tres pares de pistas (voz+bajo, batería+teclado, guitarra+otros) en
 * Descargas/JAT8D/Grabaciones separadas: sobrevive si se desinstala la app. El nombre de la carpeta hace que
 * los reproductores JAT no las muestren como canciones.
 */
object Pistas {
    const val CARPETA = "Download/JAT8D/Grabaciones separadas"
    const val SR = 44100
    const val LIMITE = 3_000_000_000L
    class Hecha(val uri: Uri, val bytes: Long)
    @Volatile private var hechas: Map<String, Hecha>? = null
    private fun usos(ctx: Context) = ctx.getSharedPreferences("pistas_uso", Context.MODE_PRIVATE)

    fun disponible() = Build.VERSION.SDK_INT >= 29 && "arm64-v8a" in Build.SUPPORTED_ABIS || BuildConfig.PRUEBA

    @Synchronized fun leer(ctx: Context, otraVez: Boolean = false): Map<String, Hecha> {
        hechas?.let { if (!otraVez) return it }
        val m = HashMap<String, Hecha>()
        if (Build.VERSION.SDK_INT >= 29) try {
            val base = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            ctx.contentResolver.query(base, arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.SIZE),
                "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?", arrayOf("$CARPETA%"), null)?.use { c ->
                while (c.moveToNext()) Regex("^Pistas ([0-9a-f]{12})").find(c.getString(1) ?: "")?.let { m[it.groupValues[1]] = Hecha(ContentUris.withAppendedId(base, c.getLong(0)), c.getLong(2)) }
            }
        } catch (e: Exception) { android.util.Log.w("JAT8D", "Pistas", e) }
        hechas = m; return m
    }
    fun ocupa(ctx: Context) = leer(ctx).values.sumOf { it.bytes }
    fun usada(ctx: Context, clave: String) = usos(ctx).edit().putLong(clave, System.currentTimeMillis()).apply()

    /** Pasa el archivo terminado a Descargas. */
    fun guardar(ctx: Context, clave: String, titulo: String, tmp: File) {
        val limpio = titulo.replace(Regex("[^\\p{L}\\p{N} ._-]"), " ").replace(Regex("\\s+"), " ").trim().take(60)
        val v = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "Pistas $clave - $limpio.m4a"); put(MediaStore.MediaColumns.MIME_TYPE, "audio/mp4")
            put(MediaStore.MediaColumns.RELATIVE_PATH, CARPETA); put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val cr = ctx.contentResolver
        val u = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: throw java.io.IOException("no se pudo crear el archivo")
        try { cr.openOutputStream(u, "w")!!.use { o -> tmp.inputStream().use { it.copyTo(o) } } } catch (e: Exception) { cr.delete(u, null, null); throw e }
        cr.update(u, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        usada(ctx, clave); leer(ctx, true)
        if (clave !in leer(ctx)) synchronized(this) { hechas = leer(ctx) + (clave to Hecha(u, tmp.length())) }
    }

    /** Borra las que hace más tiempo no se escuchan hasta dejar lugar. */
    fun hacerLugar(ctx: Context, bytes: Long) {
        val orden = leer(ctx).entries.sortedBy { usos(ctx).getLong(it.key, 0) }.toMutableList()
        while (orden.isNotEmpty() && ocupa(ctx) + bytes > LIMITE) {
            val e = orden.removeAt(0)
            try { ctx.contentResolver.delete(e.value.uri, null, null) } catch (x: Exception) { continue }     // de una instalación anterior: Android no deja
            leer(ctx, true)
        }
    }

    // ---------- lectura: tres pares de pistas a la vez
    private class Par(ctx: Context, uri: Uri, n: Int) {
        private val ex = MediaExtractor().apply { setDataSource(ctx, uri, null); selectTrack(n) }
        val formato: MediaFormat = ex.getTrackFormat(n)
        private val dec = MediaCodec.createDecoderByType(formato.getString(MediaFormat.KEY_MIME)!!).apply { configure(formato, null, null, 0); start() }
        private val info = MediaCodec.BufferInfo()
        private var hay = ShortArray(8192); private var ini = 0; private var fin = 0
        private var falta = 0L; private var primero = true; private var finE = false; private var finS = false

        /** Se para en el cuadro exacto: retrocede un poco y descarta lo que sobra. */
        fun ir(cuadro: Long) {
            dec.flush(); ini = 0; fin = 0; finE = false; finS = false; primero = true; falta = cuadro
            ex.seekTo(maxOf(0, cuadro - 4096) * 1_000_000 / SR, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        }
        fun leer(dst: ShortArray, canal: Int, n: Int) {
            var k = 0
            while (k < n) {
                if (ini == fin && !finS) sacar()
                if (ini == fin) { if (finS) { while (k < n) { dst[k * 6 + canal] = 0; dst[k * 6 + canal + 1] = 0; k++ } }; continue }
                dst[k * 6 + canal] = hay[ini++]; dst[k * 6 + canal + 1] = hay[ini++]; k++
            }
        }
        private fun sacar() {
            if (!finE) {
                val i = dec.dequeueInputBuffer(5000)
                if (i >= 0) {
                    val s = ex.readSampleData(dec.getInputBuffer(i)!!, 0)
                    if (s < 0) { dec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); finE = true } else { dec.queueInputBuffer(i, 0, s, ex.sampleTime, 0); ex.advance() }
                }
            }
            val o = dec.dequeueOutputBuffer(info, 5000); if (o < 0) return
            val b = dec.getOutputBuffer(o)!!.order(ByteOrder.LITTLE_ENDIAN); b.position(info.offset); b.limit(info.offset + info.size)
            val c = info.size / 4
            if (primero && c > 0) { primero = false; falta -= Math.round(info.presentationTimeUs * SR / 1e6) }
            val salta = falta.coerceIn(0, c.toLong()).toInt(); falta -= salta
            if (hay.size < c * 2) hay = ShortArray(c * 2)
            ini = 0; fin = (c - salta) * 2; b.position(info.offset + salta * 4); b.asShortBuffer().get(hay, 0, fin)
            dec.releaseOutputBuffer(o, false)
            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) finS = true
        }
        fun cerrar() { try { dec.stop() } catch (e: Exception) {}; dec.release(); ex.release() }
    }

    /**
     * Le entrega la música al reproductor. Si la canción está separada y está puesto el escenario, la presenta como un
     * WAV de seis pistas; así los saltos y los cambios de canción los sigue manejando el reproductor de siempre.
     */
    class Fuente(private val ctx: Context) : DataSource {
        class Fabrica(private val ctx: Context) : DataSource.Factory { override fun createDataSource() = Fuente(ctx) }
        private val normal = DefaultDataSource.Factory(ctx).createDataSource()
        private var decidido = false; private var hecha: Hecha? = null
        private var pares: List<Par>? = null; private var cabeza = ByteArray(0); private var pos = 0L; private var total = 0L
        private val M = 1024; private val bloque = ShortArray(M * 6); private val bytes = ByteBuffer.allocate(M * 12).order(ByteOrder.LITTLE_ENDIAN); private var uri: Uri? = null

        override fun addTransferListener(t: TransferListener) = normal.addTransferListener(t)
        override fun getUri() = uri

        override fun open(d: DataSpec): Long {
            val clave = d.uri.fragment; uri = d.uri
            if (!decidido) { decidido = true; if (clave != null && Ajustes.ver(ctx, "efecto") == 2) hecha = leer(ctx)[clave] }
            val h = hecha ?: return normal.open(d.buildUpon().setUri(d.uri.buildUpon().fragment(null).build()).build())
            val ps = ArrayList<Par>()
            try { for (i in 0..2) ps.add(Par(ctx, h.uri, i)) } catch (e: Exception) { ps.forEach { it.cerrar() }; throw java.io.IOException("pistas", e) }
            pares = ps; usada(ctx, clave!!)
            val datos = ps[0].formato.getLong(MediaFormat.KEY_DURATION) * SR / 1_000_000 * 12
            cabeza = wav(datos); total = cabeza.size + datos; pos = d.position
            if (pos > total) throw androidx.media3.datasource.DataSourceException(androidx.media3.common.PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
            bytes.limit(0)
            val en = maxOf(0, pos - cabeza.size); ps.forEach { it.ir(en / 12) }
            if (en % 12 > 0) { llenar(); bytes.position((en % 12).toInt()) }
            return if (d.length != C.LENGTH_UNSET.toLong()) minOf(d.length, total - pos) else total - pos
        }
        private fun llenar() {
            pares!!.forEachIndexed { i, p -> p.leer(bloque, i * 2, M) }
            bytes.clear(); bytes.asShortBuffer().put(bloque)
        }
        override fun read(b: ByteArray, off: Int, n: Int): Int {
            if (pares == null) return normal.read(b, off, n)
            if (n == 0) return 0
            if (pos >= total) return C.RESULT_END_OF_INPUT
            val k: Int
            if (pos < cabeza.size) { k = minOf(n, cabeza.size - pos.toInt()); System.arraycopy(cabeza, pos.toInt(), b, off, k) }
            else {
                try { if (!bytes.hasRemaining()) llenar() } catch (e: IllegalStateException) { throw java.io.IOException("pistas", e) }
                k = minOf(n.toLong(), bytes.remaining().toLong(), total - pos).toInt(); bytes.get(b, off, k)
            }
            pos += k; return k
        }
        override fun close() { pares?.forEach { it.cerrar() }; pares = null; normal.close() }
        private fun wav(datos: Long) = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()); putInt((datos + 36).toInt()); put("WAVEfmt ".toByteArray()); putInt(16); putShort(1); putShort(6)
            putInt(SR); putInt(SR * 12); putShort(12); putShort(16); put("data".toByteArray()); putInt(datos.toInt())
        }.array()
    }
}

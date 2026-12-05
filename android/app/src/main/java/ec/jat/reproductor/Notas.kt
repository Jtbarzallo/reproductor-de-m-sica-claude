package ec.jat.reproductor

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.channels.FileChannel
import kotlin.concurrent.thread

/**
 * 🎼 Arpegios y escalas: saca los "ataques" de cada nota de la canción con Basic Pitch (Spotify, Apache 2.0)
 * y los deja en un archivo que la página lee (/notas/<clave>) para reconocer arpegios y escalas.
 * Usa la guitarra separada si existe (sale más exacto); si no, la canción completa.
 * JanOceans · JAT – Jorge Andrés Toledo · Cuenca, Ecuador · Dic 2026
 */
object Notas {
    private const val SR = 22050
    private const val N = 43844                 // 2 s por ventana
    private const val OLAP = 30                 // cuadros encimados entre ventanas
    private const val OLEN = OLAP * 256
    private const val PASO = N - OLEN
    @Volatile private var ocupado = false

    fun archivo(ctx: Context, clave: String) = File(File(ctx.filesDir, "notas").apply { mkdirs() }, "$clave.bin")

    fun analizar(ctx: Context, mid: Long, clave: String, avisar: (String) -> Unit) {
        if (ocupado) { avisar(JSONObject().put("clave", clave).put("error", "ya hay un análisis en curso").toString()); return }
        ocupado = true
        thread(name = "notas") {
            val r = JSONObject().put("clave", clave)
            val crudo = File(ctx.cacheDir, "notas_crudo_$clave.f32")
            try {
                val g = VozService.buscar(ctx, "g$clave")
                val uri = g ?: ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, mid)
                r.put("fuente", if (g != null) "guitarra" else "cancion")
                val (frames, sr) = Separador(ctx).decodificar(uri, crudo)
                if (frames < 1000) throw Exception("La canción está vacía o no se pudo leer.")
                // a mono y a 22 050 por segundo (promedio cerca de cada punto, para no meter ruido)
                val raf = RandomAccessFile(crudo, "r")
                val m = raf.channel.map(FileChannel.MapMode.READ_ONLY, 0, crudo.length()).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
                val n0 = (frames * SR / sr).toInt()
                val audio = FloatArray(n0)
                val paso = sr.toDouble() / SR
                val r2 = maxOf(0, (paso / 2).toInt())
                for (i in 0 until n0) {
                    val c = (i * paso).toLong()
                    var s = 0f; var k = 0
                    for (j in c - r2..c + r2) if (j in 0 until frames) { s += (m.get((2 * j).toInt()) + m.get((2 * j + 1).toInt())) * 0.5f; k++ }
                    audio[i] = if (k > 0) s / k else 0f
                }
                raf.close(); crudo.delete()
                // ventanas de 2 s → modelo → ataques
                val env = OrtEnvironment.getEnvironment()
                val modelo = ctx.assets.open("nmp.onnx").use { it.readBytes() }
                val ses = env.createSession(modelo, OrtSession.SessionOptions().apply { setIntraOpNumThreads(2) })
                val entrada = ses.inputNames.first()
                val salidaAtaques = ses.outputNames.firstOrNull { it.endsWith(":2") } ?: ses.outputNames.elementAt(1)
                val nT = n0 / 256
                val out = ByteArray(4 + nT * 88)
                ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN).putInt(nT)
                val ven = FloatArray(N); val y = FloatArray(172 * 88)
                var escrito = 0
                var i = 0
                val total = n0 + OLEN / 2
                try {
                    while (i < total && escrito < nT) {
                        for (j in 0 until N) { val k = i + j - OLEN / 2; ven[j] = if (k in 0 until n0) audio[k] else 0f }
                        OnnxTensor.createTensor(env, FloatBuffer.wrap(ven), longArrayOf(1, N.toLong(), 1)).use { t ->
                            ses.run(mapOf(entrada to t), setOf(salidaAtaques)).use { res -> (res[0] as OnnxTensor).floatBuffer.get(y) }
                        }
                        for (f in OLAP / 2 until 172 - OLAP / 2) {
                            if (escrito >= nT) break
                            for (q in 0 until 88) out[4 + escrito * 88 + q] = (y[f * 88 + q] * 255f).coerceIn(0f, 255f).toInt().toByte()
                            escrito++
                        }
                        i += PASO
                        avisar(JSONObject().put("clave", clave).put("p", minOf(1.0, i.toDouble() / total)).toString())
                    }
                } finally { ses.close() }
                archivo(ctx, clave).writeBytes(out)
                r.put("ok", true)
            } catch (e: Throwable) {
                r.put("error", e.message ?: e.javaClass.simpleName)
            } finally {
                crudo.delete(); ocupado = false
            }
            avisar(r.toString())
        }
    }
}

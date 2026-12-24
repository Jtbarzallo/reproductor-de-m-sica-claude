package ec.jat.ocho

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import java.util.concurrent.Executors

/** Carátulas: se leen por detrás, de una en una, y se guardan en memoria con límite (6 MB). */
object Portadas {
    private val main = Handler(Looper.getMainLooper())
    private val hilo = Executors.newSingleThreadExecutor { Thread(it).apply { priority = Thread.MIN_PRIORITY } }
    private val memoria = object : LruCache<String, Bitmap>(6 * 1024 * 1024) { override fun sizeOf(k: String, b: Bitmap) = b.allocationByteCount }
    private val sin = HashSet<String>()

    fun pedir(ctx: Context, c: Cancion, lado: Int, vigente: () -> Boolean, listo: (Bitmap?) -> Unit) {
        val k = "${c.id}-$lado"
        memoria.get(k)?.let { listo(it); return }
        listo(null)
        if (k in sin) return
        val app = ctx.applicationContext
        main.postDelayed({
            if (vigente()) hilo.execute {
                val b = try { leer(app, c, lado) } catch (e: Throwable) { null }
                main.post { if (b != null) { memoria.put(k, b); if (vigente()) listo(b) } else sin.add(k) }
            }
        }, 60)          // al deslizar rápido no se leen las que ya pasaron
    }

    private fun leer(ctx: Context, c: Cancion, lado: Int): Bitmap? =
        if (Build.VERSION.SDK_INT >= 29) ctx.contentResolver.loadThumbnail(ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, c.id), Size(lado, lado), null)
        else ctx.contentResolver.openInputStream(ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), c.album))?.use { BitmapFactory.decodeStream(it) }

    /** El color vivo que más se ve, llevado a un fondo claro (igual que en el Reproductor JAT). null = carátula sin color claro. */
    fun fondo(b: Bitmap): Int? {
        val n = 24; val m = Bitmap.createScaledBitmap(b.let { if (Build.VERSION.SDK_INT >= 26 && it.config == Bitmap.Config.HARDWARE) it.copy(Bitmap.Config.ARGB_8888, false) else it }, n, n, true)
        val px = IntArray(n * n); m.getPixels(px, 0, n, 0, 0, n, n)
        val peso = FloatArray(16); val sum = Array(16) { FloatArray(4) }; val h = FloatArray(3)
        for (p in px) {
            Color.colorToHSV(p, h); val l = h[2] * (1 - h[1] / 2); if (l < .1f || l > .94f) continue
            val s = if (l == 0f || l == 1f) 0f else (h[2] - l) / minOf(l, 1 - l)
            val viva = maxOf(0f, s * (1 - Math.abs(l - .55f) * 1.4f)); val w = if (s < .2f) .3f else .15f + 2.5f * viva * viva
            val k = if (s < .2f) 15 else Math.round(h[0] / 24) % 15; val r = Math.toRadians(h[0].toDouble())
            peso[k] += w; sum[k][0] += s * w; sum[k][1] += l * w; sum[k][2] += Math.cos(r).toFloat() * w; sum[k][3] += Math.sin(r).toFloat() * w
        }
        val color = (0..14).maxByOrNull { peso[it] }!!; val k = if (peso[color] > peso[15] * .3f) color else 15
        if (peso[k] == 0f) return null
        val s0 = sum[k][0] / peso[k]; val l0 = sum[k][1] / peso[k]
        val s = if (s0 < .2f) minOf(s0, .12f) else (s0 * 1.25f).coerceIn(.5f, .88f); val l = if (s0 < .2f) .72f else (l0 + .12f).coerceIn(.5f, .66f)
        val v = l + s * minOf(l, 1 - l)
        return Color.HSVToColor(floatArrayOf(((Math.toDegrees(Math.atan2(sum[k][3].toDouble(), sum[k][2].toDouble())) + 360) % 360).toFloat(), 2 * (1 - l / v), v))
    }
}

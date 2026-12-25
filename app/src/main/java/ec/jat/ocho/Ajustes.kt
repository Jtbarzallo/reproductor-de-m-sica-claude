package ec.jat.ocho

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.media3.common.Player
import org.json.JSONArray
import org.json.JSONObject

/**
 * Lo que elige la persona. Regla JAT: todo queda también en un archivo que sobrevive si se desinstala la app:
 * Descargas/JAT8D/respaldo_jat8d.json
 */
object Ajustes {
    private const val NOMBRE = "respaldo_jat8d.json"
    private fun p(ctx: Context) = ctx.getSharedPreferences("ocho", Context.MODE_PRIVATE)

    /** Cada escenario: grados de voz, bajo, batería, teclado, guitarra y otros; después el arco de cada uno (0 cerca … 5 lejos, sin repetir). */
    val ESCENARIOS = listOf(intArrayOf(0, 25, 0, -50, 55, -25, 0, 3, 5, 2, 1, 4), intArrayOf(0, -45, 15, -30, 60, 40, 0, 2, 3, 4, 1, 5), intArrayOf(15, 40, 0, 50, -40, -30, 1, 3, 5, 2, 0, 4))
    /** efecto: 0 = original, 1 = 8D (gira), 2 = escenario fijo. */
    val DE_FABRICA = mapOf("efecto" to 1, "modo" to Motor8D.GIRO, "velocidad" to 1, "fuerza" to 1, "sala" to 1, "voz" to 0, "aleatorio" to 0, "repetir" to 1, "rojo" to 0) + mapOf("noche" to 1) + ESCENARIOS[0].mapIndexed { i, g -> "e$i" to g } + (0..5).map { "callado$it" to 0 }
    private val VELOCIDAD = floatArrayOf(16f, 11f, 7f)          // segundos por vuelta: más rápido, el oído ya no distingue adelante y atrás
    private val FUERZA = floatArrayOf(0.35f, 0.8f, 1f)
    private val SALA = floatArrayOf(0f, 0.35f, 0.9f)

    fun ver(ctx: Context, k: String) = p(ctx).getInt(k, DE_FABRICA.getValue(k))
    fun poner(ctx: Context, k: String, v: Int) { p(ctx).edit().putInt(k, v).apply(); aplicar(ctx); respaldar(ctx) }
    fun ponerEscenario(ctx: Context, g: IntArray) { val e = p(ctx).edit(); g.forEachIndexed { i, v -> e.putInt("e$i", v) }; e.apply(); aplicar(ctx); respaldar(ctx) }
    fun carpeta(ctx: Context) = p(ctx).getString("carpeta", "") ?: ""
    fun ponerCarpeta(ctx: Context, v: String) { p(ctx).edit().putString("carpeta", v).apply(); respaldar(ctx) }
    fun favoritas(ctx: Context): Set<String> = p(ctx).getStringSet("favoritas", null) ?: emptySet()
    fun favorita(ctx: Context, archivo: String) {
        val f = favoritas(ctx); p(ctx).edit().putStringSet("favoritas", if (archivo in f) f - archivo else f + archivo).apply(); respaldar(ctx)
    }
    fun ultima(ctx: Context) = p(ctx).getLong("ultima", -1) to p(ctx).getLong("donde", 0)
    fun guardarUltima(ctx: Context, j: Player) {
        val id = j.currentMediaItem?.mediaId?.toLongOrNull() ?: return
        p(ctx).edit().putLong("ultima", id).putLong("donde", j.currentPosition).apply()
    }

    fun aplicar(ctx: Context) = Sonido.motor.run {
        encender(ver(ctx, "efecto") > 0); escenario(ver(ctx, "efecto") == 2); for (i in 0..5) lugar(i, ver(ctx, "e$i").toFloat(), ver(ctx, "e${i + 6}"), ver(ctx, "callado$i") == 0)
        modo(ver(ctx, "modo")); vozAlCentro(ver(ctx, "voz") == 1)
        vuelta(VELOCIDAD[ver(ctx, "velocidad").coerceIn(0, 2)]); fuerza(FUERZA[ver(ctx, "fuerza").coerceIn(0, 2)]); sala(SALA[ver(ctx, "sala").coerceIn(0, 2)])
    }

    private fun respaldar(ctx: Context) {
        val o = JSONObject().put("app", "JAT 8D").put("carpeta", carpeta(ctx)).put("favoritas", JSONArray(favoritas(ctx)))
        DE_FABRICA.keys.forEach { o.put(it, ver(ctx, it)) }
        val app = ctx.applicationContext
        hilo.execute { escribir(app, o.toString(2).toByteArray()) }
    }
    private val hilo = java.util.concurrent.Executors.newSingleThreadExecutor()

    private fun escribir(ctx: Context, datos: ByteArray) {
        if (Build.VERSION.SDK_INT < 29) return
        val cr = ctx.contentResolver
        try {
            p(ctx).getString("uri", null)?.let {
                try { cr.openOutputStream(Uri.parse(it), "wt")?.use { s -> s.write(datos) }; return } catch (e: Exception) { /* lo borraron: se crea otro */ }
            }
            val v = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, NOMBRE); put(MediaStore.Downloads.MIME_TYPE, "application/json")
                put(MediaStore.Downloads.RELATIVE_PATH, "Download/JAT8D")
            }
            val u = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: return
            cr.openOutputStream(u, "wt")?.use { it.write(datos) }
            p(ctx).edit().putString("uri", u.toString()).apply()
        } catch (e: Exception) { android.util.Log.w("JAT8D", "Respaldo: $e") }
    }

    /** Devuelve false si el archivo no es un respaldo de JAT 8D. */
    fun recuperar(ctx: Context, u: Uri): Boolean = try {
        val o = JSONObject(ctx.contentResolver.openInputStream(u)!!.bufferedReader().use { it.readText() })
        if (o.optString("app") != "JAT 8D") false else {
            val e = p(ctx).edit().putString("carpeta", o.optString("carpeta"))
            DE_FABRICA.forEach { (k, d) -> e.putInt(k, o.optInt(k, d)) }
            val a = o.optJSONArray("favoritas") ?: JSONArray()
            e.putStringSet("favoritas", favoritas(ctx) + (0 until a.length()).map { a.getString(it) })
            e.apply(); aplicar(ctx); respaldar(ctx); true
        }
    } catch (e: Exception) { false }
}

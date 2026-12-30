package ec.jat.reproductor

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer
import java.util.concurrent.Executors

/**
 * Letra en el carro: la línea que se está cantando se muestra en la radio / Android Auto.
 * 1) Usa la letra con tiempos que ya buscó el reproductor (pantalla principal).
 * 2) Si no hay, la busca sola en lrclib.net (en segundo plano, una vez por canción) y la guarda
 *    en letras_carro.json, que también va dentro del respaldo (regla JAT).
 */
object LetraCarro {

    data class Linea(val ms: Long, val texto: String)

    const val ENCONTRADA = 0
    const val NO_HAY = 1
    const val SIN_INTERNET = 2
    const val SIN_CANCION = 3
    const val SIN_BUSCAR = 4

    // Hilos de poca prioridad: la música siempre va primero. Uno lee del celular y otro busca en internet.
    private fun hiloSuave() = Executors.newSingleThreadExecutor { r ->
        Thread { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND); r.run() }
    }
    private val hilo = hiloSuave()
    private val lector = hiloSuave()
    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    /** Lee la letra guardada de una canción de la cola, fuera del hilo principal. */
    fun cargar(ctx: Context, mediaId: String, listo: (Int, List<Linea>) -> Unit) {
        val app = ctx.applicationContext
        lector.execute {
            var l: List<Linea> = emptyList()
            val r = try {
                val c = Biblioteca.cancionDe(app, mediaId)
                val g = c?.let { guardada(app, it) }
                if (g != null) l = parsear(g)
                if (c == null) SIN_CANCION else if (g == null) SIN_BUSCAR else if (l.isEmpty()) NO_HAY else ENCONTRADA
            } catch (e: Exception) { NO_HAY }
            main.post { listo(r, l) }
        }
    }

    private val buscando = HashSet<String>()

    /** "[01:23.45] texto" -> líneas ordenadas por tiempo. */
    fun parsear(lrc: String): List<Linea> {
        val out = ArrayList<Linea>()
        val marca = Regex("\\[(\\d+):(\\d+(?:\\.\\d+)?)]")
        for (l in lrc.split('\n')) {
            val tiempos = marca.findAll(l).toList()
            if (tiempos.isEmpty()) continue
            val txt = l.replace(Regex("\\[[^]]*]"), "")
                .replace(Regex("<\\d+:\\d+(?:\\.\\d+)?>"), "")      // tiempos palabra por palabra
                .replace(Regex("\\s+"), " ").trim().ifEmpty { "♪" }
            for (m in tiempos) {
                val min = m.groupValues[1].toLongOrNull() ?: continue
                val seg = m.groupValues[2].toDoubleOrNull() ?: continue
                out.add(Linea(min * 60_000 + (seg * 1000).toLong(), txt))
            }
        }
        return out.sortedBy { it.ms }
    }

    /** Índice de la línea que suena en posMs (-1 = todavía no empieza la letra). */
    fun indice(lineas: List<Linea>, posMs: Long): Int {
        var i = -1
        for (k in lineas.indices) { if (lineas[k].ms <= posMs) i = k else break }
        return i
    }

    /** Letra con tiempos guardada para esta canción ("" si no hay; null si nunca se buscó). */
    fun guardada(ctx: Context, c: Cancion): String? {
        val web = Respaldo.etiquetasWeb(ctx).optJSONObject(c.nombreArchivo)?.optString("letraSync", "").orEmpty()
        if (web.isNotBlank()) return web
        val propia = Respaldo.letrasCarro(ctx).optJSONObject(c.nombreArchivo) ?: return null
        return propia.optString("s", "")
    }

    /** Busca la letra en internet sin trabar el audio; al terminar llama listo(resultado) en el hilo principal. */
    fun buscarEnFondo(ctx: Context, mediaId: String, listo: (Int) -> Unit) {
        val app = ctx.applicationContext
        synchronized(buscando) { if (!buscando.add(mediaId)) return }
        hilo.execute {
            var r = SIN_INTERNET
            try {
                val c = Biblioteca.cancionDe(app, mediaId)
                if (c != null && hayInternet(app)) {
                    val lrc = buscar(c)
                    if (lrc != null) {                       // null = falló la conexión: se reintenta otra vez
                        Respaldo.guardarLetraCarro(app, c.nombreArchivo, lrc)
                        r = if (lrc.isBlank()) NO_HAY else ENCONTRADA
                    }
                }
            } catch (e: Exception) {
            } finally {
                synchronized(buscando) { buscando.remove(mediaId) }
            }
            val res = r
            main.post { listo(res) }
        }
    }

    private fun hayInternet(ctx: Context): Boolean = try {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
    } catch (e: Exception) { false }

    // ---------------------------------------------------------------- búsqueda en lrclib.net
    /** Devuelve la letra con tiempos, "" si de verdad no existe, o null si falló la conexión. */
    private fun buscar(c: Cancion): String? {
        val seg = (c.duracionMs / 1000).toInt()
        var titulo = limpiar(c.titulo)
        var artista = limpiar(c.artista)
        // títulos tipo "Artista - Canción (Video Oficial)"
        if (titulo.contains(" - ")) {
            val (a, t) = titulo.split(" - ", limit = 2)
            if (artista.isEmpty() || normal(a).contains(normal(artista)) || normal(artista).contains(normal(a))) {
                artista = a.trim(); titulo = t.trim()
            }
        }
        if (titulo.isEmpty()) return ""
        var conexionOk = false
        // 1) búsqueda exacta
        if (artista.isNotEmpty()) {
            val r = pedir("get?track_name=${cod(titulo)}&artist_name=${cod(artista)}" + (if (seg > 0) "&duration=$seg" else ""))
            if (r != null) conexionOk = true
            val o = r?.let { try { JSONObject(it) } catch (e: Exception) { null } }
            val s = o?.optString("syncedLyrics", "").orEmpty()
            if (s.isNotBlank() && duracionOk(o!!, seg)) return s
        }
        // 2) búsqueda abierta: se acepta solo si el título coincide y la duración es parecida
        // (consulta, exigir que también coincida el artista)
        val consultas = listOfNotNull(
            if (artista.isNotEmpty()) "search?track_name=${cod(titulo)}&artist_name=${cod(artista)}" to false else null,
            "search?q=${cod((artista + " " + titulo).trim())}" to false,
            "search?track_name=${cod(titulo)}" to artista.isNotEmpty(),
        )
        for ((q, exigirArtista) in consultas) {
            val r = pedir(q) ?: continue
            conexionOk = true
            val arr = try { JSONArray(r) } catch (e: Exception) { continue }
            for (k in 0 until arr.length()) {
                val o = arr.optJSONObject(k) ?: continue
                val s = o.optString("syncedLyrics", "")
                if (s.isBlank() || !duracionOk(o, seg)) continue
                val tn = normal(o.optString("trackName", "")); val tt = normal(titulo)
                if (tn.isEmpty() || !(tn.contains(tt) || tt.contains(tn))) continue
                if (exigirArtista) {
                    val an = normal(o.optString("artistName", "")); val aa = normal(artista)
                    if (an.isEmpty() || !(an.contains(aa) || aa.contains(an))) continue
                }
                return s
            }
        }
        return if (conexionOk) "" else null
    }

    private fun duracionOk(o: JSONObject, seg: Int): Boolean {
        if (seg <= 0) return true
        val d = o.optDouble("duration", 0.0)
        return d <= 0 || Math.abs(d - seg) <= 4
    }

    /** Texto de respuesta; "" si 404; null si no hubo conexión. */
    private fun pedir(ruta: String): String? = try {
        val c = URL("https://lrclib.net/api/$ruta").openConnection() as HttpURLConnection
        c.connectTimeout = 8000; c.readTimeout = 10000
        c.setRequestProperty("User-Agent", "ReproductorJAT (Android)")
        val code = c.responseCode
        if (code == 404) "" else if (code in 200..299) c.inputStream.bufferedReader().use { it.readText() } else null
    } catch (e: Exception) { null }

    private fun cod(s: String) = URLEncoder.encode(s, "UTF-8")

    private val SOBRA_PAREN = Regex(
        "[(\\[{][^)\\]}]*(official|oficial|video|audio|lyric|letra|\\bhd\\b|\\bhq\\b|4k|remaster|versi[oó]n|version|en vivo|live|karaoke|cover|feat|ft\\.|prod|explicit|visualizer|\\d{4})[^)\\]}]*[)\\]}]",
        RegexOption.IGNORE_CASE
    )
    private val SOBRA_SUELTA = Regex(
        "\\b(video\\s*(oficial|official|lyric|letra)?|(official|oficial)\\s*(music\\s*)?(video|audio)|audio\\s*(oficial|official)|lyrics?\\s*video|con\\s*letra|letra|lyrics?|hd|hq|4k)\\b",
        RegexOption.IGNORE_CASE
    )

    fun limpiar(t: String): String = t
        .replace(Regex("\\.(mp3|m4a|aac|ogg|oga|opus|wav|flac|wma|webm|weba)$", RegexOption.IGNORE_CASE), "")
        .replace('_', ' ')
        .replace(SOBRA_PAREN, " ").replace(SOBRA_SUELTA, " ")
        .replace(Regex("^\\s*\\d{1,3}\\s*[.\\-)]\\s+"), "")
        .replace(Regex("\\s+"), " ")
        .trim().trim('-', '–', '—', '|', ' ')

    private fun normal(t: String) = Normalizer.normalize(t.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}"), "").replace(Regex("[^a-z0-9ñ]+"), " ").trim()
}

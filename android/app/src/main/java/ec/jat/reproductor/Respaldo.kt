package ec.jat.reproductor

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import org.json.JSONObject
import java.io.File

/**
 * Ajustes y respaldo.
 * Regla JAT: todo lo que guarda la app queda también en un archivo que sobrevive si se
 * desinstala la app: Descargas/ReproductorJAT/respaldo_reproductor_android.json
 */
object Respaldo {

    private const val PREFS = "reproductor"
    private const val ARCHIVO_WEB = "respaldo_web.json"
    const val NOMBRE_PUBLICO = "respaldo_reproductor_android.json"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // ---------- ajustes ----------
    fun saltarSilencios(ctx: Context) = prefs(ctx).getBoolean("saltarSilencios", false)
    fun setSaltarSilencios(ctx: Context, v: Boolean) {
        prefs(ctx).edit().putBoolean("saltarSilencios", v).apply()
        guardarPublico(ctx)
    }

    /** Segundos del fundido entre canciones (0 = apagado). */
    fun fundido(ctx: Context) = prefs(ctx).getInt("fundido", 8)
    fun setFundido(ctx: Context, seg: Int) {
        prefs(ctx).edit().putInt("fundido", seg).apply()
        guardarPublico(ctx)
    }

    /** Mostrar en la radio del carro la línea de la letra que se está cantando. */
    fun letraCarro(ctx: Context) = prefs(ctx).getBoolean("letraCarro", true)
    fun setLetraCarro(ctx: Context, v: Boolean) {
        prefs(ctx).edit().putBoolean("letraCarro", v).apply()
        guardarPublico(ctx)
    }

    /** Estéreo ampliado en el carro: lo de la izquierda más a la izquierda y lo de la derecha más a la derecha. */
    fun estereoCarro(ctx: Context) = prefs(ctx).getBoolean("estereoCarro", true)
    fun setEstereoCarro(ctx: Context, v: Boolean) {
        prefs(ctx).edit().putBoolean("estereoCarro", v).apply()
        guardarPublico(ctx)
    }

    /** Modo liviano automático cuando hay cortes / bajar letras en casa con WiFi (los dos prendidos de fábrica). */
    fun livianoAuto(ctx: Context) = prefs(ctx).getBoolean("livianoAuto", true)
    fun setLivianoAuto(ctx: Context, v: Boolean) { prefs(ctx).edit().putBoolean("livianoAuto", v).apply(); guardarPublico(ctx) }
    fun letrasCasa(ctx: Context) = prefs(ctx).getBoolean("letrasCasa", true)
    fun setLetrasCasa(ctx: Context, v: Boolean) { prefs(ctx).edit().putBoolean("letrasCasa", v).apply(); guardarPublico(ctx) }

    /** Carpeta de música elegida ("" = todas). */
    fun carpetaMusica(ctx: Context): String = prefs(ctx).getString("carpetaMusica", "") ?: ""
    fun setCarpetaMusica(ctx: Context, v: String) {
        prefs(ctx).edit().putString("carpetaMusica", v).apply()
        guardarPublico(ctx)
    }

    // ---------- letras que la app buscó sola para el carro (archivo -> letra con tiempos) ----------
    private const val ARCHIVO_LETRAS = "letras_carro.json"
    @Synchronized fun letrasCarro(ctx: Context): JSONObject = try {
        val f = File(ctx.filesDir, ARCHIVO_LETRAS)
        if (f.exists()) JSONObject(f.readText()) else JSONObject()
    } catch (e: Exception) { JSONObject() }

    /** lrc vacío = se buscó y no hay letra con tiempos (no se vuelve a buscar). */
    @Synchronized fun guardarLetraCarro(ctx: Context, archivo: String, lrc: String) {
        val o = letrasCarro(ctx)
        o.put(archivo, JSONObject().put("s", lrc).put("f", System.currentTimeMillis()))
        File(ctx.filesDir, ARCHIVO_LETRAS).writeText(o.toString())
        guardarPublico(ctx)
    }

    /** Varias letras de una vez (un solo guardado). */
    @Synchronized fun guardarLetrasCarro(ctx: Context, letras: Map<String, String>) {
        val o = letrasCarro(ctx); val f = System.currentTimeMillis()
        letras.forEach { (k, v) -> o.put(k, JSONObject().put("s", v).put("f", f)) }
        File(ctx.filesDir, ARCHIVO_LETRAS).writeText(o.toString())
        guardarPublico(ctx)
    }

    /** Archivos que ya tienen letra con tiempos, o que ya se buscaron. */
    fun conLetra(ctx: Context): Set<String> {
        val s = letrasCarro(ctx).keys().asSequence().toHashSet()
        val w = etiquetasWeb(ctx)
        w.keys().forEach { if (!w.optJSONObject(it)?.optString("letraSync").isNullOrBlank()) s.add(it) }
        return s
    }

    /** Copia del registro de cortes que sobrevive si se desinstala la app. */
    fun guardarRegistro(ctx: Context, texto: String) = escribirPublico(ctx, "uriRegistro", "registro_cortes.txt", texto.toByteArray(), "text/plain")

    fun guardarUltima(ctx: Context, mediaId: String, posMs: Long) {
        prefs(ctx).edit().putString("ultimaId", mediaId).putLong("ultimaPos", posMs).apply()
    }
    fun ultimaId(ctx: Context): String? = prefs(ctx).getString("ultimaId", null)
    fun ultimaPos(ctx: Context): Long = prefs(ctx).getLong("ultimaPos", 0L)

    // ---------- etiquetas del reproductor web (títulos, géneros, ritmo) ----------
    fun etiquetasWeb(ctx: Context): JSONObject = try {
        val f = File(ctx.filesDir, ARCHIVO_WEB)
        if (f.exists()) JSONObject(f.readText()).optJSONObject("etiquetas") ?: JSONObject() else JSONObject()
    } catch (e: Exception) { JSONObject() }

    /** Favoritas que marcaste con ❤ en el reproductor (nombres de archivo). */
    fun favoritasWeb(ctx: Context): Set<String> = try {
        val f = File(ctx.filesDir, ARCHIVO_WEB)
        val a = if (f.exists()) JSONObject(f.readText()).optJSONArray("favoritas") else null
        if (a == null) emptySet() else (0 until a.length()).map { a.optString(it) }.toSet()
    } catch (e: Exception) { emptySet() }

    private fun guardarWeb(ctx: Context, etiquetas: JSONObject, favoritas: org.json.JSONArray?) {
        val o = JSONObject().put("etiquetas", etiquetas)
        val fav = favoritas ?: try { JSONObject(File(ctx.filesDir, ARCHIVO_WEB).readText()).optJSONArray("favoritas") } catch (e: Exception) { null }
        if (fav != null) o.put("favoritas", fav)
        File(ctx.filesDir, ARCHIVO_WEB).writeText(o.toString())
    }

    /** Importa un respaldo (del reproductor web o de esta app). Devuelve cuántas canciones trae. */
    fun importar(ctx: Context, uri: Uri): Int {
        val texto = ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            ?: throw IllegalArgumentException("No se pudo leer el archivo")
        val json = JSONObject(texto)
        val etiquetas = json.optJSONObject("etiquetas") ?: throw IllegalArgumentException("No es un respaldo del reproductor")
        val previo = etiquetasWeb(ctx)
        // se juntan: lo nuevo manda, lo anterior se conserva
        val keys = etiquetas.keys()
        while (keys.hasNext()) { val k = keys.next(); previo.put(k, etiquetas.get(k)) }
        guardarWeb(ctx, previo, json.optJSONArray("favoritas"))
        json.optJSONObject("ajustesAndroid")?.let {
            prefs(ctx).edit().putBoolean("saltarSilencios", it.optBoolean("saltarSilencios", saltarSilencios(ctx)))
                .putInt("fundido", it.optInt("fundido", fundido(ctx)))
                .putBoolean("letraCarro", it.optBoolean("letraCarro", letraCarro(ctx)))
                .putBoolean("estereoCarro", it.optBoolean("estereoCarro", estereoCarro(ctx)))
                .putBoolean("livianoAuto", it.optBoolean("livianoAuto", livianoAuto(ctx)))
                .putBoolean("letrasCasa", it.optBoolean("letrasCasa", letrasCasa(ctx)))
                .putString("carpetaMusica", it.optString("carpetaMusica", carpetaMusica(ctx))).apply()
        }
        json.optJSONObject("letrasCarro")?.let { nuevas ->
            synchronized(this) {
                val o = letrasCarro(ctx)
                val ks = nuevas.keys()
                while (ks.hasNext()) { val k = ks.next(); if (!o.has(k)) o.put(k, nuevas.get(k)) }
                File(ctx.filesDir, ARCHIVO_LETRAS).writeText(o.toString())
            }
        }
        Biblioteca.sucia = true
        guardarPublico(ctx)
        return etiquetas.length()
    }

    private var ultimoPublicoWeb = 0L

    /** Llega desde el reproductor (pantalla principal) cada vez que cambia algo. */
    fun sincronizarWeb(ctx: Context, texto: String) {
        try {
            val json = JSONObject(texto)
            val etiquetas = json.optJSONObject("etiquetas") ?: JSONObject()
            val previo = etiquetasWeb(ctx)
            val keys = etiquetas.keys()
            while (keys.hasNext()) { val k = keys.next(); previo.put(k, etiquetas.get(k)) }
            guardarWeb(ctx, previo, json.optJSONArray("favoritas"))
            Biblioteca.sucia = true
            // copia automática en Descargas (máximo una vez por minuto)
            val ahora = System.currentTimeMillis()
            if (ahora - ultimoPublicoWeb > 60_000) {
                ultimoPublicoWeb = ahora
                escribirPublico(ctx, "uriPublicoWeb", "respaldo_reproductor_auto.json", texto.toByteArray())
            }
        } catch (e: Exception) {
        }
    }

    /** Botón 💾 del reproductor: archivo nuevo en Descargas/ReproductorJAT. */
    fun guardarEnDescargas(ctx: Context, nombre: String, texto: String, tipo: String = "application/json"): Boolean {
        if (Build.VERSION.SDK_INT < 29) return false
        return try {
            val v = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, nombre)
                put(MediaStore.Downloads.MIME_TYPE, tipo)
                put(MediaStore.Downloads.RELATIVE_PATH, "Download/ReproductorJAT")
            }
            val uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: return false
            ctx.contentResolver.openOutputStream(uri, "wt")?.use { it.write(texto.toByteArray()) }
            true
        } catch (e: Exception) { false }
    }

    private fun escribirPublico(ctx: Context, clave: String, nombre: String, datos: ByteArray, tipo: String = "application/json") {
        if (Build.VERSION.SDK_INT < 29) return
        try {
            val guardada = prefs(ctx).getString(clave, null)?.let { Uri.parse(it) }
            if (guardada != null) {
                try {
                    ctx.contentResolver.openOutputStream(guardada, "wt")?.use { it.write(datos) }
                    return
                } catch (e: Exception) { }
            }
            val v = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, nombre)
                put(MediaStore.Downloads.MIME_TYPE, tipo)
                put(MediaStore.Downloads.RELATIVE_PATH, "Download/ReproductorJAT")
            }
            val nueva = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: return
            ctx.contentResolver.openOutputStream(nueva, "wt")?.use { it.write(datos) }
            prefs(ctx).edit().putString(clave, nueva.toString()).apply()
        } catch (e: Exception) {
        }
    }

    fun contenido(ctx: Context): String = JSONObject()
        .put("app", "Reproductor JAT Android")
        .put("version", 1)
        .put("fecha", java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(java.util.Date()))
        .put("etiquetas", etiquetasWeb(ctx))
        .put("ajustesAndroid", JSONObject().put("saltarSilencios", saltarSilencios(ctx)).put("fundido", fundido(ctx)).put("letraCarro", letraCarro(ctx)).put("estereoCarro", estereoCarro(ctx)).put("carpetaMusica", carpetaMusica(ctx)).put("livianoAuto", livianoAuto(ctx)).put("letrasCasa", letrasCasa(ctx)))
        .put("letrasCarro", letrasCarro(ctx))
        .toString(2)

    fun exportar(ctx: Context, uri: Uri) {
        ctx.contentResolver.openOutputStream(uri, "wt")?.use { it.write(contenido(ctx).toByteArray()) }
    }

    /** Copia automática en Descargas/ReproductorJAT (queda aunque se desinstale la app). */
    fun guardarPublico(ctx: Context) {
        if (Build.VERSION.SDK_INT < 29) return
        try {
            val datos = contenido(ctx).toByteArray()
            val guardada = prefs(ctx).getString("uriPublico", null)?.let { Uri.parse(it) }
            if (guardada != null) {
                try {
                    ctx.contentResolver.openOutputStream(guardada, "wt")?.use { it.write(datos) }
                    return
                } catch (e: Exception) { /* la borraron: se crea otra */ }
            }
            val v = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, NOMBRE_PUBLICO)
                put(MediaStore.Downloads.MIME_TYPE, "application/json")
                put(MediaStore.Downloads.RELATIVE_PATH, "Download/ReproductorJAT")
            }
            val nueva = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: return
            ctx.contentResolver.openOutputStream(nueva, "wt")?.use { it.write(datos) }
            prefs(ctx).edit().putString("uriPublico", nueva.toString()).apply()
        } catch (e: Exception) {
        }
    }
}

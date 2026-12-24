package ec.jat.ocho

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata

class Cancion(val id: Long, val titulo: String, val artista: String, val album: Long, val nomAlbum: String, val carpeta: String, val archivo: String, bytes: Long) {
    /** Huella de la canción: la misma aunque cambie de carpeta. */
    val clave: String by lazy { java.security.MessageDigest.getInstance("SHA-1").digest("$archivo|$bytes".toByteArray()).take(6).joinToString("") { "%02x".format(it) } }

    fun item(): MediaItem = MediaItem.Builder().setMediaId(id.toString())
        .setUri(ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id).buildUpon().fragment(clave).build())
        .setMediaMetadata(MediaMetadata.Builder().setTitle(titulo).setArtist(artista)
            .setArtworkUri(ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), album)).build())
        .build()
}

object Musica {
    // audios de WhatsApp, notas de voz, grabadora y llamadas no son música
    private val VOZ = Regex("whatsapp|voice ?note|voicenote|recordings?|grabaci|sound_recorder|call_rec|notificaci|ringtone|alarms", RegexOption.IGNORE_CASE)
    private val ARCHIVO_VOZ = Regex("^(ptt|aud)-\\d{8}|\\.(opus|amr)$", RegexOption.IGNORE_CASE)

    fun leer(ctx: Context): List<Cancion> {
        val M = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val ruta = if (Build.VERSION.SDK_INT >= 29) MediaStore.Audio.Media.RELATIVE_PATH else MediaStore.Audio.Media.DATA
        val col = arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM_ID, MediaStore.Audio.Media.DISPLAY_NAME, ruta, MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.SIZE)
        val lista = ArrayList<Cancion>()
        ctx.contentResolver.query(M, col, "${MediaStore.Audio.Media.IS_MUSIC} != 0", null, "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE")?.use { c ->
            while (c.moveToNext()) {
                val archivo = c.getString(4) ?: ""
                var carpeta = c.getString(5) ?: ""
                carpeta = if (Build.VERSION.SDK_INT >= 29) carpeta.trimEnd('/') else carpeta.substringBeforeLast('/').substringAfter("/0/")
                if (VOZ.containsMatchIn(carpeta) || ARCHIVO_VOZ.containsMatchIn(archivo)) continue
                val art = c.getString(2).orEmpty()
                lista.add(Cancion(c.getLong(0), c.getString(1).orEmpty().ifBlank { archivo.substringBeforeLast('.') },
                    if (art == "<unknown>") "" else art, c.getLong(3),
                    c.getString(6).orEmpty().let { if (it == carpeta.substringAfterLast('/') || it == "<unknown>") "" else it }, carpeta.ifEmpty { "Carpeta principal" }, archivo, c.getLong(7)))
            }
        }
        return lista
    }
}

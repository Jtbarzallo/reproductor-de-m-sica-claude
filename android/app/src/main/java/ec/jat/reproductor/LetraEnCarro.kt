package ec.jat.reproductor

import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import java.util.concurrent.CopyOnWriteArraySet

/**
 * El reproductor tal como lo ve la radio: igual al de verdad, pero con la línea de la letra encima del título.
 * Antes la línea se escribía dentro de la lista de canciones, y cada frase le volvía a mandar la lista ENTERA a
 * la radio. Así solo viaja el texto que cambió, y el motor que suena ni se entera.
 */
class PlayerConLetra(p: Player) : ForwardingPlayer(p) {
    private val oyentes = CopyOnWriteArraySet<Player.Listener>()
    private var de: String? = null           // canción a la que pertenece el texto: al cambiar de canción ya no se ve
    private var linea: String? = null
    private var aviso: String? = null

    override fun addListener(l: Player.Listener) { oyentes.add(l); super.addListener(l) }
    override fun removeListener(l: Player.Listener) { oyentes.remove(l); super.removeListener(l) }

    override fun getMediaMetadata(): MediaMetadata {
        val m = super.getMediaMetadata()
        if (de == null || de != currentMediaItem?.mediaId) return m
        linea?.let { return m.buildUpon().setTitle(it).setDisplayTitle(it).setArtist(m.title).setSubtitle(m.title).build() }
        aviso?.let { return m.buildUpon().setArtist(it).setSubtitle(it).build() }
        return m
    }

    /** Línea en el renglón grande, o aviso debajo del título; los dos en null = la canción como siempre. */
    fun poner(cancion: String?, linea: String?, aviso: String?) {
        if (this.linea == linea && this.aviso == aviso && (de == cancion || (linea == null && aviso == null))) return
        de = cancion; this.linea = linea; this.aviso = aviso
        val m = mediaMetadata
        oyentes.forEach { it.onMediaMetadataChanged(m) }
    }
}

/**
 * Decide qué texto va en la radio. No lee archivos ni internet: eso lo hacen [cargar] y [buscar] en otro hilo.
 * REGLA: por cada canción se carga UNA vez; si no hay internet se espera cada vez más antes de reintentar.
 * (Antes, sin internet, se repetía 4 veces por segundo mientras durara la canción.)
 */
class LetraEnCarro(
    private val player: PlayerConLetra,
    private val activa: () -> Boolean,
    private val ahora: () -> Long,
    private val cargar: (id: String, listo: (Int, List<LetraCarro.Linea>) -> Unit) -> Unit,
    private val buscar: (id: String, listo: (Int) -> Unit) -> Unit,
) {
    private var de: String? = null
    private var vez = 0                      // las respuestas de una carga anterior se ignoran
    private var lineas: List<LetraCarro.Linea> = emptyList()
    private var idx = -1
    private var avisoHasta = 0L
    private var reintento = Long.MAX_VALUE
    private var espera = 0L

    fun paso() {
        val id = player.currentMediaItem?.mediaId ?: return
        if (!activa()) { if (de != null) { olvidar(); player.poner(null, null, null) }; return }
        if (de != id) { olvidar(); player.poner(null, null, null); de = id; espera = ESPERA; traer(id, true) }
        else if (ahora() >= reintento && player.isPlaying) traer(id, false)
        if (avisoHasta > 0 && ahora() > avisoHasta) { avisoHasta = 0; if (idx < 0) player.poner(null, null, null) }
        if (lineas.isEmpty() || !player.isPlaying) return
        val i = LetraCarro.indice(lineas, player.currentPosition + 300)
        if (i == idx) return
        idx = i
        if (i >= 0) { avisoHasta = 0; player.poner(id, lineas[i].texto, null) }
        else if (avisoHasta == 0L) player.poner(null, null, null)
    }

    fun olvidar() { vez++; de = null; lineas = emptyList(); idx = -1; avisoHasta = 0; reintento = Long.MAX_VALUE }

    fun avisar(texto: String, ms: Long = 6000) {
        avisoHasta = ahora() + ms; idx = -1
        player.poner(player.currentMediaItem?.mediaId, null, texto)
    }

    private fun traer(id: String, avisa: Boolean) {
        val v = ++vez
        reintento = Long.MAX_VALUE
        cargar(id) { r, l ->
            if (v != vez) return@cargar
            when (r) {
                LetraCarro.ENCONTRADA -> { lineas = l; idx = -1 }
                LetraCarro.NO_HAY -> if (avisa) avisar("🎤 Esta canción no tiene letra con tiempos")
                LetraCarro.SIN_CANCION -> if (avisa) avisar("🎤 No encuentro esta canción en el celular")
                else -> {                                    // nunca se buscó: se busca en internet
                    reintento = ahora() + espera; espera *= 2
                    if (avisa) avisar("🎤 Buscando la letra…", 15000)
                    buscar(id) { b ->
                        if (v != vez) return@buscar
                        when (b) {
                            LetraCarro.ENCONTRADA -> { avisoHasta = 1; traer(id, false) }
                            LetraCarro.NO_HAY -> { reintento = Long.MAX_VALUE; if (avisa) avisar("🎤 Esta canción no tiene letra con tiempos") }
                            else -> if (avisa) avisar("🎤 Sin internet: no pude buscar la letra")
                        }
                    }
                }
            }
        }
    }

    private companion object { const val ESPERA = 60_000L }
}

package ec.jat.reproductor

import android.app.PendingIntent
import android.content.Intent
import android.content.SharedPreferences
import android.database.ContentObserver
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.DefaultAudioTrackBufferSizeProvider
import androidx.media3.session.CommandButton
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

/** El "motor" que suena en el celular y que Android Auto muestra en la pantalla del carro. */
class PlaybackService : MediaLibraryService() {

    companion object {
        private var instancia: PlaybackService? = null
        /** Si el motor de Android Auto está sonando, se pausa (para que no suenen los dos). */
        fun pausarSiSuena() {
            val s = instancia ?: return
            if (s::player.isInitialized && s.player.isPlaying) s.player.pause()
        }
    }

    private var sesion: MediaLibrarySession? = null
    private lateinit var player: ExoPlayer
    private val main = Handler(Looper.getMainLooper())
    private val busquedas = HashMap<String, List<MediaItem>>()

    private val CMD_ALEATORIO = SessionCommand("jat.ALEATORIO", Bundle.EMPTY)
    private val CMD_REPETIR = SessionCommand("jat.REPETIR", Bundle.EMPTY)
    private val CMD_LETRA = SessionCommand("jat.LETRA", Bundle.EMPTY)

    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, k ->
        if (k == "saltarSilencios") player.skipSilenceEnabled = Respaldo.saltarSilencios(this)
    }

    // ------------------------------------------------------------------ fundido entre canciones
    // Cuando falta poco para que acabe la canción, un segundo reproductor ("ayudante") empieza la
    // siguiente en silencio. Durante el fundido la que termina BAJA poco a poco y la nueva SUBE poco a
    // poco hasta igualarse. Al final, el reproductor principal pasa a la canción nueva justo en el punto
    // donde va el ayudante, y el ayudante se apaga sin que se note.
    private lateinit var ayudante: ExoPlayer
    private enum class Fase { NADA, PREPARANDO, FUNDIENDO, TRASPASO }
    private var fase = Fase.NADA
    private var indiceNuevo = -1
    private var inicioFundido = 0L
    private var largoFundido = 0L
    private var inicioTraspaso = 0L
    private val PASO = 50L

    private val vigilante = object : Runnable {
        override fun run() {
            try { pasoFundido() } catch (e: Exception) { cancelarFundido() }
            try { pasoLetra() } catch (e: Exception) {
                try { avisoLetra("🎤 Error en la letra: " + (e.message ?: e.javaClass.simpleName).take(60)) } catch (_: Exception) {}
                letraDe = player.currentMediaItem?.mediaId     // no repetir el error a cada rato
            }
            main.postDelayed(this, if (fase == Fase.NADA) 250L else PASO)
        }
    }

    private fun pasoFundido() {
        val seg = Respaldo.fundido(this)
        when (fase) {
            Fase.NADA -> {
                if (seg <= 0 || !player.isPlaying || player.repeatMode == Player.REPEAT_MODE_ONE) return
                if (!player.hasNextMediaItem()) return
                val dur = player.duration
                if (dur == C.TIME_UNSET || dur < 20_000) return
                val falta = dur - player.currentPosition
                val quiero = seg * 1000L
                if (falta > quiero + 1500 || falta < 1500) return
                indiceNuevo = player.nextMediaItemIndex
                if (indiceNuevo == C.INDEX_UNSET) return
                ayudante.setMediaItem(player.getMediaItemAt(indiceNuevo))
                ayudante.volume = 0f
                ayudante.skipSilenceEnabled = player.skipSilenceEnabled
                ayudante.prepare()
                ayudante.playWhenReady = true
                fase = Fase.PREPARANDO
            }
            Fase.PREPARANDO -> {
                if (!player.isPlaying) { cancelarFundido(); return }
                if (ayudante.isPlaying) {
                    // el fundido dura lo elegido, pero termina antes de que se acabe la canción
                    val falta = player.duration - player.currentPosition
                    largoFundido = minOf(seg * 1000L, falta - 400).coerceAtLeast(1000L)
                    inicioFundido = System.currentTimeMillis()
                    fase = Fase.FUNDIENDO
                } else if (player.duration - player.currentPosition < 600) {
                    cancelarFundido()   // la siguiente no alcanzó a cargar: pasa normal
                }
            }
            Fase.FUNDIENDO -> {
                if (!player.isPlaying) { cancelarFundido(); return }
                val x = ((System.currentTimeMillis() - inicioFundido).toFloat() / largoFundido).coerceIn(0f, 1f)
                // curva de "potencia igual": el volumen total se mantiene parejo, sin bajón en el medio
                player.volume = Math.cos(x * Math.PI / 2).toFloat()
                ayudante.volume = Math.sin(x * Math.PI / 2).toFloat()
                if (x >= 1f) traspasar()
            }
            Fase.TRASPASO -> {
                // el principal ya está en la canción nueva (en silencio); cuando suena, se cambia en 0,4 s
                if (player.isPlaying && player.playbackState == Player.STATE_READY) {
                    val x = ((System.currentTimeMillis() - inicioTraspaso).toFloat() / 400f).coerceIn(0f, 1f)
                    player.volume = x
                    ayudante.volume = 1f - x
                    if (x >= 1f) terminarFundido()
                } else {
                    inicioTraspaso = System.currentTimeMillis()
                    if (!player.playWhenReady) cancelarFundido()
                }
            }
        }
    }

    // ------------------------------------------------------------------ letra en el carro
    // La línea que se canta se pone como "artista" de la canción que suena: así la radio / Android Auto
    // la muestra debajo del título. Se cambia solo el dato (misma canción, mismo archivo): el audio no se toca.
    private var letraDe: String? = null            // canción cuyas líneas están cargadas
    private var letraLineas: List<LetraCarro.Linea> = emptyList()
    private var letraIdx = -2
    private var letraItem: String? = null          // canción a la que se le cambió el dato
    private var letraOriginal: MediaMetadata? = null
    private var cambiandoLetra = false

    private var avisoHasta = 0L                    // hasta cuándo se ve un aviso (buscando, sin letra…)

    private fun pasoLetra() {
        if (fase != Fase.NADA) return                  // durante el fundido no se toca la cola
        val item = player.currentMediaItem ?: return
        if (letraItem != null && letraItem != item.mediaId) restaurarLetra()
        if (!Respaldo.letraCarro(this)) { if (letraItem != null) restaurarLetra(); letraDe = null; return }
        if (letraDe != item.mediaId) {
            letraDe = item.mediaId; letraIdx = -2; letraLineas = emptyList()
            val c = Biblioteca.cancionDe(this, item.mediaId)
            if (c == null) { avisoLetra("🎤 No encuentro esta canción en el celular"); return }
            val lrc = LetraCarro.guardada(this, c)
            when {
                lrc == null -> {                         // nunca se buscó: se busca ahora en internet
                    val id = item.mediaId
                    avisoLetra("🎤 Buscando la letra…", 15000)
                    LetraCarro.buscarEnFondo(this, c) { r ->
                        if (letraDe != id) return@buscarEnFondo
                        when (r) {
                            LetraCarro.ENCONTRADA -> { letraDe = null; avisoHasta = 0 }      // se vuelve a cargar
                            LetraCarro.NO_HAY -> avisoLetra("🎤 Esta canción no tiene letra con tiempos")
                            else -> { avisoLetra("🎤 Sin internet: no pude buscar la letra"); letraDe = null }
                        }
                    }
                }
                lrc.isBlank() -> avisoLetra("🎤 Esta canción no tiene letra con tiempos")
                else -> letraLineas = LetraCarro.parsear(lrc)
            }
        }
        if (letraLineas.isEmpty()) {
            // se acabó el tiempo del aviso: vuelve el artista de siempre
            if (avisoHasta > 0 && SystemClock.elapsedRealtime() > avisoHasta) { avisoHasta = 0; restaurarLetra() }
            return
        }
        if (!player.isPlaying) return
        val i = LetraCarro.indice(letraLineas, player.currentPosition + 300)
        if (i == letraIdx) return
        if (i < 0 && avisoHasta > SystemClock.elapsedRealtime()) return   // deja ver el aviso antes de que empiece la letra
        letraIdx = i; avisoHasta = 0
        val orig = if (letraItem == item.mediaId) letraOriginal ?: item.mediaMetadata else item.mediaMetadata
        // la línea va en el renglón del TÍTULO (letra grande en el carro); el nombre de la canción pasa abajo
        val md = if (i < 0) orig else orig.buildUpon()
            .setTitle(letraLineas[i].texto)
            .setDisplayTitle(letraLineas[i].texto)
            .setArtist(orig.title)
            .setSubtitle(orig.title)
            .build()
        cambiarDato(player.currentMediaItemIndex, item, md)
        letraItem = item.mediaId; letraOriginal = orig
    }

    /** Muestra un aviso corto debajo del título (en el carro y en la pantalla bloqueada). */
    private fun avisoLetra(texto: String, ms: Long = 6000) {
        val item = player.currentMediaItem ?: return
        val orig = if (letraItem == item.mediaId) letraOriginal ?: item.mediaMetadata else item.mediaMetadata
        cambiarDato(player.currentMediaItemIndex, item, orig.buildUpon().setArtist(texto).setSubtitle(texto).build())
        letraItem = item.mediaId; letraOriginal = orig
        avisoHasta = SystemClock.elapsedRealtime() + ms
        letraIdx = -2
    }

    /** La canción anterior vuelve a mostrar su artista de siempre (en la cola del carro). */
    private fun restaurarLetra() {
        avisoHasta = 0
        val id = letraItem; val orig = letraOriginal
        letraItem = null; letraOriginal = null; letraIdx = -2
        if (id == null || orig == null) return
        for (k in 0 until player.mediaItemCount) {
            val it = player.getMediaItemAt(k)
            if (it.mediaId == id) { cambiarDato(k, it, orig); return }
        }
    }

    private fun cambiarDato(indice: Int, item: MediaItem, md: MediaMetadata) {
        if (indice < 0 || indice >= player.mediaItemCount) return
        cambiandoLetra = true
        try { player.replaceMediaItem(indice, item.buildUpon().setMediaMetadata(md).build()) }
        finally { cambiandoLetra = false }
    }

    private fun traspasar() {
        fase = Fase.TRASPASO
        player.volume = 0f
        ayudante.volume = 1f
        player.seekTo(indiceNuevo, ayudante.currentPosition + 150)
        inicioTraspaso = System.currentTimeMillis()
    }

    private fun terminarFundido() {
        fase = Fase.NADA
        player.volume = 1f
        try { ayudante.stop(); ayudante.clearMediaItems() } catch (e: Exception) {}
        ayudante.volume = 0f
    }

    private var fallosSeguidos = 0
    private fun alFallar(e: PlaybackException) {
        cancelarFundido()
        Biblioteca.sucia = true                       // la lista puede estar vieja: se vuelve a leer
        fallosSeguidos++
        val n = player.mediaItemCount
        android.util.Log.w("ReproductorJAT", "No se pudo abrir: ${player.currentMediaItem?.mediaId} (${e.errorCodeName})", e)
        if (n == 0 || fallosSeguidos > minOf(n, 20)) return   // ninguna se puede abrir: no dar vueltas sin fin
        main.post {
            try {
                if (player.hasNextMediaItem()) player.seekToNextMediaItem()
                else player.seekTo(0, 0)
                player.prepare()
                player.play()
            } catch (_: Exception) {}
        }
    }

    private fun cancelarFundido() {
        if (fase == Fase.NADA) return
        fase = Fase.NADA
        player.volume = 1f
        try { ayudante.stop(); ayudante.clearMediaItems() } catch (e: Exception) {}
    }

    // Si aparece música nueva en el celular, el menú se actualiza solo
    private val observador = object : ContentObserver(main) {
        override fun onChange(selfChange: Boolean) {
            Biblioteca.sucia = true
            main.removeCallbacks(avisarCambios)
            main.postDelayed(avisarCambios, 3000)
        }
    }
    private val avisarCambios = Runnable {
        val s = sesion ?: return@Runnable
        (listOf(Biblioteca.RAIZ) + (Biblioteca.CATEGORIAS.keys + Biblioteca.SUBCATEGORIAS.keys).map { "cat:$it" })
            .forEach { s.notifyChildrenChanged(it, Int.MAX_VALUE, null) }
    }

    /** El sonido pasa por el estéreo ampliado antes de salir (se prende/apaga en Ajustes). */
    private fun conEstereo() = object : DefaultRenderersFactory(this) {
        override fun buildAudioSink(ctx: android.content.Context, flotante: Boolean, params: Boolean): AudioSink =
            DefaultAudioSink.Builder(ctx)
                .setAudioProcessors(arrayOf(EstereoAmplio()))
                .setEnableFloatOutput(false)
                .setEnableAudioTrackPlaybackParams(params)
                .setAudioTrackBufferSizeProvider(     // misma reserva que en la pantalla principal
                    DefaultAudioTrackBufferSizeProvider.Builder()
                        .setMinPcmBufferDurationUs(500_000).setMaxPcmBufferDurationUs(1_000_000).build()
                )
                .build()
    }

    override fun onCreate() {
        super.onCreate()
        EstereoAmplio.activo = Respaldo.estereoCarro(this)
        instancia = this
        player = ExoPlayer.Builder(this, conEstereo())
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        player.skipSilenceEnabled = Respaldo.saltarSilencios(this)
        // segundo reproductor solo para el fundido (no pide el audio del carro, va mezclado con el principal)
        ayudante = ExoPlayer.Builder(this, conEstereo())
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                false
            )
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        ayudante.volume = 0f
        Diario.vigilar(this, player, "carro")
        main.post(vigilante)
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                // cambio del dato de la letra (misma canción): no es un cambio de canción
                if (cambiandoLetra || (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED && mediaItem?.mediaId == letraItem)) return
                mediaItem?.let { Respaldo.guardarUltima(this@PlaybackService, it.mediaId, 0) }
                // si cambia de canción por otra razón (botón siguiente, elegir otra), se corta el fundido
                if (fase == Fase.FUNDIENDO || fase == Fase.PREPARANDO) {
                    if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && player.currentMediaItemIndex == indiceNuevo) traspasar()
                    else cancelarFundido()
                }
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (!isPlaying) guardarPosicion()
                else {
                    MainActivity.orden("pausa")   // si suena en el carro, se calla la pantalla principal
                    WebService.detener(this@PlaybackService)   // y se quita su sesión, para que el carro use esta (con la lista de música)
                }
            }
            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) { actualizarBotones() }
            override fun onRepeatModeChanged(repeatMode: Int) { actualizarBotones() }
            override fun onPlaybackStateChanged(state: Int) { if (state == Player.STATE_READY) fallosSeguidos = 0 }
            // "Source error": la canción no se pudo abrir (borrada, movida, dañada o formato raro).
            // Antes el reproductor se quedaba parado con el aviso; ahora salta sola a la siguiente.
            override fun onPlayerError(error: PlaybackException) { alFallar(error) }
        })
        ayudante.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) { cancelarFundido() }   // la siguiente falló: pasa normal
        })
        getSharedPreferences("reproductor", MODE_PRIVATE).registerOnSharedPreferenceChangeListener(prefsListener)

        val abrir = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        sesion = MediaLibrarySession.Builder(this, player, Callback())
            .setSessionActivity(abrir)
            .setCustomLayout(botones())
            .build()

        try {
            contentResolver.registerContentObserver(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true, observador)
        } catch (e: Exception) {}
    }

    private fun guardarPosicion() {
        val item = player.currentMediaItem ?: return
        Respaldo.guardarUltima(this, item.mediaId, player.currentPosition)
    }

    private fun botones(): ImmutableList<CommandButton> = ImmutableList.of(
        CommandButton.Builder()     // 🎤 encender / apagar la letra en la pantalla del carro
            .setDisplayName(if (Respaldo.letraCarro(this)) "Letra: sí" else "Letra: no")
            .setIconResId(if (Respaldo.letraCarro(this)) R.drawable.ic_letra else R.drawable.ic_letra_off)
            .setSessionCommand(CMD_LETRA)
            .build(),
        CommandButton.Builder()
            .setDisplayName(if (::player.isInitialized && player.shuffleModeEnabled) "Aleatorio: sí" else "Aleatorio: no")
            .setIconResId(R.drawable.ic_aleatorio)
            .setSessionCommand(CMD_ALEATORIO)
            .build(),
        CommandButton.Builder()
            .setDisplayName(
                if (::player.isInitialized) when (player.repeatMode) {
                    Player.REPEAT_MODE_ALL -> "Repetir: todo"
                    Player.REPEAT_MODE_ONE -> "Repetir: una"
                    else -> "Repetir: no"
                } else "Repetir: no"
            )
            .setIconResId(R.drawable.ic_repetir)
            .setSessionCommand(CMD_REPETIR)
            .build(),
    )

    private fun actualizarBotones() { sesion?.setCustomLayout(botones()) }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = sesion

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = sesion?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        if (instancia === this) instancia = null
        guardarPosicion()
        try { contentResolver.unregisterContentObserver(observador) } catch (e: Exception) {}
        getSharedPreferences("reproductor", MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(prefsListener)
        main.removeCallbacks(vigilante)
        try { ayudante.release() } catch (e: Exception) {}
        sesion?.run {
            player.release()
            release()
        }
        sesion = null
        super.onDestroy()
    }

    // ------------------------------------------------------------------ menú y órdenes

    private inner class Callback : MediaLibrarySession.Callback {

        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
            // Al conectar el carro: si la música está sonando en el celular, sigue en Android Auto
            // con la misma canción y en el mismo punto.
            if (esCarro(controller)) {
                WebService.enCarro = true
                val sonaba = WebService.estaSonando()
                main.post {
                    if (sonaba) pasarAlCarro()
                    // la sesión de la pantalla principal no tiene lista de música: se apaga para que Android Auto
                    // muestre la de este servicio (donde sí se puede escoger música)
                    WebService.detener(this@PlaybackService)
                }
            }
            val comandos = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon()
                .add(CMD_ALEATORIO).add(CMD_REPETIR).add(CMD_LETRA).build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(comandos)
                .setCustomLayout(botones())
                .build()
        }

        override fun onDisconnected(session: MediaSession, controller: MediaSession.ControllerInfo) {
            if (esCarro(controller)) WebService.enCarro = false
        }

        override fun onCustomCommand(
            session: MediaSession, controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand, args: Bundle
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                CMD_ALEATORIO.customAction -> player.shuffleModeEnabled = !player.shuffleModeEnabled
                CMD_REPETIR.customAction -> player.repeatMode = when (player.repeatMode) {
                    Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                    Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                    else -> Player.REPEAT_MODE_OFF
                }
                CMD_LETRA.customAction -> {
                    val on = !Respaldo.letraCarro(this@PlaybackService)
                    Respaldo.setLetraCarro(this@PlaybackService, on)
                    letraDe = null; letraIdx = -2
                    if (on) avisoLetra("🎤 Letra encendida", 3000) else restaurarLetra()
                }
            }
            actualizarBotones()
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        override fun onGetLibraryRoot(
            session: MediaLibrarySession, browser: MediaSession.ControllerInfo, params: LibraryParams?
        ): ListenableFuture<LibraryResult<MediaItem>> =
            if (params?.isRecent == true)    // Android Auto pide "lo último que sonó" para su tarjeta de seguir escuchando
                Futures.immediateFuture(LibraryResult.ofItem(Biblioteca.item(this@PlaybackService, Biblioteca.RECIENTES)!!, params))
            else Futures.immediateFuture(LibraryResult.ofItem(Biblioteca.item(this@PlaybackService, Biblioteca.RAIZ)!!, estiloLista()))

        override fun onGetItem(
            session: MediaLibrarySession, browser: MediaSession.ControllerInfo, mediaId: String
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val item = Biblioteca.item(this@PlaybackService, mediaId)
            return Futures.immediateFuture(
                if (item != null) LibraryResult.ofItem(item, null) else LibraryResult.ofError(LibraryResult.RESULT_ERROR_BAD_VALUE)
            )
        }

        override fun onGetChildren(
            session: MediaLibrarySession, browser: MediaSession.ControllerInfo,
            parentId: String, page: Int, pageSize: Int, params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            val todos = Biblioteca.hijos(this@PlaybackService, parentId)
            return Futures.immediateFuture(LibraryResult.ofItemList(pagina(todos, page, pageSize), params))
        }

        override fun onSearch(
            session: MediaLibrarySession, browser: MediaSession.ControllerInfo, query: String, params: LibraryParams?
        ): ListenableFuture<LibraryResult<Void>> {
            val r = Biblioteca.buscar(this@PlaybackService, query).map { Biblioteca.itemCancion(it, "todas") }
            busquedas[query] = r
            session.notifySearchResultChanged(browser, query, r.size, params)
            return Futures.immediateFuture(LibraryResult.ofVoid())
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession, browser: MediaSession.ControllerInfo,
            query: String, page: Int, pageSize: Int, params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            val r = busquedas[query] ?: Biblioteca.buscar(this@PlaybackService, query).map { Biblioteca.itemCancion(it, "todas") }
            return Futures.immediateFuture(LibraryResult.ofItemList(pagina(r, page, pageSize), params))
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: MutableList<MediaItem>
        ): ListenableFuture<MutableList<MediaItem>> {
            val salida = mutableListOf<MediaItem>()
            mediaItems.forEach { mi ->
                val r = Biblioteca.resolver(this@PlaybackService, mi.mediaId)
                if (r != null) salida.add(r.first[r.second])
                else if (mi.localConfiguration != null) salida.add(mi)
            }
            return Futures.immediateFuture(salida)
        }

        override fun onSetMediaItems(
            mediaSession: MediaSession, controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>, startIndex: Int, startPositionMs: Long
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val ctx = this@PlaybackService
            // Pedido por voz: "Ok Google, pon salsa en Reproductor JAT"
            if (mediaItems.size == 1) {
                val consulta = mediaItems[0].requestMetadata.searchQuery
                if (consulta != null) {
                    var lista = Biblioteca.buscar(ctx, consulta)
                    if (lista.isEmpty()) lista = Biblioteca.canciones(ctx)
                    val items = lista.map { Biblioteca.itemCancion(it, "todas") }
                    return Futures.immediateFuture(MediaSession.MediaItemsWithStartPosition(items, 0, C.TIME_UNSET))
                }
                // Tocar una canción: suena su grupo entero desde esa canción
                val r = Biblioteca.resolver(ctx, mediaItems[0].mediaId)
                if (r != null) {
                    player.shuffleModeEnabled = r.third || player.shuffleModeEnabled && mediaItems[0].mediaId.startsWith("song:")
                    return Futures.immediateFuture(
                        MediaSession.MediaItemsWithStartPosition(r.first, r.second, if (startPositionMs > 0) startPositionMs else C.TIME_UNSET)
                    )
                }
            }
            val salida = mediaItems.mapNotNull { mi ->
                Biblioteca.resolver(ctx, mi.mediaId)?.let { it.first[it.second] } ?: mi.takeIf { it.localConfiguration != null }
            }
            return Futures.immediateFuture(MediaSession.MediaItemsWithStartPosition(salida, startIndex.coerceIn(0, maxOf(0, salida.size - 1)), startPositionMs))
        }

        // Al subir al carro o tocar ▶ en el auricular: sigue donde te quedaste
        override fun onPlaybackResumption(
            mediaSession: MediaSession, controller: MediaSession.ControllerInfo
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val ctx = this@PlaybackService
            val id = Respaldo.ultimaId(ctx)
            val r = id?.let { Biblioteca.resolver(ctx, it) } ?: Biblioteca.resolver(ctx, Biblioteca.idTodoContexto("aleatorio"))
            return if (r == null) Futures.immediateFuture(MediaSession.MediaItemsWithStartPosition(emptyList(), 0, 0))
            else Futures.immediateFuture(
                MediaSession.MediaItemsWithStartPosition(r.first, r.second, if (id != null) Respaldo.ultimaPos(ctx) else 0L)
            )
        }
    }

    /** Pide a Android Auto que muestre las carpetas y canciones como lista (con su carátula). */
    private fun estiloLista(): LibraryParams = LibraryParams.Builder().setExtras(Bundle().apply {
        putBoolean("android.media.browse.CONTENT_STYLE_SUPPORTED", true)
        putInt("android.media.browse.CONTENT_STYLE_BROWSABLE_HINT", 1)
        putInt("android.media.browse.CONTENT_STYLE_PLAYABLE_HINT", 1)
        putBoolean("android.media.browse.SEARCH_SUPPORTED", true)
    }).build()

    private fun esCarro(c: MediaSession.ControllerInfo) =
        c.packageName.contains("gearhead") || c.packageName.contains("android.car") || c.packageName.contains("automotive")

    private var ultimoPase = 0L
    private fun pasarAlCarro() {
        val ahora = SystemClock.elapsedRealtime()
        if (ahora - ultimoPase < 5000 || player.isPlaying) return
        ultimoPase = ahora
        val id = Respaldo.ultimaId(this) ?: return
        val r = try { Biblioteca.resolver(this, id) } catch (e: Exception) { null } ?: return
        MainActivity.orden("pausa")
        player.setMediaItems(r.first, r.second, Respaldo.ultimaPos(this))
        player.prepare()
        player.play()
    }

    private fun pagina(todos: List<MediaItem>, page: Int, pageSize: Int): ImmutableList<MediaItem> {
        if (pageSize <= 0 || pageSize == Int.MAX_VALUE) return ImmutableList.copyOf(todos)
        val desde = page.toLong() * pageSize
        if (desde >= todos.size) return ImmutableList.of()
        val hasta = minOf(todos.size.toLong(), desde + pageSize).toInt()
        return ImmutableList.copyOf(todos.subList(desde.toInt(), hasta))
    }
}

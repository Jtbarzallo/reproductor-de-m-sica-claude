package ec.jat.reproductor

import android.content.ContentUris
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.DefaultAudioTrackBufferSizeProvider
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import org.json.JSONObject
import java.nio.ByteBuffer

/**
 * Motor de música nativo para la pantalla principal (como las demás apps de música).
 * Antes sonaba dentro de la página web, con una reserva de sonido muy corta, y se cortaba cuando el
 * celular se ocupaba. Aquí hay al menos medio segundo de reserva y no depende de la página, que solo manda órdenes.
 * Todo corre en el hilo principal.
 */
object MotorNativo {
    private val main = Handler(Looper.getMainLooper())
    private var player: ExoPlayer? = null       // el que suena
    private var sale: ExoPlayer? = null         // modo DJ: la canción que se va, bajando poco a poco
    private var vol = 1f
    private var orEst = floatArrayOf(1f, 1f, 0f, 0f, 1f); private var orEq = FloatArray(5); private var or8 = 0f
    private val efectosDe = HashMap<ExoPlayer, Efectos>()
    private val MUSICA = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build()
    private var num = 0              // número de carga: la página ignora avisos de una canción anterior
    private var avisada = false      // ya se dijo que la canción cargó

    private class Proceso(private val efectos: Efectos) : BaseAudioProcessor() {
        private var canales = 2
        private var buf = FloatArray(0)
        override fun onConfigure(f: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
            if (f.encoding != C.ENCODING_PCM_16BIT || f.channelCount !in 1..2) return AudioProcessor.AudioFormat.NOT_SET
            canales = f.channelCount
            return AudioProcessor.AudioFormat(f.sampleRate, 2, C.ENCODING_PCM_16BIT)   // mono → los dos lados
        }
        override fun onFlush() { if (inputAudioFormat.sampleRate > 0) efectos.frecuencia(inputAudioFormat.sampleRate) }
        override fun queueInput(entrada: ByteBuffer) {
            val n = entrada.remaining() / (2 * canales)
            if (n == 0) return
            val salida = replaceOutputBuffer(n * 4)
            if (!efectos.activo() || Liviano.activo()) {
                if (canales == 2) salida.put(entrada)
                else repeat(n) { val v = entrada.short; salida.putShort(v); salida.putShort(v) }
            } else {
                if (buf.size < n * 2) buf = FloatArray(n * 2)
                for (i in 0 until n) {
                    val l = entrada.short / 32768f
                    buf[2 * i] = l; buf[2 * i + 1] = if (canales == 2) entrada.short / 32768f else l
                }
                efectos.procesar(buf, n * 2)
                for (i in 0 until n * 2) salida.putShort((buf[i] * 32767f).coerceIn(-32768f, 32767f).toInt().toShort())
            }
            salida.flip()
        }
    }

    private fun crear(ctx: Context): ExoPlayer {
        player?.let { return it }
        return nuevo(ctx, true).also { player = it }
    }

    private fun nuevo(ctx: Context, foco: Boolean): ExoPlayer {
        val app = ctx.applicationContext
        val efectos = Efectos().apply { poner(orEst, orEq); ocho(or8) }
        val fabrica = object : DefaultRenderersFactory(app) {
            override fun buildAudioSink(c: Context, flotante: Boolean, params: Boolean): AudioSink =
                DefaultAudioSink.Builder(c)
                    .setAudioProcessors(arrayOf(Proceso(efectos)))
                    .setEnableFloatOutput(false)
                    .setEnableAudioTrackPlaybackParams(params)
                    .setAudioTrackBufferSizeProvider(
                        DefaultAudioTrackBufferSizeProvider.Builder()
                            .setMinPcmBufferDurationUs(500_000).setMaxPcmBufferDurationUs(1_000_000).build()
                    )
                    .build()
        }
        val p = ExoPlayer.Builder(app, fabrica)
            .setMediaSourceFactory(DefaultMediaSourceFactory(app, DefaultExtractorsFactory().setConstantBitrateSeekingEnabled(true)))
            .setAudioAttributes(MUSICA, foco)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        p.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(estado: Int) {
                if (p !== player) return            // la canción que se va ya no avisa
                if (estado == Player.STATE_READY && !avisada) { avisada = true; avisar("lista") }
                else if (estado == Player.STATE_ENDED) avisar("fin")
                else avisar("pos")
            }
            override fun onPlayWhenReadyChanged(si: Boolean, razon: Int) {
                if (p !== player) return
                if (!si) main.post { if (player?.playWhenReady == false) finFundido() }   // llamada o audífonos fuera: se callan las dos
                avisar(if (si) "suena" else "pausa")
            }
            override fun onIsPlayingChanged(si: Boolean) {
                if (p !== player) return
                suena = si
                avisar("pos")
                main.removeCallbacks(reloj)
                if (si) main.postDelayed(reloj, 250)
            }
            override fun onPlayerError(e: PlaybackException) {
                if (p !== player) return
                android.util.Log.w("ReproductorJAT", "Motor nativo: ${e.errorCodeName}", e)
                avisar("error")
            }
        })
        efectosDe[p] = efectos
        Diario.vigilar(app, p, "nativo", { "fundido ${if (sale != null) "sí" else "no"}" }, { if (p === player) corte(app) })
        return p
    }

    @Volatile var suena = false; private set
    fun detalle(): String = player?.let {
        "${if (it.isPlaying) "sonando" else "sin sonar"}, seg ${it.currentPosition / 1000}, reserva ${it.totalBufferedDuration} ms, mezcla ${if (sale != null) "sí" else "no"}"
    } ?: "apagado"

    fun corte(ctx: Context) {
        if (Liviano.corte(ctx)) { finFundido(); MainActivity.js("window.toast&&toast('🪶 Modo liviano: hubo cortes, se apagan los efectos 30 minutos',5000)") }
    }

    // ---- Vigilante: si la canción se queda quieta 3 s, se reanuda sola en el mismo punto
    private val guardia = Vigilante()
    private var app: Context? = null
    private val ronda = object : Runnable {
        override fun run() {
            val p = player ?: return
            val ctx = app ?: return
            val debe = p.playWhenReady && p.playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE &&
                (p.playbackState == Player.STATE_READY || p.playbackState == Player.STATE_BUFFERING)
            val a = guardia.paso(SystemClock.elapsedRealtime(), debe, "$num", p.currentPosition)
            if (a != Vigilante.Accion.NADA) {
                Diario.anotar(ctx, "🛟 COLGADA 3 s en el celular: ${a.name.lowercase()} · ${detalle()}")
                finFundido()
                val pos = p.currentPosition
                when (a) {
                    Vigilante.Accion.RETOMAR -> p.seekTo(pos)
                    Vigilante.Accion.REABRIR -> { p.stop(); p.seekTo(pos); p.prepare(); p.play() }
                    else -> avisar("fin")                 // la página pasa a la siguiente
                }
                corte(ctx)
            }
            if (p.playWhenReady) main.postDelayed(this, 500)
        }
    }
    private fun vigilar() { main.removeCallbacks(ronda); main.post(ronda) }

    // ---- La siguiente canción queda abierta antes de que acabe la actual: al terminar, suena de inmediato
    private var lista: ExoPlayer? = null
    private var listaMid = 0L
    private var listaPos = 0L
    private fun soltarLista() { lista?.let { efectosDe.remove(it); it.release() }; lista = null; listaMid = 0L }
    private fun alistar(ctx: Context, o: JSONObject) {
        soltarLista()
        val n = nuevo(ctx, false)
        listaMid = o.getLong("mid"); listaPos = (o.optDouble("pos", 0.0) * 1000).toLong()
        n.setMediaItem(cancion(o), listaPos); n.prepare()
        lista = n
    }
    /** Si la canción pedida es la que ya estaba lista, se usa esa. */
    private fun usarLista(o: JSONObject): Boolean {
        val n = lista ?: return false
        if (n.playerError != null || o.getLong("mid") != listaMid || (o.optDouble("pos", 0.0) * 1000).toLong() != listaPos) { soltarLista(); return false }
        val v = player
        lista = null; listaMid = 0L; player = n
        num = o.getInt("n"); avisada = false
        vol = o.optDouble("vol", 1.0).toFloat(); n.volume = vol
        v?.let { efectosDe.remove(it); it.release() }
        n.setAudioAttributes(MUSICA, true)
        if (n.playbackState == Player.STATE_READY) main.post { if (n === player && !avisada) { avisada = true; avisar("lista") } }
        return true
    }

    // ---- Modo DJ: la nueva SUBE mientras la que termina BAJA, cada una con su propio motor
    private var largo = 0L
    private var t0 = 0L
    private val fundido = object : Runnable {
        override fun run() {
            val n = player; val v = sale
            if (n == null || v == null) return
            if (t0 == 0L && n.isPlaying) t0 = SystemClock.elapsedRealtime()      // empieza cuando la nueva ya suena
            val x = if (t0 == 0L) 0f else ((SystemClock.elapsedRealtime() - t0).toFloat() / largo).coerceIn(0f, 1f)
            n.volume = vol * Math.sin(x * Math.PI / 2).toFloat()
            v.volume = vol * Math.cos(x * Math.PI / 2).toFloat()
            if (x >= 1f) finFundido() else main.postDelayed(this, 40)
        }
    }

    private fun finFundido() {
        main.removeCallbacks(fundido)
        sale?.let { efectosDe.remove(it); it.release() }
        sale = null
        player?.volume = vol
    }

    private fun cruzar(ctx: Context, o: JSONObject) {
        finFundido(); soltarLista()
        val v = crear(ctx)
        v.setAudioAttributes(MUSICA, false)        // el permiso de sonar pasa a la nueva sin callar a la que se va
        val n = nuevo(ctx, true)
        sale = v; player = n
        num = o.getInt("n"); avisada = false
        largo = (o.getDouble("seg") * 1000).toLong().coerceAtLeast(500); t0 = 0L
        n.volume = 0f
        n.setMediaItem(cancion(o), (o.optDouble("pos", 0.0) * 1000).toLong())
        n.prepare(); n.play()
        main.post(fundido); vigilar()
    }

    private fun cancion(o: JSONObject) =
        MediaItem.fromUri(ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, o.getLong("mid")))

    private val reloj = object : Runnable {
        override fun run() {
            if (player?.isPlaying != true) return
            avisar("pos")
            main.postDelayed(this, 250)
        }
    }

    /** Le cuenta a la página qué pasó: (evento, número de carga, segundo, duración, ¿avanza ahora?) */
    private fun avisar(ev: String) {
        val p = player ?: return
        val dur = if (p.duration == C.TIME_UNSET) 0.0 else p.duration / 1000.0
        MainActivity.js("window.natEv&&natEv('$ev',$num,${p.currentPosition / 1000.0},$dur,${p.isPlaying})")
    }

    fun orden(ctx: Context, j: String) {
        val o = JSONObject(j)
        app = ctx.applicationContext
        when (o.getString("o")) {
            "cruzar" -> cruzar(ctx, o)
            "alista" -> alistar(ctx, o)
            "cargar" -> {
                finFundido()
                if (usarLista(o)) return
                val p = crear(ctx)
                p.playWhenReady = false; p.stop()
                num = o.getInt("n"); avisada = false
                p.playbackParameters = PlaybackParameters(1f)
                vol = o.optDouble("vol", 1.0).toFloat(); p.volume = vol
                p.setMediaItem(cancion(o), (o.optDouble("pos", 0.0) * 1000).toLong())
                p.prepare()
            }
            "tocar" -> player?.let {
                PlaybackService.pausarSiSuena()                 // que no suenen los dos motores a la vez
                if (it.playbackState == Player.STATE_ENDED) it.seekTo(0)
                it.play(); vigilar()
            }
            "pausa" -> { finFundido(); player?.pause() }
            "ir" -> { finFundido(); player?.seekTo((o.getDouble("pos") * 1000).toLong()) }
            "vol" -> { vol = o.getDouble("vol").toFloat(); if (sale == null) player?.volume = vol }
            "vel" -> player?.playbackParameters = PlaybackParameters(o.getDouble("vel").toFloat().coerceIn(0.25f, 4f))
            "quitar" -> player?.let { finFundido(); soltarLista(); suena = false; num = -1; it.playWhenReady = false; it.stop(); it.clearMediaItems() }
            "efectos" -> {
                fun lista(k: String) = o.getJSONArray(k).let { a -> FloatArray(5) { a.getDouble(it).toFloat() } }
                orEst = lista("est"); orEq = lista("eq"); or8 = o.optDouble("ocho", 0.0).toFloat()
                efectosDe.values.forEach { it.poner(orEst, orEq); it.ocho(or8) }
            }
        }
    }

    fun soltar() { main.removeCallbacks(reloj); main.removeCallbacks(ronda); finFundido(); soltarLista(); suena = false; player?.release(); player = null; efectosDe.clear() }
}

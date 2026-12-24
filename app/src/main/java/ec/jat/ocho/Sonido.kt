package ec.jat.ocho

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.DefaultAudioTrackBufferSizeProvider
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import java.nio.ByteBuffer

/** El reproductor nativo de Android con el motor 8D en medio. Todo se usa desde el hilo principal. */
object Sonido {
    /** Reserva fija de sonido: suficiente para que no se corte, y el dibujo sabe cuánto esperar. */
    const val RESERVA = 0.5f
    val motor = Motor8D()
    @Volatile var sonando = false; private set
    var cortes = 0; private set
    private var player: ExoPlayer? = null

    private class Proceso : BaseAudioProcessor() {
        private var canales = 2
        private var buf = FloatArray(0); private var seis = FloatArray(0)
        override fun onConfigure(f: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
            if (f.encoding != C.ENCODING_PCM_16BIT || (f.channelCount !in 1..2 && f.channelCount != 6)) return AudioProcessor.AudioFormat.NOT_SET
            canales = f.channelCount; android.util.Log.i("JAT8D", "pistas de sonido: $canales")
            return AudioProcessor.AudioFormat(f.sampleRate, 2, C.ENCODING_PCM_16BIT)      // mono → los dos lados
        }
        override fun onFlush() { if (inputAudioFormat.sampleRate > 0) motor.frecuencia(inputAudioFormat.sampleRate) }
        override fun queueInput(entrada: ByteBuffer) {
            val n = entrada.remaining() / (2 * canales)
            if (n == 0) return
            val sal = replaceOutputBuffer(n * 4)
            if (buf.size < n * 2) buf = FloatArray(n * 2)
            if (canales == 6) {                                    // canción separada: voz, bajo, batería, teclado, guitarra, otros
                if (seis.size < n * 6) seis = FloatArray(n * 6)
                for (i in 0 until n * 6) seis[i] = entrada.short / 32768f
                motor.procesarPistas(seis, buf, n)
            } else {
            for (i in 0 until n) {
                val l = entrada.short / 32768f
                buf[2 * i] = l; buf[2 * i + 1] = if (canales == 2) entrada.short / 32768f else l
            }
            if (motor.activo()) motor.procesar(buf, n * 2)
            }
            for (i in 0 until n * 2) sal.putShort((buf[i] * 32768f).coerceIn(-32768f, 32767f).toInt().toShort())
            sal.flip()
        }
    }

    fun jugador(ctx: Context): ExoPlayer = player ?: crear(ctx.applicationContext).also { player = it }
    fun jugadorSiHay() = player

    private fun crear(app: Context): ExoPlayer {
        val us = (RESERVA * 1_000_000).toInt()
        val fabrica = object : DefaultRenderersFactory(app) {
            override fun buildAudioSink(c: Context, flotante: Boolean, params: Boolean): AudioSink =
                DefaultAudioSink.Builder(c).setAudioProcessors(arrayOf(Proceso())).setEnableFloatOutput(false)
                    .setAudioTrackBufferSizeProvider(DefaultAudioTrackBufferSizeProvider.Builder()
                        .setMinPcmBufferDurationUs(us).setMaxPcmBufferDurationUs(us).build())
                    .build()
        }
        val p = ExoPlayer.Builder(app, fabrica)
            .setMediaSourceFactory(DefaultMediaSourceFactory(Pistas.Fuente.Fabrica(app), DefaultExtractorsFactory().setConstantBitrateSeekingEnabled(true)))
            .setLoadControl(androidx.media3.exoplayer.DefaultLoadControl.Builder().setBufferDurationsMs(12_000, 20_000, 500, 1000).build())
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
            .setHandleAudioBecomingNoisy(true)          // si se salen los audífonos, pausa
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        p.repeatMode = if (Ajustes.ver(app, "repetir") == 2) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_ALL
        p.shuffleModeEnabled = Ajustes.ver(app, "aleatorio") == 1
        var malas = 0
        p.addAnalyticsListener(object : AnalyticsListener {
            override fun onAudioUnderrun(e: AnalyticsListener.EventTime, tam: Int, ms: Long, desde: Long) {
                cortes++; android.util.Log.w("JAT8D", "CORTE $desde ms")
            }
        })
        p.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(s: Int) { if (s == Player.STATE_READY) malas = 0 }
            override fun onIsPlayingChanged(si: Boolean) { sonando = si; if (!si) Ajustes.guardarUltima(app, p) }
            override fun onPlayerError(e: PlaybackException) {        // canción dañada: pasa a la siguiente
                android.util.Log.w("JAT8D", "No se pudo abrir: ${e.errorCodeName}")
                if (++malas <= 5 && p.hasNextMediaItem()) { p.seekToNextMediaItem(); p.prepare() }
            }
        })
        return p
    }

    /** Vuelve a abrir la canción en el mismo segundo, para pasar entre la original y la separada. */
    fun reabrir() { player?.let { if (it.mediaItemCount > 0 && it.playbackState != Player.STATE_IDLE) { it.stop(); it.prepare() } } }

    fun soltar() { sonando = false; player?.release(); player = null }
}

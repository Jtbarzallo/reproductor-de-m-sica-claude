package ec.jat.reproductor

import android.content.ContentUris
import android.content.Context
import android.os.Handler
import android.os.Looper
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
    private val efectos = Efectos()
    private var player: ExoPlayer? = null
    private var num = 0              // número de carga: la página ignora avisos de una canción anterior
    private var avisada = false      // ya se dijo que la canción cargó

    private class Proceso : BaseAudioProcessor() {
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
            if (!efectos.activo()) {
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
        val app = ctx.applicationContext
        val fabrica = object : DefaultRenderersFactory(app) {
            override fun buildAudioSink(c: Context, flotante: Boolean, params: Boolean): AudioSink =
                DefaultAudioSink.Builder(c)
                    .setAudioProcessors(arrayOf(Proceso()))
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
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        p.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(estado: Int) {
                if (estado == Player.STATE_READY && !avisada) { avisada = true; avisar("lista") }
                else if (estado == Player.STATE_ENDED) avisar("fin")
                else avisar("pos")
            }
            override fun onPlayWhenReadyChanged(si: Boolean, razon: Int) = avisar(if (si) "suena" else "pausa")
            override fun onIsPlayingChanged(si: Boolean) {
                avisar("pos")
                main.removeCallbacks(reloj)
                if (si) main.postDelayed(reloj, 250)
            }
            override fun onPlayerError(e: PlaybackException) {
                android.util.Log.w("ReproductorJAT", "Motor nativo: ${e.errorCodeName}", e)
                avisar("error")
            }
        })
        player = p
        return p
    }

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
        when (o.getString("o")) {
            "cargar" -> {
                val p = crear(ctx)
                p.playWhenReady = false; p.stop()
                num = o.getInt("n"); avisada = false
                p.playbackParameters = PlaybackParameters(1f)
                p.volume = o.optDouble("vol", 1.0).toFloat()
                val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, o.getLong("mid"))
                p.setMediaItem(MediaItem.fromUri(uri), (o.optDouble("pos", 0.0) * 1000).toLong())
                p.prepare()
            }
            "tocar" -> player?.let {
                PlaybackService.pausarSiSuena()                 // que no suenen los dos motores a la vez
                if (it.playbackState == Player.STATE_ENDED) it.seekTo(0)
                it.play()
            }
            "pausa" -> player?.pause()
            "ir" -> player?.seekTo((o.getDouble("pos") * 1000).toLong())
            "vol" -> player?.volume = o.getDouble("vol").toFloat()
            "vel" -> player?.playbackParameters = PlaybackParameters(o.getDouble("vel").toFloat().coerceIn(0.25f, 4f))
            "quitar" -> player?.let { num = -1; it.playWhenReady = false; it.stop(); it.clearMediaItems() }
            "efectos" -> {
                fun lista(k: String) = o.getJSONArray(k).let { a -> FloatArray(5) { a.getDouble(it).toFloat() } }
                efectos.poner(lista("est"), lista("eq"))
            }
        }
    }

    fun soltar() { main.removeCallbacks(reloj); player?.release(); player = null }
}

package ec.jat.reproductor

import android.content.Context
import android.os.Build
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Anota los cortes de sonido DE VERDAD (los mide Android) y con qué motor sonaba. Solo escribe cuando pasa algo. */
object Diario {
    private val lineas = ArrayDeque<String>()
    private var leido = false
    private fun archivo(ctx: Context) = File(ctx.filesDir, "diario_sonido.txt")

    @Synchronized fun anotar(ctx: Context, t: String) {
        try {
            if (!leido) { leido = true; archivo(ctx).takeIf { it.exists() }?.readLines()?.takeLast(80)?.let { lineas.addAll(it) } }
            lineas.addLast(SimpleDateFormat("dd/MM HH:mm:ss", Locale.US).format(Date()) + " " + t)
            while (lineas.size > 80) lineas.removeFirst()
            archivo(ctx).writeText(lineas.joinToString("\n"))
        } catch (e: Exception) {}
    }

    @Synchronized fun texto(ctx: Context): String {
        if (!leido) anotar(ctx, "diagnóstico abierto")
        val v = try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName } catch (e: Exception) { "?" }
        return "Reproductor JAT $v · ${Build.MODEL} · Android ${Build.VERSION.RELEASE}\n" + lineas.joinToString("\n")
    }

    fun vigilar(ctx: Context, p: ExoPlayer, quien: String, detalle: () -> String = { "" }) {
        p.addAnalyticsListener(object : AnalyticsListener {
            private var desdeCuando = 0L       // para saber si falla enseguida o "después de un rato"
            override fun onIsPlayingChanged(e: AnalyticsListener.EventTime, si: Boolean) {
                if (si && desdeCuando == 0L) desdeCuando = e.realtimeMs
            }
            override fun onAudioUnderrun(e: AnalyticsListener.EventTime, tam: Int, ms: Long, desde: Long) =
                anotar(ctx, "CORTE motor $quien (reserva $ms ms, $desde ms sin datos) a los ${if (desdeCuando > 0) (e.realtimeMs - desdeCuando) / 60_000 else 0} min · ${detalle()}")
            override fun onPlaybackSuppressionReasonChanged(e: AnalyticsListener.EventTime, r: Int) {
                if (r != Player.PLAYBACK_SUPPRESSION_REASON_NONE) anotar(ctx, "otra app pidió el sonido ($quien)")
            }
            override fun onPlayerError(e: AnalyticsListener.EventTime, x: PlaybackException) = anotar(ctx, "ERROR $quien: ${x.errorCodeName}")
        })
    }
}

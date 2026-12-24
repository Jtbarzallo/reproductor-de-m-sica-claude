package ec.jat.ocho

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

/** Mantiene la música sonando con la pantalla apagada y pone los botones en la notificación. */
class Servicio : MediaSessionService() {
    private var sesion: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        Ajustes.aplicar(this)
        val abrir = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        sesion = MediaSession.Builder(this, Sonido.jugador(this)).setSessionActivity(abrir).build()
    }

    override fun onGetSession(c: MediaSession.ControllerInfo) = sesion

    override fun onTaskRemoved(i: Intent?) {
        val p = Sonido.jugadorSiHay()
        if (p == null || !p.isPlaying) stopSelf()
    }

    override fun onDestroy() {
        Sonido.jugadorSiHay()?.let { Ajustes.guardarUltima(this, it) }
        sesion?.release(); sesion = null
        Sonido.soltar()
        super.onDestroy()
    }
}

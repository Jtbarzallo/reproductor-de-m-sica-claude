package ec.jat.reproductor

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Base64
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Mantiene viva la app mientras suena música desde la pantalla principal, muestra la notificación
 * con ⏮ ⏯ ⏭ y publica una "sesión multimedia" del sistema: así la canción aparece en el centro de
 * control, en la pantalla bloqueada, en el radio del carro por Bluetooth y responde a los botones
 * de los audífonos.
 */
class WebService : Service() {

    companion object {
        private const val CANAL = "reproduccion"
        private const val ID = 7
        private var vivo: WebService? = null
        private var titulo = ""
        private var artista = ""
        private var album = ""
        private var sonando = false
        private var posMs = 0L
        private var durMs = 0L
        private var vel = 1f
        private var arte: Bitmap? = null
        private var claveArte = ""
        private val main = Handler(Looper.getMainLooper())

        fun estaSonando() = sonando

        /** true mientras Android Auto está conectado: ahí manda la sesión del carro (con lista de música). */
        @Volatile var enCarro = false

        fun crearCanal(ctx: Context) {
            if (Build.VERSION.SDK_INT >= 26) {
                val nm = ctx.getSystemService(NotificationManager::class.java)
                if (nm.getNotificationChannel(CANAL) == null) {
                    nm.createNotificationChannel(
                        NotificationChannel(CANAL, "Música sonando", NotificationManager.IMPORTANCE_LOW).apply {
                            setShowBadge(false)
                        }
                    )
                }
            }
        }

        fun actualizar(ctx: Context, t: String, a: String, s: Boolean) {
            titulo = t; artista = a; sonando = s
            refrescar(ctx)
        }

        /** Datos completos que manda la pantalla principal (título, artista, álbum, posición, duración…). */
        fun actualizarDatos(ctx: Context, o: JSONObject) {
            titulo = o.optString("t"); album = o.optString("al")
            // letra en el carro: la línea que se canta se muestra debajo del título (en vez del artista)
            val linea = o.optString("ln").trim()
            artista = if (linea.isNotEmpty() && Respaldo.letraCarro(ctx)) linea else o.optString("a")
            sonando = o.optBoolean("s")
            posMs = (o.optDouble("pos", 0.0) * 1000).toLong()
            durMs = (o.optDouble("dur", 0.0).takeIf { !it.isNaN() && !it.isInfinite() } ?: 0.0).times(1000).toLong()
            vel = o.optDouble("rate", 1.0).toFloat()
            val mid = o.optLong("mid", 0L)
            // para que Android Auto siga con la misma canción en el mismo punto
            if (mid > 0) Respaldo.guardarUltima(ctx, Biblioteca.idCancion("todas", mid), posMs)
            refrescar(ctx)
        }

        private fun refrescar(ctx: Context) {
            if (enCarro && !sonando) { detener(ctx); return }
            val v = vivo
            if (v != null) { v.mostrar(); return }
            if (sonando) {
                try {
                    if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(Intent(ctx, WebService::class.java))
                    else ctx.startService(Intent(ctx, WebService::class.java))
                } catch (e: Exception) {}
            }
        }

        /** Carátula: "data:image/…;base64,…", una dirección https:// o vacío. */
        fun ponerPortada(ctx: Context, s: String) {
            if (s == claveArte) return
            claveArte = s
            if (s.isEmpty()) { arte = null; vivo?.mostrar(); return }
            Thread {
                val bm = try {
                    if (s.startsWith("data:")) {
                        val b = Base64.decode(s.substringAfter(","), Base64.DEFAULT)
                        BitmapFactory.decodeByteArray(b, 0, b.size)
                    } else if (s.startsWith("https://")) {
                        val c = URL(s).openConnection() as HttpURLConnection
                        c.connectTimeout = 8000; c.readTimeout = 8000
                        c.inputStream.use { BitmapFactory.decodeStream(it) }
                    } else null
                } catch (e: Exception) { null }
                val chico = bm?.let {
                    val m = maxOf(it.width, it.height)
                    if (m > 512) Bitmap.createScaledBitmap(it, it.width * 512 / m, it.height * 512 / m, true) else it
                }
                main.post { if (claveArte == s) { arte = chico; vivo?.mostrar() } }
            }.start()
        }

        fun detener(ctx: Context) {
            try { vivo?.apagarSesion() } catch (e: Exception) {}
            try { ctx.stopService(Intent(ctx, WebService::class.java)) } catch (e: Exception) {}
        }
    }

    private var sesion: MediaSession? = null

    // Con la pantalla apagada el procesador se dormía a ratos y el sonido se cortaba: despierto solo mientras suena
    private var despierto: PowerManager.WakeLock? = null
    private fun mantenerDespierto(si: Boolean) {
        try {
            if (si) {
                val w = despierto ?: getSystemService(PowerManager::class.java)
                    .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ReproductorJAT:musica")
                    .apply { setReferenceCounted(false) }.also { despierto = it }
                if (!w.isHeld) w.acquire()
            } else despierto?.let { if (it.isHeld) it.release() }
        } catch (e: Exception) {}
    }

    private val soltar = Runnable {
        if (!sonando) { mantenerDespierto(false); stopForeground(STOP_FOREGROUND_DETACH) }
    }

    // Lo último que se mandó: solo se vuelve a mandar lo que de verdad cambió
    private var mdHecho: List<Any?>? = null
    private var notaHecha: List<Any?>? = null
    private var estHecho: List<Any?>? = null
    private var estPos = 0L
    private var estT = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        vivo = this
        crearCanal(this)
        sesion = MediaSession(this, "ReproductorJAT").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() = MainActivity.orden("reanudar")
                override fun onPause() = MainActivity.orden("pausa")
                override fun onStop() = MainActivity.orden("pausa")
                override fun onSkipToNext() = MainActivity.orden("sig")
                override fun onSkipToPrevious() = MainActivity.orden("ant")
                override fun onSeekTo(pos: Long) = MainActivity.orden("seek:" + (pos / 1000.0))
            })
            setSessionActivity(
                PendingIntent.getActivity(
                    this@WebService, 1, Intent(this@WebService, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
            )
            isActive = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            "ant" -> MainActivity.orden("ant")
            "sig" -> MainActivity.orden("sig")
            "play" -> MainActivity.orden(if (sonando) "pausa" else "reanudar")
            "cerrar" -> { MainActivity.orden("pausa"); sonando = false }
        }
        notaHecha = null      // Android exige la notificación cada vez que se arranca el servicio
        mostrar()
        return START_NOT_STICKY
    }

    fun apagarSesion() { try { sesion?.isActive = false } catch (e: Exception) {} }

    override fun onDestroy() {
        main.removeCallbacks(soltar)
        mantenerDespierto(false)
        try { sesion?.isActive = false; sesion?.release() } catch (e: Exception) {}
        sesion = null
        if (vivo === this) vivo = null
        super.onDestroy()
    }

    private fun accion(nombre: String, icono: Int, texto: String): Notification.Action {
        val pi = PendingIntent.getService(
            this, nombre.hashCode(), Intent(this, WebService::class.java).setAction(nombre),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        @Suppress("DEPRECATION")
        return Notification.Action.Builder(icono, texto, pi).build()
    }

    private fun publicarSesion() {
        val s = sesion ?: return
        val clave = listOf(titulo, artista, album, durMs, arte)
        if (clave != mdHecho) {
        mdHecho = clave
        val md = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, titulo.ifEmpty { "Reproductor JAT" })
            .putString(MediaMetadata.METADATA_KEY_ARTIST, artista)
            .putString(MediaMetadata.METADATA_KEY_ALBUM, album)
            .putString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE, titulo.ifEmpty { "Reproductor JAT" })
            .putString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE, artista)
        if (durMs > 0) md.putLong(MediaMetadata.METADATA_KEY_DURATION, durMs)
        arte?.let { md.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, it); md.putBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON, it) }
        s.setMetadata(md.build())
        }
        // la radio calcula sola el avance: la posición se manda solo si cambió algo o se saltó más de 1,5 s
        val ahora = SystemClock.elapsedRealtime()
        val est = listOf(sonando, vel)
        val espero = estPos + if (sonando) ((ahora - estT) * vel).toLong() else 0L
        if (est != estHecho || Math.abs(posMs - espero) > 1500) {
        estHecho = est; estPos = posMs; estT = ahora
        s.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
                        PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or
                        PlaybackState.ACTION_SEEK_TO or PlaybackState.ACTION_STOP
                )
                .setState(if (sonando) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, posMs, if (sonando) vel else 0f, ahora)
                .build()
        )
        }
        if (!s.isActive) s.isActive = true
    }

    fun mostrar() {
        if (sonando) mantenerDespierto(true)
        publicarSesion()
        val clave = listOf(titulo, sonando, arte)
        if (clave == notaHecha) return      // la línea de la letra o la posición no rehacen la notificación
        notaHecha = clave
        val abrir = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val estilo = Notification.MediaStyle().setShowActionsInCompactView(0, 1, 2)
        sesion?.let { estilo.setMediaSession(it.sessionToken) }
        val b = Notification.Builder(this, CANAL)
            .setSmallIcon(R.drawable.ic_nota)
            .setContentTitle(titulo.ifEmpty { "Reproductor JAT" })
            .setContentText(artista.ifEmpty { if (sonando) "Sonando" else "En pausa" })
            .setContentIntent(abrir)
            .setOngoing(sonando)
            .setShowWhen(false)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(accion("ant", android.R.drawable.ic_media_previous, "Anterior"))
            .addAction(
                if (sonando) accion("play", android.R.drawable.ic_media_pause, "Pausa")
                else accion("play", android.R.drawable.ic_media_play, "Reproducir")
            )
            .addAction(accion("sig", android.R.drawable.ic_media_next, "Siguiente"))
            .setStyle(estilo)
        arte?.let { b.setLargeIcon(it) }
        val n = b.build()
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            else startForeground(ID, n)
        } catch (e: Exception) {
            getSystemService(NotificationManager::class.java).notify(ID, n)
        }
        // en pausa: se puede quitar deslizando, y Android puede cerrar el servicio. Se espera un poco: entre canción y
        // canción hay una "pausa" cortita, y si se suelta ahí Android ya no deja volver con la pantalla apagada
        main.removeCallbacks(soltar)
        if (!sonando) main.postDelayed(soltar, 8000)
    }
}

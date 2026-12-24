package ec.jat.ocho

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager
import android.app.job.JobInfo.NETWORK_TYPE_UNMETERED
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent

/**
 * 🔌 A cualquier hora, con el celular cargando y la pantalla apagada, separa las canciones que faltan (favoritas primero).
 * La primera vez baja sola el modelo, solo por WiFi.
 * Android deja trabajar unos 10 minutos seguidos por detrás: se hace por turnos de 8 y el avance queda anotado.
 */
class Noche : JobService() {
    @Volatile private var parar = false

    override fun onStartJob(p: JobParameters): Boolean {
        val hasta = System.currentTimeMillis() + 8 * 60_000L
        Thread {
            var espera = 2_000L
            try {
                if (!Separador.hayModelo(this)) {
                    Separador.bajar(this) { avisar() }
                    while (Separador.bajando && !parar) Thread.sleep(500)
                    jobFinished(p, false); programar(this, if (Separador.hayModelo(this)) 2_000L else if (Separador.cancelada) 12 * 3600_000L else 15 * 60_000L); return@Thread
                }
                if (enUso(this)) { jobFinished(p, false); programar(this, 5 * 60_000L); return@Thread }
                val todas = Musica.leer(this); val fav = Ajustes.favoritas(this)
                while (!parar) {
                    if (enUso(this)) { espera = 5 * 60_000L; break }
                    if (caliente(this)) { espera = 15 * 60_000L; break }
                    if (Sonido.sonando || Separador.trabajando) { espera = 10 * 60_000L; break }      // está escuchando música: no se la trabo
                    val hechas = Pistas.leer(this, true); val malas = Separador.falladas(this); val media = Separador.aMedias(this)
                    if (Pistas.ocupa(this) > Pistas.LIMITE - 30_000_000L) { espera = LUEGO; break }      // lleno: no borra lo ya hecho para poner otra
                    val s = todas.filter { it.clave !in hechas && it.clave !in malas }.sortedByDescending { (if (it.clave == media) 2 else 0) + (if (it.archivo in fav) 1 else 0) }.firstOrNull()
                    if (s == null) { espera = LUEGO; break }
                    Separador.separar(this, s, 4) { !parar && System.currentTimeMillis() < hasta && !enUso(this) && !Sonido.sonando && !caliente(this) }
                    if (System.currentTimeMillis() >= hasta) break
                }
            } catch (e: Throwable) { android.util.Log.w("JAT8D", "Noche", e); espera = 10 * 60_000L }
            jobFinished(p, false); programar(this, espera)
        }.start()
        return true
    }
    override fun onStopJob(p: JobParameters): Boolean { parar = true; programar(this, 60_000L); return false }

    private fun avisar() = try {
        val nm = getSystemService(NotificationManager::class.java); nm.createNotificationChannel(NotificationChannel("avisos", "Avisos", NotificationManager.IMPORTANCE_LOW))
        nm.notify(81, Notification.Builder(this, "avisos").setSmallIcon(android.R.drawable.stat_sys_download_done).setContentTitle("✔ Modelo listo")
            .setStyle(Notification.BigTextStyle().bigText("Desde ahora separo tus canciones, sin internet, cuando el celular esté cargando y no lo uses.")).setAutoCancel(true)
            .setContentIntent(PendingIntent.getActivity(this, 81, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)).build())
    } catch (e: Exception) { android.util.Log.w("JAT8D", "Aviso", e); Unit }

    companion object {
        private const val ID = 81; private const val LUEGO = 3 * 3600_000L      // todo hecho: vuelve a mirar en 3 horas por si hay canciones nuevas
        private fun enUso(c: Context) = (c.getSystemService(Context.POWER_SERVICE) as PowerManager).isInteractive
        private fun caliente(c: Context) = (c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) > 430    // 43 °C

        fun programar(c: Context, espera: Long = 5_000L) {
            val js = c.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
            js.cancel(80)                                                                          // el turno nocturno de las versiones anteriores
            if (Ajustes.ver(c, "noche") == 0) { js.cancel(ID); return }
            val b = JobInfo.Builder(ID, ComponentName(c, Noche::class.java)).setRequiresCharging(true).setMinimumLatency(espera).setPersisted(true)
            if (!Separador.hayModelo(c)) b.setRequiredNetworkType(NETWORK_TYPE_UNMETERED)             // el modelo, solo por WiFi
            js.schedule(b.build())
        }
        /** Al abrir la app: si no está programada, la programa. */
        fun revisar(c: Context) { if ((c.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler).getPendingJob(ID) == null) programar(c) }
    }
}

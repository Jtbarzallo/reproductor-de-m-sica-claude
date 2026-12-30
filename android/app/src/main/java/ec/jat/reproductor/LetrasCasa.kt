package ec.jat.reproductor

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/**
 * Baja en casa, SOLO con WiFi, la letra con tiempos de toda la música, para que en el carro no haga falta internet.
 * Va de una en una, con poca prioridad, y se detiene mientras suena música (para no causar cortes).
 */
object LetrasCasa {
    private val hilo = LetraCarro.hiloSuave()
    @Volatile var estado = ""; private set
    @Volatile var trabajando = false; private set
    @Volatile private var cancelar = false

    fun parar() { cancelar = true }

    fun empezar(ctx: Context) {
        if (trabajando) return
        trabajando = true; cancelar = false
        val app = ctx.applicationContext
        hilo.execute {
            try {
                estado = correr(
                    Biblioteca.canciones(app), Respaldo.conLetra(app), { hayWifi(app) }, { suenaAlgo() }, { cancelar },
                    { Thread.sleep(it) }, { LetraCarro.buscar(it) }, { Respaldo.guardarLetrasCarro(app, it) }, { estado = it })
            } catch (e: Exception) { estado = "No se pudo: ${e.message}" } finally { trabajando = false }
        }
    }

    /** El trabajo en sí, sin nada de Android (así se puede probar). Devuelve cómo terminó. */
    fun correr(
        canciones: List<Cancion>, yaTienen: Set<String>, wifi: () -> Boolean, suena: () -> Boolean, cancelada: () -> Boolean,
        esperar: (Long) -> Unit, buscar: (Cancion) -> String?, guardar: (Map<String, String>) -> Unit, avisar: (String) -> Unit,
    ): String {
        val faltan = canciones.filter { it.nombreArchivo !in yaTienen }.distinctBy { it.nombreArchivo }
        val lote = LinkedHashMap<String, String>()
        var hechas = 0; var encontradas = 0; var fallos = 0
        fun fin(t: String): String { if (lote.isNotEmpty()) { guardar(LinkedHashMap(lote)); lote.clear() }; return t }
        if (faltan.isEmpty()) return "✔ Todas tus canciones ya están revisadas"
        for (c in faltan) {
            while (suena() && !cancelada()) { avisar("⏸ Espera: suena música ($hechas de ${faltan.size})"); esperar(5000) }
            if (cancelada()) return fin("Detenido: $hechas de ${faltan.size} revisadas")
            if (!wifi()) return fin("Sin WiFi: sigue sola la próxima vez ($hechas de ${faltan.size})")
            val l = buscar(c)
            if (l == null) { if (++fallos >= 3) return fin("El internet falló: sigue la próxima vez ($hechas de ${faltan.size})"); esperar(3000); continue }
            fallos = 0; hechas++; if (l.isNotBlank()) encontradas++
            lote[c.nombreArchivo] = l
            if (lote.size >= 20) { guardar(LinkedHashMap(lote)); lote.clear() }
            avisar("Bajando: $hechas de ${faltan.size} · $encontradas con letra")
            esperar(700)
        }
        return fin("✔ Listo: $encontradas canciones nuevas con letra, de ${faltan.size} revisadas")
    }

    private fun suenaAlgo() = PlaybackService.suena || MotorNativo.suena || WebService.estaSonando()

    /** WiFi de verdad (no datos del plan ni punto de acceso medido). */
    private fun hayWifi(ctx: Context): Boolean = try {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        cm.getNetworkCapabilities(cm.activeNetwork)?.let {
            it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && it.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) &&
                it.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } == true
    } catch (e: Exception) { false }
}

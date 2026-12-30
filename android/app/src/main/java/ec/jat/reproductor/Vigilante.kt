package ec.jat.reproductor

import android.content.Context
import android.os.SystemClock

/**
 * Vigila que la canción AVANCE. Si debería sonar y lleva 3 s en el mismo punto, dice qué hacer, de lo más suave a lo más fuerte:
 * retomar en el mismo punto → abrirla otra vez → pasar a la siguiente. No da vueltas sin fin: tras 5 canciones muertas, para.
 */
class Vigilante(private val limite: Long = 3000L) {
    enum class Accion { NADA, RETOMAR, REABRIR, SIGUIENTE }
    private var clave: String? = null
    private var pos = -1L
    private var quieta = 0L          // desde cuándo no avanza
    private var bien = 0L            // desde cuándo avanza sin problemas
    private var pasos = 0
    private var saltadas = 0

    fun paso(ahora: Long, debeSonar: Boolean, clave: String?, pos: Long): Accion {
        if (!debeSonar) { this.clave = null; return Accion.NADA }
        if (clave != this.clave) { this.clave = clave; this.pos = pos; quieta = ahora; bien = ahora; pasos = 0; return Accion.NADA }
        if (pos != this.pos) {
            this.pos = pos; quieta = ahora
            if (ahora - bien > 5000) { pasos = 0; saltadas = 0 }
            return Accion.NADA
        }
        if (ahora - quieta < limite || saltadas >= 5) return Accion.NADA
        quieta = ahora; bien = ahora; pasos++
        return when (pasos) { 1 -> Accion.RETOMAR; 2 -> Accion.REABRIR; else -> { saltadas++; pasos = 0; Accion.SIGUIENTE } }
    }
}

/**
 * Modo liviano: con 2 cortes en 5 minutos se apagan SOLOS la letra, el fundido y los efectos, por 30 minutos desde el último corte.
 * No cambia ningún ajuste guardado: después todo vuelve como estaba.
 */
object Liviano {
    private const val VENTANA = 5 * 60_000L
    private const val DURA = 30 * 60_000L
    private val cortes = ArrayDeque<Long>()
    @Volatile private var hasta = 0L

    fun activo() = hasta != 0L && SystemClock.elapsedRealtime() < hasta

    /** Hubo un corte. Devuelve true si justo ahora se prendió el modo liviano. */
    @Synchronized fun corte(ctx: Context): Boolean {
        if (!Respaldo.livianoAuto(ctx)) return false
        val ahora = SystemClock.elapsedRealtime()
        val estaba = activo()
        while (cortes.isNotEmpty() && ahora - cortes.first() > VENTANA) cortes.removeFirst()
        cortes.addLast(ahora)
        if (!estaba && cortes.size < 2) return false
        hasta = ahora + DURA
        if (!estaba) Diario.anotar(ctx, "🪶 modo liviano prendido por 30 min")
        return !estaba
    }
    @Synchronized fun quitar() { hasta = 0L; cortes.clear() }
}

package ec.jat.reproductor

import android.net.Uri
import android.os.Looper
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = android.app.Application::class)
class IdeasTest {
    private val ctx get() = RuntimeEnvironment.getApplication()
    private fun pasar(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
    private val N = Vigilante.Accion.NADA
    @Before fun limpiar() = Liviano.quitar()

    @Test fun vigilanteNoMolestaSiAvanza() {
        val v = Vigilante(); var t = 0L
        repeat(4 * 3600 * 2) { t += 250; assertEquals(N, v.paso(t, true, "a", t)) }             // 2 horas sonando
        repeat(400) { t += 250; assertEquals(N, v.paso(t, false, "a", 5)) }                       // en pausa: no hace nada
    }

    @Test fun vigilanteSubeDeNivelYNoDaVueltasSinFin() {
        val v = Vigilante(); var t = 0L; val hechas = ArrayList<Vigilante.Accion>(); var cancion = 0
        repeat(4 * 600) { t += 250; val a = v.paso(t, true, "c$cancion", 7); if (a != N) { hechas.add(a); if (a == Vigilante.Accion.SIGUIENTE) cancion++ } }
        assertEquals(listOf(Vigilante.Accion.RETOMAR, Vigilante.Accion.REABRIR, Vigilante.Accion.SIGUIENTE), hechas.take(3))
        assertEquals(15, hechas.size)                                                            // 5 canciones y para
        println("PRUEBA vigilante: $hechas")
    }

    @Test fun vigilanteReaccionaALos3Segundos() {
        val v = Vigilante(); v.paso(0, true, "a", 0); v.paso(250, true, "a", 250)
        assertEquals(N, v.paso(3000, true, "a", 250)); assertEquals(Vigilante.Accion.RETOMAR, v.paso(3250, true, "a", 250))
        for (k in 1..30) v.paso(3250 + k * 250L, true, "a", 250 + k * 250L)                     // volvió a sonar bien
        val t = 3250 + 30 * 250L
        assertEquals(Vigilante.Accion.RETOMAR, v.paso(t + 3000, true, "a", 250 + 30 * 250L))    // empieza otra vez por lo suave
    }

    @Test fun livianoConDosCortesYVuelveSolo() {
        assertFalse(Liviano.corte(ctx)); assertFalse(Liviano.activo())
        pasar(6 * 60_000); assertFalse(Liviano.corte(ctx))                                       // el otro fue hace más de 5 min
        pasar(60_000); assertTrue(Liviano.corte(ctx)); assertTrue(Liviano.activo())
        assertTrue(Respaldo.letraCarro(ctx)); assertEquals(8, Respaldo.fundido(ctx))             // los ajustes guardados no se tocan
        pasar(31 * 60_000); assertFalse(Liviano.activo())
        Respaldo.setLivianoAuto(ctx, false)
        repeat(5) { assertFalse(Liviano.corte(ctx)) }; assertFalse(Liviano.activo())
    }

    private fun can(i: Int) = Cancion(i.toLong(), Uri.EMPTY, "c$i.mp3", "C$i", "A", "", 0, "", "", 0, 0, "Music", 1000)
    @Test fun letrasEnCasa() {
        val todas = (0 until 50).map { can(it) }; val guardadas = HashMap<String, String>(); var veces = 0; var pedidas = 0
        fun correr(wifi: () -> Boolean = { true }, suena: () -> Boolean = { false }, cancela: () -> Boolean = { false }, busca: (Cancion) -> String? = { if (it.id % 2 == 0L) "[00:01]x" else "" }) =
            LetrasCasa.correr(todas, guardadas.keys.toSet(), wifi, suena, cancela, {}, { pedidas++; busca(it) }, { veces++; guardadas.putAll(it) }, {})
        assertTrue(correr(wifi = { false }).startsWith("Sin WiFi")); assertEquals(0, pedidas)    // sin WiFi no pide nada
        correr(wifi = { pedidas < 30 }); assertEquals(30, guardadas.size)                         // se fue el WiFi: lo hecho queda
        assertTrue(correr(busca = { null }).startsWith("El internet falló")); assertEquals(33, pedidas); assertEquals(30, guardadas.size)
        var toca = 3; correr(suena = { toca-- > 0 }); assertEquals(50, guardadas.size); assertEquals(53, pedidas)
        assertTrue(correr().startsWith("✔ Todas")); assertEquals(53, pedidas); assertTrue(veces <= 5)
        println("PRUEBA letras en casa: 50 canciones, $veces guardados")
    }

    @Test fun guardarYLeerLetrasJuntas() {
        Respaldo.guardarLetrasCarro(ctx, mapOf("a.mp3" to "[00:01]hola", "b.mp3" to ""))
        assertEquals(setOf("a.mp3", "b.mp3"), Respaldo.conLetra(ctx))
        val j = JSONObject(Respaldo.contenido(ctx)); assertTrue(j.getJSONObject("letrasCarro").has("a.mp3"))
        assertTrue(j.getJSONObject("ajustesAndroid").has("livianoAuto"))
    }

    @Test fun registroYBoton() {
        Diario.seCorto(ctx); assertTrue(Diario.texto(ctx).contains("SE CORTÓ (botón)"))
        pasar(2000); repeat(100) { if (java.io.File(ctx.filesDir, "diario_sonido.txt").exists()) return@repeat; Thread.sleep(20) }
        assertTrue(java.io.File(ctx.filesDir, "diario_sonido.txt").readText().contains("SE CORTÓ"))
    }

    /** El motor de verdad: alistar, usar la lista y vigilar, con órdenes rápidas y mezcladas. */
    @Test fun motorConSiguienteLista() {
        fun o(s: String) = MotorNativo.orden(ctx, s)
        for (n in 1..40) {
            o("""{"o":"alista","mid":${n + 1},"pos":0}""")
            o("""{"o":"cargar","n":$n,"mid":${if (n % 3 == 0) 99 else n + 1},"pos":0,"vol":1}"""); o("""{"o":"tocar"}""")
            if (n % 5 == 0) o("""{"o":"cruzar","n":$n,"mid":7,"pos":0,"seg":2}"""); if (n % 7 == 0) o("""{"o":"quitar"}""")
            pasar(200)
        }
        pasar(20_000); assertTrue(MotorNativo.detalle().isNotEmpty()); MotorNativo.soltar(); assertEquals("apagado", MotorNativo.detalle())
    }
}

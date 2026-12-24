package ec.jat.ocho

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** El semicírculo del escenario: cada instrumento en su lugar. Se arrastran con el dedo. */
class VistaEscenario(ctx: Context) : View(ctx) {
    class Musico(val dibujo: String, val nombre: String, val radio: Float)
    companion object {
        // mismo orden que Motor8D: voz, bajo, batería, teclado, guitarra 1, guitarra 2, viento, cuerdas
        val MUSICOS = listOf(Musico("🎙️", "Voz", 1f), Musico("🎸", "Bajo", 1f), Musico("🥁", "Batería", .16f), Musico("🎹", "Teclado", 1f),
            Musico("🎸", "Guitarra 1", 1f), Musico("🎸", "Guitarra 2", .52f), Musico("🎺", "Viento", 1f), Musico("🎻", "Cuerdas", .52f))
        fun lado(g: Int) = when { g < -65 -> "Izq."; g < -12 -> "Izq. medio"; g <= 12 -> "Centro"; g <= 65 -> "Der. medio"; else -> "Der." }
    }
    val grados = IntArray(8)
    var alMover: (Int, Int) -> Unit = { _, _ -> }
    var alSoltar: () -> Unit = {}
    private val den = resources.displayMetrics.density
    private val linea = Paint(1).apply { style = Paint.Style.STROKE; strokeWidth = 1.5f * den }
    private val lleno = Paint(1)
    private val letra = Paint(1).apply { textSize = 13.5f * den; textAlign = Paint.Align.CENTER }
    private val emoji = Paint(1).apply { textSize = 27 * den; textAlign = Paint.Align.CENTER }
    private val caja = RectF()
    private var agarrado = -1; private var ac = 0

    init { contentDescription = "Escenario: arrastra los instrumentos" }
    fun colores(tinta: Int, linea2: Int, acento: Int) { letra.color = tinta; linea.color = linea2; ac = acento; invalidate() }

    private fun cx() = width / 2f
    private fun base() = height - 30 * den
    private fun radio() = minOf(width / 2f - 34 * den, height - 74 * den)
    private fun x(i: Int) = cx() + radio() * MUSICOS[i].radio * sin(Math.toRadians(grados[i].toDouble())).toFloat()
    private fun y(i: Int) = base() - 20 * den - radio() * MUSICOS[i].radio * cos(Math.toRadians(grados[i].toDouble())).toFloat()

    override fun onDraw(c: Canvas) {
        val r = radio(); val b = base()
        for (k in floatArrayOf(1f, .52f)) { caja.set(cx() - r * k, b - r * k, cx() + r * k, b + r * k); c.drawArc(caja, 180f, 180f, true, linea) }
        lleno.color = linea.color; lleno.alpha = 60; caja.set(cx() - r * .36f, b - r * .36f, cx() + r * .36f, b + r * .36f); c.drawArc(caja, 180f, 180f, true, lleno)
        c.drawText("Izquierda", cx() - r + 12 * den, b + 20 * den, letra); c.drawText("Centro", cx(), b + 20 * den, letra); c.drawText("Derecha", cx() + r - 12 * den, b + 20 * den, letra)
        for (i in MUSICOS.indices) {
            val m = MUSICOS[i]
            if (i == agarrado) { lleno.color = ac; lleno.alpha = 60; c.drawCircle(x(i), y(i), 30 * den, lleno) }
            c.drawText(m.dibujo, x(i), y(i) + 4 * den, emoji)
            c.drawText(m.nombre, x(i), y(i) + 20 * den, letra)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val i = MUSICOS.indices.minByOrNull { hypot(e.x - x(it), e.y - y(it)) }!!
                if (hypot(e.x - x(i), e.y - y(i)) > 36 * den) return false
                agarrado = i; parent.requestDisallowInterceptTouchEvent(true); invalidate()
            }
            MotionEvent.ACTION_MOVE -> if (agarrado >= 0) {
                val alto = maxOf(1f, base() - 20 * den - e.y)
                var g = if (MUSICOS[agarrado].radio < .3f) ((e.x - cx()) / radio() * 90).toInt() else Math.toDegrees(atan2(e.x - cx(), alto).toDouble()).toInt()
                g = g.coerceIn(-85, 85); if (abs(g) < 5) g = 0
                if (g != grados[agarrado]) { grados[agarrado] = g; alMover(agarrado, g); invalidate() }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (agarrado >= 0) { agarrado = -1; alSoltar(); invalidate() }
        }
        return true
    }
}

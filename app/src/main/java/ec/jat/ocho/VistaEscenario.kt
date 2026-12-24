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

/** El escenario: un arco por instrumento. A los lados = izquierda o derecha; hacia ti = más cerca. Al pasar a otro arco intercambian lugares. */
class VistaEscenario(ctx: Context) : View(ctx) {
    companion object {
        val DIBUJO = arrayOf("🎙️", "🎸", "🥁", "🎹", "🎸", "🎻"); val NOMBRE = arrayOf("Voz", "Bajo", "Batería", "Teclado", "Guitarra", "Otros")
        fun lado(g: Int) = when { g < -12 -> "Izq."; g <= 12 -> "Centro"; else -> "Der." }
        fun lejos(a: Int) = when { a < 2 -> "cerca"; a < 4 -> "medio"; else -> "lejos" }
    }
    /** Seis grados y después seis arcos. */
    val lugar = IntArray(12)
    val callado = BooleanArray(6)
    var elegido = 0
    var alMover: () -> Unit = {}
    var alElegir: () -> Unit = {}
    var alSoltar: () -> Unit = {}
    private val den = resources.displayMetrics.density
    private val linea = Paint(1).apply { style = Paint.Style.STROKE; strokeWidth = 1.5f * den }
    private val lleno = Paint(1)
    private val letra = Paint(1).apply { textSize = 14 * den; isFakeBoldText = true }
    private val emoji = Paint(1).apply { textSize = 22 * den; textAlign = Paint.Align.CENTER }
    private val caja = RectF(); private val puestas = ArrayList<RectF>()
    private val antes = IntArray(12)                 // cómo estaban al agarrarlo: se intercambia con uno solo, no se corren todos
    private var agarrado = false; private var ac = 0

    init { contentDescription = "Escenario: arrastra los instrumentos" }
    fun colores(tinta: Int, linea2: Int, acento: Int) { letra.color = tinta; linea.color = linea2; ac = acento; invalidate() }

    private fun cx() = width / 2f
    private fun base() = height - 34 * den
    private fun radio(arco: Int) = minOf(width / 2f - 18 * den, height - 52 * den) * (.29f + .142f * arco)
    private fun x(i: Int) = cx() + radio(lugar[i + 6]) * sin(Math.toRadians(lugar[i].toDouble())).toFloat()
    private fun y(i: Int) = base() - radio(lugar[i + 6]) * cos(Math.toRadians(lugar[i].toDouble())).toFloat()

    override fun onDraw(c: Canvas) {
        val b = base(); val h = 11 * den
        for (a in 0..5) {
            val r = radio(a); caja.set(cx() - r, b - r, cx() + r, b + r); val suyo = lugar[elegido + 6] == a
            linea.strokeWidth = (if (suyo) 3.5f else 1.5f) * den; linea.alpha = if (suyo) 255 else 120; c.drawArc(caja, 180f, 180f, false, linea)
        }
        letra.textAlign = Paint.Align.CENTER
        emoji.alpha = 255; c.drawText("🎧", cx(), b + 4 * den, emoji); c.drawText("Tú", cx(), b + 24 * den, letra)
        c.drawText("Izquierda", cx() - radio(4), b + 24 * den, letra); c.drawText("Derecha", cx() + radio(4), b + 24 * den, letra)
        puestas.clear(); for (i in 0..5) puestas.add(RectF(x(i) - h, y(i) - h, x(i) + h, y(i) + h))
        for (i in 0..5) {
            if (i == elegido) { lleno.color = ac; lleno.alpha = 70; c.drawCircle(x(i), y(i), 18 * den, lleno) }
            emoji.alpha = if (callado[i]) 70 else 255; c.drawText(DIBUJO[i], x(i), y(i) + 8 * den, emoji)
        }
        // el nombre va donde haya sitio: a un lado, abajo o arriba; si no cabe sin encimarse, no se pone (abajo están todos en los botones)
        letra.textAlign = Paint.Align.LEFT
        for (i in (0..5).sortedBy { it != elegido }) {
            val t = (if (callado[i]) "🔇" else "") + NOMBRE[i]; val w = letra.measureText(t); val a = 15 * den
            for ((nx, ny) in listOf(x(i) + h + 4 * den to y(i) + 5 * den, x(i) - h - 4 * den - w to y(i) + 5 * den, x(i) - w / 2 to y(i) + h + 13 * den, x(i) - w / 2 to y(i) - h - 3 * den)) {
                val q = RectF(nx, ny - a + 3 * den, nx + w, ny + 3 * den)
                if (q.left < 0 || q.right > width || q.top < 0 || q.bottom > b + 6 * den && i != elegido || puestas.any { RectF.intersects(it, q) }) continue
                puestas.add(q); c.drawText(t, nx, ny, letra); break
            }
        }
    }

    /** Pasa al arco a; el que estaba ahí toma el suyo. */
    fun cambiarArco(i: Int, a: Int) {
        if (a !in 0..5 || a == lugar[i + 6]) return
        for (j in 6..11) if (lugar[j] == a) lugar[j] = lugar[i + 6]
        lugar[i + 6] = a
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val i = (0..5).minByOrNull { hypot(e.x - x(it), e.y - y(it)) }!!
                if (hypot(e.x - x(i), e.y - y(i)) > 34 * den) return false
                elegido = i; agarrado = true; lugar.copyInto(antes); parent.requestDisallowInterceptTouchEvent(true); alElegir(); invalidate()
            }
            MotionEvent.ACTION_MOVE -> if (agarrado) {
                val dx = e.x - cx(); val dy = maxOf(1f, base() - e.y); val r = hypot(dx, dy); val i = elegido; val g0 = lugar[i]; val a0 = lugar[i + 6]
                var g = Math.toDegrees(atan2(dx, dy).toDouble()).toInt().coerceIn(-80, 80); if (abs(g) < 4) g = 0
                lugar[i] = g
                val a = (0..5).minByOrNull { abs(radio(it) - r) }!!
                if (a != a0 && abs(radio(a) - r) < abs(radio(a0) - r) * .55f) { antes.copyInto(lugar, 6, 6, 12); cambiarArco(i, a) }          // un poco de resistencia para no saltar de arco sin querer
                if (g != g0 || lugar[i + 6] != a0) { alMover(); invalidate() }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (agarrado) { agarrado = false; alSoltar(); invalidate() }
        }
        return true
    }
}

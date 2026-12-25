package ec.jat.ocho

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.MotionEvent
import android.view.View
import kotlin.math.hypot
import kotlin.math.min

/** La cabeza vista desde arriba y el sonido dando vueltas. Se puede arrastrar el sonido con el dedo. */
class Vista8D(ctx: Context) : View(ctx) {
    var alArrastrar: () -> Unit = {}
    var girando = false
        set(v) { field = v; invalidate() }
    private val den = resources.displayMetrics.density
    private val linea = Paint(1).apply { style = Paint.Style.STROKE; strokeWidth = 2 * den }
    private val lleno = Paint(1)
    private val letra = Paint(1).apply { textSize = 15 * den; textAlign = Paint.Align.CENTER }
    private var acento = 0; private var cabeza = 0
    fun colores(tinta2: Int, linea2: Int, ac: Int, cab: Int) { letra.color = tinta2; linea.color = linea2; acento = ac; cabeza = cab; invalidate() }
    private val nariz = Path()
    private val pos = FloatArray(3)
    private var tx = 0f; private var tz = 0f; private var tocando = false

    init { contentDescription = "Mapa del sonido: arrastra el punto con el dedo" }

    override fun onDraw(c: Canvas) {
        val cx = width / 2f; val cy = height / 2f; val r = min(width, height) / 2f - 34 * den; val u = r / 1.4f
        c.drawCircle(cx, cy, u, linea); linea.alpha = 110; c.drawCircle(cx, cy, r, linea); linea.alpha = 255
        c.drawText("Adelante", cx, cy - r - 10 * den, letra); c.drawText("Atrás", cx, cy + r + 24 * den, letra)
        val lado = min(cx - 28 * den, r + 34 * den)
        c.drawText("Izq.", cx - lado, cy + 6 * den, letra); c.drawText("Der.", cx + lado, cy + 6 * den, letra)
        val h = u * 0.36f
        lleno.color = cabeza
        nariz.rewind(); nariz.moveTo(cx - h * .28f, cy - h * .9f); nariz.lineTo(cx, cy - h * 1.35f); nariz.lineTo(cx + h * .28f, cy - h * .9f); nariz.close()
        c.drawPath(nariz, lleno); c.drawCircle(cx, cy, h, lleno)
        lleno.color = letra.color                                   // los audífonos
        c.drawRoundRect(cx - h * 1.3f, cy - h * .45f, cx - h * .88f, cy + h * .45f, h * .2f, h * .2f, lleno)
        c.drawRoundRect(cx + h * .88f, cy - h * .45f, cx + h * 1.3f, cy + h * .45f, h * .2f, h * .2f, lleno)

        Sonido.motor.posicion(Sonido.RESERVA, pos)
        val x = cx + pos[0] * u; val y = cy - pos[1] * u
        if (tocando) c.drawCircle(cx + tx * u, cy - tz * u, 22 * den, linea)
        lleno.color = acento
        lleno.alpha = 60; c.drawCircle(x, y, 26 * den, lleno); lleno.alpha = 255; c.drawCircle(x, y, 15 * den * (1 + pos[2] * .35f), lleno)       // más grande = más arriba
        val o = Sonido.motor.acompana(); if (o < 0) c.drawCircle(cx + (x - cx) * o, cy + (y - cy) * o, 13 * den, linea)      // el acompañamiento, enfrente
        c.drawText(if (pos[2] > .3f) "▲ Arriba" else if (pos[2] < -.3f) "▼ Abajo" else "A tu altura", cx, cy + h * 1.7f, letra)
        if (girando || tocando) postInvalidateDelayed(33)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val u = (min(width, height) / 2f - 34 * den) / 1.4f
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                tx = (e.x - width / 2f) / u; tz = -(e.y - height / 2f) / u
                val d = hypot(tx, tz)
                if (e.actionMasked == MotionEvent.ACTION_DOWN) {
                    if (d > 1.4f) return false                            // fuera del círculo: deja mover la pantalla
                    parent.requestDisallowInterceptTouchEvent(true); tocando = true; alArrastrar()
                }
                if (d > 1) { tx /= d; tz /= d }
                Sonido.motor.dedo(tx, tz); invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { tocando = false; invalidate() }
        }
        return true
    }
}

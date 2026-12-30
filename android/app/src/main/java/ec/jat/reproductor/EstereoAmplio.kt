package ec.jat.reproductor

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer

/**
 * Estéreo ampliado (centro/lados): la voz principal y el bajo se quedan al centro,
 * y lo que la grabación puso a un lado se abre más hacia ese lado. Muy liviano: unas sumas por muestra.
 */
class EstereoAmplio : BaseAudioProcessor() {
    companion object {
        @Volatile var activo = true
        private const val ANCHO = 1.7f       // 1 = original
    }

    override fun onConfigure(f: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat =
        if (f.channelCount == 2 && f.encoding == C.ENCODING_PCM_16BIT) f else AudioProcessor.AudioFormat.NOT_SET

    override fun queueInput(entrada: ByteBuffer) {
        val n = entrada.remaining()
        if (n == 0) return
        val salida = replaceOutputBuffer(n)
        if (!activo || Liviano.activo()) { salida.put(entrada); salida.flip(); return }
        val gC = 1f / (1f + (ANCHO - 1f) * 0.35f)   // baja un poco todo para que no se sature
        while (entrada.remaining() >= 4) {
            val l = entrada.short.toFloat(); val r = entrada.short.toFloat()
            val m = (l + r) * 0.5f; val s = (l - r) * 0.5f * ANCHO
            salida.putShort(((m + s) * gC).coerceIn(-32768f, 32767f).toInt().toShort())
            salida.putShort(((m - s) * gC).coerceIn(-32768f, 32767f).toInt().toShort())
        }
        salida.flip()
    }
}

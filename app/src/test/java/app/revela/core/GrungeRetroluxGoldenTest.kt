package app.revela.core

import java.nio.ByteBuffer
import java.util.zip.CRC32
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Fija la salida de Grunge y Retrolux en sus parametros de serie (estilo por defecto, semilla
 * de fabrica, sin variacion numerada), para demostrar que anadir las variaciones numeradas de
 * Grunge y el barajado completo no cambia ni un pixel de las capas guardadas antes (#425).
 *
 * El golden se congela sobre el codigo de ANTES del cambio: el camino legacy
 * (`styleNumber == 0`) tiene que dibujar exactamente lo mismo que dibujaba cuando el campo no
 * existia.
 */
class GrungeRetroluxGoldenTest {

    private fun crc(px: IntArray): Long {
        val buf = ByteBuffer.allocate(px.size * 4)
        px.forEach { buf.putInt(it) }
        return CRC32().apply { update(buf.array()) }.value
    }

    /** Foto de prueba con gradiente en los tres canales. */
    private fun base(w: Int, h: Int): IntArray = IntArray(w * h) { i ->
        val x = i % w
        val y = i / w
        val r = 40 + x * 12
        val g = 60 + y * 14
        val b = 200 - x * 6
        (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private val w = 16
    private val h = 12

    @Test
    fun `el render legacy de grunge no cambia`() {
        val px = base(w, h)
        FrameMath.applyGrunge(
            px, w, h,
            strength = 0.6f, brightness = 0.1f, contrast = 0.1f, texture = 0.5f,
            blur = 0.2f, seed = 12345, style = GrungeStyle.CLASSIC, saturation = 0.1f
        )
        val c = crc(px)
        println("GOLDEN_GRUNGE_CRC=$c")
        assertEquals(GOLDEN_GRUNGE_CRC, c)
    }

    @Test
    fun `el render legacy de retrolux no cambia`() {
        val px = base(w, h)
        FrameMath.applyRetrolux(
            px, w, h,
            strength = 0.6f, brightness = 0.1f, saturation = 0.1f, scratches = 0.4f,
            leaks = 0.3f, seed = 12345, style = RetroluxStyle.CLASSIC, contrast = 0.1f
        )
        val c = crc(px)
        println("GOLDEN_RETROLUX_CRC=$c")
        assertEquals(GOLDEN_RETROLUX_CRC, c)
    }

    private companion object {
        const val GOLDEN_GRUNGE_CRC = 2281921294L
        const val GOLDEN_RETROLUX_CRC = 3481438450L
    }
}

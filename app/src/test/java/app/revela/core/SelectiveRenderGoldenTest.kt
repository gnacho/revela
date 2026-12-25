package app.revela.core

import java.nio.ByteBuffer
import java.util.zip.CRC32
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Golden del render selectivo (#424).
 *
 * Congela la salida bit a bit ANTES de extraer la funcion de peso que usara la
 * superposicion roja. Es la unica forma de demostrar en un test de JVM que mover esa
 * cuenta a una funcion propia no cambia ni un nivel lo que pinta el punto.
 */
class SelectiveRenderGoldenTest {

    private val w = 24
    private val h = 18

    /** Marco determinista con gradiente y detalle, para que el desenfoque de estructura cuente. */
    private fun frame(): IntArray = IntArray(w * h) { i ->
        val x = i % w
        val y = i / w
        val r = 50 + x * 7
        val g = 90 + y * 9 + (x % 3) * 12
        val b = 180 - x * 4 - (y % 2) * 20
        (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun crc(px: IntArray): Long {
        val buf = ByteBuffer.allocate(px.size * 4)
        px.forEach { buf.putInt(it) }
        return CRC32().apply { update(buf.array()) }.value
    }

    @Test
    fun `el render selectivo es bit a bit el de siempre`() {
        val px = frame()
        FrameMath.applySelective(
            px, w, h,
            listOf(
                ControlPoint(
                    x = 0.5f, y = 0.5f,
                    brightness = 0.4f, contrast = -0.3f, saturation = 0.5f,
                    structure = 0.6f, radius = 0.4f
                )
            )
        )
        assertEquals(GOLDEN_CRC, crc(px))
    }

    private companion object {
        const val GOLDEN_CRC = 3131379391L
    }
}

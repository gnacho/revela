package app.revela.core

import java.nio.ByteBuffer
import java.util.zip.CRC32
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Fija la salida del relleno inteligente de Expand para demostrar que una extraccion de sus
 * primitivas de inpaint a un objeto compartido no cambia ni un pixel (#427).
 *
 * El golden se congela sobre el codigo de ANTES de la extraccion: si el refactor mueve los
 * primitivos sin alterar el algoritmo, este CRC no se mueve.
 */
class ExpandSmartFillGoldenTest {

    private fun crc(px: IntArray): Long {
        val buf = ByteBuffer.allocate(px.size * 4)
        px.forEach { buf.putInt(it) }
        return CRC32().apply { update(buf.array()) }.value
    }

    /** Textura determinista con detalle en las dos direcciones. */
    private fun textura(w: Int, h: Int): IntArray {
        val px = IntArray(w * h)
        var s = 12345
        for (i in px.indices) {
            s = s * 1103515245 + 12345
            val n = ((s ushr 16) and 0x3F) - 32
            val x = i % w
            val y = i / w
            val base = 110 + 40 * (((x / 7) + (y / 7)) % 2)
            val v = (base + n).coerceIn(0, 255)
            px[i] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        return px
    }

    @Test
    fun `la salida del relleno inteligente de expand no cambia`() {
        val w = 96
        val h = 72
        val src = textura(w, h)
        val edges = ExpandEdges(left = 0.2f, top = 0.1f, right = 0.15f, bottom = 0.25f)
        val (out, _, _) = ExpandMath.expand(src, w, h, edges, ExpandFill.SMART)
        val c = crc(out)
        println("GOLDEN_EXPAND_SMART_CRC=$c")
        assertEquals(GOLDEN_CRC, c)
    }

    private companion object {
        const val GOLDEN_CRC = 710523454L
    }
}

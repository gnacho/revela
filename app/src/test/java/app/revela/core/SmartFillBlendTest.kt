package app.revela.core

import java.nio.ByteBuffer
import java.util.zip.CRC32
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * Relleno inteligente con el tono corregido (#439).
 *
 * En un cielo, cada parche copiado traia su propio brillo y la banda nueva salia como una
 * rejilla de baldosas. La medida es objetiva: el salto medio entre pixeles vecinos JUSTO en
 * la frontera de bloque contra el salto medio dentro del bloque. Sin rejilla los dos son el
 * ruido de la foto y la razon ronda 1.
 */
class SmartFillBlendTest {

    /** Cielo sintetico: degradado vertical con un poco de deriva horizontal y ruido. */
    private fun cielo(w: Int, h: Int): IntArray {
        var s = 99
        return IntArray(w * h) { i ->
            s = s * 1103515245 + 12345
            val n = ((s ushr 16) and 0x7) - 4
            val x = i % w
            val y = i / w
            val t = y.toFloat() / h
            val r = (60 + 120 * t + 10f * x / w + n).toInt().coerceIn(0, 255)
            val g = (110 + 90 * t + n).toInt().coerceIn(0, 255)
            val b = (200 + 40 * t + n).toInt().coerceIn(0, 255)
            (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
    }

    private fun lum(p: Int) = ((p ushr 16) and 0xFF) + ((p ushr 8) and 0xFF) + (p and 0xFF)

    /** Razon frontera/dentro en las filas [0, rows) de [out]. */
    private fun rejilla(out: IntArray, ow: Int, rows: Int, block: Int): Double {
        var jb = 0.0
        var nb = 0
        var ji = 0.0
        var ni = 0
        for (y in 1 until rows) for (x in 1 until ow) {
            val dx = Math.abs(lum(out[y * ow + x]) - lum(out[y * ow + x - 1])).toDouble()
            val dy = Math.abs(lum(out[y * ow + x]) - lum(out[(y - 1) * ow + x])).toDouble()
            if (x % block == 0) { jb += dx; nb++ } else { ji += dx; ni++ }
            if (y % block == 0) { jb += dy; nb++ } else { ji += dy; ni++ }
        }
        return (jb / nb) / (ji / ni)
    }

    private fun expandirArriba(blend: Boolean): Triple<IntArray, Int, Int> =
        ExpandMath.expand(cielo(600, 400), 600, 400, ExpandEdges(top = 0.4f), ExpandFill.SMART, blend)

    @Test
    fun `con la correccion el cielo ampliado no sale a baldosas`() {
        val block = SmartFill.blockSize(600, 400)
        val (antes, ow, oh) = expandirArriba(blend = false)
        val (ahora, _, _) = expandirArriba(blend = true)
        val banda = oh - 400
        val rAntes = rejilla(antes, ow, banda, block)
        val rAhora = rejilla(ahora, ow, banda, block)
        // Medido: 1.53 sin corregir, 0.99 corregido.
        assertTrue(rAntes > 1.3, "sin corregir ya se veia la rejilla: $rAntes")
        assertTrue(rAhora < 1.15, "con la correccion sigue la rejilla: $rAhora")
    }

    @Test
    fun `la banda empalma con la foto sin escalon`() {
        fun union(out: IntArray, ow: Int, banda: Int): Double {
            var s = 0.0
            for (x in 0 until ow) s += Math.abs(lum(out[banda * ow + x]) - lum(out[(banda - 1) * ow + x]))
            return s / ow
        }
        val (antes, ow, oh) = expandirArriba(blend = false)
        val (ahora, _, _) = expandirArriba(blend = true)
        // Medido: 16.6 sin corregir, 8.5 corregido.
        assertTrue(union(ahora, ow, oh - 400) < union(antes, ow, oh - 400) * 0.7)
    }

    /** Cielo liso arriba y mar picado abajo, como la foto del faro. */
    private fun cieloYRoca(w: Int, h: Int): IntArray {
        val px = cielo(w, h)
        var s = 7
        for (y in h / 2 until h) for (x in 0 until w) {
            s = s * 1103515245 + 12345
            // Mar oscuro con oleaje: azul como lo alto del cielo, pero con mucho detalle.
            val n = ((s ushr 16) and 0x3F) - 32
            val r = (40 + n).coerceIn(0, 255)
            val g = (90 + n).coerceIn(0, 255)
            val b = (185 + n).coerceIn(0, 255)
            px[y * w + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        return px
    }

    @Test
    fun `lejos de la foto el cielo no se llena de mar`() {
        val w = 400
        val h = 300
        val (out, ow, oh) = ExpandMath.expand(
            cieloYRoca(w, h), w, h, ExpandEdges(top = 0.8f), ExpandFill.SMART, blend = true
        )
        val banda = oh - h
        // Detalle medio (salto entre vecinos) en la mitad de la banda mas alejada de la foto,
        // contra el del cielo de la propia foto. El mar da saltos de decenas.
        fun detalle(y0: Int, y1: Int): Double {
            var t = 0.0
            var n = 0
            for (y in y0 until y1) for (x in 1 until ow) {
                t += Math.abs(lum(out[y * ow + x]) - lum(out[y * ow + x - 1])); n++
            }
            return t / n
        }
        val cielo = detalle(banda + 5, banda + h / 2 - 5)
        val lejos = detalle(0, banda / 2)
        // Medido: 7.8 lejos contra 7.9 en el cielo; con el coste en crudo, 48.7.
        assertTrue(lejos < cielo * 1.5, "detalle lejos $lejos contra cielo $cielo")
    }

    @Test
    fun `la correccion tambien vale para los bordes de perspectiva`() {
        val w = 400
        val src = cielo(w, w)
        val corners = PerspectiveMath.rotatedPlane(0f, 18f, 0f)
        val antes = PerspectiveMath.warp(src, w, w, corners, ExpandFill.SMART, blend = false)
        val ahora = PerspectiveMath.warp(src, w, w, corners, ExpandFill.SMART, blend = true)
        assertNotEquals(antes.toList(), ahora.toList())
        // La foto deformada no se toca: solo cambia el hueco.
        val mask = PerspectiveMath.blankMask(w, w, corners)
        for (i in mask.indices) if (!mask[i]) assertEquals(antes[i], ahora[i])
    }

    @Test
    fun `la version cero es el relleno de siempre`() {
        assertFalse(SmartFill.blends(0))
        assertTrue(SmartFill.blends(SmartFill.VERSION))
        assertEquals(1, SmartFill.VERSION)
    }

    @Test
    fun `la version se omite en cero y una sesion vieja lee cero`() {
        val viejo = EditStack.editsJson(listOf(Edit.Expand(ExpandEdges(top = 0.2f), fill = ExpandFill.SMART)))
        assertFalse("fillVersion" in viejo, viejo)
        assertEquals(0, (EditStack.fromJson(viejo).edits.single() as Edit.Expand).fillVersion)
        val nuevo = EditStack.editsJson(listOf(Edit.Perspective(fill = ExpandFill.SMART, fillVersion = 1)))
        assertEquals(1, (EditStack.fromJson(nuevo).edits.single() as Edit.Perspective).fillVersion)
    }

    /** El pase de la pila elige el relleno por la version de cada capa. */
    @Test
    fun `la pila respeta la version de cada capa`() {
        fun pinta(e: Edit): IntArray =
            FramePipeline.apply(cielo(120, 90), 120, 90, EditStack(), listOf(e)).first
        val viejo = Edit.Expand(ExpandEdges(top = 0.4f), fill = ExpandFill.SMART)
        val nuevo = viejo.copy(fillVersion = SmartFill.VERSION)
        val directoViejo = ExpandMath.expand(cielo(120, 90), 120, 90, viejo.edges, ExpandFill.SMART).first
        val directoNuevo = ExpandMath.expand(cielo(120, 90), 120, 90, viejo.edges, ExpandFill.SMART, true).first
        assertEquals(directoViejo.toList(), pinta(viejo).toList())
        assertEquals(directoNuevo.toList(), pinta(nuevo).toList())
        val p = Edit.Perspective(PerspectiveMath.rotatedPlane(0f, 18f, 0f), fill = ExpandFill.SMART)
        val pv = PerspectiveMath.warp(cielo(120, 90), 120, 90, p.corners, ExpandFill.SMART)
        val pn = PerspectiveMath.warp(cielo(120, 90), 120, 90, p.corners, ExpandFill.SMART, true)
        assertEquals(pv.toList(), FramePipeline.apply(cielo(120, 90), 120, 90, EditStack(), listOf(p)).first.toList())
        assertEquals(
            pn.toList(),
            FramePipeline.apply(cielo(120, 90), 120, 90, EditStack(), listOf(p.copy(fillVersion = 1))).first.toList()
        )
    }

    private fun crc(px: IntArray): Long {
        val buf = ByteBuffer.allocate(px.size * 4)
        px.forEach { buf.putInt(it) }
        return CRC32().apply { update(buf.array()) }.value
    }

    /** Congela el relleno nuevo, para que un cambio en la correccion se vea en el diff. */
    @Test
    fun `el relleno corregido no cambia sin querer`() {
        val (out, _, _) = ExpandMath.expand(
            cielo(96, 72), 96, 72,
            ExpandEdges(left = 0.2f, top = 0.1f, right = 0.15f, bottom = 0.25f),
            ExpandFill.SMART, blend = true
        )
        val c = crc(out)
        println("GOLDEN_SMART_BLEND_CRC=$c")
        assertEquals(GOLDEN_CRC, c)
    }

    private companion object {
        const val GOLDEN_CRC = 2342670067L
    }
}

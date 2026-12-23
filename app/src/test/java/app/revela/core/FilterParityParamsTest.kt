package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Los dos parametros de Snapseed que faltaban (#378): Contraste en Retrolux y Saturacion
 * en Grunge. Van encima de lo que ya pone el estilo, como la saturacion de Vintage.
 */
class FilterParityParamsTest {

    private fun pixel(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    private fun r(p: Int) = (p ushr 16) and 0xFF
    private fun g(p: Int) = (p ushr 8) and 0xFF
    private fun b(p: Int) = p and 0xFF
    private fun luma(p: Int): Double = 0.299 * r(p) + 0.587 * g(p) + 0.114 * b(p)

    private val w = 48
    private val h = 48

    /** Degradado en color: hay luces, sombras y saturacion que quitar. */
    private fun foto(): IntArray = IntArray(w * h) { i ->
        val v = (i % w) * 255 / (w - 1)
        pixel(v, (v * 0.6f).toInt(), 255 - v)
    }

    private fun render(edit: Edit): IntArray {
        val out = foto()
        FramePipeline.apply(out, w, h, EditStack(), listOf(edit))
        return out
    }

    /** Diferencia de brillo entre la columna mas clara y la mas oscura de la fila central. */
    private fun spread(px: IntArray): Double {
        val row = h / 2 * w
        val l = (0 until w).map { luma(px[row + it]) }
        return l.max() - l.min()
    }

    /** Lo lejos que esta cada pixel del gris, de media. */
    private fun chroma(px: IntArray): Double = px.map { p ->
        maxOf(r(p), g(p), b(p)) - minOf(r(p), g(p), b(p))
    }.average()

    @Test
    fun `a cero, Retrolux y Grunge pintan lo mismo que antes`() {
        val retro = Edit.Retrolux(strength = 0.6f, brightness = 0.1f, saturation = 0.2f)
        val antes = foto()
        FrameMath.applyRetrolux(antes, w, h, 0.6f, 0.1f, 0.2f, 0f, 0f, 1, RetroluxStyle.DEFAULT)
        assertTrue(antes.contentEquals(render(retro)), "Retrolux sin contraste")

        val grunge = Edit.Grunge(strength = 0.6f, brightness = 0.1f, contrast = 0.2f, texture = 0.4f)
        val antesG = foto()
        FrameMath.applyGrunge(antesG, w, h, 0.6f, 0.1f, 0.2f, 0.4f, 0f, 1, GrungeStyle.DEFAULT)
        assertTrue(antesG.contentEquals(render(grunge)), "Grunge sin saturacion")
    }

    @Test
    fun `el contraste de Retrolux separa luces y sombras`() {
        val base = spread(render(Edit.Retrolux(strength = 0.5f)))
        val mas = spread(render(Edit.Retrolux(strength = 0.5f, contrast = 0.8f)))
        val menos = spread(render(Edit.Retrolux(strength = 0.5f, contrast = -0.8f)))
        assertTrue(mas > base + 5, "mas contraste: $mas frente a $base")
        assertTrue(menos < base - 5, "menos contraste: $menos frente a $base")
    }

    @Test
    fun `la saturacion de Grunge quita y pone color`() {
        val base = chroma(render(Edit.Grunge(strength = 0.5f)))
        val mas = chroma(render(Edit.Grunge(strength = 0.5f, saturation = 0.8f)))
        val menos = chroma(render(Edit.Grunge(strength = 0.5f, saturation = -1f)))
        assertTrue(mas > base + 3, "mas saturacion: $mas frente a $base")
        assertTrue(menos < base / 3, "sin saturacion: $menos frente a $base")
    }

    /** Como los demas parametros: moverlo hace algo aunque la intensidad del estilo este a 0. */
    @Test
    fun `funcionan con la intensidad del estilo a cero`() {
        assertFalse(foto().contentEquals(render(Edit.Retrolux(contrast = 0.6f))), "Retrolux")
        assertFalse(foto().contentEquals(render(Edit.Grunge(saturation = -0.6f))), "Grunge")
    }

    @Test
    fun `una sesion guardada sin los campos nuevos los lee a cero`() {
        val stack = EditStack(listOf(Edit.Retrolux(strength = 0.5f), Edit.Grunge(strength = 0.5f)))
        val json = stack.toJson()
        // Lo que escribia la 0.2.0: sin estos dos campos.
        val viejo = json.replace(Regex(",?\"(contrast|saturation)\":0\\.0"), "")
        assertEquals(stack.toJson(), EditStack.fromJson(viejo).toJson())
    }
}

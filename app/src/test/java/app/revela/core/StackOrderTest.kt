package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * El orden de la pila tiene que notarse (#8). Hasta este cambio el pipeline recorria
 * los edits por categoria fija, asi que [Bnw, Saturation] y [Saturation, Bnw] salian
 * pixel a pixel identicos.
 */
class StackOrderTest {

    private val w = 24
    private val h = 24

    /** Base con color real: sobre un gris puro la saturacion no tiene nada que hacer. */
    private fun colour(): IntArray =
        IntArray(w * h) { i ->
            val x = i % w
            0xFF000000.toInt() or ((60 + x * 6) shl 16) or (110 shl 8) or 90
        }

    private fun render(edits: List<Edit>): IntArray {
        val px = colour()
        FramePipeline.apply(px, w, h, EditStack(edits), edits)
        return px
    }

    @Test
    fun `saturar antes o despues de blanco y negro no es lo mismo`() {
        val antes = render(listOf(Edit.Saturation(0.9f), Edit.Bnw("neutral")))
        val despues = render(listOf(Edit.Bnw("neutral"), Edit.Saturation(0.9f)))
        assertFalse(
            antes.contentEquals(despues),
            "el orden de la pila no cambia nada: el pipeline sigue yendo por categorias"
        )
    }

    @Test
    fun `saturar sobre una imagen ya en blanco y negro la deja en blanco y negro`() {
        val px = render(listOf(Edit.Bnw("neutral"), Edit.Saturation(1f)))
        // Gris de verdad: los tres canales iguales en todos los pixeles.
        for (p in px) {
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            assertEquals(r, g, "deberia seguir siendo gris")
            assertEquals(g, b, "deberia seguir siendo gris")
        }
    }

    @Test
    fun `saturar antes de blanco y negro si cambia el gris resultante`() {
        val sinSaturar = render(listOf(Edit.Bnw("neutral")))
        val saturado = render(listOf(Edit.Saturation(0.9f), Edit.Bnw("neutral")))
        assertFalse(sinSaturar.contentEquals(saturado))
    }

    @Test
    fun `la vineta antes del grano no es igual que despues`() {
        val a = render(listOf(Edit.Vignette(0.8f), Edit.Grain(0.6f)))
        val b = render(listOf(Edit.Grain(0.6f), Edit.Vignette(0.8f)))
        assertFalse(a.contentEquals(b))
    }

    @Test
    fun `una pila de solo color se sigue plegando en una pasada`() {
        // Conmutan entre si, asi que el resultado no debe depender del orden ni diferir
        // del que daba el fold de toda la vida.
        val uno = render(listOf(Edit.Exposure(0.4f), Edit.Contrast(0.3f), Edit.Saturation(0.2f)))
        val otro = render(listOf(Edit.Saturation(0.2f), Edit.Exposure(0.4f), Edit.Contrast(0.3f)))
        assertTrue(uno.contentEquals(otro), "los ajustes de color consecutivos deben conmutar")

        val adj = EffectiveAdjustments.fromEdits(
            listOf(Edit.Exposure(0.4f), Edit.Contrast(0.3f), Edit.Saturation(0.2f))
        )
        val esperado = colour()
        ColorMath.applyInPlace(esperado, ColorMath.buildLuts(adj), adj.saturation)
        assertTrue(uno.contentEquals(esperado), "una pila solo-color no debe cambiar respecto a antes de #8")
    }

    @Test
    fun `una pila vacia no toca los pixeles`() {
        assertTrue(render(emptyList()).contentEquals(colour()))
    }

    @Test
    fun `identity devuelve la imagen tal cual`() {
        val px = colour()
        val edits = listOf<Edit>(Edit.Exposure(1f), Edit.Bnw("neutral"))
        FramePipeline.apply(px, w, h, EditStack(edits), edits, identity = true)
        assertTrue(px.contentEquals(colour()))
    }

    @Test
    fun `el color se corta en dos pasadas cuando hay una capa no cromatica en medio`() {
        // Exposicion -> blanco y negro -> contraste: el contraste trabaja ya sobre el gris.
        val partido = render(listOf(Edit.Exposure(0.5f), Edit.Bnw("neutral"), Edit.Contrast(0.5f)))
        val junto = render(listOf(Edit.Exposure(0.5f), Edit.Contrast(0.5f), Edit.Bnw("neutral")))
        assertFalse(partido.contentEquals(junto))
    }

    @Test
    fun `clasificacion de capas cromaticas`() {
        assertTrue(FramePipeline.isGlobalColour(Edit.Exposure(0f)))
        assertTrue(FramePipeline.isGlobalColour(Edit.Contrast(0f)))
        assertTrue(FramePipeline.isGlobalColour(Edit.Saturation(0f)))
        assertTrue(FramePipeline.isGlobalColour(Edit.WhiteBalance(0f, 0f)))
        assertTrue(FramePipeline.isGlobalColour(Edit.TonalContrast(0f, 0f, 0f)))
        assertTrue(FramePipeline.isGlobalColour(Edit.Look("warm")))
        assertFalse(FramePipeline.isGlobalColour(Edit.Bnw("neutral")))
        assertFalse(FramePipeline.isGlobalColour(Edit.Vignette(0.5f)))
        assertFalse(FramePipeline.isGlobalColour(Edit.Grain(0.5f)))
        assertFalse(FramePipeline.isGlobalColour(Edit.Hdr(0.5f)))
    }

    @Test
    fun `el valor en curso entra en la posicion de su capa`() {
        val pila = listOf<Edit>(Edit.Exposure(0.2f), Edit.Bnw("neutral"), Edit.Vignette(0.4f))
        val merged = EffectiveAdjustments.mergeWorking(pila, listOf(Edit.Exposure(0.9f)))
        assertEquals(3, merged.size)
        assertEquals(0, merged.indexOfFirst { it is Edit.Exposure })
        assertEquals(0.9f, (merged[0] as Edit.Exposure).stops)
    }

    @Test
    fun `un valor en curso de una capa que aun no existe va al final`() {
        val pila = listOf<Edit>(Edit.Bnw("neutral"))
        val merged = EffectiveAdjustments.mergeWorking(pila, listOf(Edit.Saturation(0.5f)))
        assertEquals(2, merged.size)
        assertTrue(merged.last() is Edit.Saturation)
    }
}

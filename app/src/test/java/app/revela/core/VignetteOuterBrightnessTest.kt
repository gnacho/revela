package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Brillo exterior de la vineta en los dos sentidos, como en Snapseed (#405). */
class VignetteOuterBrightnessTest {

    private val w = 80
    private val h = 60

    private fun gris() = IntArray(w * h) { (0xFF shl 24) or (120 shl 16) or (120 shl 8) or 120 }

    private fun esquina(px: IntArray) = (px[0] ushr 16) and 0xFF

    private fun render(e: Edit.Vignette): IntArray {
        val out = gris()
        FramePipeline.apply(out, w, h, EditStack(), listOf(e))
        return out
    }

    private fun outer(e: Edit.Vignette) = ToolParams.ofVignette(e).first { it.id == ToolParams.OUTER }

    @Test
    fun `el brillo exterior es lo contrario de lo que oscurece`() {
        assertEquals(-0.4f, outer(Edit.Vignette(strength = 0.4f)).value, 1e-6f)
        assertEquals(0.3f, outer(Edit.Vignette(strength = -0.3f)).value, 1e-6f)
    }

    @Test
    fun `a la derecha aclara los bordes y a la izquierda los oscurece`() {
        val base = Edit.Vignette()
        val claro = outer(base).with(0.6f)
        val oscuro = outer(base).with(-0.6f)
        assertEquals(-0.6f, claro.strength, 1e-6f)
        assertEquals(0.6f, oscuro.strength, 1e-6f)
        assertTrue(esquina(render(claro)) > 120 + 20, "aclarar: ${esquina(render(claro))}")
        assertTrue(esquina(render(oscuro)) < 120 - 20, "oscurecer: ${esquina(render(oscuro))}")
        // El centro no lo toca el exterior.
        assertEquals(120, (render(claro)[(h / 2) * w + w / 2] ushr 16) and 0xFF)
    }

    @Test
    fun `la herramienta se abre oscureciendo, a menos cincuenta`() {
        assertEquals(-OpeningLook.STRENGTH, outer(OpeningLook.vignette()).value, 1e-6f)
    }
}

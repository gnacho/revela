package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals

/** Retocar un paso desde la lista de ediciones lo deja en su sitio (#407). */
class KeepInPlaceTest {

    private fun pila() = EditStack().apply {
        apply(Edit.Exposure(0.3f))
        apply(Edit.Vignette(0.5f))
        apply(Edit.Grain(0.4f))
    }

    private fun orden(s: EditStack) = s.edits.map { it.toolId }

    @Test
    fun `sin ancla la capa confirmada se va al final`() {
        val s = pila()
        s.apply(Edit.Exposure(0.6f))
        assertEquals(listOf(Tool.VIGNETTE, Tool.GRAIN, Tool.EXPOSURE), orden(s))
    }

    @Test
    fun `con ancla se sustituye en su sitio`() {
        val s = pila()
        s.keepInPlace = idsOf(s, Tool.EXPOSURE)
        s.apply(Edit.Exposure(0.6f))
        assertEquals(listOf(Tool.EXPOSURE, Tool.VIGNETTE, Tool.GRAIN), orden(s))
        assertEquals(0.6f, (s.edits.first() as Edit.Exposure).stops, 1e-6f)
    }

    @Test
    fun `el ancla de una herramienta no frena a las demas`() {
        val s = pila()
        s.keepInPlace = idsOf(s, Tool.EXPOSURE)
        s.apply(Edit.Vignette(0.9f))
        assertEquals(listOf(Tool.EXPOSURE, Tool.GRAIN, Tool.VIGNETTE), orden(s))
    }

    @Test
    fun `applyAll respeta el ancla y lo nuevo va al final, con un solo deshacer`() {
        val s = pila()
        s.keepInPlace = idsOf(s, Tool.EXPOSURE, Tool.CONTRAST)
        s.applyAll(listOf(Edit.Exposure(0.6f), Edit.Contrast(0.2f)))
        assertEquals(listOf(Tool.EXPOSURE, Tool.VIGNETTE, Tool.GRAIN, Tool.CONTRAST), orden(s))
        s.undo()
        assertEquals(listOf(Tool.EXPOSURE, Tool.VIGNETTE, Tool.GRAIN), orden(s))
        assertEquals(0.3f, (s.edits.first() as Edit.Exposure).stops, 1e-6f)
    }

    @Test
    fun `con ancla, una capa que se queda sin efecto se sigue quitando`() {
        val s = pila()
        s.apply(Edit.Perspective(corners = PerspectiveCorners(tlX = 0.17f, tlY = 0.18f)))
        s.apply(Edit.Grain(0.5f))
        s.keepInPlace = idsOf(s, Tool.PERSPECTIVE)
        s.apply(Edit.Perspective())
        assertEquals(listOf(Tool.EXPOSURE, Tool.VIGNETTE, Tool.GRAIN), orden(s))
    }

    /** Ids de las capas de [tools]: el ancla va por capa desde #409. */
    private fun idsOf(s: EditStack, vararg tools: String): Set<String> =
        s.layerIds.filterIndexed { i, _ -> s.edits[i].toolId in tools }.toSet()
}

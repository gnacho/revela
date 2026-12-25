package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Insertar en mitad de la pila corta la previa en el punto de insercion (#474).
 *
 * Como en Snapseed: lo de detras no se pinta mientras se inserta, la hoja lo atenua y al
 * confirmar se vuelve a aplicar. La pila no cambia; solo la vista.
 */
class InsertPreviewTest {

    private fun pila(): EditStack = EditStack().apply {
        apply(Edit.Vignette(0.5f))
        apply(Edit.Grain(0.3f))
        apply(Edit.Details(0.2f, 0.1f))
    }

    @Test
    fun `sin slot no se esconde nada`() {
        val s = pila()
        assertTrue(LayerList.afterSlot(s.layerIds, null).isEmpty())
        assertTrue(LayerList.afterSlot(s.layerIds, "no-existe").isEmpty())
    }

    @Test
    fun `con slot se esconden las capas de detras y la hoja las marca`() {
        val s = pila()
        val ids = s.layerIds
        s.insertAfter = ids[0]
        assertEquals(setOf(ids[1], ids[2]), LayerList.afterSlot(s.layerIds, s.insertAfter))
        val rows = LayerList.rows(s, emptySet()) { it.toolId }
        assertEquals(listOf(false, true, true), rows.map { it.pending })
        assertEquals(listOf(true, false, false), rows.map { it.insertionPoint })
        val vista = LayerList.visibleStack(s, LayerList.afterSlot(s.layerIds, s.insertAfter))
        assertEquals(listOf(Tool.VIGNETTE), vista.edits.map { it.toolId })
    }

    @Test
    fun `la capa que se esta insertando se ve y al cerrar el paso vuelve todo`() {
        val s = pila()
        s.insertAfter = s.layerIds[0]
        s.beginStep()
        val copia = s.copy()
        copia.apply(Edit.GrainyFilm(strength = 0.4f))
        val vista = LayerList.visibleStack(copia, LayerList.afterSlot(copia.layerIds, copia.insertAfter))
        assertEquals(listOf(Tool.VIGNETTE, Tool.GRAINY_FILM), vista.edits.map { it.toolId })

        s.apply(Edit.GrainyFilm(strength = 0.4f))
        s.endStep()
        assertTrue(LayerList.afterSlot(s.layerIds, s.insertAfter).isEmpty())
        assertTrue(LayerList.rows(s, emptySet()) { it.toolId }.none { it.pending })
    }
}

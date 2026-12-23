package app.revela

import app.revela.core.Edit
import app.revela.core.LayerMask
import app.revela.core.Tool
import app.revela.core.ToolCompare
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Comparar con antes de abrir la herramienta (#370). */
class ToolCompareTest {

    /** Los ids de la lista de exclusion tienen que ser los de EditorTool, no parecidos. */
    @Test
    fun notOfferedWhereTheEyeWouldShowNothing() {
        for (t in listOf(EditorTool.CROP, EditorTool.ROTATE, EditorTool.MASK)) {
            assertFalse(ToolCompare.offered(t.id), t.name)
        }
        assertFalse(ToolCompare.offered(null), "sin herramienta el ojo es el del original")
    }

    @Test
    fun offeredInEveryOtherTool() {
        val excluidas = setOf(EditorTool.CROP, EditorTool.ROTATE, EditorTool.MASK)
        for (t in EditorTool.entries - excluidas) {
            assertTrue(ToolCompare.offered(t.id), t.name)
        }
    }

    private val antes = listOf(Edit.Exposure(stops = 0.5f), Edit.Vignette(strength = 0.3f))
    private val ahora = listOf(Edit.Exposure(stops = 0.5f), Edit.Vignette(strength = 0.9f))

    @Test
    fun comparingShowsTheStackAsItWasWhenTheToolOpened() {
        assertEquals(antes, ToolCompare.edits(ahora, antes, comparing = true, hidden = emptySet()))
    }

    @Test
    fun notComparingOrNoSnapshotLeavesTheLivePreviewAlone() {
        assertEquals(ahora, ToolCompare.edits(ahora, antes, comparing = false, hidden = emptySet()))
        assertEquals(ahora, ToolCompare.edits(ahora, null, comparing = true, hidden = emptySet()))
    }

    /** Una capa oculta sigue oculta al comparar, igual que en la vista normal. */
    @Test
    fun hiddenLayersStayHiddenWhileComparing() {
        assertEquals(
            listOf(Edit.Vignette(strength = 0.3f)),
            ToolCompare.edits(ahora, antes, comparing = true, hidden = setOf(Tool.EXPOSURE))
        )
    }

    @Test
    fun masksFollowTheSameRule() {
        val m0 = mapOf(Tool.VIGNETTE to LayerMask(emptyList(), inverted = false))
        val m1 = mapOf(Tool.VIGNETTE to LayerMask(emptyList(), inverted = true))
        assertEquals(m0, ToolCompare.masks(m1, m0, comparing = true))
        assertEquals(m1, ToolCompare.masks(m1, m0, comparing = false))
        assertEquals(m1, ToolCompare.masks(m1, null, comparing = true))
    }
}

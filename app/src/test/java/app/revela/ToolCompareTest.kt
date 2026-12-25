package app.revela

import app.revela.core.Edit
import app.revela.core.EditStack
import app.revela.core.HealStroke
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

    private val antesStack = EditStack(listOf(Edit.Exposure(stops = 0.5f), Edit.Vignette(strength = 0.3f)))
    private val ahoraStack = EditStack(listOf(Edit.Exposure(stops = 0.5f), Edit.Vignette(strength = 0.9f)))

    @Test
    fun comparingShowsTheStackAsItWasWhenTheToolOpened() {
        assertEquals(
            antesStack.edits,
            ToolCompare.stack(ahoraStack, antesStack, comparing = true, hidden = emptySet()).edits
        )
    }

    @Test
    fun notComparingOrNoSnapshotLeavesTheLivePreviewAlone() {
        assertEquals(
            ahoraStack.edits,
            ToolCompare.stack(ahoraStack, antesStack, comparing = false, hidden = emptySet()).edits
        )
        assertEquals(
            ahoraStack.edits,
            ToolCompare.stack(ahoraStack, null, comparing = true, hidden = emptySet()).edits
        )
    }

    /** Una capa oculta sigue oculta al comparar, igual que en la vista normal. */
    @Test
    fun hiddenLayersStayHiddenWhileComparing() {
        assertEquals(
            listOf(Edit.Vignette(strength = 0.3f)),
            ToolCompare.stack(ahoraStack, antesStack, comparing = true, hidden = setOf(Tool.EXPOSURE)).edits
        )
    }

    @Test
    fun masksFollowTheSameRule() {
        val m0 = LayerMask(listOf(HealStroke(radiusNorm = 0.2f, xs = listOf(0.5f), ys = listOf(0.5f))), inverted = false)
        val m1 = LayerMask(listOf(HealStroke(radiusNorm = 0.2f, xs = listOf(0.5f), ys = listOf(0.5f))), inverted = true)
        val atOpen = EditStack(listOf(Edit.Vignette(strength = 0.3f)), mapOf(Tool.VIGNETTE to m0))
        val live = EditStack(listOf(Edit.Vignette(strength = 0.3f)), mapOf(Tool.VIGNETTE to m1))
        assertEquals(m0, ToolCompare.stack(live, atOpen, comparing = true, hidden = emptySet()).layerMasks[Tool.VIGNETTE])
        assertEquals(m1, ToolCompare.stack(live, atOpen, comparing = false, hidden = emptySet()).layerMasks[Tool.VIGNETTE])
        assertEquals(m1, ToolCompare.stack(live, null, comparing = true, hidden = emptySet()).layerMasks[Tool.VIGNETTE])
    }

    /** #441: el manten pulsado sobre la foto vale donde el ojo, salvo al pintar. */
    @Test
    fun holdOnThePhotoRevealsBeforeExceptWherePaintingStarts() {
        for (t in listOf(EditorTool.BRUSH, EditorTool.HEAL)) {
            assertFalse(ToolCompare.holdOffered(t.id), t.name)
        }
        for (t in listOf(EditorTool.CROP, EditorTool.ROTATE, EditorTool.MASK)) {
            assertFalse(ToolCompare.holdOffered(t.id), t.name)
        }
        assertFalse(ToolCompare.holdOffered(null), "sin herramienta manda showOriginal (#423)")
        val fuera = setOf(
            EditorTool.CROP, EditorTool.ROTATE, EditorTool.MASK, EditorTool.BRUSH, EditorTool.HEAL
        )
        for (t in EditorTool.entries - fuera) {
            assertTrue(ToolCompare.holdOffered(t.id), t.name)
        }
    }
}

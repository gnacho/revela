package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UndoCapTest {

    private fun stroke(i: Int) = HealStroke(0.05f, listOf(i * 0.01f), listOf(0.5f))

    @Test
    fun `la pila de deshacer no crece sin limite`() {
        val stack = EditStack()
        repeat(EditStack.MAX_UNDO * 3) { stack.applyHealStroke(stroke(it)) }
        assertEquals(EditStack.MAX_UNDO, stack.undoDepth)
    }

    @Test
    fun `por debajo del tope se guardan todos los pasos`() {
        val stack = EditStack()
        repeat(10) { stack.applyHealStroke(stroke(it)) }
        assertEquals(10, stack.undoDepth)
    }

    @Test
    fun `deshacer sigue funcionando tras pasar del tope`() {
        val stack = EditStack()
        repeat(EditStack.MAX_UNDO + 20) { stack.applyHealStroke(stroke(it)) }
        val before = stack.healStrokes().size
        assertTrue(stack.undo())
        assertEquals(before - 1, stack.healStrokes().size)
    }

    @Test
    fun `se descarta el paso mas antiguo, no el mas reciente`() {
        val stack = EditStack()
        repeat(EditStack.MAX_UNDO + 1) { stack.applyHealStroke(stroke(it)) }
        // Deshacer hasta el fondo: el estado mas viejo alcanzable ya tiene trazos,
        // porque la instantanea vacia inicial fue la que se descarto.
        var steps = 0
        while (stack.undo()) steps++
        assertEquals(EditStack.MAX_UNDO, steps)
        assertTrue(stack.healStrokes().isNotEmpty())
        assertFalse(stack.canUndo)
    }

    @Test
    fun `rehacer recupera lo deshecho`() {
        val stack = EditStack()
        repeat(5) { stack.applyHealStroke(stroke(it)) }
        stack.undo()
        stack.undo()
        assertEquals(3, stack.healStrokes().size)
        assertTrue(stack.redo())
        assertEquals(4, stack.healStrokes().size)
    }
}

package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Historial de la visita a Sanacion: trazos + cursor, con deshacer y rehacer de uno en uno
 * (#421).
 */
class HealSessionTest {

    private fun trazo(x: Float, y: Float, r: Float = 0.05f) =
        HealStroke(radiusNorm = r, xs = listOf(x), ys = listOf(y))

    @Test
    fun `empieza vacia y sin nada que deshacer ni rehacer`() {
        val s = HealSession()
        assertEquals(0, s.cursor)
        assertTrue(s.visible.isEmpty())
        assertFalse(s.canUndo)
        assertFalse(s.canRedo)
    }

    @Test
    fun `anadir trazos avanza el cursor y lo deja todo visible`() {
        val s = HealSession()
            .add(trazo(0.1f, 0.1f))
            .add(trazo(0.2f, 0.2f))
        assertEquals(2, s.cursor)
        assertEquals(listOf(0.1f, 0.2f), s.visible.map { it.xs[0] })
        assertTrue(s.canUndo)
        assertFalse(s.canRedo)
    }

    @Test
    fun `deshacer baja el cursor y rehacer lo sube, sin salirse`() {
        val s = HealSession()
            .add(trazo(0.1f, 0.1f))
            .add(trazo(0.2f, 0.2f))
            .add(trazo(0.3f, 0.3f))
        val un = s.undo()
        assertEquals(2, un.cursor)
        assertEquals(listOf(0.1f, 0.2f), un.visible.map { it.xs[0] })
        assertTrue(un.canUndo)
        assertTrue(un.canRedo)

        val cero = un.undo().undo()
        assertEquals(0, cero.cursor)
        assertTrue(cero.visible.isEmpty())
        assertFalse(cero.canUndo)
        assertTrue(cero.canRedo)

        // Deshacer en el tope no se pasa.
        assertEquals(0, cero.undo().cursor)

        val rehecho = cero.redo().redo().redo()
        assertEquals(3, rehecho.cursor)
        // Rehacer en el tope no se pasa.
        assertEquals(3, rehecho.redo().cursor)
        assertFalse(rehecho.canRedo)
    }

    @Test
    fun `un trazo nuevo descarta el rehacer pendiente`() {
        val s = HealSession()
            .add(trazo(0.1f, 0.1f))
            .add(trazo(0.2f, 0.2f))
            .add(trazo(0.3f, 0.3f))
        val un = s.undo() // cursor 2, rehacer pendiente con el tercero
        val nuevo = un.add(trazo(0.9f, 0.9f))
        assertEquals(3, nuevo.cursor)
        assertEquals(listOf(0.1f, 0.2f, 0.9f), nuevo.visible.map { it.xs[0] })
        assertFalse(nuevo.canRedo, "el trazo descartado ya no se puede rehacer")
    }

    @Test
    fun `visible es justo lo que Aplicar confirma`() {
        val s = HealSession()
            .add(trazo(0.1f, 0.1f))
            .add(trazo(0.2f, 0.2f))
            .undo()
        val stack = EditStack()
        stack.setHeal(s.visible)
        assertEquals(listOf(0.1f), stack.healStrokes().map { it.xs[0] })
    }

    @Test
    fun `Aplicar con todo deshecho quita la capa de sanado`() {
        val stack = EditStack()
        stack.setHeal(listOf(trazo(0.1f, 0.1f)))
        assertTrue(stack.healStrokes().isNotEmpty())
        stack.setHeal(emptyList())
        assertTrue(stack.healStrokes().isEmpty(), "la capa desaparece si no queda trazo")
    }

    @Test
    fun `Aplicar sin nada no toca la pila`() {
        val stack = EditStack()
        assertFalse(stack.setHeal(emptyList()))
        assertFalse(stack.setHeal(emptyList()), "una pila sin sanado no cambia")
    }

    @Test
    fun `confirmar sin tocar nada no gasta un deshacer`() {
        val stack = EditStack()
        stack.setHeal(listOf(trazo(0.1f, 0.1f), trazo(0.2f, 0.2f)))
        val antes = stack.undoDepth
        assertFalse(stack.setHeal(stack.healStrokes()), "los mismos trazos no cambian la pila")
        assertEquals(antes, stack.undoDepth)
    }
}

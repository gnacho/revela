package app.revela.core

import app.revela.EditorTool
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Previa en vivo del trazo en curso (#455). */
class LiveStrokeTest {

    @Test
    fun `solo Pincel y la mascara pintan en vivo`() {
        assertTrue(LiveStroke.previews(EditorTool.BRUSH.id))
        assertTrue(LiveStroke.previews(EditorTool.MASK.id))
        // Sanacion cura al levantar el dedo (#421).
        assertFalse(LiveStroke.previews(EditorTool.HEAL.id))
        assertFalse(LiveStroke.previews(null))
    }

    @Test
    fun `sin trazo no hay capa pendiente`() {
        assertNull(PendingStrokes.brushLayer(null, "exposure", emptyList(), emptyList(), emptyList(), 0.05f, 0.5f))
    }

    @Test
    fun `la capa pendiente es la misma cuenta que el boton Aplicar`() {
        val xs = listOf(0.1f, 0.2f, 0.3f, 0.7f, 0.8f)
        val ys = listOf(0.1f, 0.1f, 0.1f, 0.6f, 0.6f)
        val breaks = listOf(3)
        val previa = BrushStrokes.with(null, "exposure", HealStroke(0.04f, listOf(0.5f), listOf(0.5f)), 0.3f)
        val pasadas = PendingStrokes.split(xs, ys, breaks, 0.05f)
        val esperado = pasadas.drop(1).fold(BrushStrokes.with(previa, "exposure", pasadas.first(), 0.6f)) { acc, st ->
            BrushStrokes.with(acc, "exposure", st, 0.6f)
        }
        val capa = PendingStrokes.brushLayer(previa, "exposure", xs, ys, breaks, 0.05f, 0.6f)
        assertEquals(esperado, capa)
        // Dos pasadas mas la que ya habia: las pasadas no se unen (#391).
        assertEquals(3, capa!!.strokes.size)
    }
}

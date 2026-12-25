package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Pasadas de Pincel aplicadas al levantar el dedo y confirmadas de golpe (#466). */
class BrushSessionTest {

    private fun trazo(x: Float) = HealStroke(0.05f, listOf(x, x + 0.1f), listOf(0.5f, 0.5f))
    private fun pasada(x: Float, param: String = "exposure", amount: Float = 0.5f) =
        BrushSession.Pass(param, trazo(x), amount)

    @Test
    fun `deshacer y rehacer se mueven de pasada en pasada`() {
        var s = BrushSession().add(pasada(0.1f)).add(pasada(0.3f))
        assertEquals(2, s.visible.size)
        s = s.undo()
        assertEquals(listOf(pasada(0.1f)), s.visible)
        assertTrue(s.canRedo)
        s = s.add(pasada(0.6f))
        assertEquals(listOf(pasada(0.1f), pasada(0.6f)), s.visible, "pintar tras deshacer tira el rehacer")
        assertFalse(s.canRedo)
    }

    @Test
    fun `aplicar la sesion da lo mismo que el boton pasada a pasada`() {
        val antes = EditStack()
        antes.apply(BrushStrokes.with(null, "exposure", trazo(0.1f), 0.5f))
        antes.apply(BrushStrokes.with(antes.edits.single() as Edit.Brush, "exposure", trazo(0.3f), 1f))
        antes.apply(BrushStrokes.with(null, "saturation", trazo(0.5f), 0.25f))

        val ahora = EditStack()
        BrushSession()
            .add(pasada(0.1f))
            .add(pasada(0.3f, amount = 1f))
            .add(pasada(0.5f, "saturation", 0.25f))
            .applyTo(ahora)
        assertEquals(antes.edits, ahora.edits)
    }

    @Test
    fun `borrar todo lo pintado quita la capa`() {
        val stack = EditStack()
        BrushSession().add(pasada(0.1f, amount = 0f)).applyTo(stack)
        assertTrue(stack.edits.isEmpty(), "una capa que no pinta nada no entra")
    }

    @Test
    fun `el tick confirma la visita en un solo paso de deshacer`() {
        val stack = EditStack(listOf(Edit.Exposure(stops = 1f)))
        val copia = stack.copy()
        BrushSession().add(pasada(0.1f)).add(pasada(0.4f, "saturation")).applyTo(copia)
        assertTrue(stack.commit(copia))
        assertEquals(3, stack.edits.size)
        stack.undo()
        assertEquals(listOf<Edit>(Edit.Exposure(stops = 1f)), stack.edits, "un tick, un deshacer")
    }

    @Test
    fun `confirmar sin pintar no gasta paso`() {
        val stack = EditStack(listOf(Edit.Exposure(stops = 1f)))
        assertFalse(stack.commit(stack.copy()))
        assertFalse(stack.canUndo)
    }

    @Test
    fun `una visita nueva no copia los trazos de una capa anterior`() {
        val vieja = BrushStrokes.with(null, "exposure", trazo(0.1f), 0.5f)
        val stack = EditStack(listOf(vieja))
        // Abrir Pincel desde el menu: paso abierto sin anclas, la pincelada crea capa nueva.
        stack.beginStep()
        val copia = stack.copy()
        BrushSession().add(pasada(0.6f)).applyTo(copia)
        stack.commit(copia)
        val capas = stack.edits.filterIsInstance<Edit.Brush>()
        assertEquals(2, capas.size)
        assertEquals(listOf(trazo(0.6f)), capas[1].strokes, "solo lo pintado en esta visita (#470)")
    }

    @Test
    fun `reabrir la capa suma a sus trazos`() {
        val vieja = BrushStrokes.with(null, "exposure", trazo(0.1f), 0.5f)
        val stack = EditStack(listOf(vieja))
        stack.beginStep(setOf(stack.layerIds.single()))
        val copia = stack.copy()
        BrushSession().add(pasada(0.6f)).applyTo(copia)
        stack.commit(copia)
        assertEquals(listOf(trazo(0.1f), trazo(0.6f)), (stack.edits.single() as Edit.Brush).strokes)
    }
}

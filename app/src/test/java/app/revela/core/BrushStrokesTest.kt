package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * La cuenta de como se acumulan las pinceladas y de quien pone la intensidad (#270).
 */
class BrushStrokesTest {

    private fun trazo(x: Float, y: Float, r: Float = 0.08f) =
        HealStroke(radiusNorm = r, xs = listOf(x), ys = listOf(y))

    @Test
    fun `la primera pincelada estrena la capa`() {
        val capa = BrushStrokes.with(null, BrushMath.EXPOSURE, trazo(0.3f, 0.5f), 0.7f)
        assertEquals(BrushMath.EXPOSURE, capa.param)
        assertEquals(1, capa.strokes.size)
        assertEquals(listOf(0.7f), capa.amounts)
    }

    @Test
    fun `la segunda pincelada se suma a la primera en vez de sustituirla`() {
        // Era el bug: pintar una segunda zona borraba la primera porque la capa solo
        // guardaba una brochada y `EditStack.apply` reemplaza por toolId.
        val una = BrushStrokes.with(null, BrushMath.EXPOSURE, trazo(0.3f, 0.5f), 0.7f)
        val dos = BrushStrokes.with(una, BrushMath.EXPOSURE, trazo(0.7f, 0.5f), 0.7f)
        assertEquals(2, dos.strokes.size)
        assertEquals(0.3f, dos.strokes[0].xs[0], "la primera pincelada tiene que seguir ahi")
        assertEquals(0.7f, dos.strokes[1].xs[0])
    }

    @Test
    fun `cada pincelada se queda con la intensidad que tenia el mando`() {
        val una = BrushStrokes.with(null, BrushMath.EXPOSURE, trazo(0.3f, 0.5f), 1f)
        val dos = BrushStrokes.with(una, BrushMath.EXPOSURE, trazo(0.7f, 0.5f), 0.2f)
        assertEquals(listOf(1f, 0.2f), dos.amounts)
    }

    @Test
    fun `la pincelada nueva va al final`() {
        // El orden es el de pintado y manda la ultima: es lo que deja repasar una zona
        // para subirla, bajarla o borrarla.
        val una = BrushStrokes.with(null, BrushMath.SATURATION, trazo(0.3f, 0.5f), 0.5f)
        val dos = BrushStrokes.with(una, BrushMath.SATURATION, trazo(0.9f, 0.1f), -0.5f)
        assertEquals(0.9f, dos.strokes.last().xs[0])
        assertEquals(-0.5f, dos.amounts.last())
    }

    @Test
    fun `una capa de otro parametro no arrastra sus pinceladas`() {
        // Cada parametro es su propia capa ("brush:exposure", "brush:saturation"). Si se
        // pasara la capa equivocada, las pinceladas de exposicion acabarian pintando
        // saturacion.
        val expo = BrushStrokes.with(null, BrushMath.EXPOSURE, trazo(0.3f, 0.5f), 0.7f)
        val sat = BrushStrokes.with(expo, BrushMath.SATURATION, trazo(0.7f, 0.5f), 0.4f)
        assertEquals(1, sat.strokes.size)
        assertEquals(BrushMath.SATURATION, sat.param)
    }

    @Test
    fun `una sesion anterior a 270 lee su intensidad de capa en todas las pinceladas`() {
        // Lo guardado antes no tiene lista de intensidades: lleva una sola para la capa
        // entera, que es lo que esas pinceladas tenian.
        val vieja = Edit.Brush(
            param = BrushMath.EXPOSURE,
            amount = 0.6f,
            strokes = listOf(trazo(0.3f, 0.5f), trazo(0.7f, 0.5f))
        )
        assertEquals(listOf(0.6f, 0.6f), BrushStrokes.dabs(vieja).map { it.amount })
    }

    @Test
    fun `una lista de intensidades corta se completa con la de la capa`() {
        // No deberia pasar, pero si una sesion llega a medio escribir no puede reventar:
        // lo que falta se lee como lo leia la version anterior.
        val mixta = Edit.Brush(
            param = BrushMath.EXPOSURE,
            amount = 0.6f,
            strokes = listOf(trazo(0.3f, 0.5f), trazo(0.7f, 0.5f)),
            amounts = listOf(0.1f)
        )
        assertEquals(listOf(0.1f, 0.6f), BrushStrokes.dabs(mixta).map { it.amount })
    }

    @Test
    fun `la capa conserva como intensidad suelta la de la ultima pincelada`() {
        // Una version anterior de la app que abra esta sesion solo sabe leer `amount`. Que
        // vea el valor con el que se dejo el mando es mejor que un cero.
        val una = BrushStrokes.with(null, BrushMath.EXPOSURE, trazo(0.3f, 0.5f), 0.7f)
        val dos = BrushStrokes.with(una, BrushMath.EXPOSURE, trazo(0.7f, 0.5f), -0.4f)
        assertEquals(-0.4f, dos.amount)
    }

    @Test
    fun `una capa sin pinceladas o toda a cero no pinta`() {
        assertTrue(BrushStrokes.isEmpty(Edit.Brush(BrushMath.EXPOSURE, 0.8f)))
        val cero = BrushStrokes.with(null, BrushMath.EXPOSURE, trazo(0.5f, 0.5f), 0f)
        assertTrue(BrushStrokes.isEmpty(cero), "una sola pincelada a cero no pinta nada")
        val borrada = BrushStrokes.with(cero, BrushMath.EXPOSURE, trazo(0.2f, 0.2f), 0f)
        assertTrue(BrushStrokes.isEmpty(borrada))
    }

    @Test
    fun `una capa con una sola pincelada con fuerza si pinta`() {
        val capa = BrushStrokes.with(null, BrushMath.EXPOSURE, trazo(0.5f, 0.5f), 0.01f)
        assertFalse(BrushStrokes.isEmpty(capa))
    }

    @Test
    fun `una pincelada a cero entre dos con fuerza no apaga la capa`() {
        // `isEmpty` mira si queda ALGO que pintar, no si la ultima fue un borrado.
        val una = BrushStrokes.with(null, BrushMath.EXPOSURE, trazo(0.2f, 0.2f), 0.9f)
        val borra = BrushStrokes.with(una, BrushMath.EXPOSURE, trazo(0.8f, 0.8f), 0f)
        assertFalse(BrushStrokes.isEmpty(borra))
    }
}

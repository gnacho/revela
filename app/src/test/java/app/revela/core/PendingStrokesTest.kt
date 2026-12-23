package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Pasadas pendientes de Pincel y Sanacion: una por trazo, sin puentes (#391, #390). */
class PendingStrokesTest {

    private val xs = listOf(0.1f, 0.2f, 0.8f, 0.9f, 0.5f)
    private val ys = listOf(0.1f, 0.1f, 0.7f, 0.7f, 0.5f)

    @Test
    fun `sin cortes es un solo trazo, como antes`() {
        assertEquals(listOf(HealStroke(0.05f, xs, ys)), PendingStrokes.split(xs, ys, emptyList(), 0.05f))
    }

    @Test
    fun `cada pasada es su propio trazo`() {
        val s = PendingStrokes.split(xs, ys, listOf(2, 4), 0.05f)
        assertEquals(
            listOf(
                HealStroke(0.05f, listOf(0.1f, 0.2f), listOf(0.1f, 0.1f)),
                HealStroke(0.05f, listOf(0.8f, 0.9f), listOf(0.7f, 0.7f)),
                // Un toque: un trazo de un solo punto.
                HealStroke(0.05f, listOf(0.5f), listOf(0.5f))
            ),
            s
        )
    }

    @Test
    fun `cortes fuera de rango, repetidos o desordenados no rompen nada`() {
        val s = PendingStrokes.split(xs, ys, listOf(4, 0, 2, 2, 9), 0.05f)
        assertEquals(listOf(2, 2, 1), s.map { it.xs.size })
    }

    @Test
    fun `sin puntos no hay trazos`() {
        assertTrue(PendingStrokes.split(emptyList(), emptyList(), listOf(1), 0.05f).isEmpty())
    }

    @Test
    fun `la mascara de dos pasadas no cura el hueco entre ellas`() {
        val pasadas = PendingStrokes.split(xs.take(4), ys.take(4), listOf(2), 0.02f)
        val juntas = PendingStrokes.split(xs.take(4), ys.take(4), emptyList(), 0.02f)
        // Punto a medio camino entre las dos manchas: (0.5, 0.4) en una imagen de 100x100.
        val enMedio = 40 * 100 + 50
        assertTrue(HealMath.buildMask(juntas, 100, 100)[enMedio])
        assertTrue(!HealMath.buildMask(pasadas, 100, 100)[enMedio])
    }
}

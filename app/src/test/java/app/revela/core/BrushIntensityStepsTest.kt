package app.revela.core

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Los pasos de intensidad del pincel (#428): discretos, con la goma en el 0 y simetricos
 * alrededor de ella, con la misma rejilla que la opacidad de la mascara.
 */
class BrushIntensityStepsTest {

    @Test
    fun `el 0 es la goma y queda entre negativos y positivos`() {
        val s = BrushMath.INTENSITY_STEPS
        assertTrue(0f in s, "la goma tiene que ser un paso")
        val neg = s.filter { it < 0f }
        val pos = s.filter { it > 0f }
        assertTrue(neg.isNotEmpty() && pos.isNotEmpty(), "tiene que haber de los dos signos")
    }

    @Test
    fun `los pasos van de -1 a 1 en orden creciente`() {
        val s = BrushMath.INTENSITY_STEPS
        assertEquals(-1f, s.first())
        assertEquals(1f, s.last())
        assertTrue(s.zipWithNext().all { (a, b) -> a < b }, "pasos en orden creciente")
    }

    @Test
    fun `los pasos positivos son el espejo de los negativos`() {
        val s = BrushMath.INTENSITY_STEPS
        val neg = s.filter { it < 0f }.map { -it }.sorted()
        val pos = s.filter { it > 0f }.sorted()
        assertEquals(pos, neg, "mismos escalones a un lado y otro de la goma")
    }

    @Test
    fun `los pasos usan la misma rejilla que la opacidad de la mascara`() {
        // La mascara va de cuarto en cuarto (0, 25, 50, 75, 100). El pincel, en el rango
        // con signo, ofrece los mismos escalones para no desparejar las dos herramientas.
        val magnitudes = BrushMath.INTENSITY_STEPS
            .map { abs(it) }
            .filter { it > 0f }
            .distinct()
            .sorted()
        assertEquals(listOf(0.25f, 0.5f, 0.75f, 1f), magnitudes)
    }

    @Test
    fun `las flechas recorren los pasos y topan en los extremos`() {
        assertEquals(0.75f, BrushMath.stepIntensity(0.5f, 1))
        assertEquals(0f, BrushMath.stepIntensity(0.25f, -1))
        assertEquals(-0.25f, BrushMath.stepIntensity(0f, -1))
        assertEquals(1f, BrushMath.stepIntensity(1f, 1))
        assertEquals(-1f, BrushMath.stepIntensity(-1f, -1))
        // Un valor fuera de la lista salta al paso mas cercano en esa direccion.
        assertEquals(0.5f, BrushMath.stepIntensity(0.37f, 1))
        assertEquals(0.25f, BrushMath.stepIntensity(0.37f, -1))
    }
}

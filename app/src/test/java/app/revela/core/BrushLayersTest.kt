package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Regresion: la pila puede tener un pincel por parametro y todos deben renderizarse. */
class BrushLayersTest {

    private val w = 48
    private val h = 48

    private fun gray(v: Int): IntArray =
        IntArray(w * h) { 0xFF000000.toInt() or (v shl 16) or (v shl 8) or v }

    /** Base con color real: sobre un gris puro la saturacion no tiene nada que hacer. */
    private fun colour(): IntArray =
        IntArray(w * h) { 0xFF000000.toInt() or (150 shl 16) or (110 shl 8) or 90 }

    private fun strokeAt(x: Float, y: Float) =
        listOf(HealStroke(radiusNorm = 0.3f, xs = listOf(x), ys = listOf(y)))

    private fun render(edits: List<Edit>, base: IntArray = colour()): IntArray {
        val px = base
        FramePipeline.apply(px, w, h, EditStack(edits), edits)
        return px
    }

    @Test
    fun `dos capas de pincel distintas conviven en la pila`() {
        val stack = EditStack()
        stack.apply(Edit.Brush(BrushMath.EXPOSURE, 0.8f, strokeAt(0.3f, 0.5f)))
        stack.apply(Edit.Brush(BrushMath.SATURATION, 0.8f, strokeAt(0.7f, 0.5f)))
        assertEquals(2, stack.edits.count { it is Edit.Brush })
    }

    @Test
    fun `la segunda capa de pincel tambien se aplica`() {
        val first = Edit.Brush(BrushMath.EXPOSURE, 0.9f, strokeAt(0.3f, 0.5f))
        val second = Edit.Brush(BrushMath.TEMPERATURE, 0.9f, strokeAt(0.7f, 0.5f))

        val onlyFirst = render(listOf(first))
        val both = render(listOf(first, second))

        assertFalse(onlyFirst.contentEquals(both), "la segunda capa no cambio ningun pixel")
    }

    @Test
    fun `cada capa actua en su propia zona`() {
        val left = Edit.Brush(BrushMath.EXPOSURE, 0.9f, strokeAt(0.25f, 0.5f))
        val right = Edit.Brush(BrushMath.EXPOSURE, -0.9f, strokeAt(0.75f, 0.5f))
        val px = render(listOf(left, right), gray(120))

        val row = h / 2
        val lit = px[row * w + w / 4] and 0xFF
        val dark = px[row * w + 3 * w / 4] and 0xFF
        assertTrue(lit > 120, "izquierda deberia aclarar: $lit")
        assertTrue(dark < 120, "derecha deberia oscurecer: $dark")
    }

    @Test
    fun `tres capas se acumulan`() {
        val base = Edit.Brush(BrushMath.EXPOSURE, 0.5f, strokeAt(0.5f, 0.5f))
        val one = render(listOf(base))
        val two = render(listOf(base, Edit.Brush(BrushMath.SATURATION, 0.9f, strokeAt(0.5f, 0.5f))))
        val three = render(
            listOf(
                base,
                Edit.Brush(BrushMath.SATURATION, 0.9f, strokeAt(0.5f, 0.5f)),
                Edit.Brush(BrushMath.TEMPERATURE, 0.9f, strokeAt(0.5f, 0.5f))
            )
        )
        assertFalse(one.contentEquals(two), "1 vs 2 capas")
        assertFalse(two.contentEquals(three), "2 vs 3 capas")
    }

    @Test
    fun `una capa sin trazos no altera el marco`() {
        val withStrokes = Edit.Brush(BrushMath.EXPOSURE, 0.9f, strokeAt(0.5f, 0.5f))
        val empty = Edit.Brush(BrushMath.SATURATION, 0.9f, emptyList())
        assertTrue(render(listOf(withStrokes)).contentEquals(render(listOf(withStrokes, empty))))
    }
}

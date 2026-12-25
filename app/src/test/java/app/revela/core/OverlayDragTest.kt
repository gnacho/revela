package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Arrastre de un texto posicional con capas geometricas detras (#464). */
class OverlayDragTest {

    private fun near(e: Float, a: Float, tol: Float = 1e-3f) =
        assertTrue(Math.abs(e - a) <= tol, "esperado $e, sale $a")

    @Test
    fun `sin capas geometricas detras el arrastre es el de siempre`() {
        val m = OverlayDrag.mapper(listOf(Edit.Exposure(0.5f)), 400, 300)
        val p = m.moved(Pair(0.5f, 0.5f), Pair(0.2f, 0.2f), Pair(0.3f, 0.25f), 0.02f)
        near(0.6f, p.first)
        near(0.55f, p.second)
    }

    @Test
    fun `con un Ampliar detras el texto sigue al dedo`() {
        val edges = ExpandEdges(left = 0.5f)
        val (nw, nh) = ExpandMath.outputSize(400, 300, edges)
        val m = OverlayDrag.mapper(listOf(Edit.Expand(edges)), 400, 300)
        // El centro del lienzo de la capa esta, en el encuadre final, desplazado por el margen.
        val left = (nw - 400).toFloat()
        val (lx, ly) = m.toLayer((left + 200f) / nw, 150f / nh)
        near(0.5f, lx)
        near(0.5f, ly)
        // Mover el dedo un 10% del encuadre final mueve el texto nw/400 veces eso en la capa.
        val p = m.moved(Pair(0.5f, 0.5f), Pair(0.5f, 0.5f), Pair(0.6f, 0.5f), 0.02f)
        near(0.5f + 0.1f * nw / 400f, p.first)
        near(0.5f, p.second)
    }

    @Test
    fun `con un recorte la cuenta va en fracciones de la ventana`() {
        val edges = ExpandEdges(top = 1f)
        val (nw, nh) = ExpandMath.outputSize(200, 200, edges)
        val crop = OverlayDrag.Crop(left = 0.25f, top = 0.5f, width = 0.5f, height = 0.5f)
        val m = OverlayDrag.mapper(listOf(Edit.Expand(edges)), 200, 200, crop)
        // Un punto concreto del lienzo de la capa, (100, 150) px, ida a mano y vuelta con el mapper.
        val fx = ((100f + (nw - 200)) / nw - crop.left) / crop.width
        val fy = ((150f + (nh - 200)) / nh - crop.top) / crop.height
        val (lx, ly) = m.toLayer(fx, fy)
        near((100f / 200f - crop.left) / crop.width, lx)
        near((150f / 200f - crop.top) / crop.height, ly)
    }

    @Test
    fun `con una Perspectiva detras se deshace el warp`() {
        val corners = PerspectiveMath.rotatedPlane(15f, 0f, 0f)
        val m = OverlayDrag.mapper(listOf(Edit.Perspective(corners)), 300, 300)
        val r = PerspectiveMath.sourceOf(corners, 0.7f, 0.4f)
        val (lx, ly) = m.toLayer(0.7f, 0.4f)
        near(r[0], lx)
        near(r[1], ly)
    }

    @Test
    fun `una Perspectiva sin deformar no cuenta`() {
        val m = OverlayDrag.mapper(listOf(Edit.Perspective()), 300, 300)
        assertEquals(Pair(0.3f, 0.6f), m.toLayer(0.3f, 0.6f))
    }

    @Test
    fun `el texto no se sale del marco`() {
        val m = OverlayDrag.mapper(listOf(Edit.Expand(ExpandEdges(left = 1f))), 100, 100)
        val p = m.moved(Pair(0.9f, 0.5f), Pair(0.1f, 0.5f), Pair(0.9f, 0.5f), 0.05f)
        assertEquals(0.95f, p.first)
    }
}

package app.revela.core

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Mascara por capa (#21): una edicion se aplica solo donde se pinto. */
class LayerMaskTest {

    private val w = 64
    private val h = 64

    private fun base(): IntArray = IntArray(w * h) { 0xFF806040.toInt() }

    /** Trazo gordo en la esquina superior izquierda. */
    private fun cornerStroke() = HealStroke(radiusNorm = 0.2f, xs = listOf(0.1f), ys = listOf(0.1f))

    private fun render(edits: List<Edit>, masks: Map<String, LayerMask> = emptyMap()): IntArray {
        val px = base()
        FramePipeline.apply(px, w, h, EditStack(edits, masks), edits, masks = masks)
        return px
    }

    private fun at(px: IntArray, x: Int, y: Int) = px[y * w + x]

    @Test
    fun `una mascara sin trazos no restringe nada`() {
        val edits = listOf<Edit>(Edit.Exposure(1f))
        val sin = render(edits)
        val con = render(edits, mapOf(Tool.EXPOSURE to LayerMask()))
        assertTrue(sin.contentEquals(con))
        assertNull(MaskMath.density(LayerMask(), w, h))
        assertNull(MaskMath.density(null, w, h))
    }

    @Test
    fun `con mascara la capa solo toca lo pintado`() {
        val edits = listOf<Edit>(Edit.Exposure(1.5f))
        val masks = mapOf(Tool.EXPOSURE to LayerMask(listOf(cornerStroke())))
        val px = render(edits, masks)
        val original = base()

        assertNotEquals(at(original, 4, 4), at(px, 4, 4), "la esquina pintada deberia haber cambiado")
        assertEquals(at(original, 60, 60), at(px, 60, 60), "fuera del trazo la capa no deberia tocar nada")
    }

    @Test
    fun `invertir la mascara da la vuelta a la zona`() {
        val edits = listOf<Edit>(Edit.Exposure(1.5f))
        val normal = render(edits, mapOf(Tool.EXPOSURE to LayerMask(listOf(cornerStroke()))))
        val invertida = render(edits, mapOf(Tool.EXPOSURE to LayerMask(listOf(cornerStroke()), inverted = true)))
        val original = base()
        val sinMascara = render(edits)

        // Fuera del radio del trazo la densidad es 0 exacta, asi que ahi se puede comparar
        // con igualdad: la invertida se aplica entera y la normal no toca nada.
        assertEquals(at(sinMascara, 60, 60), at(invertida, 60, 60), "fuera del trazo, invertida, se aplica entera")
        assertEquals(at(original, 60, 60), at(normal, 60, 60), "fuera del trazo, normal, no se aplica")

        // Dentro el borde es gaussiano, asi que se compara cuanto cambio cada una.
        fun delta(px: IntArray) = abs(((at(px, 4, 4) shr 16) and 0xFF) - ((at(original, 4, 4) shr 16) and 0xFF))
        assertTrue(
            delta(normal) > delta(invertida) * 5,
            "en la zona pintada la normal deberia cambiar mucho mas que la invertida (${delta(normal)} vs ${delta(invertida)})"
        )
        assertFalse(normal.contentEquals(invertida))
    }

    @Test
    fun `una capa no cromatica tambien se enmascara`() {
        val edits = listOf<Edit>(Edit.Bnw("neutral"))
        val px = render(edits, mapOf(Tool.BNW to LayerMask(listOf(cornerStroke()))))

        // "Cuanto color queda": en blanco y negro los tres canales coinciden.
        fun croma(p: Int): Int {
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            return maxOf(r, g, b) - minOf(r, g, b)
        }
        val original = croma(at(base(), 0, 0))
        assertTrue(
            croma(at(px, 4, 4)) < original / 5,
            "donde se pinto casi no deberia quedar color (${croma(at(px, 4, 4))} de $original)"
        )
        assertEquals(at(base(), 60, 60), at(px, 60, 60), "fuera del trazo la foto sigue en color")
    }

    @Test
    fun `una capa de color con mascara no se pliega con sus vecinas`() {
        // Si se plegara, la mascara de la exposicion se aplicaria tambien al contraste.
        val edits = listOf<Edit>(Edit.Exposure(1.5f), Edit.Contrast(0.6f))
        val masks = mapOf(Tool.EXPOSURE to LayerMask(listOf(cornerStroke())))
        val px = render(edits, masks)
        val soloContraste = render(listOf(Edit.Contrast(0.6f)))

        assertEquals(
            at(soloContraste, 60, 60),
            at(px, 60, 60),
            "lejos del trazo solo deberia haberse aplicado el contraste"
        )
        assertNotEquals(at(soloContraste, 4, 4), at(px, 4, 4))
    }

    @Test
    fun `la densidad invertida es el complemento`() {
        val d = MaskMath.density(LayerMask(listOf(cornerStroke())), w, h)!!
        val inv = MaskMath.density(LayerMask(listOf(cornerStroke()), inverted = true), w, h)!!
        for (i in d.indices) assertEquals(1f - d[i], inv[i], 1e-6f)
    }

    @Test
    fun `la mezcla respeta los extremos de la densidad`() {
        val after = intArrayOf(0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt())
        val before = intArrayOf(0xFF000000.toInt(), 0xFF000000.toInt(), 0xFF000000.toInt())
        MaskMath.blendInPlace(after, before, floatArrayOf(0f, 1f, 0.5f))
        assertEquals(0xFF000000.toInt(), after[0], "densidad 0: se queda como estaba")
        assertEquals(0xFFFFFFFF.toInt(), after[1], "densidad 1: se aplica entera")
        assertEquals(127, after[2] and 0xFF, "densidad 0.5: a mitad de camino")
    }

    @Test
    fun `las mascaras viajan en el json de la sesion`() {
        val stack = EditStack(listOf(Edit.Exposure(1f)))
        stack.setMask(Tool.EXPOSURE, LayerMask(listOf(cornerStroke()), inverted = true))
        val vuelta = EditStack.fromJson(stack.toJson())

        val mask = vuelta.maskFor(Tool.EXPOSURE)
        assertTrue(mask != null && !mask.isEmpty)
        assertTrue(mask!!.inverted)
        assertEquals(1, mask.strokes.size)
        assertEquals(0.2f, mask.strokes[0].radiusNorm)
    }

    @Test
    fun `una sesion guardada antes de las mascaras se lee igual`() {
        val legacy = """{"edits":[{"type":"exposure","stops":0.5}]}"""
        val stack = EditStack.fromJson(legacy)
        assertEquals(1, stack.edits.size)
        assertTrue(stack.masks.isEmpty())
    }

    @Test
    fun `fijar una mascara vacia la borra`() {
        val stack = EditStack(listOf(Edit.Exposure(1f)))
        stack.setMask(Tool.EXPOSURE, LayerMask(listOf(cornerStroke())))
        stack.setMask(Tool.EXPOSURE, LayerMask())
        assertNull(stack.maskFor(Tool.EXPOSURE))
    }

    @Test
    fun `deshacer devuelve la mascara anterior`() {
        val stack = EditStack(listOf(Edit.Exposure(1f)))
        stack.setMask(Tool.EXPOSURE, LayerMask(listOf(cornerStroke())))
        assertTrue(stack.undo())
        assertNull(stack.maskFor(Tool.EXPOSURE))
        assertTrue(stack.redo())
        assertTrue(stack.maskFor(Tool.EXPOSURE) != null)
    }

    @Test
    fun `borrar una capa se lleva su mascara`() {
        val stack = EditStack(listOf(Edit.Exposure(1f)))
        stack.setMask(Tool.EXPOSURE, LayerMask(listOf(cornerStroke())))
        assertTrue(stack.removeTool(Tool.EXPOSURE))
        assertNull(stack.maskFor(Tool.EXPOSURE))
    }

    @Test
    fun `restablecer la pila no deja mascaras huerfanas`() {
        val stack = EditStack(listOf(Edit.Exposure(1f), Edit.Bnw("neutral")))
        stack.setMask(Tool.EXPOSURE, LayerMask(listOf(cornerStroke())))
        stack.setMask(Tool.BNW, LayerMask(listOf(cornerStroke())))
        stack.reset(listOf(Edit.Bnw("neutral")))
        assertNull(stack.maskFor(Tool.EXPOSURE))
        assertTrue(stack.maskFor(Tool.BNW) != null)
    }

    @Test
    fun `geometria texto y marco no admiten mascara`() {
        assertFalse(FramePipeline.isMaskable(Edit.Perspective()))
        assertFalse(FramePipeline.isMaskable(Edit.Expand()))
        assertFalse(FramePipeline.isMaskable(Edit.TextOverlay("hola")))
        assertFalse(FramePipeline.isMaskable(Edit.Frame()))
        assertFalse(FramePipeline.isMaskable(Edit.HeadPose()))
        assertTrue(FramePipeline.isMaskable(Edit.Exposure(0f)))
        assertTrue(FramePipeline.isMaskable(Edit.Bnw("neutral")))
        assertTrue(FramePipeline.isMaskable(Edit.Vignette(0.5f)))
    }

    @Test
    fun `la fila de capas dice si lleva mascara y si la admite`() {
        val edits = listOf<Edit>(Edit.Exposure(1f), Edit.Frame())
        val masks = mapOf(Tool.EXPOSURE to LayerMask(listOf(cornerStroke())))
        val rows = LayerList.rows(EditStack(edits, masks), emptySet()) { it.toolId }
        assertTrue(rows[0].masked)
        assertTrue(rows[0].maskable)
        assertFalse(rows[1].masked)
        assertFalse(rows[1].maskable)
    }
}

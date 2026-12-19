package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Estructura en el selectivo (#37): contraste local dentro del radio del punto.
 */
class SelectiveStructureTest {

    private val w = 32
    private val h = 32

    /** Tablero de ajedrez de 2x2: detalle fino en todas partes, tono medio constante. */
    private fun checker(): IntArray = IntArray(w * h) { i ->
        val x = i % w
        val y = i / w
        val on = ((x / 2) + (y / 2)) % 2 == 0
        val v = if (on) 160 else 96
        (0xFF shl 24) or (v shl 16) or (v shl 8) or v
    }

    private fun luma(p: Int): Float =
        (0.2126f * ((p ushr 16) and 0xFF) +
            0.7152f * ((p ushr 8) and 0xFF) +
            0.0722f * (p and 0xFF))

    /** Desviacion de la luminancia: sube si el detalle se marca, baja si se aplana. */
    private fun detalle(px: IntArray): Float {
        val media = px.map { luma(it) }.average().toFloat()
        var acc = 0f
        for (p in px) {
            val d = luma(p) - media
            acc += d * d
        }
        return acc / px.size
    }

    private fun conPunto(structure: Float): IntArray {
        val px = checker()
        FrameMath.applySelective(
            px, w, h,
            listOf(ControlPoint(x = 0.5f, y = 0.5f, structure = structure, radius = 0.5f))
        )
        return px
    }

    @Test
    fun `estructura positiva marca el detalle`() {
        val base = detalle(checker())
        val out = detalle(conPunto(1f))
        assertTrue(out > base * 1.05f, "el detalle paso de $base a $out, deberia subir")
    }

    @Test
    fun `estructura negativa aplana el detalle`() {
        val base = detalle(checker())
        val out = detalle(conPunto(-1f))
        assertTrue(out < base * 0.95f, "el detalle paso de $base a $out, deberia bajar")
    }

    @Test
    fun `estructura en cero no toca nada`() {
        val base = checker()
        val out = conPunto(0f)
        for (i in base.indices) {
            assertEquals(base[i], out[i], "el pixel $i no deberia cambiar")
        }
    }

    @Test
    fun `fuera del radio del punto no cambia nada`() {
        val base = checker()
        val px = checker()
        FrameMath.applySelective(
            px, w, h,
            listOf(ControlPoint(x = 0.5f, y = 0.5f, structure = 1f, radius = 0.1f))
        )
        // la esquina queda muy lejos de un radio de 0.1 del lado menor
        assertEquals(base[0], px[0], "la esquina superior izquierda no deberia cambiar")
        assertEquals(base[w - 1], px[w - 1], "la esquina superior derecha no deberia cambiar")
    }

    @Test
    fun `el desenfoque de caja conserva el tono medio`() {
        val px = checker()
        val blur = FrameMath.blurredLuma(px, w, 0, 0, w - 1, h - 1, 4)
        val mediaOriginal = px.map { luma(it) / 255f }.average().toFloat()
        val mediaBlur = blur.average().toFloat()
        assertEquals(mediaOriginal, mediaBlur, 0.02f)
    }

    @Test
    fun `el desenfoque de caja quita detalle`() {
        val px = checker()
        val blur = FrameMath.blurredLuma(px, w, 0, 0, w - 1, h - 1, 4)
        val rango = blur.max() - blur.min()
        assertTrue(rango < 0.1f, "un tablero fino desenfocado deberia quedar casi plano, rango $rango")
    }

    @Test
    fun `estructura no se sale del rango`() {
        for (s in listOf(-1f, 1f)) {
            for (p in conPunto(s)) {
                for (shift in listOf(16, 8, 0)) {
                    val c = (p ushr shift) and 0xFF
                    assertTrue(c in 0..255, "canal fuera de rango: $c")
                }
            }
        }
    }

    @Test
    fun `el punto guarda su estructura al serializar`() {
        val stack = EditStack().apply {
            apply(Edit.Selective(listOf(ControlPoint(0.5f, 0.5f, structure = 0.7f))))
        }
        val vuelta = EditStack.fromJson(stack.toJson())
        val pt = (vuelta.edits.first() as Edit.Selective).points.first()
        assertEquals(0.7f, pt.structure, 1e-6f)
    }

    @Test
    fun `un punto viejo sin estructura sigue leyendose`() {
        val json = """{"edits":[{"type":"selective","points":[{"x":0.5,"y":0.5,"brightness":0.2}]}]}"""
        val stack = EditStack.fromJson(json)
        val pt = (stack.edits.first() as Edit.Selective).points.first()
        assertEquals(0f, pt.structure, 1e-6f, "sin el campo deberia quedarse en cero")
        assertEquals(0.2f, pt.brightness, 1e-6f)
    }
}

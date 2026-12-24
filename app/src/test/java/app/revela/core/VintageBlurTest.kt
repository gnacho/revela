package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Desenfoque de la vineta de Vintage (#400). */
class VintageBlurTest {

    private val w = 160
    private val h = 120

    /** Damero de 2 px: el desenfoque lo convierte en gris, asi que se mide bien. */
    private fun damero(alpha: Int = 0xFF): IntArray = IntArray(w * h) { i ->
        val v = if (((i % w) / 2 + (i / w) / 2) % 2 == 0) 40 else 220
        (alpha shl 24) or (v shl 16) or (v shl 8) or v
    }

    /** Contraste local medio (diferencia con el vecino de la derecha) en un recuadro. */
    private fun contraste(px: IntArray, x0: Int, y0: Int, x1: Int, y1: Int): Double {
        var s = 0.0
        var n = 0
        for (y in y0 until y1) for (x in x0 until x1 - 1) {
            s += kotlin.math.abs(((px[y * w + x] ushr 16) and 0xFF) - ((px[y * w + x + 1] ushr 16) and 0xFF))
            n++
        }
        return s / n
    }

    private fun vintage(px: IntArray, vignette: Float, blur: Boolean): IntArray {
        val out = px.copyOf()
        FrameMath.applyVintage(
            out, w, h, 1f, 0f, 0f, vignette, 0.5f, 0.5f, VintageStyle.DEFAULT, null, blur
        )
        return out
    }

    @Test
    fun `sin cantidad no toca nada`() {
        val px = damero()
        val out = px.copyOf()
        FrameMath.blurEdges(out, w, h, 0f)
        assertTrue(px.contentEquals(out))
    }

    @Test
    fun `los bordes se desenfocan y el centro se queda nitido`() {
        val sin = vintage(damero(), 0.5f, false)
        val con = vintage(damero(), 0.5f, true)
        // Esquina: el damero casi desaparece con el desenfoque.
        val esqSin = contraste(sin, 0, 0, 16, 12)
        val esqCon = contraste(con, 0, 0, 16, 12)
        assertTrue(esqCon < esqSin * 0.5, "esquina con $esqCon sin $esqSin")
        // Centro (dentro del arranque de la caida): pixel a pixel igual.
        for (y in h / 2 - 8 until h / 2 + 8) for (x in w / 2 - 8 until w / 2 + 8) {
            assertEquals(sin[y * w + x], con[y * w + x], "centro ($x,$y)")
        }
    }

    @Test
    fun `sin vineta no hay desenfoque`() {
        assertTrue(vintage(damero(), 0f, false).contentEquals(vintage(damero(), 0f, true)))
    }

    @Test
    fun `cuanta mas vineta, mas desenfoque, hasta el tope`() {
        val poca = contraste(vintage(damero(), 0.1f, true), 0, 0, 16, 12) /
            contraste(vintage(damero(), 0.1f, false), 0, 0, 16, 12)
        val mucha = contraste(vintage(damero(), 0.5f, true), 0, 0, 16, 12) /
            contraste(vintage(damero(), 0.5f, false), 0, 0, 16, 12)
        assertTrue(mucha < poca, "a 0,1 queda $poca del contraste, a 0,5 $mucha")
    }

    @Test
    fun `conserva el alfa de cada pixel`() {
        // Alfa a rayas: si se colase el del desenfocado, saldria promediado.
        val src = damero().mapIndexed { i, p -> (p and 0x00FFFFFF) or ((if ((i % w) % 2 == 0) 0x40 else 0xC0) shl 24) }
            .toIntArray()
        val out = src.copyOf()
        FrameMath.blurEdges(out, w, h, 1f)
        for (i in out.indices) assertEquals(src[i] ushr 24, out[i] ushr 24, "alfa en $i")
    }

    @Test
    fun `la capa guardada llega al render con su desenfoque`() {
        fun render(blur: Boolean): IntArray {
            val out = damero()
            FramePipeline.apply(out, w, h, EditStack(), listOf(Edit.Vintage(strength = 1f, vignette = 0.5f, vignetteBlur = blur)))
            return out
        }
        val sin = contraste(render(false), 0, 0, 16, 12)
        val con = contraste(render(true), 0, 0, 16, 12)
        assertTrue(con < sin * 0.5, "con $con sin $sin")
    }

    @Test
    fun `una capa vieja no guarda el campo y la nueva lo conserva`() {
        val vieja = EditStack().apply { apply(Edit.Vintage(strength = 0.5f)) }
        assertTrue(!vieja.toJson().contains("vignetteBlur"))
        val nueva = EditStack().apply { apply(Edit.Vintage(strength = 0.5f, vignetteBlur = true)) }
        val leida = EditStack.fromJson(nueva.toJson()).edits.single() as Edit.Vintage
        assertTrue(leida.vignetteBlur)
    }
}

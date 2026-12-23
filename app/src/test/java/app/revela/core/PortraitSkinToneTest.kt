package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Tono de piel de Retrato elegido aparte del estilo (#398). */
class PortraitSkinToneTest {

    private val w = 96
    private val h = 96

    private fun foto(): IntArray = IntArray(w * h) { i ->
        val v = 90 + (i % w) + (i / w) / 3
        (0xFF shl 24) or ((v + 30).coerceAtMost(255) shl 16) or (v shl 8) or (v - 20)
    }

    private fun render(style: String, tone: String): IntArray {
        val out = foto()
        val e = Edit.Portrait(
            strength = 1f, faceX = 0.5f, faceY = 0.45f, faceRadius = 0.3f,
            faceFound = true, style = style, skinTone = tone
        )
        FramePipeline.apply(out, w, h, EditStack(), listOf(e))
        return out
    }

    /** Media de rojo menos azul en el centro de la cara. */
    private fun calidez(px: IntArray): Double {
        var s = 0.0
        var n = 0
        for (y in 36 until 50) for (x in 40 until 56) {
            val p = px[y * w + x]
            s += ((p ushr 16) and 0xFF) - (p and 0xFF)
            n++
        }
        return s / n
    }

    @Test
    fun `sin tono elegido manda el del estilo`() {
        for (s in PortraitStyle.ids) {
            assertEquals(PortraitStyle.spec(s).skin, PortraitStyle.skinCast(s, PortraitStyle.SKIN_FROM_STYLE))
        }
    }

    @Test
    fun `el tono del estilo y el mismo tono elegido dibujan igual`() {
        assertTrue(render(PortraitStyle.WARM, "").contentEquals(render(PortraitStyle.WARM, PortraitStyle.SKIN_WARM)))
        assertTrue(render(PortraitStyle.COOL, "").contentEquals(render(PortraitStyle.COOL, PortraitStyle.SKIN_COOL)))
        assertTrue(render(PortraitStyle.BRIGHT, "").contentEquals(render(PortraitStyle.BRIGHT, PortraitStyle.SKIN_ROSY)))
        assertTrue(render(PortraitStyle.NATURAL, "").contentEquals(render(PortraitStyle.NATURAL, PortraitStyle.SKIN_NONE)))
    }

    @Test
    fun `el tono se combina con cualquier estilo`() {
        val base = calidez(render(PortraitStyle.NATURAL, ""))
        assertTrue(calidez(render(PortraitStyle.NATURAL, PortraitStyle.SKIN_WARM)) > base + 1, "calido no calienta")
        assertTrue(calidez(render(PortraitStyle.NATURAL, PortraitStyle.SKIN_COOL)) < base - 1, "frio no enfria")
        // Y quita el del estilo: Calido sin tono deja de virar la piel.
        val calido = calidez(render(PortraitStyle.WARM, ""))
        assertTrue(calidez(render(PortraitStyle.WARM, PortraitStyle.SKIN_NONE)) < calido - 1)
    }

    @Test
    fun `una capa guardada sin el campo sigue con el tono de su estilo`() {
        val out = foto()
        FramePipeline.apply(
            out, w, h, EditStack(),
            listOf(Edit.Portrait(strength = 1f, faceX = 0.5f, faceY = 0.45f, faceRadius = 0.3f, faceFound = true, style = PortraitStyle.WARM))
        )
        assertTrue(out.contentEquals(render(PortraitStyle.WARM, PortraitStyle.SKIN_WARM)))
    }

    @Test
    fun `una capa vieja no guarda el campo y la nueva lo conserva`() {
        val vieja = EditStack().apply { apply(Edit.Portrait(strength = 0.5f)) }
        assertFalse(vieja.toJson().contains("skinTone"))
        val nueva = EditStack().apply { apply(Edit.Portrait(strength = 0.5f, skinTone = PortraitStyle.SKIN_COOL)) }
        val leida = EditStack.fromJson(nueva.toJson()).edits.single() as Edit.Portrait
        assertEquals(PortraitStyle.SKIN_COOL, leida.skinTone)
    }
}

package app.revela.core

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Pincel de Pilas con opacidad por trazo y goma a 0, como en Snapseed (#408). */
class MaskOpacityTest {

    private val w = 60
    private val h = 40
    private val centro = (h / 2) * w + w / 2

    private fun trazo(x: Float = 0.5f) = HealStroke(0.2f, listOf(x), listOf(0.5f))

    private fun d(m: LayerMask) = MaskMath.density(m, w, h)!!

    @Test
    fun `sin opacidades, o todas a 100, la densidad es la de siempre`() {
        val strokes = listOf(trazo(0.4f), trazo(0.6f))
        val antes = BrushMath.buildDensity(strokes, w, h)
        assertContentEquals(antes, d(LayerMask(strokes)))
        assertContentEquals(antes, d(LayerMask(strokes, opacities = listOf(1f, 1f))))
    }

    @Test
    fun `un trazo a 50 deja media mascara`() {
        assertEquals(0.5f, d(LayerMask(listOf(trazo()), opacities = listOf(0.5f)))[centro], 1e-3f)
    }

    @Test
    fun `la goma quita lo pintado debajo y solo eso`() {
        val m = LayerMask(listOf(trazo(0.5f), trazo(0.5f)), opacities = listOf(1f, 0f))
        val dens = d(m)
        assertEquals(0f, dens[centro], 1e-3f)
        assertTrue(dens.all { it <= 1f && it >= 0f })
    }

    @Test
    fun `pintar a 25 encima de 100 lo baja a 25`() {
        val m = LayerMask(listOf(trazo(), trazo()), opacities = listOf(1f, 0.25f))
        assertEquals(0.25f, d(m)[centro], 1e-3f)
    }

    @Test
    fun `la goma antes de pintar no borra lo que viene despues`() {
        val m = LayerMask(listOf(trazo(), trazo()), opacities = listOf(0f, 1f))
        assertEquals(1f, d(m)[centro], 1e-3f)
    }

    @Test
    fun `invertida, la goma devuelve la capa entera`() {
        val m = LayerMask(listOf(trazo(), trazo()), inverted = true, opacities = listOf(1f, 0f))
        assertEquals(1f, d(m)[centro], 1e-3f)
    }

    @Test
    fun `una mascara solo a 100 se guarda como antes`() {
        val strokes = listOf(trazo())
        val m = LayerMask.of(strokes, false, listOf(1f))
        assertEquals(Json.encodeToString(LayerMask(strokes)), Json.encodeToString(m))
        assertFalse(Json.encodeToString(m).contains("opacities"))
        assertEquals(listOf(0.5f), LayerMask.of(strokes, false, listOf(0.5f)).opacities)
    }

    @Test
    fun `los niveles son los de Snapseed`() {
        assertEquals(listOf(0f, 0.25f, 0.5f, 0.75f, 1f), LayerMask.OPACITY_STEPS)
    }

    @Test
    fun `al subir, los trazos a 100 se unen igual aunque haya otros a menos`() {
        // Uno a 50 lejos obliga a componer en orden; donde no llega, los dos trazos a 100
        // solapados tienen que dar la union de siempre y no sumarse en el borde.
        val dos = listOf(trazo(0.4f), trazo(0.6f))
        val union = BrushMath.buildDensity(dos, w, h)
        val dens = d(LayerMask(dos + trazo(0.05f), opacities = listOf(1f, 1f, 0.5f)))
        for (y in 0 until h) for (x in 16 until w) {
            assertEquals(union[y * w + x], dens[y * w + x], 1e-6f, "($x,$y)")
        }
    }
}

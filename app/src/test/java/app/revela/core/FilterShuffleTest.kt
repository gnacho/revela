package app.revela.core

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * Barajado completo y variaciones numeradas de estilo (#425).
 *
 * El barajado es una funcion pura de [Random]: la misma secuencia de extracciones da la misma
 * capa, y cada campo cae dentro del tope de su deslizador. La variacion numerada de Grunge es
 * una funcion pura del numero: la misma entrada da la misma receta, y todos los valores
 * quedan dentro de un rango sano.
 */
class FilterShuffleTest {

    @Test
    fun `barajar es determinista dada la semilla`() {
        assertEquals(FilterShuffle.grunge(Random(42)), FilterShuffle.grunge(Random(42)))
        assertEquals(FilterShuffle.retrolux(Random(42)), FilterShuffle.retrolux(Random(42)))
    }

    @Test
    fun `barajar grunge sortea cada campo dentro de su tope`() {
        for (s in 0 until 200) {
            val g = FilterShuffle.grunge(Random(s))
            assertTrue(g.strength in 0f..1f, "strength ${g.strength}")
            assertTrue(g.brightness in -1f..1f, "brightness ${g.brightness}")
            assertTrue(g.contrast in -1f..1f, "contrast ${g.contrast}")
            assertTrue(g.texture in 0f..1f, "texture ${g.texture}")
            assertTrue(g.saturation in -1f..1f, "saturation ${g.saturation}")
            assertTrue(g.blur in 0f..1f, "blur ${g.blur}")
            assertTrue(g.styleNumber in 1..GrungeStyle.STYLE_COUNT, "styleNumber ${g.styleNumber}")
        }
    }

    @Test
    fun `barajar cambia deslizadores y estilo, no solo la semilla`() {
        // El defecto de #425 era barajar solo la semilla y dejar estilo y deslizadores
        // como estaban. Dos semillas distintas tienen que dar, ademas de semilla distinta,
        // deslizadores o estilo distintos.
        val a = FilterShuffle.retrolux(Random(1))
        val b = FilterShuffle.retrolux(Random(2))
        assertNotEquals(a.strength, b.strength)
        val ga = FilterShuffle.grunge(Random(1))
        val gb = FilterShuffle.grunge(Random(2))
        assertNotEquals(ga.styleNumber, gb.styleNumber)
    }

    @Test
    fun `barajar retrolux sortea cada campo dentro de su tope y un estilo valido`() {
        for (s in 0 until 200) {
            val r = FilterShuffle.retrolux(Random(s))
            assertTrue(r.strength in 0f..1f, "strength ${r.strength}")
            assertTrue(r.brightness in -1f..1f, "brightness ${r.brightness}")
            assertTrue(r.saturation in -1f..1f, "saturation ${r.saturation}")
            assertTrue(r.contrast in -1f..1f, "contrast ${r.contrast}")
            assertTrue(r.scratches in 0f..1f, "scratches ${r.scratches}")
            assertTrue(r.leaks in 0f..1f, "leaks ${r.leaks}")
            assertTrue(r.style in RetroluxStyle.ids, "style ${r.style}")
        }
    }

    @Test
    fun `la variacion numerada es determinista`() {
        for (n in intArrayOf(1, 2, 500, 1499, 1500)) {
            assertEquals(GrungeStyle.specFromNumber(n), GrungeStyle.specFromNumber(n))
        }
    }

    @Test
    fun `la variacion numerada queda dentro de rangos sanos`() {
        for (n in 1..GrungeStyle.STYLE_COUNT) {
            val sp = GrungeStyle.specFromNumber(n)
            assertTrue(sp.contrast in 0.5f..2f, "$n contrast ${sp.contrast}")
            assertTrue(sp.saturation in -0.6f..1.2f, "$n saturation ${sp.saturation}")
            assertTrue(sp.grain in 0.6f..1.5f, "$n grain ${sp.grain}")
            assertTrue(sp.fade in 0f..0.5f, "$n fade ${sp.fade}")
            for (c in listOf(sp.shadows, sp.mids, sp.highs)) {
                assertTrue(c.r in -0.31f..0.31f, "$n shadows.r ${c.r}")
                assertTrue(c.g in -0.31f..0.31f, "$n shadows.g ${c.g}")
                assertTrue(c.b in -0.31f..0.31f, "$n shadows.b ${c.b}")
            }
            assertTrue(sp.texture.kind in setOf(Textures.BLOTCHES, Textures.SCRATCHED, Textures.PAPER, Textures.SPOTS))
        }
    }

    @Test
    fun `las variaciones numeradas no son todas iguales`() {
        val distintas = (1..GrungeStyle.STYLE_COUNT).map { GrungeStyle.specFromNumber(it) }.distinct().size
        assertTrue(distintas > 1, "todas las variaciones dan la misma receta")
    }

    @Test
    fun `el paso de estilo se envuelve por los extremos y entra desde cero`() {
        assertEquals(1, GrungeStyle.stepStyleNumber(0, +1))
        assertEquals(GrungeStyle.STYLE_COUNT, GrungeStyle.stepStyleNumber(0, -1))
        assertEquals(GrungeStyle.STYLE_COUNT, GrungeStyle.stepStyleNumber(1, -1))
        assertEquals(1, GrungeStyle.stepStyleNumber(GrungeStyle.STYLE_COUNT, +1))
        assertEquals(2, GrungeStyle.stepStyleNumber(1, +1))
    }

    @Test
    fun `el render con variacion numerada no es el del estilo con nombre`() {
        val w = 16
        val h = 12
        fun base() = IntArray(w * h) { i ->
            val x = i % w
            val y = i / w
            (0xFF shl 24) or ((40 + x * 12) shl 16) or ((60 + y * 14) shl 8) or (200 - x * 6)
        }
        val legado = base()
        FrameMath.applyGrunge(
            legado, w, h, 0.6f, 0.1f, 0.1f, 0.5f, 0.2f, 12345, GrungeStyle.CLASSIC,
            saturation = 0.1f
        )
        val numerado = base()
        FrameMath.applyGrunge(
            numerado, w, h, 0.6f, 0.1f, 0.1f, 0.5f, 0.2f, 12345, GrungeStyle.CLASSIC,
            saturation = 0.1f, styleNumber = 1
        )
        assertNotEquals(legado.toList(), numerado.toList(), "la variacion 1 pinta igual que el clasico")
    }

    @Test
    fun `el dado no sortea looks quemados`() {
        val r = Random(7)
        repeat(500) {
            val g = FilterShuffle.grunge(r)
            listOf(g.brightness, g.contrast, g.saturation).forEach {
                assertTrue(kotlin.math.abs(it) <= FilterShuffle.MILD, "grunge con signo $it")
            }
            assertTrue(g.blur <= 0.3f, "desenfoque ${g.blur}")
            val x = FilterShuffle.retrolux(r)
            listOf(x.brightness, x.contrast, x.saturation).forEach {
                assertTrue(kotlin.math.abs(it) <= FilterShuffle.MILD, "retrolux con signo $it")
            }
        }
    }

    @Test
    fun `volver a tocar el estilo de Retrolux sortea sus opciones sin cambiar de estilo`() {
        val cur = Edit.Retrolux(strength = 0.5f, style = RetroluxStyle.ids.last(), seed = 7)
        val r = kotlin.random.Random(3)
        repeat(20) {
            val v = FilterShuffle.retroluxVariation(cur, r)
            kotlin.test.assertEquals(cur.style, v.style, "el estilo se queda (#476)")
            kotlin.test.assertTrue(v.seed != cur.seed, "y la semilla cambia")
            kotlin.test.assertTrue(v.strength in 0.3f..0.8f)
        }
    }

    @Test
    fun `volver a tocar el estilo de Grunge solo recoloca la textura`() {
        val cur = Edit.Grunge(strength = 0.6f, texture = 0.4f, blur = 0.2f, seed = 7)
        val v = FilterShuffle.grungeVariation(cur, kotlin.random.Random(3))
        kotlin.test.assertEquals(cur.copy(seed = v.seed), v, "los deslizadores son del usuario (#476)")
        kotlin.test.assertTrue(v.seed != cur.seed)
    }
}

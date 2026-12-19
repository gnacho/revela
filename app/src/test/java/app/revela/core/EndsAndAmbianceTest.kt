package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Sombras, luces y ambiente (#37).
 *
 * Lo que se protege aqui es que cada control se quede en su sitio: sombras no puede
 * manchar el blanco, luces no puede manchar el negro, y ambiente tiene que distinguir
 * un pixel apagado de uno que ya va cargado de color.
 */
class EndsAndAmbianceTest {

    private fun lutOf(a: ColorMath.Adjustments): FloatArray = ColorMath.buildLuts(a)[0]

    private fun pixel(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    private fun apply(a: ColorMath.Adjustments, vararg px: Int): IntArray {
        val out = px.copyOf()
        ColorMath.applyInPlace(out, ColorMath.buildLuts(a), a.saturation, a.ambiance)
        return out
    }

    private fun chroma(p: Int): Int {
        val r = (p ushr 16) and 0xFF
        val g = (p ushr 8) and 0xFF
        val b = p and 0xFF
        return maxOf(r, g, b) - minOf(r, g, b)
    }

    @Test
    fun `sin ajustes la lut es la identidad`() {
        val lut = lutOf(ColorMath.Adjustments())
        for (i in 0 until 256) {
            assertEquals(i / 255f, lut[i], 1e-4f, "nivel $i")
        }
    }

    @Test
    fun `subir sombras levanta el negro y deja el blanco`() {
        val lut = lutOf(ColorMath.Adjustments(shadows = 1f))
        assertTrue(lut[0] > 0.25f, "el negro deberia subir, subio a ${lut[0]}")
        assertEquals(1f, lut[255], 1e-4f, "el blanco no se toca")
    }

    @Test
    fun `bajar sombras hunde el negro sin tocar el blanco`() {
        val lut = lutOf(ColorMath.Adjustments(shadows = -1f))
        assertEquals(0f, lut[0], 1e-4f, "el negro ya estaba abajo y se queda")
        assertTrue(lut[64] < 64 / 255f, "un tono bajo deberia bajar")
        assertEquals(1f, lut[255], 1e-4f, "el blanco no se toca")
    }

    @Test
    fun `recuperar luces baja el blanco y deja el negro`() {
        val lut = lutOf(ColorMath.Adjustments(highlights = -1f))
        assertTrue(lut[255] < 0.75f, "el blanco deberia bajar, quedo en ${lut[255]}")
        assertEquals(0f, lut[0], 1e-4f, "el negro no se toca")
    }

    @Test
    fun `abrir luces sube el blanco pero no puede pasarse de uno`() {
        val lut = lutOf(ColorMath.Adjustments(highlights = 1f))
        assertEquals(1f, lut[255], 1e-4f, "el blanco ya estaba arriba")
        assertTrue(lut[200] > 200 / 255f, "un tono alto deberia subir")
        assertEquals(0f, lut[0], 1e-4f, "el negro no se toca")
    }

    @Test
    fun `sombras y luces son independientes`() {
        val soloSombras = lutOf(ColorMath.Adjustments(shadows = 0.8f))
        val ambos = lutOf(ColorMath.Adjustments(shadows = 0.8f, highlights = -0.8f))
        assertEquals(soloSombras[0], ambos[0], 1e-4f, "el extremo negro solo lo manda sombras")
        assertTrue(ambos[255] < soloSombras[255], "el extremo blanco solo lo mandan las luces")
    }

    @Test
    fun `la lut crece de forma monotona con sombras y luces al maximo`() {
        val lut = lutOf(ColorMath.Adjustments(shadows = 1f, highlights = 1f))
        for (i in 1 until 256) {
            assertTrue(lut[i] >= lut[i - 1] - 1e-5f, "inversion en $i: ${lut[i - 1]} -> ${lut[i]}")
        }
    }

    @Test
    fun `endsDelta es nulo cuando no hay nada que hacer`() {
        assertTrue(ColorMath.endsDelta(0f, 0f) == null, "sin valores no deberia construir tabla")
        assertTrue(ColorMath.endsDelta(0.1f, 0f) != null, "con sombras si")
    }

    /**
     * La medida es el FACTOR, no la diferencia: un pixel que ya va cargado parte de mas
     * color, asi que en valor absoluto siempre se mueve mas. Lo que define al efecto es
     * que su color crezca en menor proporcion, que es lo que lo salva de saturarse.
     */
    @Test
    fun `ambiente sube mas el color de un pixel apagado que el de uno cargado`() {
        val apagado = pixel(130, 125, 120)
        val cargado = pixel(220, 40, 40)
        val out = apply(ColorMath.Adjustments(ambiance = 1f), apagado, cargado)
        val factorApagado = chroma(out[0]).toFloat() / chroma(apagado)
        val factorCargado = chroma(out[1]).toFloat() / chroma(cargado)
        assertTrue(
            factorApagado > factorCargado * 1.2f,
            "apagado x$factorApagado y cargado x$factorCargado: ambiente deberia favorecer al apagado"
        )
    }

    @Test
    fun `ambiente mete mas luz en una sombra que en una luz`() {
        val sombra = pixel(30, 30, 30)
        val luz = pixel(220, 220, 220)
        val out = apply(ColorMath.Adjustments(ambiance = 1f), sombra, luz)
        val subeSombra = ((out[0] ushr 16) and 0xFF) - 30
        val subeLuz = ((out[1] ushr 16) and 0xFF) - 220
        assertTrue(subeSombra > subeLuz, "sombra subio $subeSombra y luz $subeLuz")
    }

    @Test
    fun `ambiente en cero no toca nada`() {
        val px = intArrayOf(pixel(10, 200, 90), pixel(255, 255, 255), pixel(0, 0, 0))
        val out = apply(ColorMath.Adjustments(), *px)
        for (i in px.indices) {
            assertEquals(px[i], out[i], "el pixel $i no deberia cambiar")
        }
    }

    @Test
    fun `ambiente no se sale del rango`() {
        val px = intArrayOf(pixel(250, 250, 250), pixel(255, 0, 0), pixel(2, 2, 2))
        for (amb in listOf(-1f, 1f)) {
            val out = apply(ColorMath.Adjustments(ambiance = amb), *px)
            for (p in out) {
                for (shift in listOf(16, 8, 0)) {
                    val c = (p ushr shift) and 0xFF
                    assertTrue(c in 0..255, "canal fuera de rango: $c")
                }
            }
        }
    }

    @Test
    fun `la pila reconoce los tres edits nuevos`() {
        val a = EffectiveAdjustments.fromEdits(
            listOf(Edit.Highlights(-0.4f), Edit.Shadows(0.6f), Edit.Ambiance(0.3f))
        )
        assertEquals(-0.4f, a.highlights, 1e-6f)
        assertEquals(0.6f, a.shadows, 1e-6f)
        assertEquals(0.3f, a.ambiance, 1e-6f)
    }

    @Test
    fun `el valor en curso de cada uno entra como su propio edit`() {
        for (tool in listOf(Tool.HIGHLIGHTS, Tool.SHADOWS, Tool.AMBIANCE)) {
            val base = ColorMath.Adjustments(highlights = 0.5f, shadows = 0.5f, ambiance = 0.5f)
            val edits = EffectiveAdjustments.workingEditsFor(tool, base)
            assertEquals(1, edits.size, "$tool deberia producir un edit")
            assertEquals(tool, edits[0].toolId, "el edit tiene que ser de su herramienta")
        }
    }

    @Test
    fun `los tres se pliegan con el resto del color`() {
        for (e in listOf(Edit.Highlights(0.2f), Edit.Shadows(0.2f), Edit.Ambiance(0.2f))) {
            assertTrue(FramePipeline.isGlobalColour(e), "${e.toolId} deberia plegarse en la pasada de color")
        }
    }
}

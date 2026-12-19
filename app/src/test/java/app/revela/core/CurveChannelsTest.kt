package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Curvas por canal, luminancia y ajustes de fabrica (#39).
 *
 * La curva compartida ya existia; lo que se protege aqui es que las de canal se
 * apilen encima sin pisarla, que la de luminancia mueva el brillo sin virar el
 * color, y que una curva guardada antes de este cambio siga dando el mismo render.
 */
class CurveChannelsTest {

    private val subida = listOf(CurvePoint(0f, 0.3f), CurvePoint(1f, 1f))
    private val bajada = listOf(CurvePoint(0f, 0f), CurvePoint(1f, 0.7f))

    private fun pixel(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    private fun canal(p: Int, shift: Int) = (p ushr shift) and 0xFF

    private fun render(a: ColorMath.Adjustments, p: Int): Int {
        val px = intArrayOf(p)
        ColorMath.applyInPlace(
            px, ColorMath.buildLuts(a), a.saturation, a.ambiance,
            CurveMath.lutOrNull(a.curveLuma)
        )
        return px[0]
    }

    // --- Curvas por canal ---------------------------------------------------

    @Test
    fun `la curva roja solo mueve el rojo`() {
        val p = pixel(100, 100, 100)
        val out = render(ColorMath.Adjustments(curveR = subida), p)
        assertTrue(canal(out, 16) > 100, "el rojo deberia subir, quedo en ${canal(out, 16)}")
        assertEquals(100, canal(out, 8), "el verde no se toca")
        assertEquals(100, canal(out, 0), "el azul no se toca")
    }

    @Test
    fun `cada canal tiene su curva y no se mezclan`() {
        val p = pixel(128, 128, 128)
        val out = render(
            ColorMath.Adjustments(curveR = subida, curveB = bajada),
            p
        )
        assertTrue(canal(out, 16) > 128, "el rojo sube")
        assertEquals(128, canal(out, 8), "el verde se queda")
        assertTrue(canal(out, 0) < 128, "el azul baja")
    }

    @Test
    fun `la curva de canal se aplica encima de la compartida`() {
        val p = pixel(128, 128, 128)
        val soloCompartida = render(ColorMath.Adjustments(curve = subida), p)
        val ambas = render(ColorMath.Adjustments(curve = subida, curveR = subida), p)
        assertEquals(
            canal(soloCompartida, 8), canal(ambas, 8),
            "el verde solo ve la compartida"
        )
        assertTrue(
            canal(ambas, 16) > canal(soloCompartida, 16),
            "el rojo tiene que ver las dos"
        )
    }

    @Test
    fun `una curva de canal identidad no cuesta nada`() {
        assertNull(CurveMath.lutOrNull(null), "sin curva no hay tabla")
        assertNull(
            CurveMath.lutOrNull(listOf(CurvePoint(0f, 0f), CurvePoint(1f, 1f))),
            "la identidad no necesita tabla"
        )
        assertNull(CurveMath.lutOrNull(listOf(CurvePoint(0f, 0f))), "un punto suelto no es curva")
        assertTrue(CurveMath.lutOrNull(subida) != null, "una curva de verdad si")
    }

    @Test
    fun `una curva de canal identidad deja el pixel intacto`() {
        val p = pixel(70, 140, 210)
        val out = render(
            ColorMath.Adjustments(
                curveR = listOf(CurvePoint(0f, 0f), CurvePoint(1f, 1f)),
                curveG = listOf(CurvePoint(0f, 0f), CurvePoint(1f, 1f))
            ),
            p
        )
        assertEquals(p, out, "no deberia cambiar nada")
    }

    // --- Luminancia ---------------------------------------------------------

    @Test
    fun `la curva de luminancia sube el brillo`() {
        val p = pixel(100, 100, 100)
        val out = render(ColorMath.Adjustments(curveLuma = subida), p)
        assertTrue(canal(out, 16) > 100, "deberia aclarar")
    }

    @Test
    fun `la curva de luminancia no vira el color`() {
        // Mover Y dejando Cb y Cr quietos es sumar lo mismo a los tres canales: la
        // diferencia entre canales, que es lo que define el tono, tiene que aguantar.
        val p = pixel(160, 100, 60)
        val out = render(ColorMath.Adjustments(curveLuma = subida), p)
        val antesRG = 160 - 100
        val antesGB = 100 - 60
        assertEquals(antesRG, canal(out, 16) - canal(out, 8), "la diferencia rojo-verde aguanta")
        assertEquals(antesGB, canal(out, 8) - canal(out, 0), "la diferencia verde-azul aguanta")
    }

    @Test
    fun `la curva de luminancia pesa los canales como Rec 709`() {
        // Verde y azul del mismo nivel no tienen la misma luminancia, asi que la misma
        // curva no puede moverlos igual. Si lo hiciera, seria una curva por canal.
        val verde = render(ColorMath.Adjustments(curveLuma = subida), pixel(0, 180, 0))
        val azul = render(ColorMath.Adjustments(curveLuma = subida), pixel(0, 0, 180))
        assertTrue(
            canal(azul, 0) - 180 > canal(verde, 8) - 180,
            "el azul, de luminancia baja, deberia subir mas que el verde"
        )
    }

    @Test
    fun `sin curva de luminancia no hay pasada extra`() {
        val p = pixel(33, 99, 200)
        assertEquals(p, render(ColorMath.Adjustments(), p), "no deberia cambiar nada")
    }

    // --- Ajustes de fabrica -------------------------------------------------

    @Test
    fun `los ajustes de fabrica estan todos y el neutro es la identidad`() {
        assertEquals(8, CurvePresets.ids.size, "deberian ser ocho")
        assertTrue(CurveMath.isIdentity(CurvePresets.byId("neutral")), "el neutro no hace nada")
        for (id in CurvePresets.ids - "neutral") {
            assertFalse(CurveMath.isIdentity(CurvePresets.byId(id)), "$id deberia hacer algo")
        }
    }

    @Test
    fun `un id desconocido cae en el neutro`() {
        assertEquals(CurvePresets.NEUTRAL, CurvePresets.byId("loquesea"))
    }

    @Test
    fun `los contrastes separan los extremos y el suave menos que el fuerte`() {
        val suave = CurveMath.lut(CurvePresets.SOFT_CONTRAST)
        val fuerte = CurveMath.lut(CurvePresets.HARD_CONTRAST)
        assertTrue(suave[64] < 64 / 255f, "el suave deberia hundir las sombras")
        assertTrue(suave[192] > 192 / 255f, "el suave deberia subir las luces")
        assertTrue(fuerte[64] < suave[64], "el fuerte hunde mas")
        assertTrue(fuerte[192] > suave[192], "el fuerte sube mas")
    }

    @Test
    fun `aclarar y oscurecer mueven los medios en sentidos opuestos`() {
        val claro = CurveMath.lut(CurvePresets.BRIGHTEN)
        val oscuro = CurveMath.lut(CurvePresets.DIM)
        assertTrue(claro[128] > 0.5f, "aclarar sube el medio")
        assertTrue(oscuro[128] < 0.5f, "oscurecer lo baja")
        assertEquals(0f, claro[0], 1e-3f, "los extremos se quedan")
        assertEquals(1f, claro[255], 1e-3f, "los extremos se quedan")
    }

    @Test
    fun `el desvaido levanta el negro y recorta el blanco`() {
        val lut = CurveMath.lut(CurvePresets.FADE)
        assertTrue(lut[0] > 0.05f, "el negro deberia levantarse")
        assertTrue(lut[255] < 0.98f, "el blanco deberia recortarse")
    }

    @Test
    fun `todos los ajustes de fabrica son monotonos`() {
        for (id in CurvePresets.ids) {
            val lut = CurveMath.lut(CurvePresets.byId(id))
            for (i in 1 until 256) {
                assertTrue(lut[i] >= lut[i - 1] - 1e-5f, "$id se invierte en $i")
            }
        }
    }

    // --- Pila y compatibilidad ----------------------------------------------

    @Test
    fun `la pila propaga las cinco curvas`() {
        val a = EffectiveAdjustments.fromEdits(
            listOf(Edit.Curves(subida, red = subida, green = bajada, blue = subida, luma = bajada))
        )
        assertEquals(subida, a.curve)
        assertEquals(subida, a.curveR)
        assertEquals(bajada, a.curveG)
        assertEquals(subida, a.curveB)
        assertEquals(bajada, a.curveLuma)
    }

    @Test
    fun `el edit en curso conserva las curvas de canal`() {
        val base = ColorMath.Adjustments(curve = subida, curveR = bajada, curveLuma = subida)
        val edits = EffectiveAdjustments.workingEditsFor(Tool.CURVES, base)
        val c = edits.single() as Edit.Curves
        assertEquals(bajada, c.red, "el rojo en curso tiene que llegar al render")
        assertEquals(subida, c.luma, "y la luminancia tambien")
    }

    @Test
    fun `las curvas nuevas sobreviven a la serializacion`() {
        val stack = EditStack().apply {
            apply(Edit.Curves(subida, red = bajada, luma = subida))
        }
        val c = EditStack.fromJson(stack.toJson()).edits.first() as Edit.Curves
        assertEquals(bajada, c.red)
        assertEquals(subida, c.luma)
        assertNull(c.green, "un canal sin tocar sigue sin existir")
    }

    @Test
    fun `una curva vieja se lee sin canales`() {
        val json = """{"edits":[{"type":"curves","points":[{"x":0.0,"y":0.2},{"x":1.0,"y":1.0}]}]}"""
        val c = EditStack.fromJson(json).edits.first() as Edit.Curves
        assertEquals(2, c.points.size)
        assertEquals(0.2f, c.points[0].y, 1e-6f)
        assertNull(c.red, "sin los campos no hay curvas de canal")
        assertNull(c.luma)
    }

    @Test
    fun `una curva vieja da el mismo render que antes del cambio`() {
        val p = pixel(90, 150, 210)
        val viejo = render(ColorMath.Adjustments(curve = subida), p)
        val nuevo = render(
            ColorMath.Adjustments(curve = subida, curveR = null, curveLuma = null),
            p
        )
        assertEquals(viejo, nuevo, "los campos nuevos en null no pueden cambiar nada")
    }

    @Test
    fun `las curvas se pliegan con el resto del color`() {
        assertTrue(
            FramePipeline.isGlobalColour(Edit.Curves(subida, red = subida)),
            "siguen siendo una pasada de color"
        )
    }

    @Test
    fun `el pipeline aplica canales y luminancia`() {
        fun render(e: Edit): Int {
            val px = intArrayOf(pixel(120, 120, 120))
            FramePipeline.apply(px, 1, 1, EditStack(), listOf(e))
            return px[0]
        }
        val plano = render(Edit.Curves(CurvePresets.NEUTRAL))
        val rojo = render(Edit.Curves(CurvePresets.NEUTRAL, red = subida))
        val luma = render(Edit.Curves(CurvePresets.NEUTRAL, luma = subida))
        assertTrue(canal(rojo, 16) > canal(plano, 16), "el canal rojo tiene que llegar al render")
        assertEquals(canal(rojo, 8), canal(plano, 8), "y no tocar el verde")
        assertTrue(canal(luma, 8) > canal(plano, 8), "la luminancia tiene que llegar al render")
    }
}

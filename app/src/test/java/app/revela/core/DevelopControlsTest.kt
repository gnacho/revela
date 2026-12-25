package app.revela.core

import kotlin.test.Test
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Direccion de los controles lineales de Revelar (#429). */
class DevelopControlsTest {

    private fun apply(d: Edit.Develop, vararg rgb: Float): FloatArray {
        val row = rgb.copyOf()
        DevelopControls.hookFor(d, 1f)!!.apply(row, rgb.size / 3)
        return row
    }

    @Test
    fun `el neutro no tiene enganche`() {
        assertNull(DevelopControls.hookFor(Edit.Develop(), 1f))
        assertNull(DevelopControls.hookFor(Edit.Develop(), 2f))
    }

    @Test
    fun `la exposicion positiva sube la luminancia`() {
        val row = apply(Edit.Develop(exposure = 1f), 0.2f, 0.2f, 0.2f)
        assertTrue(row[0] > 0.2f)
        val neg = apply(Edit.Develop(exposure = -1f), 0.2f, 0.2f, 0.2f)
        assertTrue(neg[0] < 0.2f)
    }

    @Test
    fun `las sombras suben los oscuros y bajan poco los claros`() {
        val oscuro = apply(Edit.Develop(shadows = 0.5f), 0.05f, 0.05f, 0.05f)
        assertTrue(oscuro[0] > 0.05f)
        val claro = apply(Edit.Develop(shadows = 0.5f), 0.9f, 0.9f, 0.9f)
        assertTrue(claro[0] <= 0.9f + 1e-3f)
    }

    @Test
    fun `las altas luces negativas recuperan el rango por encima del gris medio`() {
        val claro = apply(Edit.Develop(highlights = -1f), 0.9f, 0.9f, 0.9f)
        assertTrue(claro[0] < 0.9f)
        val oscuro = apply(Edit.Develop(highlights = -1f), 0.1f, 0.1f, 0.1f)
        assertTrue(oscuro[0] >= 0.1f - 1e-3f)
    }

    @Test
    fun `el contraste positivo separa claros y oscuros`() {
        val claro = apply(Edit.Develop(contrast = 1f), 0.8f, 0.8f, 0.8f)
        assertTrue(claro[0] > 0.8f)
        val oscuro = apply(Edit.Develop(contrast = 1f), 0.05f, 0.05f, 0.05f)
        assertTrue(oscuro[0] < 0.05f)
    }

    @Test
    fun `la temperatura positiva calienta y la negativa enfria`() {
        val calida = apply(Edit.Develop(temperature = 1f), 0.5f, 0.5f, 0.5f)
        assertTrue(calida[0] > calida[2], "mas rojo que azul")
        val fria = apply(Edit.Develop(temperature = -1f), 0.5f, 0.5f, 0.5f)
        assertTrue(fria[0] < fria[2], "mas azul que rojo")
    }

    @Test
    fun `el tinte positivo da magenta y el negativo verde`() {
        val magenta = apply(Edit.Develop(tint = 1f), 0.5f, 0.5f, 0.5f)
        assertTrue(magenta[1] < magenta[0], "menos verde que rojo")
        val verde = apply(Edit.Develop(tint = -1f), 0.5f, 0.5f, 0.5f)
        assertTrue(verde[1] > verde[0], "mas verde que rojo")
    }
}

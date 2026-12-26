package app.revela.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolsDrawerFitTest {

    private val margin = 10f

    @Test
    fun `en el telefono la rejilla cabe y no cambia nada`() {
        // Medidas del emulador 1080x2400: zona de 1880 px, foto 3:2 de 700 px, rejilla
        // entera de 1080 px. Cabe debajo de la foto subida, asi que el tope es el de antes.
        val max = ToolsDrawerFit.panelMaxH(1880f, 700f, 1080f, margin)
        assertEquals(1880f - 700f - margin, max, 0.01f)
        assertFalse(ToolsDrawerFit.photoNeedsFit(1880f, 700f, 1080f, margin))
    }

    @Test
    fun `en el plegable abierto la rejilla sale entera y la foto encoge`() {
        // Medido en el emulador a 2156x2344 y 420 dpi: zona de 1976 px y foto de 1380.
        // Antes el cajon se quedaba en 586 px (tres filas y media de seis).
        val max = ToolsDrawerFit.panelMaxH(1976f, 1380f, 1080f, margin)
        assertEquals(1080f, max, 0.01f)
        assertTrue(ToolsDrawerFit.photoNeedsFit(1976f, 1380f, 1080f, margin))
    }

    @Test
    fun `la foto no baja de la mitad aunque la rejilla no quepa`() {
        val max = ToolsDrawerFit.panelMaxH(1000f, 900f, 2000f, margin)
        assertEquals(1000f - 900f * ToolsDrawerFit.MIN_PHOTO_SCALE - margin, max, 0.01f)
    }

    @Test
    fun `nunca se queda por debajo del tope de antes`() {
        // Rejilla enorme: manda el suelo de la foto a la mitad. Y en una zona minima, donde
        // ese suelo deja menos que el alto minimo del cajon, se respeta el minimo.
        val max = ToolsDrawerFit.panelMaxH(1000f, 100f, 5000f, margin)
        assertEquals(1000f - 50f - margin, max, 0.01f)
        val tiny = ToolsDrawerFit.panelMaxH(300f, 280f, 5000f, margin)
        assertEquals(ToolsDrawerFit.MIN_PANEL_PX, tiny, 0.01f)
    }

    @Test
    fun `sin medida de la rejilla se queda el comportamiento de antes`() {
        val max = ToolsDrawerFit.panelMaxH(1976f, 1380f, Float.NaN, margin)
        assertEquals(1976f - 1380f - margin, max, 0.01f)
        assertFalse(ToolsDrawerFit.photoNeedsFit(1976f, 1380f, Float.NaN, margin))
    }

    @Test
    fun `si la foto cabe justa no se encoge`() {
        assertFalse(ToolsDrawerFit.photoNeedsFit(1000f, 590f, 400f, margin))
        assertTrue(ToolsDrawerFit.photoNeedsFit(1000f, 592f, 400f, margin))
    }
}

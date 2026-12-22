package app.revela.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WideLayoutTest {

    @Test
    fun `un telefono en vertical no es ancho`() {
        assertFalse(WideLayout.isWide(411, 891))
    }

    @Test
    fun `un telefono tumbado si es ancho, que es donde mas falta hace`() {
        // No pasa con el manifiesto puesto en vertical, pero si en multiventana: ahi la
        // pila de siempre deja la foto en una tira de 251dp de alto.
        assertTrue(WideLayout.isWide(891, 411))
    }

    @Test
    fun `una tableta apaisada es ancha`() {
        assertTrue(WideLayout.isWide(1280, 800))
    }

    @Test
    fun `una tableta en vertical se queda con la pila de siempre`() {
        assertFalse(WideLayout.isWide(800, 1280))
    }

    @Test
    fun `una ventana cuadrada no es ancha`() {
        assertFalse(WideLayout.isWide(800, 800))
    }

    @Test
    fun `justo en el minimo de ancho, manda que sea mas ancha que alta`() {
        assertTrue(WideLayout.isWide(720, 719))
        assertFalse(WideLayout.isWide(719, 400))
    }

    @Test
    fun `una ventana a media pantalla de tableta se queda con la pila de siempre`() {
        assertFalse(WideLayout.isWide(640, 800))
    }

    @Test
    fun `la columna se lleva un tercio largo de una tableta`() {
        assertEquals(409, WideLayout.sideColumnWidthDp(1280))
    }

    @Test
    fun `la columna nunca baja del ancho de un telefono`() {
        assertEquals(WideLayout.SIDE_MIN_DP, WideLayout.sideColumnWidthDp(720))
    }

    @Test
    fun `la columna no crece sin fin en una ventana enorme`() {
        assertEquals(WideLayout.SIDE_MAX_DP, WideLayout.sideColumnWidthDp(3840))
    }

    @Test
    fun `a la foto siempre le queda mas de la mitad`() {
        for (w in WideLayout.MIN_WIDTH_DP..3840 step 7) {
            val side = WideLayout.sideColumnWidthDp(w)
            assertTrue("ancho $w deja $side", w - side > w / 2)
        }
    }
}

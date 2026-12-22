package app.revela.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Columnas de la biblioteca segun el ancho de la ventana (#236). */
class LibraryGridTest {

    @Test
    fun `un telefono estrecho sigue con tres columnas`() {
        assertEquals(3, LibraryGrid.columns(320))
        assertEquals(3, LibraryGrid.columns(360))
    }

    @Test
    fun `el telefono de referencia sigue con tres columnas`() {
        assertEquals(3, LibraryGrid.columns(411))
    }

    @Test
    fun `ningun telefono pierde columnas, por estrecho que sea`() {
        for (w in 240..600) {
            assertTrue("$w dp", LibraryGrid.columns(w) >= 3)
        }
    }

    @Test
    fun `una tableta vertical gana una columna`() {
        assertEquals(4, LibraryGrid.columns(600))
        assertEquals(4, LibraryGrid.columns(720))
    }

    @Test
    fun `una ventana de tableta apaisada reparte en ocho`() {
        assertEquals(8, LibraryGrid.columns(1280))
    }

    @Test
    fun `una pantalla de escritorio no se queda en tres tarjetas enormes`() {
        assertEquals(23, LibraryGrid.columns(3840))
    }

    @Test
    fun `mas ancho nunca da menos columnas`() {
        var prev = 0
        for (w in 240..3840) {
            val c = LibraryGrid.columns(w)
            assertTrue("$w dp: $c < $prev", c >= prev)
            prev = c
        }
    }

    @Test
    fun `la tarjeta nunca sale mas pequena que en un telefono`() {
        // Un telefono de 411dp con tres columnas da celdas de 125dp: ninguna ventana mas
        // ancha puede dar menos que eso, que seria encoger la biblioteca en vez de
        // arreglarla. Cuentas de la rejilla: 10dp de margen a cada lado y 8dp entre celdas.
        for (w in 411..3840) {
            val c = LibraryGrid.columns(w)
            val cell = (w - 20 - 8 * (c - 1)) / c.toFloat()
            assertTrue("$w dp: celda de $cell dp", cell >= 125f)
        }
    }

    @Test
    fun `la tarjeta tampoco se estira sin medida`() {
        for (w in 240..3840) {
            val c = LibraryGrid.columns(w)
            val cell = (w - 20 - 8 * (c - 1)) / c.toFloat()
            assertTrue("$w dp: celda de $cell dp", cell <= 200f)
        }
    }

    @Test
    fun `el salto a cuatro columnas cae donde la tarjeta se iba a pasar de grande`() {
        assertEquals(3, LibraryGrid.columns(594))
        assertEquals(4, LibraryGrid.columns(595))
    }
}

package app.revela.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ancho de fila de la vista de lista de la biblioteca (#239). */
class LibraryListTest {

    @Test
    fun `un telefono sigue usando toda la ventana menos los margenes`() {
        assertEquals(340f, LibraryList.rowWidthDp(360f), 0f)
        assertEquals(391.4f, LibraryList.rowWidthDp(411.4f), 0.001f)
    }

    @Test
    fun `ningun telefono pierde ancho de fila`() {
        for (w in 240..660) {
            assertEquals("$w dp", w - 20f, LibraryList.rowWidthDp(w.toFloat()), 0f)
        }
    }

    @Test
    fun `el ancho sale sin redondear, que es como lo tenia el telefono`() {
        // Truncar a dp enteros le quitaba un pixel por lado a una ventana de 411.4dp.
        assertEquals(391.4f, LibraryList.rowWidthDp(411.4f), 0.001f)
    }

    @Test
    fun `una ventana de tableta corta la fila en el tope`() {
        assertEquals(640f, LibraryList.rowWidthDp(1280f), 0f)
        assertEquals(640f, LibraryList.rowWidthDp(3840f), 0f)
    }

    @Test
    fun `el corte empieza justo donde la fila pasaria del tope`() {
        assertEquals(640f, LibraryList.rowWidthDp(660f), 0f)
        assertEquals(639f, LibraryList.rowWidthDp(659f), 0f)
    }

    @Test
    fun `la fila nunca es mas ancha que la ventana`() {
        for (w in 240..3840) {
            assertTrue("$w dp", LibraryList.rowWidthDp(w.toFloat()) <= w)
        }
    }

    @Test
    fun `mas ancho nunca da una fila mas estrecha`() {
        var prev = 0f
        for (w in 240..3840) {
            val r = LibraryList.rowWidthDp(w.toFloat())
            assertTrue("$w dp: $r < $prev", r >= prev)
            prev = r
        }
    }
}

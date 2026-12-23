package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals

/** Enderezar deslizando en Girar (#396). */
class StraightenSwipeTest {

    @Test
    fun `cruzar el visor entero recorre 45 grados y hacia la derecha suma`() {
        assertEquals(45f, StraightenSwipe.angle(0f, 1000f, 1000f), 1e-5f)
        assertEquals(-11.25f, StraightenSwipe.angle(0f, -250f, 1000f), 1e-5f)
    }

    @Test
    fun `parte del angulo que ya tenia`() {
        assertEquals(12.5f, StraightenSwipe.angle(10f, 50f, 900f), 1e-5f)
    }

    @Test
    fun `no pasa del limite del deslizador de Recortar`() {
        assertEquals(45f, StraightenSwipe.angle(40f, 900f, 900f), 0f)
        assertEquals(-45f, StraightenSwipe.angle(-40f, -900f, 900f), 0f)
    }

    @Test
    fun `un visor sin medir no mueve nada`() {
        assertEquals(7f, StraightenSwipe.angle(7f, 300f, 0f), 0f)
    }
}

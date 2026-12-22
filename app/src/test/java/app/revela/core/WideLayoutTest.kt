package app.revela.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WideLayoutTest {

    /** Foto 3:2 apaisada, la que se midio en el emulador. */
    private val apaisada = 1.5f

    /** La misma foto de pie. */
    private val vertical = 1f / 1.5f

    @Test
    fun `un telefono en vertical no es ancho`() {
        assertFalse(WideLayout.isWide(411, 891))
    }

    @Test
    fun `un telefono tumbado si es ancho, que es donde mas falta hace`() {
        // No pasa con el manifiesto puesto en vertical, pero si en multiventana: ahi la
        // pila de siempre deja la foto en una tira de 153dp de alto y la columna la pone
        // en 257dp.
        assertTrue(WideLayout.isWide(891, 411, apaisada))
        assertEquals(153f, WideLayout.stackedPhotoHeightDp(891, 411, apaisada), 1f)
        assertEquals(257f, WideLayout.columnPhotoHeightDp(891, 411, apaisada), 1f)
    }

    @Test
    fun `una tableta apaisada es ancha`() {
        assertTrue(WideLayout.isWide(1280, 800, apaisada))
    }

    @Test
    fun `una tableta en vertical se queda con la pila de siempre`() {
        assertFalse(WideLayout.isWide(800, 1280, apaisada))
    }

    @Test
    fun `una ventana cuadrada no es ancha`() {
        assertFalse(WideLayout.isWide(800, 800, apaisada))
    }

    @Test
    fun `una ventana a media pantalla de tableta se queda con la pila de siempre`() {
        assertFalse(WideLayout.isWide(640, 800, apaisada))
    }

    @Test
    fun `una ventana mas alta que ancha se queda con la pila aunque la cuenta diga otra cosa`() {
        // 900x1000dp con una foto 1:2: comparando cajas ganaria la columna (846dp contra
        // 742dp), pero una ventana de pie con una columna al lado es otra app, no la misma
        // mejor repartida. Manda la forma de la ventana.
        assertTrue(
            WideLayout.columnPhotoHeightDp(900, 1000, 0.5f) >
                WideLayout.stackedPhotoHeightDp(900, 1000, 0.5f)
        )
        assertFalse(WideLayout.isWide(900, 1000, 0.5f))
    }

    @Test
    fun `por debajo del minimo de ancho no se mira nada mas`() {
        assertFalse(WideLayout.isWide(719, 400, vertical))
    }

    // --- #241: la decision es que foto sale mas grande, no cuanto ancho hay ---

    @Test
    fun `la pila deja la misma foto apaisada a cualquier ancho, porque la limita el alto`() {
        // MEDIDO en el emulador (API 37, densidad 320, ventana de 640dp de alto, foto 3:2):
        // 382dp de alto de 720 a 1280dp de ancho.
        for (w in intArrayOf(720, 840, 960, 1080, 1200, 1280)) {
            assertEquals("$w dp", 382f, WideLayout.stackedPhotoHeightDp(w, 640, apaisada), 1f)
        }
    }

    @Test
    fun `la columna crece con el ancho hasta topar en el alto de la zona`() {
        // MEDIDO en la misma tanda: 246, 326, 406, 468, 486, 486.
        val medido = mapOf(
            720 to 246f, 840 to 326f, 960 to 406f,
            1080 to 468f, 1200 to 486f, 1280 to 486f
        )
        for ((w, h) in medido) {
            assertEquals("$w dp", h, WideLayout.columnPhotoHeightDp(w, 640, apaisada), 1f)
        }
    }

    @Test
    fun `con foto apaisada el cruce esta entre 840 y 960, no en el minimo de ancho`() {
        // Era el bug: a 740dp la app se pasaba a la columna y la foto encogia de 382 a 259.
        assertFalse(WideLayout.isWide(740, 640, apaisada))
        assertFalse(WideLayout.isWide(840, 640, apaisada))
        assertTrue(WideLayout.isWide(960, 640, apaisada))
        assertTrue(WideLayout.isWide(1280, 640, apaisada))
    }

    @Test
    fun `con la misma ventana, a una foto vertical le viene bien la columna antes`() {
        // A la foto de pie la pila le quita alto, que es justo lo que necesita.
        assertTrue(WideLayout.isWide(740, 640, vertical))
        assertFalse(WideLayout.isWide(740, 640, apaisada))
    }

    @Test
    fun `una ventana baja se pasa a la columna antes que una alta`() {
        // Cuanto menos alto hay, mas duele la franja de 104dp de abajo.
        assertTrue(WideLayout.isWide(760, 420, apaisada))
        assertFalse(WideLayout.isWide(760, 640, apaisada))
    }

    @Test
    fun `cuando se elige la columna es porque la foto sale mas grande`() {
        for (w in WideLayout.MIN_WIDTH_DP..3840 step 11) {
            for (h in 360..1600 step 37) {
                for (a in floatArrayOf(0.5f, vertical, 1f, apaisada, 2f)) {
                    if (WideLayout.isWide(w, h, a)) {
                        assertTrue(
                            "$w x $h aspecto $a",
                            WideLayout.columnPhotoHeightDp(w, h, a) >
                                WideLayout.stackedPhotoHeightDp(w, h, a)
                        )
                    }
                }
            }
        }
    }

    @Test
    fun `una ventana mas ancha nunca vuelve a la pila`() {
        for (h in intArrayOf(420, 640, 800)) {
            for (a in floatArrayOf(vertical, 1f, apaisada)) {
                var yaAncha = false
                for (w in WideLayout.MIN_WIDTH_DP..3840 step 7) {
                    val ancha = WideLayout.isWide(w, h, a)
                    if (yaAncha) assertTrue("$w x $h aspecto $a", ancha)
                    yaAncha = yaAncha || ancha
                }
            }
        }
    }

    @Test
    fun `sin foto abierta se supone la apaisada, que es la que mas castiga a la columna`() {
        assertEquals(WideLayout.DEFAULT_ASPECT, 1.5f, 0f)
        assertEquals(
            WideLayout.isWide(740, 640, WideLayout.DEFAULT_ASPECT),
            WideLayout.isWide(740, 640)
        )
    }

    // --- la forma que se mide es la DIBUJADA, con el recorte puesto ---

    @Test
    fun `sin recorte, la forma es la del bitmap`() {
        assertEquals(1.5f, WideLayout.drawnAspect(3000, 2000, 1f, 1f)!!, 0.001f)
    }

    @Test
    fun `una foto apaisada recortada de pie se mide de pie`() {
        // Media anchura del original: 1500x2000 dibujados, o sea vertical.
        assertEquals(0.75f, WideLayout.drawnAspect(3000, 2000, 0.5f, 1f)!!, 0.001f)
    }

    @Test
    fun `un recorte alto ensancha la foto dibujada`() {
        assertEquals(3f, WideLayout.drawnAspect(3000, 2000, 1f, 0.5f)!!, 0.001f)
    }

    @Test
    fun `sin nada que medir no hay forma`() {
        assertNull(WideLayout.drawnAspect(0, 2000, 1f, 1f))
        assertNull(WideLayout.drawnAspect(3000, 0, 1f, 1f))
        assertNull(WideLayout.drawnAspect(3000, 2000, 0f, 1f))
        assertNull(WideLayout.drawnAspect(3000, 2000, 1f, 0f))
    }

    @Test
    fun `una foto recortada de pie se lleva la columna donde la entera no`() {
        val entera = WideLayout.drawnAspect(3000, 2000, 1f, 1f)!!
        val dePie = WideLayout.drawnAspect(3000, 2000, 0.5f, 1f)!!
        assertFalse(WideLayout.isWide(840, 640, entera))
        assertTrue(WideLayout.isWide(840, 640, dePie))
    }

    // --- ancho de la columna, sin cambios ---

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
}

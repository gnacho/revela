package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * La aritmetica de la ventana del encuadre.
 *
 * El lienzo que recibe `of` es siempre el que llega a los pases, con los cuartos de vuelta y
 * el enderezado YA horneados: desde #140 lo hornean la exportacion y la previa por igual.
 */
class FrameWindowTest {

    @Test
    fun `sin recorte la ventana es el lienzo entero`() {
        val v = FrameWindow.of(GeometryModel(), 1200, 900)
        assertEquals(FrameWindow.whole(1200, 900), v)
        assertTrue(v.isWhole(1200, 900))
    }

    @Test
    fun `un recorte a la mitad izquierda da esa mitad`() {
        val g = GeometryModel(cropLeft = 0f, cropRight = 0.5f)
        val v = FrameWindow.of(g, 1200, 900)
        assertEquals(0, v.left)
        assertEquals(600, v.width)
        assertEquals(900, v.height)
        assertEquals(600, v.right)
    }

    @Test
    fun `el lienzo logico no se mueve con el recorte`() {
        // Las coordenadas que guarda el editor (el centro de la vineta entre ellas) son
        // fracciones del lienzo COMPLETO, no del encuadre: el recorte va despues. Medirlas
        // contra el encuadre movia la vineta respecto al punto que marco el dedo (#137).
        val g = GeometryModel(cropLeft = 0f, cropRight = 0.5f)
        val v = FrameWindow.of(g, 1200, 900)
        assertEquals(1200, v.canvasWidth)
        assertEquals(0, v.canvasLeft)
        assertEquals(
            600f,
            v.canvasX(0.5f),
            "el centro del lienzo cae en el borde de un encuadre que es la mitad izquierda"
        )
    }

    @Test
    fun `un recorte 1 a 1 centrado de una foto 4 a 3 queda centrado`() {
        val g = GeometryModel(cropLeft = 0.125f, cropRight = 0.875f)
        val v = FrameWindow.of(g, 3000, 2250)
        assertEquals(375, v.left)
        assertEquals(2250, v.width)
        assertEquals(0, v.top)
        assertEquals(2250, v.height)
    }

    @Test
    fun `con el lienzo ya enderezado solo cuenta el recorte`() {
        // Lo que ven los pases: el enderezado ya se llevo las esquinas vacias, asi que el
        // recorte se mide sobre el rectangulo inscrito y nada mas.
        val g = GeometryModel(straightenDeg = 15f, cropLeft = 0.25f, cropRight = 0.75f)
        val v = FrameWindow.of(g, 916, 687)
        assertEquals(229, v.left)
        assertEquals(458, v.width)
        assertEquals(687, v.height, "el alto completo del lienzo ya enderezado")
    }

    @Test
    fun `la ventana nunca se sale del lienzo`() {
        val g = GeometryModel(cropLeft = 0.99f, cropRight = 1f, cropTop = 0.99f, cropBottom = 1f)
        val v = FrameWindow.of(g, 100, 100)
        assertTrue(v.left in 0..99 && v.top in 0..99)
        assertTrue(v.width >= 1 && v.height >= 1)
    }
}

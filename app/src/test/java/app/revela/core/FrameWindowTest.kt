package app.revela.core

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** La ventana del encuadre: lo que sobrevive al recorte (#130, #137). */
class FrameWindowTest {

    @Test
    fun `sin recorte ni enderezado la ventana es el lienzo entero`() {
        // Es el caso de la inmensa mayoria de las fotos, y tiene que dar exactamente el
        // render de siempre: si esto no fuese el lienzo entero, cambiaria todo.
        val v = FrameWindow.of(GeometryModel(), 1200, 900, straightenTrimmed = false)
        assertEquals(FrameWindow.whole(1200, 900), v)
        assertTrue(v.isWhole(1200, 900))
    }

    @Test
    fun `un recorte a la mitad izquierda da esa mitad`() {
        val g = GeometryModel(cropLeft = 0f, cropRight = 0.5f)
        val v = FrameWindow.of(g, 1200, 900, straightenTrimmed = false)
        assertEquals(0, v.left)
        assertEquals(600, v.width)
        assertEquals(900, v.height)
        assertEquals(600, v.right)
        // El lienzo no se ha movido: ahi siguen viviendo las coordenadas que guarda el editor.
        assertEquals(1200, v.canvasWidth)
        assertEquals(600f, v.canvasX(0.5f), "el centro del lienzo cae en el borde del encuadre")
    }

    @Test
    fun `un recorte 1 a 1 centrado de una foto 4 a 3 queda centrado`() {
        // El mismo recorte que destapo #129: 0,125 .. 0,875.
        val g = GeometryModel(cropLeft = 0.125f, cropRight = 0.875f)
        val v = FrameWindow.of(g, 3000, 2250, straightenTrimmed = false)
        assertEquals(375, v.left)
        assertEquals(2625, v.right, "y acaba donde empieza el margen de la derecha")
        assertEquals(0, v.top)
        assertEquals(2250, v.height)
    }

    @Test
    fun `con el lienzo ya recortado por el enderezado solo cuenta el recorte`() {
        // Lo que ve la exportacion: el enderezado ya se llevo las esquinas vacias.
        val g = GeometryModel(straightenDeg = 15f, cropLeft = 0.25f, cropRight = 0.75f)
        val v = FrameWindow.of(g, 916, 687, straightenTrimmed = true)
        assertEquals(229, v.left)
        assertEquals(458, v.width)
        assertEquals(687, v.height, "el alto completo del lienzo ya recortado")
    }

    @Test
    fun `la previa descuenta el enderezado y acaba midiendo el mismo encuadre`() {
        // La previa no hornea el enderezado, asi que su lienzo es el completo. La ventana
        // tiene que salir del mismo tamano que la que mide la exportacion, o la vineta y
        // el marco vuelven a salir distintos en pantalla y en el fichero (#137).
        val g = GeometryModel(straightenDeg = 15f, cropLeft = 0.25f, cropRight = 0.75f)
        val rad = Math.toRadians(15.0).toFloat()
        val (iw, ih) = GeometryMath.largestInscribed(1200f, 900f, rad, 1200f / 900f)

        val previa = FrameWindow.of(g, 1200, 900, straightenTrimmed = false)
        val fichero = FrameWindow.of(g, iw.toInt(), ih.toInt(), straightenTrimmed = true)

        assertTrue(
            kotlin.math.abs(previa.width - fichero.width) <= 1,
            "ancho previa ${previa.width} vs fichero ${fichero.width}"
        )
        assertTrue(
            kotlin.math.abs(previa.height - fichero.height) <= 1,
            "alto previa ${previa.height} vs fichero ${fichero.height}"
        )
        // Y la previa la coloca donde esta de verdad el encuadre dentro del lienzo entero.
        assertTrue(previa.left > 0, "el enderezado deja margen a la izquierda")
        assertTrue(previa.top > 0, "y arriba")
    }

    @Test
    fun `con el enderezado ya aplicado el lienzo logico es el de antes de recortarlo`() {
        // Lo que ve la exportacion: le llega el inscrito de 1200x900 a 15 grados y tiene que
        // deducir que las coordenadas guardadas hablan de aquel 1200x900, que ahora empieza
        // fuera del lienzo por arriba y por la izquierda.
        val g = GeometryModel(straightenDeg = 15f)
        val rad = Math.toRadians(15.0).toFloat()
        val (iw, ih) = GeometryMath.largestInscribed(1200f, 900f, rad, 1200f / 900f)

        val v = FrameWindow.of(g, iw.toInt(), ih.toInt(), straightenTrimmed = true)

        assertTrue(abs(v.canvasWidth - 1200) <= 2, "ancho logico ${v.canvasWidth}, esperado 1200")
        assertTrue(abs(v.canvasHeight - 900) <= 2, "alto logico ${v.canvasHeight}, esperado 900")
        assertTrue(v.canvasLeft < 0 && v.canvasTop < 0, "el lienzo empieza fuera: ${v.canvasLeft},${v.canvasTop}")
        // Y el centro del lienzo sigue siendo el centro del inscrito, que es concentrico.
        assertTrue(abs(v.canvasX(0.5f) - iw / 2f) <= 1f)
        // Y el recorte se sigue midiendo sobre el inscrito, que es el lienzo que tiene.
        assertEquals(iw.toInt(), v.width)
    }

    @Test
    fun `el centro del lienzo cae en el mismo sitio en la previa y en la exportacion`() {
        // Es la cuenta de la que depende que la vineta no se mueva al exportar: el mismo
        // punto guardado tiene que caer en la misma fraccion del encuadre por los dos lados.
        val g = GeometryModel(straightenDeg = 15f)
        val rad = Math.toRadians(15.0).toFloat()
        val (iw, ih) = GeometryMath.largestInscribed(1200f, 900f, rad, 1200f / 900f)

        val previa = FrameWindow.of(g, 1200, 900, straightenTrimmed = false)
        val fichero = FrameWindow.of(g, iw.toInt(), ih.toInt(), straightenTrimmed = true)

        for (n in listOf(0.25f, 0.5f, 0.75f)) {
            val enPrevia = (previa.canvasX(n) - previa.left) / previa.width
            val enFichero = (fichero.canvasX(n) - fichero.left) / fichero.width
            assertTrue(
                abs(enPrevia - enFichero) < 0.01f,
                "el punto $n cae en $enPrevia del encuadre en pantalla y en $enFichero en el fichero"
            )
        }
    }

    @Test
    fun `la ventana nunca se sale del lienzo`() {
        val g = GeometryModel(cropLeft = 0.99f, cropRight = 1f, cropTop = 0.99f, cropBottom = 1f)
        val v = FrameWindow.of(g, 100, 100, straightenTrimmed = false)
        assertTrue(v.left in 0..99 && v.top in 0..99)
        assertTrue(v.width >= 1 && v.height >= 1)
    }
}

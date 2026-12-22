package app.revela.core

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Como se encaja la 2a foto en el marco (#279).
 *
 * La 2a foto de las pruebas lleva su borde de arriba en rojo y el de abajo en azul, que es
 * lo unico que se embadurnaba por el marco, y un circulo blanco en el centro, que delata
 * cualquier deformacion: si sale ovalado, la proporcion se ha perdido.
 */
class DoubleExpoCoverTest {

    private val w = 996
    private val h = 664

    private fun segunda(ow: Int, oh: Int, radio: Float = 60f): IntArray {
        val o = IntArray(ow * oh) { (0xFF shl 24) or 0x808080 }
        for (y in 0 until 20) for (x in 0 until ow) o[y * ow + x] = (0xFF shl 24) or 0xFF0000
        for (y in oh - 20 until oh) for (x in 0 until ow) o[y * ow + x] = (0xFF shl 24) or 0x0000FF
        for (y in 0 until oh) for (x in 0 until 20) o[y * ow + x] = (0xFF shl 24) or 0x00FF00
        for (y in 0 until oh) for (x in ow - 20 until ow) o[y * ow + x] = (0xFF shl 24) or 0x00FF00
        val cx = ow / 2f
        val cy = oh / 2f
        for (y in 0 until oh) for (x in 0 until ow) {
            val dx = x - cx
            val dy = y - cy
            if (dx * dx + dy * dy <= radio * radio) o[y * ow + x] = -1
        }
        return o
    }

    private fun mezcla(
        ow: Int,
        oh: Int,
        radio: Float = 60f,
        scale: Float = 1f,
        offsetX: Float = 0f,
        offsetY: Float = 0f
    ): IntArray {
        val px = IntArray(w * h) { (0xFF shl 24) }
        FrameMath.applyDoubleExpo(
            px, segunda(ow, oh, radio), ow, oh, w, h, "normal", 1f,
            scale = scale, offsetX = offsetX, offsetY = offsetY
        )
        return px
    }

    private fun rojos(px: IntArray) =
        px.count { ((it ushr 16) and 0xFF) > 180 && (it and 0xFF) < 80 }

    private fun azules(px: IntArray) =
        px.count { (it and 0xFF) > 180 && ((it ushr 16) and 0xFF) < 80 }

    /** Los bordes de los lados, en verde. */
    private fun verdes(px: IntArray) =
        px.count { ((it ushr 8) and 0xFF) > 180 && ((it ushr 16) and 0xFF) < 80 && (it and 0xFF) < 80 }

    private fun circulo(px: IntArray): IntArray {
        val b = (0 until w * h).filter {
            (px[it] and 0xFF) > 200 && ((px[it] ushr 16) and 0xFF) > 200 && ((px[it] ushr 8) and 0xFF) > 200
        }
        if (b.isEmpty()) return intArrayOf(0, 0, 0, 0)
        val xs = b.map { it % w }
        val ys = b.map { it / w }
        return intArrayOf(xs.min(), xs.max(), ys.min(), ys.max())
    }

    @Test
    fun `una segunda foto mas estrecha llena el marco sin embadurnar su borde`() {
        val px = mezcla(400, 1200)
        assertEquals(0, rojos(px), "el borde de arriba de la 2a foto sale en el marco")
        assertEquals(0, azules(px), "el borde de abajo de la 2a foto sale en el marco")
        assertTrue(verdes(px) > 0, "los bordes de los lados tenian que entrar enteros")
    }

    @Test
    fun `una segunda foto mas ancha tampoco embadurna`() {
        // El caso simetrico: cuando sobra ancho en vez de alto, el cociente que manda es el
        // otro, asi que hay que comprobar los dos o se arregla solo la mitad. Aqui lo que
        // se recorta son los LADOS, porque el alto es el que se ajusta: cubrir pierde la
        // dimension que sobra, no las cuatro.
        val px = mezcla(1600, 500)
        assertEquals(0, verdes(px), "los bordes de los lados salen en el marco")
        assertTrue(rojos(px) > 0, "el borde de arriba tenia que entrar entero")
    }

    @Test
    fun `la segunda foto no se deforma al llenar el marco`() {
        val c = circulo(mezcla(400, 1200))
        val ancho = c[1] - c[0]
        val alto = c[3] - c[2]
        assertTrue(ancho > 100, "no se ve el circulo: ${ancho}x$alto")
        assertTrue(
            abs(ancho - alto) <= 2,
            "el circulo sale ovalado, ${ancho}x$alto: se ha perdido la proporcion"
        )
    }

    @Test
    fun `el centro de la segunda foto cae en el centro del marco`() {
        for ((ow, oh) in listOf(400 to 1200, 1600 to 500, 1200 to 800)) {
            val c = circulo(mezcla(ow, oh))
            val cx = (c[0] + c[1]) / 2
            val cy = (c[2] + c[3]) / 2
            assertTrue(abs(cx - w / 2) <= 2, "con ${ow}x$oh el circulo cae en x=$cx")
            assertTrue(abs(cy - h / 2) <= 2, "con ${ow}x$oh el circulo cae en y=$cy")
        }
    }

    @Test
    fun `con la misma proporcion no cambia nada`() {
        // Dos fotos de la misma camara es el caso corriente y los dos cocientes son el mismo
        // numero, asi que esto tiene que seguir dando exactamente lo de siempre: la 2a foto
        // entera, a escala, sin recortar nada.
        val px = mezcla(1200, 800)
        assertTrue(rojos(px) > 0, "con la misma proporcion el borde de arriba tiene que verse")
        assertTrue(azules(px) > 0, "con la misma proporcion el borde de abajo tiene que verse")
        // 20 px de 800 de alto, a lo ancho del marco
        assertEquals(20f / 800f * h * w, rojos(px).toFloat(), 0.06f * h * w)
    }

    @Test
    fun `el deslizador de escala sigue acercando la segunda foto`() {
        val lejos = circulo(mezcla(400, 1200))
        val cerca = circulo(mezcla(400, 1200, scale = 2f))
        assertTrue(
            (cerca[1] - cerca[0]) > (lejos[1] - lejos[0]) + 50,
            "al escalar el circulo mide ${cerca[1] - cerca[0]} y antes ${lejos[1] - lejos[0]}"
        )
    }

    @Test
    fun `arrastrar sigue moviendo la segunda foto`() {
        val quieta = circulo(mezcla(400, 1200))
        val movida = circulo(mezcla(400, 1200, offsetX = 0.2f))
        assertTrue(
            movida[0] > quieta[0] + 100,
            "el circulo no se ha movido: ${quieta[0]} -> ${movida[0]}"
        )
    }

    @Test
    fun `una segunda foto cuadrada en un marco apaisado se recorta arriba y abajo`() {
        // Lo que cubrir quiere decir: se pierde parte de la 2a foto, no se rellena el marco
        // con su borde. Un circulo que ocupa casi toda la foto cuadrada tiene que salir
        // cortado por arriba y por abajo, pero tocando los dos lados del marco.
        val px = mezcla(800, 800, radio = 390f)
        val c = circulo(px)
        assertEquals(0, rojos(px), "el borde de arriba sale en el marco")
        assertEquals(0, azules(px), "el borde de abajo sale en el marco")
        assertTrue(c[2] <= 1 && c[3] >= h - 2, "el circulo no llega a los bordes de arriba y abajo")
    }
}

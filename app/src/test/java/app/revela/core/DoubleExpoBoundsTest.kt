package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Que pasa donde la capa de doble exposicion NO llega (#283).
 *
 * Los tres mandos del panel la sacan del marco a proposito: la escala baja a 0.5, la
 * rotacion llega a 45 grados y se puede arrastrar medio marco. Donde no llega tiene que
 * quedarse la foto de abajo, no su ultima fila o columna repetida.
 *
 * La 2a foto de las pruebas lleva los cuatro bordes marcados con un color distinto, que es
 * justo lo que se embadurnaba, y el fondo de la foto de abajo es un negro que no aparece en
 * ninguna de las dos, asi que contarlo dice cuanto ha sobrevivido sin tocar.
 */
class DoubleExpoBoundsTest {

    private val w = 996
    private val h = 664
    private val ow = 1200
    private val oh = 800
    private val fondo = 0xFF shl 24

    private fun segunda(): IntArray {
        val o = IntArray(ow * oh) { (0xFF shl 24) or 0x808080 }
        for (y in 0 until 20) for (x in 0 until ow) o[y * ow + x] = (0xFF shl 24) or 0xFF0000
        for (y in oh - 20 until oh) for (x in 0 until ow) o[y * ow + x] = (0xFF shl 24) or 0x0000FF
        for (y in 0 until oh) for (x in 0 until 20) o[y * ow + x] = (0xFF shl 24) or 0x00FF00
        for (y in 0 until oh) for (x in ow - 20 until ow) o[y * ow + x] = (0xFF shl 24) or 0x00FF00
        return o
    }

    private fun mezcla(scale: Float = 1f, rot: Float = 0f, offX: Float = 0f, offY: Float = 0f): IntArray {
        val px = IntArray(w * h) { fondo }
        FrameMath.applyDoubleExpo(
            px, segunda(), ow, oh, w, h, "normal", 1f,
            scale = scale, rotationDeg = rot, offsetX = offX, offsetY = offY
        )
        return px
    }

    /** Pixeles de la foto de abajo que siguen intactos. */
    private fun intactos(px: IntArray) = px.count { it == fondo }

    private fun rojos(px: IntArray) =
        px.count { ((it ushr 16) and 0xFF) > 180 && (it and 0xFF) < 80 && ((it ushr 8) and 0xFF) < 80 }

    private fun verdes(px: IntArray) =
        px.count { ((it ushr 8) and 0xFF) > 180 && ((it ushr 16) and 0xFF) < 80 && (it and 0xFF) < 80 }

    @Test
    fun `a escala 1 la capa sigue cubriendo el marco entero`() {
        // La guarda de #283 no puede quitarle nada a #279/#280: con `cover`, a escala 1 todos
        // los puntos del marco caen dentro de la 2a foto. Este es el caso corriente y tiene
        // que seguir sin un solo pixel de la foto de abajo a la vista.
        val px = mezcla()
        assertEquals(0, intactos(px), "han quedado huecos a escala 1")
    }

    @Test
    fun `al encoger la capa se ve la foto de abajo alrededor`() {
        val px = mezcla(scale = 0.5f)
        // La mitad de lado es la cuarta parte de area, asi que tres cuartos del marco son la
        // foto de abajo. Antes eran cero: el hueco se llenaba con el borde repetido.
        assertEquals(0.75f, intactos(px).toFloat() / (w * h), 0.02f)
    }

    @Test
    fun `al encoger ya no se repite el borde de la capa`() {
        val entera = mezcla()
        val pequena = mezcla(scale = 0.5f)
        // Los bordes marcados son 20 px de la 2a foto, asi que a media escala tienen que
        // ocupar aproximadamente la cuarta parte de lo que ocupan a escala 1, no mas.
        assertTrue(
            rojos(pequena) < rojos(entera) / 2,
            "el borde de arriba ocupa ${rojos(pequena)} y a escala 1 ocupa ${rojos(entera)}"
        )
        assertTrue(
            verdes(pequena) < verdes(entera) / 2,
            "los bordes de los lados ocupan ${verdes(pequena)} y a escala 1 ${verdes(entera)}"
        )
    }

    @Test
    fun `al rotar la capa las esquinas que deja fuera son la foto de abajo`() {
        val px = mezcla(rot = 45f)
        assertTrue(intactos(px) > 50_000, "al rotar no ha quedado hueco: ${intactos(px)}")
        assertTrue(
            verdes(px) < verdes(mezcla()) / 2,
            "al rotar los lados se siguen repitiendo: ${verdes(px)}"
        )
    }

    @Test
    fun `al arrastrar la capa el lado del que se va es la foto de abajo`() {
        val px = mezcla(offX = 0.4f)
        assertTrue(intactos(px) > 150_000, "al arrastrar no ha quedado hueco: ${intactos(px)}")
        // La capa se va hacia la derecha, asi que lo que queda a la izquierda tiene que ser la
        // foto de abajo, no su columna del borde estirada.
        val fila = (h / 2) * w
        assertEquals(fondo, px[fila + 2], "el borde izquierdo no es la foto de abajo")
    }

    @Test
    fun `arrastrada del todo fuera no deja ni un pixel de la capa`() {
        // El caso extremo, que es el que delata una guarda puesta del reves: si se va entera
        // por un lado, el marco tiene que ser la foto de abajo y nada mas.
        val px = mezcla(scale = 0.5f, offX = 0.5f, offY = 0.5f)
        assertTrue(
            intactos(px) > 0.9f * w * h,
            "quedan ${w * h - intactos(px)} px de capa con todo fuera"
        )
    }

    @Test
    fun `al agrandar la capa no hay huecos`() {
        // Al reves: si sobra capa por todos lados, el marco se llena entero. Si esto falla, la
        // guarda esta descartando puntos que si caen dentro.
        assertEquals(0, intactos(mezcla(scale = 2f)), "han quedado huecos a escala 2")
    }

    @Test
    fun `una segunda foto de otra proporcion tampoco deja huecos a escala 1`() {
        // El caso de #279, por si la guarda se comiera medio pixel justo en el borde de lo
        // que `cover` recorta: con las proporciones distintas el recorte toca los bordes de
        // la 2a foto, que es donde una guarda mal puesta se nota.
        for ((a, b) in listOf(400 to 1200, 1600 to 500, 800 to 800)) {
            val o = IntArray(a * b) { (0xFF shl 24) or 0x808080 }
            val px = IntArray(w * h) { fondo }
            FrameMath.applyDoubleExpo(px, o, a, b, w, h, "normal", 1f)
            assertEquals(0, px.count { it == fondo }, "huecos con una 2a foto de ${a}x$b")
        }
    }

    @Test
    fun `con opacidad a cero no se toca nada, como siempre`() {
        val px = mezcla(scale = 0.5f).let {
            val q = IntArray(w * h) { fondo }
            FrameMath.applyDoubleExpo(q, segunda(), ow, oh, w, h, "normal", 0f, scale = 0.5f)
            q
        }
        assertEquals(w * h, intactos(px))
    }
}

package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Relleno plano de los huecos de lienzo en Ampliar y Perspectiva (#76). */
class FlatFillTest {

    private fun px(r: Int, g: Int, b: Int): Int =
        0xFF000000.toInt() or (r shl 16) or (g shl 8) or b

    private val rojo = px(200, 30, 30)

    private fun foto(w: Int, h: Int): IntArray = IntArray(w * h) { rojo }

    @Test
    fun `blanco y negro estan en la lista de rellenos`() {
        assertTrue(ExpandFill.WHITE in ExpandFill.ids)
        assertTrue(ExpandFill.BLACK in ExpandFill.ids)
    }

    @Test
    fun `solo blanco y negro son planos`() {
        assertEquals(0xFFFFFFFF.toInt(), ExpandFill.flatColor(ExpandFill.WHITE))
        assertEquals(0xFF000000.toInt(), ExpandFill.flatColor(ExpandFill.BLACK))
        for (id in listOf(ExpandFill.EDGE, ExpandFill.MIRROR, ExpandFill.SMART, "", "loquesea")) {
            assertEquals(null, ExpandFill.flatColor(id), id)
        }
    }

    @Test
    fun `ampliar en blanco deja la banda blanca y la foto intacta`() {
        // 0,25 de 8 px son 2 filas de banda. El tope de ExpandEdges es 0,45, asi que
        // pedir 0,5 no daria 4 filas sino 3, y el test estaria midiendo otra cosa.
        val (out, ow, oh) = ExpandMath.expand(
            foto(8, 8), 8, 8, ExpandEdges(top = 0.25f), ExpandFill.WHITE
        )
        assertEquals(8, ow)
        assertEquals(10, oh)
        // La banda de arriba es blanca entera.
        for (x in 0 until ow) {
            assertEquals(0xFFFFFFFF.toInt(), out[x], "fila 0, columna $x")
        }
        // Y la foto sigue donde tiene que estar, sin recolocarse ni perder una fila.
        for (y in 2 until 10) {
            for (x in 0 until 8) {
                assertEquals(rojo, out[y * ow + x], "foto en $x,$y")
            }
        }
    }

    @Test
    fun `ampliar en negro deja la banda negra`() {
        val (out, ow, _) = ExpandMath.expand(
            foto(8, 8), 8, 8, ExpandEdges(left = 0.5f), ExpandFill.BLACK
        )
        assertEquals(0xFF000000.toInt(), out[0])
        assertEquals(rojo, out[ow - 1])
    }

    @Test
    fun `el plano no inventa nada, al reves que replicar el borde`() {
        // La diferencia que da sentido a la herramienta: con borde replicado la esquina
        // nueva lleva color de la foto; con plano, no.
        val edges = ExpandEdges(top = 0.4f, left = 0.4f)
        val (replicado, _, _) = ExpandMath.expand(foto(10, 10), 10, 10, edges, ExpandFill.EDGE)
        val (plano, _, _) = ExpandMath.expand(foto(10, 10), 10, 10, edges, ExpandFill.WHITE)
        assertEquals(rojo, replicado[0])
        assertEquals(0xFFFFFFFF.toInt(), plano[0])
    }

    @Test
    fun `sin ampliacion el relleno da igual`() {
        for (id in ExpandFill.ids) {
            val (out, ow, oh) = ExpandMath.expand(foto(6, 6), 6, 6, ExpandEdges(), id)
            assertEquals(6, ow, id)
            assertEquals(6, oh, id)
            assertTrue(out.all { it == rojo }, id)
        }
    }

    @Test
    fun `la perspectiva de fabrica sigue replicando el borde`() {
        // MUTACION: si alguien cambia el valor por defecto de fill, este test cae. Una
        // pila guardada antes de #76 tiene que verse EXACTAMENTE igual.
        assertEquals("", Edit.Perspective().fill)
    }

    @Test
    fun `la perspectiva con relleno negro deja negro el hueco`() {
        // Esquinas metidas hacia dentro: la salida pide pixeles de fuera de la foto.
        val corners = PerspectiveCorners(
            0.2f, 0.2f,
            0.8f, 0.0f,
            0.8f, 1.0f,
            0.2f, 0.8f
        )
        val src = foto(32, 32)
        val replicado = PerspectiveMath.warp(src, 32, 32, corners)
        val negro = PerspectiveMath.warp(src, 32, 32, corners, ExpandFill.BLACK)
        assertTrue(replicado.all { it == rojo }, "replicando el borde no hay huecos")
        assertTrue(
            negro.any { it == 0xFF000000.toInt() },
            "con relleno negro tiene que haber hueco marcado"
        )
        // Y el centro de la foto se sigue viendo: el relleno no la tapa.
        assertEquals(rojo, negro[16 * 32 + 16])
    }

    @Test
    fun `la perspectiva con relleno blanco deja blanco el hueco`() {
        val corners = PerspectiveCorners(
            0.15f, 0.15f,
            0.85f, 0.05f,
            0.85f, 0.95f,
            0.15f, 0.85f
        )
        val blanco = PerspectiveMath.warp(foto(32, 32), 32, 32, corners, ExpandFill.WHITE)
        assertTrue(blanco.any { it == 0xFFFFFFFF.toInt() })
    }

    @Test
    fun `sin deformacion el relleno no pinta nada`() {
        val src = foto(16, 16)
        val out = PerspectiveMath.warp(src, 16, 16, PerspectiveCorners.IDENTITY, ExpandFill.BLACK)
        assertTrue(out.all { it == rojo })
    }

    @Test
    fun `el relleno de la perspectiva viaja en la pila`() {
        val stack = EditStack()
        // Esquinas deformadas de verdad: desde #312 una perspectiva identidad no entra en la
        // pila, porque no cambia nada de la foto (lo ensena el test de aqui arriba: con
        // IDENTITY el relleno no pinta un solo pixel). Lo que este test comprueba, que el
        // relleno viaja en el JSON, se comprueba igual con una capa que si hace algo.
        stack.apply(
            Edit.Perspective(PerspectiveCorners(tlX = 0.12f, tlY = 0.08f), "free", ExpandFill.BLACK)
        )
        val leido = EditStack.fromJson(stack.toJson()).edits
            .filterIsInstance<Edit.Perspective>()
            .single()
        assertEquals(ExpandFill.BLACK, leido.fill)
    }
}

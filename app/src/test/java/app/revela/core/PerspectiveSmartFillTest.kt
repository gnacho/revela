package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Relleno inteligente de los bordes de la perspectiva (#427). */
class PerspectiveSmartFillTest {

    private fun px(r: Int, g: Int, b: Int): Int =
        (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    private val rojo = px(200, 30, 30)

    private fun foto(w: Int, h: Int): IntArray = IntArray(w * h) { rojo }

    /** Textura determinista con detalle en las dos direcciones. */
    private fun textura(w: Int, h: Int): IntArray {
        val px = IntArray(w * h)
        var s = 12345
        for (i in px.indices) {
            s = s * 1103515245 + 12345
            val n = ((s ushr 16) and 0x3F) - 32
            val x = i % w
            val y = i / w
            val base = 110 + 40 * (((x / 7) + (y / 7)) % 2)
            val v = (base + n).coerceIn(0, 255)
            px[i] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        return px
    }

    /** Esquinas metidas hacia dentro: la salida pide pixeles de fuera de la foto. */
    private val corners = PerspectiveCorners(
        0.2f, 0.2f,
        0.8f, 0.0f,
        0.8f, 1.0f,
        0.2f, 0.8f
    )

    // --- Mascara de huecos --------------------------------------------------

    @Test
    fun `la mascara de huecos coincide con el hueco negro`() {
        // Con relleno negro, el hueco es justo donde la foto ya no llega. La mascara
        // publica tiene que decir lo mismo, pixel a pixel: si se desincroniza del warp,
        // el relleno inteligente pintaria donde no debe.
        val w = 32
        val negro = PerspectiveMath.warp(foto(w, w), w, w, corners, ExpandFill.BLACK)
        val mask = PerspectiveMath.blankMask(w, w, corners)
        for (i in 0 until w * w) {
            assertEquals(negro[i] == 0xFF000000.toInt(), mask[i], "pixel $i")
        }
    }

    @Test
    fun `la mascara marca hueco en el borde y foto en el centro`() {
        val w = 32
        val mask = PerspectiveMath.blankMask(w, w, corners)
        assertTrue(mask.any { it }, "tiene que haber hueco")
        assertTrue(mask.any { !it }, "tiene que quedar foto")
        assertTrue(!mask[16 * w + 16], "el centro es foto")
    }

    @Test
    fun `sin deformacion no hay huecos`() {
        val mask = PerspectiveMath.blankMask(16, 16, PerspectiveCorners.IDENTITY)
        assertTrue(mask.none { it })
    }

    // --- Serializacion ------------------------------------------------------

    @Test
    fun `el defecto de fabrica del relleno sigue siendo el borde replicado`() {
        // MUTACION: una pila guardada antes de #427 tiene que verse EXACTAMENTE igual.
        assertEquals("", Edit.Perspective().fill)
    }

    @Test
    fun `el relleno inteligente viaja en la pila`() {
        val stack = EditStack()
        stack.apply(Edit.Perspective(corners, "free", ExpandFill.SMART))
        val leido = EditStack.fromJson(stack.toJson()).edits
            .filterIsInstance<Edit.Perspective>()
            .single()
        assertEquals(ExpandFill.SMART, leido.fill)
    }

    // --- Relleno inteligente ------------------------------------------------

    @Test
    fun `el relleno inteligente no toca la foto deformada`() {
        val w = 48
        val src = textura(w, w)
        val mask = PerspectiveMath.blankMask(w, w, corners)
        val borde = PerspectiveMath.warp(src, w, w, corners, "")
        val smart = PerspectiveMath.warp(src, w, w, corners, ExpandFill.SMART)
        for (i in 0 until w * w) {
            if (!mask[i]) {
                assertEquals(borde[i], smart[i], "pixel de foto $i modificado")
            }
        }
    }

    @Test
    fun `el relleno inteligente no deja huecos transparentes`() {
        val w = 48
        val src = textura(w, w)
        val smart = PerspectiveMath.warp(src, w, w, corners, ExpandFill.SMART)
        for (p in smart) {
            assertTrue((p ushr 24) and 0xFF == 0xFF, "pixel sin alfa completo")
        }
    }

    @Test
    fun `el relleno inteligente no inventa colores`() {
        // Solo copia trozos de la propia foto: lado izquierdo rojo y derecho azul, sin
        // verde. Si el relleno inventara, apareceria verde; si solo copia y funde, no.
        val w = 48
        val src = IntArray(w * w) { if (it % w < w / 2) px(200, 40, 40) else px(40, 40, 200) }
        val smart = PerspectiveMath.warp(src, w, w, corners, ExpandFill.SMART)
        for (p in smart) {
            val g = (p ushr 8) and 0xFF
            assertTrue(g <= 45, "aparecio verde que no estaba: $p")
        }
    }

    @Test
    fun `el relleno inteligente es determinista`() {
        val w = 48
        val src = textura(w, w)
        val a = PerspectiveMath.warp(src, w, w, corners, ExpandFill.SMART)
        val b = PerspectiveMath.warp(src, w, w, corners, ExpandFill.SMART)
        assertTrue(a.contentEquals(b), "dos exportaciones de la misma foto deben coincidir")
    }

    // --- Coste de preview ---------------------------------------------------

    @Test
    fun `el relleno inteligente cabe en un frame de preview de 1440 por 1080`() {
        // Medida de coste, no asercion de tiempo: se imprime para el digest, y la asercion
        // solo comprueba que no revienta y que devuelve el lienzo entero.
        val w = 1440
        val h = 1080
        val src = textura(w, h)
        val c = PerspectiveCorners(0.08f, 0.06f, 0.94f, 0.02f, 0.92f, 0.96f, 0.06f, 0.92f)
        val t0 = System.nanoTime()
        val borde = PerspectiveMath.warp(src, w, h, c, "")
        val t1 = System.nanoTime()
        val smart = PerspectiveMath.warp(src, w, h, c, ExpandFill.SMART)
        val t2 = System.nanoTime()
        val edgeMs = (t1 - t0) / 1_000_000
        val smartMs = (t2 - t1) / 1_000_000
        println("SMARTFILL_PREVIEW edgeMs=$edgeMs smartFillDeltaMs=$smartMs")
        assertEquals(w * h, borde.size)
        assertEquals(w * h, smart.size)
    }
}

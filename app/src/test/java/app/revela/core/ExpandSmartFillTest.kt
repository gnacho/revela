package app.revela.core

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Relleno inteligente del lienzo ampliado (#41). */
class ExpandSmartFillTest {

    private fun pixel(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    private fun luma(p: Int) = ((p ushr 16 and 0xFF) + (p ushr 8 and 0xFF) + (p and 0xFF)) / 3

    /** Textura con detalle en las dos direcciones: replicar un borde la destruye. */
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
            px[i] = pixel(v, v, v)
        }
        return px
    }

    /** Energia de alta frecuencia en VERTICAL dentro de una ventana. */
    private fun detalleVertical(px: IntArray, w: Int, x0: Int, y0: Int, x1: Int, y1: Int): Double {
        var sum = 0L
        var n = 0
        for (y in y0 until y1 - 1) {
            for (x in x0 until x1) {
                sum += abs(luma(px[y * w + x]) - luma(px[(y + 1) * w + x]))
                n++
            }
        }
        return if (n == 0) 0.0 else sum.toDouble() / n
    }

    @Test
    fun `el relleno inteligente no toca la foto original`() {
        val w = 120
        val h = 120
        val src = textura(w, h)
        val e = ExpandEdges(left = 0.2f, top = 0.2f, right = 0.2f, bottom = 0.2f)
        val (out, ow, _) = ExpandMath.expand(src, w, h, e, ExpandFill.SMART)
        val offX = (w * 0.2f).toInt()
        val offY = (h * 0.2f).toInt()
        for (y in 0 until h) {
            for (x in 0 until w) {
                assertEquals(
                    src[y * w + x], out[(y + offY) * ow + (x + offX)],
                    "pixel original ($x,$y) modificado"
                )
            }
        }
    }

    @Test
    fun `el relleno inteligente conserva la textura que replicar el borde estira`() {
        val w = 120
        val h = 120
        val src = textura(w, h)
        val e = ExpandEdges(top = 0.3f)
        val (replicado, ow, _) = ExpandMath.expand(src, w, h, e, ExpandFill.EDGE)
        val (sintetizado, _, _) = ExpandMath.expand(src, w, h, e, ExpandFill.SMART)
        val banda = (h * 0.3f).toInt()
        val original = detalleVertical(src, w, 10, 10, w - 10, h - 10)
        val rep = detalleVertical(replicado, ow, 10, 2, ow - 10, banda - 2)
        val smart = detalleVertical(sintetizado, ow, 10, 2, ow - 10, banda - 2)
        assertTrue(rep < 1.0, "replicar deja la banda lisa en vertical, salio $rep")
        assertTrue(
            smart > original * 0.5,
            "la banda sintetizada deberia tener detalle de verdad: $smart contra $original"
        )
    }

    @Test
    fun `el relleno inteligente no inventa colores`() {
        // Solo copia trozos de la propia foto, asi que todo nivel que aparezca en la
        // banda tiene que existir ya en el original (con margen por el fundido).
        val w = 96
        val h = 96
        val src = IntArray(w * h) { if (it % w < w / 2) pixel(200, 40, 40) else pixel(40, 40, 200) }
        val e = ExpandEdges(left = 0.25f, bottom = 0.25f)
        val (out, ow, oh) = ExpandMath.expand(src, w, h, e, ExpandFill.SMART)
        for (i in 0 until ow * oh) {
            val r = out[i] ushr 16 and 0xFF
            val g = out[i] ushr 8 and 0xFF
            val b = out[i] and 0xFF
            assertTrue(g <= 45, "aparecio verde que no estaba: $r,$g,$b")
            assertTrue(r > 35 || b > 35, "pixel sin color: $r,$g,$b")
        }
    }

    @Test
    fun `el relleno inteligente es determinista`() {
        val w = 96
        val h = 96
        val src = textura(w, h)
        val e = ExpandEdges(right = 0.3f, bottom = 0.2f)
        val a = ExpandMath.expand(src, w, h, e, ExpandFill.SMART).first
        val b = ExpandMath.expand(src, w, h, e, ExpandFill.SMART).first
        assertTrue(a.contentEquals(b), "dos exportaciones de la misma foto deben coincidir")
    }

    @Test
    fun `el relleno inteligente llena toda la banda`() {
        val w = 100
        val h = 100
        val src = textura(w, h)
        val e = ExpandEdges(left = 0.35f, top = 0.35f, right = 0.35f, bottom = 0.35f)
        val (out, ow, oh) = ExpandMath.expand(src, w, h, e, ExpandFill.SMART)
        var transparentes = 0
        for (p in out) if ((p ushr 24) and 0xFF != 0xFF) transparentes++
        assertEquals(0, transparentes, "no puede quedar ni un hueco sin rellenar")
        assertTrue(ow > w && oh > h)
    }

    @Test
    fun `una foto diminuta no se sintetiza pero tampoco revienta`() {
        // Sin sitio para buscar parches, el relleno se queda en la replica del borde.
        val w = 6
        val h = 6
        val src = IntArray(w * h) { pixel(10 * it, 0, 0) }
        val e = ExpandEdges(left = 0.4f, top = 0.4f)
        val (out, ow, oh) = ExpandMath.expand(src, w, h, e, ExpandFill.SMART)
        assertEquals(ow * oh, out.size)
        assertEquals(src[0], out[0], "esquina replicada, como siempre")
    }

    @Test
    fun `sin ampliacion el relleno inteligente no hace nada`() {
        val w = 40
        val src = textura(w, w)
        val (out, ow, oh) = ExpandMath.expand(src, w, w, ExpandEdges(), ExpandFill.SMART)
        assertEquals(w, ow)
        assertEquals(w, oh)
        assertTrue(out.contentEquals(src))
    }

    @Test
    fun `el relleno inteligente empalma en color con el borde de la foto`() {
        // Una foto con el lado derecho MUY azul y el izquierdo MUY naranja, los dos con
        // el mismo brillo. Comparando solo luminancia, el relleno de la derecha se
        // llenaba de parches naranjas: medido, pasaba de 11 a 180 de diferencia media.
        val w = 120
        val h = 120
        val src = IntArray(w * h) {
            val x = it % w
            var s = (it * 2654435761L).toInt()
            s = s xor (s ushr 13)
            val n = (s and 0x1F) - 16
            fun c(v: Int) = (v + n).coerceIn(0, 255)
            if (x < w / 2) pixel(c(220), c(130), c(20)) else pixel(c(20), c(90), c(230))
        }
        val (out, ow, _) = ExpandMath.expand(
            src, w, h, ExpandEdges(right = 0.3f), ExpandFill.SMART
        )
        // Diferencia media entre la ultima columna de la foto y la primera del relleno.
        var suma = 0L
        for (y in 0 until h) {
            val a = out[y * ow + (w - 1)]
            val b = out[y * ow + w]
            suma += abs((a ushr 16 and 0xFF) - (b ushr 16 and 0xFF)) +
                abs((a ushr 8 and 0xFF) - (b ushr 8 and 0xFF)) +
                abs((a and 0xFF) - (b and 0xFF))
        }
        val media = suma.toDouble() / h
        // Saltar del azul al naranja son mas de 400 de diferencia; el ruido del propio
        // lado azul anda por 30.
        assertTrue(media < 120, "la costura con la foto desentona: $media")
    }

    @Test
    fun `la foto original cabe entera en el lienzo ampliado`() {
        // El tamano de salida se calculaba multiplicando por el total y los
        // desplazamientos lado a lado, y los dos redondeos no coincidian: con 3000 px
        // y 30% arriba, el lienzo salia de 3899 y la foto empezaba en la fila 900, asi
        // que su ultima fila se quedaba fuera.
        for (lado in listOf(0.3f, 0.15f, 0.45f, 0.07f, 0.33f)) {
            for (n in listOf(3000, 4000, 999, 1081)) {
                val e = ExpandEdges(left = lado, top = lado, right = lado, bottom = lado)
                val (ow, oh) = ExpandMath.outputSize(n, n, e)
                assertTrue((n * lado).toInt() + n <= ow, "lado $lado, $n px: no cabe de ancho")
                assertTrue((n * lado).toInt() + n <= oh, "lado $lado, $n px: no cabe de alto")
            }
        }
    }

    @Test
    fun `una ampliacion grande no se sale del lienzo`() {
        // Reventaba con ArrayIndexOutOfBounds antes de cuadrar los redondeos.
        val w = 300
        val h = 220
        val src = textura(w, h)
        for (e in listOf(
            ExpandEdges(top = 0.3f, right = 0.3f),
            ExpandEdges(left = 0.45f, bottom = 0.45f),
            ExpandEdges(left = 0.33f, top = 0.33f, right = 0.33f, bottom = 0.33f)
        )) {
            val (out, ow, oh) = ExpandMath.expand(src, w, h, e, ExpandFill.SMART)
            assertEquals(ow * oh, out.size)
        }
    }

    // --- Compatibilidad -----------------------------------------------------

    @Test
    fun `la firma antigua sigue dando el mismo relleno`() {
        val w = 60
        val src = textura(w, w)
        val e = ExpandEdges(left = 0.2f, bottom = 0.1f)
        assertTrue(
            ExpandMath.expand(src, w, w, e, mirror = false).first
                .contentEquals(ExpandMath.expand(src, w, w, e, ExpandFill.EDGE).first),
            "mirror=false era replicar el borde"
        )
        assertTrue(
            ExpandMath.expand(src, w, w, e, mirror = true).first
                .contentEquals(ExpandMath.expand(src, w, w, e, ExpandFill.MIRROR).first),
            "mirror=true era el espejo"
        )
    }

    @Test
    fun `una ampliacion guardada antes del cambio conserva su relleno`() {
        val espejo = EditStack.fromJson(
            """{"edits":[{"type":"expand","edges":{"left":0.2},"mirror":true}]}"""
        ).edits.first() as Edit.Expand
        assertEquals(ExpandFill.MIRROR, espejo.fillMode)
        val borde = EditStack.fromJson(
            """{"edits":[{"type":"expand","edges":{"left":0.2}}]}"""
        ).edits.first() as Edit.Expand
        assertEquals(ExpandFill.EDGE, borde.fillMode, "sin el campo, el relleno de entonces")
    }

    @Test
    fun `el relleno elegido manda sobre el campo viejo`() {
        val e = Edit.Expand(ExpandEdges(left = 0.2f), mirror = true, fill = ExpandFill.SMART)
        assertEquals(ExpandFill.SMART, e.fillMode)
        val back = EditStack.fromJson(EditStack().apply { apply(e) }.toJson())
            .edits.first() as Edit.Expand
        assertEquals(ExpandFill.SMART, back.fillMode)
    }
}

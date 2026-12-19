package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Noir como capa propia, con peliculas de verdad y lavado (#59). */
class NoirTest {

    private fun pixel(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    private fun luma(p: Int): Double =
        0.299 * ((p ushr 16) and 0xFF) + 0.587 * ((p ushr 8) and 0xFF) + 0.114 * (p and 0xFF)

    private fun foto(w: Int = 48, h: Int = 48): IntArray = IntArray(w * h) { i ->
        val v = ((i % w) * 255 / (w - 1))
        pixel(v, (v * 0.85f).toInt(), (v * 0.7f).toInt())
    }

    private fun render(px: IntArray, w: Int, h: Int, edits: List<Edit>): IntArray {
        val out = px.copyOf()
        FramePipeline.apply(out, w, h, EditStack(), edits)
        return out
    }

    @Test
    fun `el estilo de fabrica reproduce la receta anterior pixel a pixel`() {
        // Noir era blanco y negro neutro + contraste 0,35 escalado por la intensidad.
        val w = 48
        val h = 48
        val px = foto(w, h)
        for (t in listOf(0.25f, 0.5f, 1f)) {
            val receta = render(px, w, h, listOf(Edit.Bnw("neutral"), Edit.Contrast(0.35f * t)))
            val capa = render(px, w, h, listOf(Edit.Noir(strength = t)))
            assertTrue(receta.contentEquals(capa), "la intensidad $t no da el render de antes")
        }
    }

    @Test
    fun `a intensidad cero no toca nada`() {
        val w = 32
        val h = 32
        val px = foto(w, h)
        assertTrue(px.contentEquals(render(px, w, h, listOf(Edit.Noir()))))
    }

    @Test
    fun `los ocho estilos dan ocho renders distintos`() {
        val w = 40
        val h = 40
        val px = IntArray(w * h) { i ->
            when ((i / w) % 3) {
                0 -> pixel(200, 60, 60)
                1 -> pixel(60, 200, 60)
                else -> pixel(60, 60, 200)
            }
        }
        val renders = NoirStyle.ids.associateWith {
            render(px, w, h, listOf(Edit.Noir(strength = 0.9f, style = it)))
        }
        for (a in NoirStyle.ids) {
            for (b in NoirStyle.ids) {
                if (a >= b) continue
                assertTrue(
                    !renders.getValue(a).contentEquals(renders.getValue(b)),
                    "los estilos $a y $b pintan lo mismo"
                )
            }
        }
    }

    @Test
    fun `el cielo se va a negro con el filtro rojo y sale palido con el azul`() {
        // Es la razon de ser de una pelicula en blanco y negro: la misma escena da dos
        // fotos distintas segun a que color responde la emulsion. Si los estilos solo
        // cambiasen el contraste, los dos cielos saldrian del mismo gris.
        val w = 8
        val h = 8
        val cielo = IntArray(w * h) { pixel(60, 120, 220) }
        val rojo = render(cielo, w, h, listOf(Edit.Noir(strength = 1f, style = NoirStyle.RED)))
        val azul = render(cielo, w, h, listOf(Edit.Noir(strength = 1f, style = NoirStyle.BLUE)))
        assertTrue(
            luma(azul[0]) > luma(rojo[0]) + 40,
            "el cielo tendria que ser mucho mas claro en azul: ${luma(azul[0])} contra ${luma(rojo[0])}"
        )
    }

    @Test
    fun `la piel se aclara con el filtro rojo y se marca con el verde`() {
        val w = 8
        val h = 8
        val piel = IntArray(w * h) { pixel(205, 150, 125) }
        val rojo = render(piel, w, h, listOf(Edit.Noir(strength = 1f, style = NoirStyle.RED)))
        val verde = render(piel, w, h, listOf(Edit.Noir(strength = 1f, style = NoirStyle.GREEN)))
        assertTrue(luma(rojo[0]) > luma(verde[0]) + 15, "${luma(rojo[0])} contra ${luma(verde[0])}")
    }

    @Test
    fun `el resultado es gris de verdad`() {
        val w = 32
        val h = 32
        val px = foto(w, h)
        for (id in NoirStyle.ids) {
            val out = render(px, w, h, listOf(Edit.Noir(strength = 1f, style = id)))
            assertTrue(
                out.all { ((it ushr 16) and 0xFF) == ((it ushr 8) and 0xFF) && ((it ushr 8) and 0xFF) == (it and 0xFF) },
                "el estilo $id deja color suelto"
            )
        }
    }

    @Test
    fun `el pie hunde las sombras sin tocar el blanco`() {
        assertEquals(0f, FrameMath.filmCurve(0f, toe = 0.5f, shoulder = 0f), 1e-6f)
        assertEquals(1f, FrameMath.filmCurve(1f, toe = 0.5f, shoulder = 0f), 1e-6f)
        assertTrue(
            FrameMath.filmCurve(0.25f, toe = 0.5f, shoulder = 0f) < 0.25f,
            "el pie tiene que hundir las sombras"
        )
    }

    @Test
    fun `el hombro frena las luces y la curva sigue siendo monotona`() {
        assertTrue(
            FrameMath.filmCurve(1f, toe = 0f, shoulder = 0.3f) < 1f,
            "el hombro tiene que frenar el blanco"
        )
        // Si dejase de subir, dos grises distintos acabarian en el mismo nivel y se
        // perderia el dibujo de las altas luces en vez de comprimirlo.
        var prev = -1f
        for (i in 0..100) {
            val v = FrameMath.filmCurve(i / 100f, toe = 0.4f, shoulder = 0.33f)
            assertTrue(v >= prev, "la curva baja en $i")
            prev = v
        }
    }

    @Test
    fun `el lavado desplaza igual todo el fotograma`() {
        // Lavar no es virar las sombras: el mismo desplazamiento en cada pixel.
        val px = intArrayOf(pixel(0, 0, 0), pixel(100, 100, 100), pixel(180, 180, 180))
        val antes = px.copyOf()
        FrameMath.applyWash(px, 0.5f, Cast(r = 1f, g = 1f, b = 1f))
        val saltos = px.indices.map { ((px[it] ushr 16) and 0xFF) - ((antes[it] ushr 16) and 0xFF) }
        assertTrue(saltos.max() == saltos.min(), "el lavado no es plano: $saltos")
        assertTrue(saltos.first() > 0, "el lavado tiene que levantar")
    }

    @Test
    fun `el lavado baja el contraste`() {
        // Al sumar igual en todas partes, el negro sube mucho en proporcion y el blanco
        // no puede subir, asi que la foto se aplana sola.
        val w = 16
        val h = 16
        val px = IntArray(w * h) { if (it % 2 == 0) pixel(10, 10, 10) else pixel(245, 245, 245) }
        fun rango(arr: IntArray) = arr.maxOf { luma(it) } - arr.minOf { luma(it) }
        val sin = render(px, w, h, listOf(Edit.Noir(strength = 0.5f)))
        val con = render(px, w, h, listOf(Edit.Noir(strength = 0.5f, wash = 1f)))
        assertTrue(rango(con) < rango(sin), "${rango(con)} contra ${rango(sin)}")
    }

    @Test
    fun `el lavado del estilo lleva su tinte`() {
        val px = IntArray(4) { pixel(100, 100, 100) }
        val calido = px.copyOf()
        FrameMath.applyWash(calido, 1f, NoirStyle.spec(NoirStyle.ORANGE).wash)
        val frio = px.copyOf()
        FrameMath.applyWash(frio, 1f, NoirStyle.spec(NoirStyle.BLUE).wash)
        assertTrue(
            ((calido[0] ushr 16) and 0xFF) > (calido[0] and 0xFF),
            "el naranja tiene que virar a calido"
        )
        assertTrue((frio[0] and 0xFF) > ((frio[0] ushr 16) and 0xFF), "el azul tiene que enfriar")
    }

    @Test
    fun `el brillo sube y baja la foto`() {
        val w = 24
        val h = 24
        val px = foto(w, h)
        fun media(arr: IntArray) = arr.sumOf { luma(it) } / arr.size
        val base = media(render(px, w, h, listOf(Edit.Noir(strength = 0.5f))))
        val sube = media(render(px, w, h, listOf(Edit.Noir(strength = 0.5f, brightness = 0.5f))))
        val baja = media(render(px, w, h, listOf(Edit.Noir(strength = 0.5f, brightness = -0.5f))))
        assertTrue(sube > base + 10, "no aclara: $sube contra $base")
        assertTrue(baja < base - 10, "no oscurece: $baja contra $base")
    }

    @Test
    fun `todo sobrevive a guardar y cargar`() {
        val stack = EditStack().apply {
            apply(
                Edit.Noir(
                    strength = 0.7f, brightness = -0.2f, wash = 0.4f,
                    grain = 0.6f, style = NoirStyle.SILVER
                )
            )
        }
        val n = EditStack.fromJson(stack.toJson()).edits.first() as Edit.Noir
        assertEquals(0.7f, n.strength, 1e-6f)
        assertEquals(0.4f, n.wash, 1e-6f)
        assertEquals(0.6f, n.grain, 1e-6f)
        assertEquals(NoirStyle.SILVER, n.style)
    }

    @Test
    fun `un noir guardado sin los campos nuevos se lee con los de fabrica`() {
        val json = """{"edits":[{"type":"noir","strength":0.4}]}"""
        val n = EditStack.fromJson(json).edits.first() as Edit.Noir
        assertEquals(0.4f, n.strength, 1e-6f)
        assertEquals(0f, n.wash, 1e-6f, "el lavado viene apagado")
        assertEquals(0f, n.grain, 1e-6f, "el grano viene apagado, como en la receta")
        assertEquals(NoirStyle.DEFAULT, n.style)
    }

    @Test
    fun `un estilo desconocido cae en el de fabrica`() {
        val w = 24
        val h = 24
        val px = foto(w, h)
        val raro = render(px, w, h, listOf(Edit.Noir(strength = 0.7f, style = "loquesea")))
        val fabrica = render(px, w, h, listOf(Edit.Noir(strength = 0.7f)))
        assertTrue(raro.contentEquals(fabrica))
    }
}

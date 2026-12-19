package app.revela.core

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Drama como capa propia con estilos (#54). */
class DramaTest {

    private fun pixel(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    private fun luma(p: Int): Double =
        0.299 * ((p ushr 16) and 0xFF) + 0.587 * ((p ushr 8) and 0xFF) + 0.114 * (p and 0xFF)

    /** Foto con textura y los dos extremos del rango representados. */
    private fun foto(w: Int = 48, h: Int = 48): IntArray {
        var s = 12345
        return IntArray(w * h) { i ->
            val x = i % w
            val y = i / w
            s = s * 1103515245 + 12345
            val n = ((s ushr 16) and 0x1F) - 16
            // Rampa diagonal de negro a blanco, con ruido para que haya que estructurar.
            val base = ((x + y) * 255 / (w + h - 2))
            val v = (base + n).coerceIn(0, 255)
            pixel(v, (v * 0.8f).toInt().coerceIn(0, 255), (v * 0.6f).toInt().coerceIn(0, 255))
        }
    }

    private fun render(px: IntArray, w: Int, h: Int, edits: List<Edit>): IntArray {
        val out = px.copyOf()
        FramePipeline.apply(out, w, h, EditStack(), edits)
        return out
    }

    private fun mediaLuma(px: IntArray): Double = px.sumOf { luma(it) } / px.size

    @Test
    fun `el estilo de fabrica reproduce la receta anterior pixel a pixel`() {
        // Drama era una receta de `Presets`: contraste 0,35 + saturacion -0,15 +
        // estructura 0,5, escalados por la intensidad. Una sesion guardada antes de #54
        // lleva esos tres edits sueltos y tiene que seguir dando lo mismo, asi que la
        // capa nueva tiene que coincidir con ellos, no parecerse.
        val w = 48
        val h = 48
        val px = foto(w, h)
        for (t in listOf(0.25f, 0.5f, 1f)) {
            val receta = render(
                px, w, h,
                listOf(
                    Edit.Contrast(0.35f * t),
                    Edit.Saturation(-0.15f * t),
                    Edit.Details(structure = 0.5f * t)
                )
            )
            val capa = render(px, w, h, listOf(Edit.Drama(strength = t)))
            assertTrue(receta.contentEquals(capa), "la intensidad $t no da el render de antes")
        }
    }

    @Test
    fun `a intensidad cero y sin saturacion extra no toca nada`() {
        val w = 32
        val h = 32
        val px = foto(w, h)
        assertTrue(px.contentEquals(render(px, w, h, listOf(Edit.Drama()))))
    }

    @Test
    fun `los seis estilos dan seis renders distintos`() {
        // Si un estilo fuese el mismo gesto a otra fuerza, con la fuerza fija saldria
        // identico a otro y esto lo cazaria.
        val w = 40
        val h = 40
        val px = foto(w, h)
        val renders = DramaStyle.ids.associateWith {
            render(px, w, h, listOf(Edit.Drama(strength = 0.8f, style = it)))
        }
        for (a in DramaStyle.ids) {
            for (b in DramaStyle.ids) {
                if (a >= b) continue
                assertTrue(
                    !renders.getValue(a).contentEquals(renders.getValue(b)),
                    "los estilos $a y $b pintan lo mismo"
                )
            }
        }
    }

    @Test
    fun `los claros levantan la foto y los oscuros la cierran`() {
        val w = 40
        val h = 40
        val px = foto(w, h)
        val base = mediaLuma(render(px, w, h, listOf(Edit.Drama(strength = 1f))))
        val claro1 = mediaLuma(render(px, w, h, listOf(Edit.Drama(strength = 1f, style = DramaStyle.BRIGHT_1))))
        val claro2 = mediaLuma(render(px, w, h, listOf(Edit.Drama(strength = 1f, style = DramaStyle.BRIGHT_2))))
        val oscuro1 = mediaLuma(render(px, w, h, listOf(Edit.Drama(strength = 1f, style = DramaStyle.DARK_1))))
        val oscuro2 = mediaLuma(render(px, w, h, listOf(Edit.Drama(strength = 1f, style = DramaStyle.DARK_2))))
        assertTrue(claro1 > base + 5, "Claro 1 no aclara: $claro1 contra $base")
        assertTrue(claro2 > claro1, "Claro 2 tiene que ir mas lejos que Claro 1: $claro2 contra $claro1")
        assertTrue(oscuro1 < base - 5, "Oscuro 1 no cierra: $oscuro1 contra $base")
        assertTrue(oscuro2 < oscuro1, "Oscuro 2 tiene que ir mas lejos que Oscuro 1: $oscuro2 contra $oscuro1")
    }

    @Test
    fun `la saturacion del panel se suma a la que baja el filtro`() {
        val w = 32
        val h = 32
        val px = foto(w, h)
        fun croma(arr: IntArray): Double = arr.sumOf {
            val r = (it ushr 16) and 0xFF
            val g = (it ushr 8) and 0xFF
            val b = it and 0xFF
            (maxOf(r, g, b) - minOf(r, g, b)).toDouble()
        } / arr.size

        val solo = croma(render(px, w, h, listOf(Edit.Drama(strength = 0.6f))))
        val mas = croma(render(px, w, h, listOf(Edit.Drama(strength = 0.6f, saturation = 0.6f))))
        val menos = croma(render(px, w, h, listOf(Edit.Drama(strength = 0.6f, saturation = -0.6f))))
        assertTrue(mas > solo, "subir saturacion no sube el croma: $mas contra $solo")
        assertTrue(menos < solo, "bajarla no lo baja: $menos contra $solo")
    }

    @Test
    fun `la saturacion del panel funciona con el filtro apagado`() {
        // El deslizador de Snapseed es independiente de la fuerza: se puede desaturar
        // sin meter contraste.
        val w = 24
        val h = 24
        val px = foto(w, h)
        val out = render(px, w, h, listOf(Edit.Drama(strength = 0f, saturation = -1f)))
        assertTrue(!px.contentEquals(out), "con fuerza 0 la saturacion no hacia nada")
        for (p in out) {
            val r = (p ushr 16) and 0xFF
            val g = (p ushr 8) and 0xFF
            val b = p and 0xFF
            assertTrue(abs(r - g) <= 2 && abs(g - b) <= 2, "deberia estar en gris: $r,$g,$b")
        }
    }

    @Test
    fun `el estilo y la saturacion sobreviven a guardar y cargar`() {
        val stack = EditStack().apply {
            apply(Edit.Drama(strength = 0.7f, saturation = -0.4f, style = DramaStyle.DARK_2))
        }
        val d = EditStack.fromJson(stack.toJson()).edits.first() as Edit.Drama
        assertEquals(0.7f, d.strength, 1e-6f)
        assertEquals(-0.4f, d.saturation, 1e-6f)
        assertEquals(DramaStyle.DARK_2, d.style)
    }

    @Test
    fun `un drama guardado sin los campos nuevos se lee con los de fabrica`() {
        val json = """{"edits":[{"type":"drama","strength":0.4}]}"""
        val d = EditStack.fromJson(json).edits.first() as Edit.Drama
        assertEquals(0.4f, d.strength, 1e-6f)
        assertEquals(0f, d.saturation, 1e-6f)
        assertEquals(DramaStyle.DEFAULT, d.style, "sin el campo tiene que ser Drama 1")
    }

    @Test
    fun `un estilo desconocido cae en el de fabrica`() {
        // Una sesion escrita por una version posterior no puede reventar el render.
        val w = 24
        val h = 24
        val px = foto(w, h)
        val raro = render(px, w, h, listOf(Edit.Drama(strength = 0.7f, style = "loquesea")))
        val fabrica = render(px, w, h, listOf(Edit.Drama(strength = 0.7f)))
        assertTrue(raro.contentEquals(fabrica))
    }
}

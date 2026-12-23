package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Pelicula granulada como capa propia, con grano de emulsion (#56). */
class GrainyFilmTest {

    private fun pixel(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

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
    fun `el estilo de fabrica deja el color donde lo dejaba la receta`() {
        // La receta era saturacion -0,25 + grano 0,6 + contraste 0,1. El grano cambia a
        // proposito en #56, asi que lo que tiene que coincidir es TODO lo demas: con el
        // grano apagado, el render tiene que ser el mismo pixel a pixel.
        val w = 48
        val h = 48
        val px = foto(w, h)
        for (t in listOf(0.25f, 0.5f, 1f)) {
            val receta = render(
                px, w, h,
                listOf(Edit.Saturation(-0.25f * t), Edit.Contrast(0.1f * t))
            )
            val capa = render(px, w, h, listOf(Edit.GrainyFilm(strength = t, grain = 0f)))
            assertTrue(receta.contentEquals(capa), "la intensidad $t no da el color de antes")
        }
    }

    @Test
    fun `a intensidad cero no toca nada`() {
        val w = 32
        val h = 32
        val px = foto(w, h)
        assertTrue(px.contentEquals(render(px, w, h, listOf(Edit.GrainyFilm()))))
        assertTrue(px.contentEquals(render(px, w, h, listOf(Edit.GrainyFilm(grain = 0f, grainAlone = true)))))
    }

    private fun gris(w: Int, h: Int) = IntArray(w * h) { pixel(120, 120, 120) }

    private fun media(arr: IntArray) = arr.sumOf { ((it ushr 16) and 0xFF).toDouble() } / arr.size

    /** Varianza de lo que el grano anade encima del mismo render sin grano. */
    private fun varGrano(con: IntArray, sin: IntArray): Double {
        val d = DoubleArray(con.size) { (((con[it] ushr 16) and 0xFF) - ((sin[it] ushr 16) and 0xFF)).toDouble() }
        val m = d.average()
        return d.sumOf { (it - m) * (it - m) } / d.size
    }

    @Test
    fun `a intensidad cero solo pone grano, como en Snapseed`() {
        // "A value of 0 will ensure no additional style is added, allowing only grain" (#399).
        val w = 64
        val h = 64
        val px = gris(w, h)
        val out = render(px, w, h, listOf(Edit.GrainyFilm(strength = 0f, grain = 0.6f, grainAlone = true)))
        assertTrue(varGrano(out, px) > 1.0, "sin grano a intensidad 0: ${varGrano(out, px)}")
        // Ni contraste ni viraje: el tono medio se queda donde estaba.
        assertEquals(120.0, media(out), 3.0)
    }

    @Test
    fun `el grano no escala con la intensidad del estilo`() {
        val w = 64
        val h = 64
        val px = gris(w, h)
        fun v(t: Float) = varGrano(
            render(px, w, h, listOf(Edit.GrainyFilm(strength = t, grain = 0.6f, grainAlone = true))),
            render(px, w, h, listOf(Edit.GrainyFilm(strength = t, grain = 0f, grainAlone = true)))
        )
        val bajo = v(0.25f)
        val alto = v(1f)
        // Antes la amplitud iba x0,25 y la varianza x1/16.
        assertTrue(bajo > alto * 0.6 && bajo < alto * 1.6, "a 0,25 $bajo contra a 1 $alto")
    }

    @Test
    fun `la herramienta se abre con el grano que salia antes a esa intensidad`() {
        val o = OpeningLook.grainyFilm()
        assertEquals(GrainyFilmStyle.BASE_GRAIN * OpeningLook.STRENGTH, o.grain, 1e-6f)
        assertEquals(OpeningLook.STRENGTH, o.strength, 0f)
        assertTrue(o.grainAlone)
        val w = 48
        val h = 48
        val px = foto(w, h)
        val antes = render(px, w, h, listOf(Edit.GrainyFilm(strength = OpeningLook.STRENGTH)))
        assertTrue(antes.contentEquals(render(px, w, h, listOf(o))), "la apertura cambio de aspecto")
    }

    @Test
    fun `una capa vieja se dibuja igual antes y despues de pasarla al grano independiente`() {
        val w = 48
        val h = 48
        val px = foto(w, h)
        for (t in listOf(0f, 0.3f, 0.75f, 1f)) for (g in listOf(0f, 0.4f, 0.6f, 1f)) {
            val vieja = Edit.GrainyFilm(strength = t, grain = g, style = GrainyFilmStyle.PUSHED)
            val nueva = vieja.upgraded()
            assertTrue(nueva.grainAlone)
            assertTrue(
                render(px, w, h, listOf(vieja)).contentEquals(render(px, w, h, listOf(nueva))),
                "intensidad $t grano $g cambia al pasarla"
            )
        }
    }

    @Test
    fun `una capa guardada sin el campo sigue con la cuenta antigua y la nueva lo guarda`() {
        val vieja = EditStack().apply { apply(Edit.GrainyFilm(strength = 0.4f)) }
        assertTrue(!vieja.toJson().contains("grainAlone"))
        val leida = EditStack.fromJson(vieja.toJson()).edits.filterIsInstance<Edit.GrainyFilm>().single()
        assertEquals(false, leida.grainAlone)
        val nueva = EditStack().apply { apply(OpeningLook.grainyFilm()) }
        assertTrue(nueva.toJson().contains("grainAlone"))
    }

    @Test
    fun `el grano de pelicula no toca el negro ni el blanco`() {
        // Es lo que delata al ruido digital: granular una luz quemada, donde no queda
        // plata que revelar, o un negro que nunca se expuso.
        val w = 32
        val h = 32
        val negro = IntArray(w * h) { pixel(0, 0, 0) }
        val blanco = IntArray(w * h) { pixel(255, 255, 255) }
        val medio = IntArray(w * h) { pixel(120, 120, 120) }
        fun conGrano(src: IntArray): IntArray {
            val out = src.copyOf()
            FrameMath.applyGrain(out, w, h, strength = 1f, modulate = true)
            return out
        }
        assertTrue(negro.contentEquals(conGrano(negro)), "el negro no se granula")
        assertTrue(blanco.contentEquals(conGrano(blanco)), "una luz quemada no se granula")
        assertTrue(!medio.contentEquals(conGrano(medio)), "el medio si tiene que granularse")
    }

    @Test
    fun `el grano sin modular si toca los extremos`() {
        // La herramienta Grano de siempre no cambia: sigue siendo ruido parejo.
        val w = 32
        val h = 32
        val negro = IntArray(w * h) { pixel(0, 0, 0) }
        val out = negro.copyOf()
        FrameMath.applyGrain(out, w, h, strength = 1f)
        assertTrue(!negro.contentEquals(out), "sin modular, el grano llega hasta el negro")
    }

    @Test
    fun `el peso del grano sube hasta el medio y baja despues`() {
        assertEquals(0f, FrameMath.filmGrainWeight(0f), 1e-6f)
        assertEquals(0f, FrameMath.filmGrainWeight(1f), 1e-6f)
        assertEquals(1f, FrameMath.filmGrainWeight(0.45f), 1e-4f)
        assertTrue(
            FrameMath.filmGrainWeight(0.2f) > FrameMath.filmGrainWeight(0.9f),
            "una sombra densa conserva mas estructura que una alta luz quemada"
        )
    }

    @Test
    fun `los ocho estilos dan ocho renders distintos`() {
        val w = 40
        val h = 40
        val px = foto(w, h)
        val renders = GrainyFilmStyle.ids.associateWith {
            render(px, w, h, listOf(Edit.GrainyFilm(strength = 0.8f, style = it)))
        }
        for (a in GrainyFilmStyle.ids) {
            for (b in GrainyFilmStyle.ids) {
                if (a >= b) continue
                assertTrue(
                    !renders.getValue(a).contentEquals(renders.getValue(b)),
                    "los estilos $a y $b pintan lo mismo"
                )
            }
        }
    }

    @Test
    fun `la forzada mete grano de color y la contrastada casi ninguno`() {
        val w = 48
        val h = 48
        val px = IntArray(w * h) { pixel(120, 120, 120) }
        fun desvio(arr: IntArray): Double {
            val m = arr.sumOf { ((it ushr 16) and 0xFF).toDouble() } / arr.size
            return arr.sumOf {
                val v = ((it ushr 16) and 0xFF).toDouble(); (v - m) * (v - m)
            } / arr.size
        }
        fun moteadoDeColor(arr: IntArray): Int = arr.count {
            ((it ushr 16) and 0xFF) != (it and 0xFF)
        }
        val forzada = render(px, w, h, listOf(Edit.GrainyFilm(strength = 1f, style = GrainyFilmStyle.PUSHED)))
        val dura = render(px, w, h, listOf(Edit.GrainyFilm(strength = 1f, style = GrainyFilmStyle.PUNCH)))
        assertTrue(desvio(forzada) > desvio(dura), "la forzada tiene que tener mas grano")
        assertTrue(moteadoDeColor(forzada) > arr(w, h) / 2, "la forzada lleva grano de color")
        assertEquals(0, moteadoDeColor(dura), "la contrastada lleva grano gris")
    }

    private fun arr(w: Int, h: Int) = w * h

    @Test
    fun `la lavada levanta el negro`() {
        val w = 32
        val h = 32
        val px = IntArray(w * h) { pixel(5, 5, 5) }
        val out = render(px, w, h, listOf(Edit.GrainyFilm(strength = 1f, grain = 0f, style = GrainyFilmStyle.FADED)))
        val v = (out[0] ushr 8) and 0xFF
        assertTrue(v > 25, "el negro de una pelicula lavada no cierra: $v")
    }

    @Test
    fun `el deslizador de grano manda sobre la cantidad`() {
        val w = 40
        val h = 40
        val px = IntArray(w * h) { pixel(120, 120, 120) }
        fun desvio(arr: IntArray): Double {
            val m = arr.sumOf { ((it ushr 16) and 0xFF).toDouble() } / arr.size
            return arr.sumOf {
                val v = ((it ushr 16) and 0xFF).toDouble(); (v - m) * (v - m)
            } / arr.size
        }
        val poco = render(px, w, h, listOf(Edit.GrainyFilm(strength = 1f, grain = 0.2f)))
        val mucho = render(px, w, h, listOf(Edit.GrainyFilm(strength = 1f, grain = 1f)))
        assertTrue(desvio(mucho) > desvio(poco) * 2, "el deslizador no manda: ${desvio(poco)} contra ${desvio(mucho)}")
    }

    @Test
    fun `el estilo y el grano sobreviven a guardar y cargar`() {
        val stack = EditStack().apply {
            apply(Edit.GrainyFilm(strength = 0.6f, grain = 0.9f, style = GrainyFilmStyle.AMBER))
        }
        val f = EditStack.fromJson(stack.toJson()).edits.first() as Edit.GrainyFilm
        assertEquals(0.6f, f.strength, 1e-6f)
        assertEquals(0.9f, f.grain, 1e-6f)
        assertEquals(GrainyFilmStyle.AMBER, f.style)
    }

    @Test
    fun `una pelicula guardada sin los campos nuevos se lee con los de fabrica`() {
        val json = """{"edits":[{"type":"grainyFilm","strength":0.4}]}"""
        val f = EditStack.fromJson(json).edits.first() as Edit.GrainyFilm
        assertEquals(0.4f, f.strength, 1e-6f)
        assertEquals(GrainyFilmStyle.BASE_GRAIN, f.grain, 1e-6f, "el grano de fabrica es el de la receta")
        assertEquals(GrainyFilmStyle.DEFAULT, f.style)
    }

    @Test
    fun `un estilo desconocido cae en el de fabrica`() {
        val w = 24
        val h = 24
        val px = foto(w, h)
        val raro = render(px, w, h, listOf(Edit.GrainyFilm(strength = 0.7f, style = "loquesea")))
        val fabrica = render(px, w, h, listOf(Edit.GrainyFilm(strength = 0.7f)))
        assertTrue(raro.contentEquals(fabrica))
    }
}

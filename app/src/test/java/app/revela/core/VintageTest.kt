package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Vintage como capa propia con viraje por rango tonal (#55). */
class VintageTest {

    private fun pixel(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    private fun luma(p: Int): Double =
        0.299 * ((p ushr 16) and 0xFF) + 0.587 * ((p ushr 8) and 0xFF) + 0.114 * (p and 0xFF)

    /** Rampa de negro a blanco con algo de color, para ver que hace cada rango tonal. */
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
        // Vintage era una receta: temperatura 0,4 + saturacion -0,2 + vineta 0,35 +
        // grano 0,25, en ese orden, escalados por la intensidad. Una sesion guardada
        // antes de #55 lleva esos cuatro edits sueltos y tiene que seguir dando lo mismo.
        val w = 48
        val h = 48
        val px = foto(w, h)
        for (t in listOf(0.25f, 0.5f, 1f)) {
            val receta = render(
                px, w, h,
                listOf(
                    Edit.WhiteBalance(temperature = 0.4f * t, tint = 0f),
                    Edit.Saturation(-0.2f * t),
                    Edit.Vignette(0.35f * t),
                    Edit.Grain(0.25f * t)
                )
            )
            val capa = render(px, w, h, listOf(Edit.Vintage(strength = t)))
            assertTrue(receta.contentEquals(capa), "la intensidad $t no da el render de antes")
        }
    }

    @Test
    fun `a intensidad cero y sin retoques no toca nada`() {
        val w = 32
        val h = 32
        val px = foto(w, h)
        assertTrue(px.contentEquals(render(px, w, h, listOf(Edit.Vintage()))))
    }

    @Test
    fun `los ocho estilos dan ocho renders distintos`() {
        val w = 40
        val h = 40
        val px = foto(w, h)
        val renders = VintageStyle.ids.associateWith {
            render(px, w, h, listOf(Edit.Vintage(strength = 0.8f, style = it)))
        }
        for (a in VintageStyle.ids) {
            for (b in VintageStyle.ids) {
                if (a >= b) continue
                assertTrue(
                    !renders.getValue(a).contentEquals(renders.getValue(b)),
                    "los estilos $a y $b pintan lo mismo"
                )
            }
        }
    }

    @Test
    fun `el lavado levanta el negro y deja el blanco donde estaba`() {
        // Es lo que separa lavar de subir la exposicion: si el blanco tambien subiese,
        // no habria nada que subir y la foto saldria quemada en vez de desvaida.
        val px = IntArray(4) { if (it < 2) pixel(0, 0, 0) else pixel(255, 255, 255) }
        FrameMath.applyToneCast(px, Cast(), Cast(), Cast(), fade = 1f, amount = 1f)
        assertTrue(luma(px[0]) > 60, "el negro no se levanto: ${luma(px[0])}")
        assertEquals(255, (px[3] ushr 16) and 0xFF, "el blanco tiene que quedarse en 255")
    }

    @Test
    fun `una dominante igual en los tres rangos sale plana`() {
        // Los pesos de sombras, medios y luces no suman uno por si solos: sin
        // normalizarlos, un medio recibia mas desplazamiento que un negro o un blanco
        // solo por estar en el centro del rango.
        val niveles = intArrayOf(0, 64, 128, 192, 255)
        val px = IntArray(niveles.size) { pixel(niveles[it], niveles[it], niveles[it]) }
        val antes = px.copyOf()
        val c = Cast(r = 1f)
        FrameMath.applyToneCast(px, c, c, c, fade = 0f, amount = 1f)
        val saltos = px.indices.map { ((px[it] ushr 16) and 0xFF) - ((antes[it] ushr 16) and 0xFF) }
        // El 0 y el 255 se recortan, asi que se miran solo los que tienen sitio.
        val medios = saltos.subList(1, 4)
        assertTrue(
            medios.max() - medios.min() <= 1,
            "el desplazamiento tendria que ser el mismo en todo el rango: $medios"
        )
    }

    @Test
    fun `cada rango tonal recibe su propia dominante`() {
        val px = IntArray(3).also {
            it[0] = pixel(20, 20, 20)
            it[1] = pixel(128, 128, 128)
            it[2] = pixel(235, 235, 235)
        }
        FrameMath.applyToneCast(
            px,
            shadows = Cast(b = 1f), mids = Cast(g = 1f), highs = Cast(r = 1f),
            fade = 0f, amount = 1f
        )
        fun canal(p: Int, shift: Int) = (p ushr shift) and 0xFF
        assertTrue(canal(px[0], 0) > canal(px[0], 16), "la sombra tenia que irse a azul")
        assertTrue(canal(px[1], 8) > canal(px[1], 16), "el medio tenia que irse a verde")
        assertTrue(canal(px[2], 16) > canal(px[2], 8), "la luz tenia que irse a rojo")
    }

    @Test
    fun `sepia deja la foto practicamente en un solo tono`() {
        // Una rampa de colores distintos tiene que acabar con el mismo tinte: si sepia
        // solo bajase la saturacion, los tonos originales seguirian asomando.
        val w = 32
        val h = 32
        val px = IntArray(w * h) { i ->
            when ((i / w) % 3) {
                0 -> pixel(200, 40, 40)
                1 -> pixel(40, 200, 40)
                else -> pixel(40, 40, 200)
            }
        }
        val out = render(px, w, h, listOf(Edit.Vintage(strength = 1f, style = VintageStyle.SEPIA)))
        // Todo tiene que quedar con mas rojo que azul, sea cual sea el color de partida.
        var fallos = 0
        for (p in out) if (((p ushr 16) and 0xFF) <= (p and 0xFF)) fallos++
        assertTrue(fallos < out.size / 20, "quedan pixeles sin virar a pardo: $fallos de ${out.size}")
    }

    @Test
    fun `el brillo sube y baja la foto con el filtro al minimo`() {
        val w = 24
        val h = 24
        val px = foto(w, h)
        fun media(arr: IntArray) = arr.sumOf { luma(it) } / arr.size
        val base = media(px)
        val sube = media(render(px, w, h, listOf(Edit.Vintage(brightness = 0.5f))))
        val baja = media(render(px, w, h, listOf(Edit.Vintage(brightness = -0.5f))))
        assertTrue(sube > base + 10, "no aclara: $sube contra $base")
        assertTrue(baja < base - 10, "no oscurece: $baja contra $base")
    }

    @Test
    fun `la vineta del filtro se puede descentrar`() {
        val w = 60
        val h = 60
        val px = IntArray(w * h) { pixel(200, 200, 200) }
        val izq = render(
            px, w, h,
            listOf(Edit.Vintage(strength = 1f, vignette = 1f, centerX = 0.15f, centerY = 0.5f))
        )
        fun col(arr: IntArray, x: Int) = (0 until h).sumOf { luma(arr[it * w + x]) } / h
        assertTrue(
            col(izq, 6) > col(izq, w - 7),
            "con el centro a la izquierda, el borde derecho tiene que ser el mas oscuro"
        )
    }

    @Test
    fun `la vineta a cero deja las esquinas limpias`() {
        val w = 40
        val h = 40
        val px = IntArray(w * h) { pixel(180, 180, 180) }
        val out = render(px, w, h, listOf(Edit.Vintage(strength = 1f, vignette = 0f)))
        val centro = luma(out[(h / 2) * w + w / 2])
        val esquina = luma(out[0])
        // Queda el grano, que es de +-60 niveles como mucho sobre un gris plano.
        assertTrue(
            kotlin.math.abs(centro - esquina) < 70,
            "sin vineta la esquina no puede hundirse: $esquina contra $centro"
        )
    }

    @Test
    fun `el estilo y la vineta sobreviven a guardar y cargar`() {
        val stack = EditStack().apply {
            apply(
                Edit.Vintage(
                    strength = 0.7f, brightness = -0.2f, saturation = 0.3f,
                    vignette = 0.8f, centerX = 0.25f, centerY = 0.75f,
                    style = VintageStyle.CROSS
                )
            )
        }
        val v = EditStack.fromJson(stack.toJson()).edits.first() as Edit.Vintage
        assertEquals(0.7f, v.strength, 1e-6f)
        assertEquals(-0.2f, v.brightness, 1e-6f)
        assertEquals(0.3f, v.saturation, 1e-6f)
        assertEquals(0.8f, v.vignette, 1e-6f)
        assertEquals(0.25f, v.centerX, 1e-6f)
        assertEquals(VintageStyle.CROSS, v.style)
    }

    @Test
    fun `un vintage guardado sin los campos nuevos se lee con los de fabrica`() {
        val json = """{"edits":[{"type":"vintage","strength":0.4}]}"""
        val v = EditStack.fromJson(json).edits.first() as Edit.Vintage
        assertEquals(0.4f, v.strength, 1e-6f)
        assertEquals(VintageStyle.BASE_VIGNETTE, v.vignette, 1e-6f, "la vineta de fabrica es la de la receta")
        assertEquals(0.5f, v.centerX, 1e-6f)
        assertEquals(VintageStyle.DEFAULT, v.style)
    }

    @Test
    fun `un estilo desconocido cae en el de fabrica`() {
        val w = 24
        val h = 24
        val px = foto(w, h)
        val raro = render(px, w, h, listOf(Edit.Vintage(strength = 0.7f, style = "loquesea")))
        val fabrica = render(px, w, h, listOf(Edit.Vintage(strength = 0.7f)))
        assertTrue(raro.contentEquals(fabrica))
    }
}

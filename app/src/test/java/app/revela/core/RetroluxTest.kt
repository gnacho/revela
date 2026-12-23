package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Retrolux como capa propia, con rozones y fugas de luz (#57). */
class RetroluxTest {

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
        // Retrolux era una receta: contraste 0,3 + temperatura 0,25 + vineta 0,5 +
        // grano 0,4, escalados por la intensidad. Una sesion guardada antes de #57
        // lleva esos cuatro edits sueltos y tiene que seguir dando lo mismo.
        val w = 48
        val h = 48
        val px = foto(w, h)
        for (t in listOf(0.25f, 0.5f, 1f)) {
            val receta = render(
                px, w, h,
                listOf(
                    Edit.Contrast(0.3f * t),
                    Edit.WhiteBalance(temperature = 0.25f * t, tint = 0f),
                    Edit.Vignette(0.5f * t),
                    Edit.Grain(0.4f * t)
                )
            )
            val capa = render(px, w, h, listOf(Edit.Retrolux(strength = t)))
            assertTrue(receta.contentEquals(capa), "la intensidad $t no da el render de antes")
        }
    }

    @Test
    fun `a intensidad cero y sin retoques no toca nada`() {
        val w = 32
        val h = 32
        val px = foto(w, h)
        assertTrue(px.contentEquals(render(px, w, h, listOf(Edit.Retrolux()))))
    }

    @Test
    fun `los ocho estilos dan ocho renders distintos`() {
        val w = 40
        val h = 40
        val px = foto(w, h)
        val renders = RetroluxStyle.ids.associateWith {
            render(px, w, h, listOf(Edit.Retrolux(strength = 0.8f, style = it)))
        }
        for (a in RetroluxStyle.ids) {
            for (b in RetroluxStyle.ids) {
                if (a >= b) continue
                assertTrue(
                    !renders.getValue(a).contentEquals(renders.getValue(b)),
                    "los estilos $a y $b pintan lo mismo"
                )
            }
        }
    }

    @Test
    fun `la misma semilla da siempre los mismos rozones`() {
        // Si no, la vista previa y la exportacion colocarian rozones distintos y la foto
        // guardada no seria la que se estaba mirando.
        val w = 64
        val h = 64
        val px = IntArray(w * h) { pixel(120, 120, 120) }
        val a = px.copyOf().also { FilmDefects.applyScratches(it, w, h, 0.8f, seed = 7) }
        val b = px.copyOf().also { FilmDefects.applyScratches(it, w, h, 0.8f, seed = 7) }
        assertTrue(a.contentEquals(b), "la misma semilla tiene que dar la misma tirada")
    }

    @Test
    fun `barajar cambia los rozones`() {
        val w = 64
        val h = 64
        val px = IntArray(w * h) { pixel(120, 120, 120) }
        val a = px.copyOf().also { FilmDefects.applyScratches(it, w, h, 0.8f, seed = 7) }
        val b = px.copyOf().also { FilmDefects.applyScratches(it, w, h, 0.8f, seed = 7 * 31 + 11) }
        assertTrue(!a.contentEquals(b), "otra semilla tiene que dar otra tirada")
    }

    @Test
    fun `los rozones son lineas verticales y no manchas`() {
        // Un rozon de carrete va en el sentido del arrastre: si saliese ancho y corto se
        // leeria como suciedad, no como un roce de la ventanilla.
        val w = 80
        val h = 80
        val px = IntArray(w * h) { pixel(120, 120, 120) }
        FilmDefects.applyScratches(px, w, h, 1f, seed = 3)
        val columnasTocadas = (0 until w).count { x ->
            (0 until h).any { y -> px[y * w + x] != pixel(120, 120, 120) }
        }
        val filasTocadas = (0 until h).count { y ->
            (0 until w).any { x -> px[y * w + x] != pixel(120, 120, 120) }
        }
        assertTrue(columnasTocadas in 1 until w / 2, "demasiadas columnas: $columnasTocadas")
        assertTrue(filasTocadas > columnasTocadas * 2, "los rozones no son verticales")
    }

    @Test
    fun `casi todos los rozones aclaran`() {
        // En un negativo el rozon quita emulsion y por ahi pasa la luz, asi que en el
        // positivo sale una linea clara. Alguno sale oscuro, que es cuando lo rozado es
        // el propio positivo.
        val w = 120
        val h = 120
        val base = pixel(120, 120, 120)
        val px = IntArray(w * h) { base }
        FilmDefects.applyScratches(px, w, h, 1f, seed = 11)
        val claros = px.count { luma(it) > luma(base) + 2 }
        val oscuros = px.count { luma(it) < luma(base) - 2 }
        assertTrue(claros > oscuros, "tendria que haber mas claros: $claros contra $oscuros")
        assertTrue(oscuros > 0, "alguno oscuro tiene que salir")
    }

    @Test
    fun `los rozones no dependen del tamano en pixeles`() {
        // La vista previa trabaja a tamano reducido: si los rozones se sortearan en
        // pixeles, al exportar saldrian en otro sitio.
        fun fracciones(w: Int, h: Int): List<Float> {
            val px = IntArray(w * h) { pixel(120, 120, 120) }
            FilmDefects.applyScratches(px, w, h, 0.5f, seed = 5)
            return (0 until w).filter { x ->
                (0 until h).any { y -> px[y * w + x] != pixel(120, 120, 120) }
            }.map { it / w.toFloat() }
        }
        val chico = fracciones(100, 100)
        val grande = fracciones(400, 400)
        assertTrue(chico.isNotEmpty(), "no salio ningun rozon")
        for (f in chico) {
            assertTrue(
                grande.any { kotlin.math.abs(it - f) < 0.02f },
                "el rozon de la fraccion $f no esta en la version grande: $grande"
            )
        }
    }

    @Test
    fun `la fuga de luz entra por un borde y se apaga hacia dentro`() {
        val w = 64
        val h = 64
        val px = IntArray(w * h) { pixel(60, 60, 60) }
        FilmDefects.applyLightLeak(px, w, h, 1f, seed = 2, colour = Cast(r = 1f, g = 1f, b = 1f))
        fun media(x0: Int, x1: Int, y0: Int, y1: Int): Double {
            var s = 0.0
            var n = 0
            for (y in y0 until y1) for (x in x0 until x1) { s += luma(px[y * w + x]); n++ }
            return s / n
        }
        val bordes = listOf(
            media(0, 8, 0, h), media(w - 8, w, 0, h),
            media(0, w, 0, 8), media(0, w, h - 8, h)
        )
        val centro = media(w / 2 - 4, w / 2 + 4, h / 2 - 4, h / 2 + 4)
        assertTrue(bordes.max() > centro + 20, "la fuga no entra por el borde: $bordes vs $centro")
    }

    @Test
    fun `la fuga de luz suma en vez de tapar`() {
        // Una fuga es luz de mas que llega al negativo, no una capa de pintura: donde la
        // foto ya estaba clara se quema, donde estaba oscura se levanta.
        val w = 48
        val h = 48
        val oscura = IntArray(w * h) { pixel(20, 20, 20) }
        val clara = IntArray(w * h) { pixel(200, 200, 200) }
        val c = Cast(r = 1f, g = 1f, b = 1f)
        val o = oscura.copyOf().also { FilmDefects.applyLightLeak(it, w, h, 1f, 2, c) }
        val cl = clara.copyOf().also { FilmDefects.applyLightLeak(it, w, h, 1f, 2, c) }
        assertTrue(o.indices.all { luma(o[it]) >= luma(oscura[it]) - 0.5 }, "la fuga nunca oscurece")
        assertTrue(cl.count { luma(it) > 254.0 } > 0, "sobre un claro tiene que quemar")
    }

    @Test
    fun `cada estilo trae su fuga de su color`() {
        val w = 48
        val h = 48
        val px = IntArray(w * h) { pixel(60, 60, 60) }
        fun fuga(style: String): Triple<Double, Double, Double> {
            val out = px.copyOf()
            FilmDefects.applyLightLeak(out, w, h, 1f, 2, RetroluxStyle.spec(style).leak)
            return Triple(
                out.sumOf { ((it ushr 16) and 0xFF).toDouble() } / out.size,
                out.sumOf { ((it ushr 8) and 0xFF).toDouble() } / out.size,
                out.sumOf { (it and 0xFF).toDouble() } / out.size
            )
        }
        val calida = fuga(RetroluxStyle.CLASSIC)
        val fria = fuga(RetroluxStyle.COLD)
        val violeta = fuga(RetroluxStyle.VIOLET)
        assertTrue(calida.first - calida.third > 10, "la clasica entra naranja: $calida")
        assertTrue(fria.third >= fria.first, "la fria entra blanca o azulada: $fria")
        assertTrue(violeta.third > violeta.second, "la violeta tiene mas azul que verde: $violeta")
    }

    @Test
    fun `los defectos a cero dejan la foto como el estilo la dejo`() {
        val w = 32
        val h = 32
        val px = foto(w, h)
        val sin = render(px, w, h, listOf(Edit.Retrolux(strength = 0.6f)))
        val con = render(
            px, w, h,
            listOf(Edit.Retrolux(strength = 0.6f, scratches = 0.5f, leaks = 0.5f))
        )
        assertTrue(!sin.contentEquals(con), "los deslizadores de defectos tienen que hacer algo")
    }

    @Test
    fun `los defectos funcionan con la intensidad del estilo a cero, como en Snapseed`() {
        // #381: "Scratches can apply even with a Style Strength value of 0".
        val w = 32
        val h = 32
        val px = foto(w, h)
        val ar = render(px, w, h, listOf(Edit.Retrolux(strength = 0f, scratches = 0.6f)))
        val fu = render(px, w, h, listOf(Edit.Retrolux(strength = 0f, leaks = 0.6f)))
        val solo = px.copyOf()
        FilmDefects.applyScratches(solo, w, h, 0.6f, 1)
        assertTrue(ar.contentEquals(solo), "los arañazos son los del deslizador, sin estilo encima")
        val soloF = px.copyOf()
        FilmDefects.applyLightLeak(soloF, w, h, 0.6f, 1, RetroluxStyle.spec(RetroluxStyle.DEFAULT).leak)
        assertTrue(fu.contentEquals(soloF), "la fuga tambien")
    }

    @Test
    fun `los defectos no se encogen con la intensidad del estilo`() {
        val w = 32
        val h = 32
        val px = foto(w, h)
        val media = render(px, w, h, listOf(Edit.Retrolux(strength = 0.5f, scratches = 0.6f, leaks = 0.6f)))
        val esperado = render(px, w, h, listOf(Edit.Retrolux(strength = 0.5f)))
        FilmDefects.applyScratches(esperado, w, h, 0.6f, 1)
        FilmDefects.applyLightLeak(esperado, w, h, 0.6f, 1, RetroluxStyle.spec(RetroluxStyle.DEFAULT).leak)
        assertTrue(media.contentEquals(esperado), "al 50 % los defectos siguen siendo los del deslizador")
    }

    @Test
    fun `todo sobrevive a guardar y cargar`() {
        val stack = EditStack().apply {
            apply(
                Edit.Retrolux(
                    strength = 0.7f, brightness = -0.2f, saturation = 0.3f,
                    scratches = 0.4f, leaks = 0.6f, seed = 1234, style = RetroluxStyle.LOMO
                )
            )
        }
        val r = EditStack.fromJson(stack.toJson()).edits.first() as Edit.Retrolux
        assertEquals(0.7f, r.strength, 1e-6f)
        assertEquals(0.4f, r.scratches, 1e-6f)
        assertEquals(0.6f, r.leaks, 1e-6f)
        assertEquals(1234, r.seed)
        assertEquals(RetroluxStyle.LOMO, r.style)
    }

    @Test
    fun `un retrolux guardado sin los campos nuevos se lee con los de fabrica`() {
        val json = """{"edits":[{"type":"retrolux","strength":0.4}]}"""
        val r = EditStack.fromJson(json).edits.first() as Edit.Retrolux
        assertEquals(0.4f, r.strength, 1e-6f)
        assertEquals(0f, r.scratches, 1e-6f, "los defectos vienen apagados")
        assertEquals(0f, r.leaks, 1e-6f)
        assertEquals(RetroluxStyle.DEFAULT, r.style)
    }

    @Test
    fun `un estilo desconocido cae en el de fabrica`() {
        val w = 24
        val h = 24
        val px = foto(w, h)
        val raro = render(px, w, h, listOf(Edit.Retrolux(strength = 0.7f, style = "loquesea")))
        val fabrica = render(px, w, h, listOf(Edit.Retrolux(strength = 0.7f)))
        assertTrue(raro.contentEquals(fabrica))
    }
}

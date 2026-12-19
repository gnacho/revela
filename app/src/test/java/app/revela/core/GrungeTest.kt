package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Grunge como capa propia, con texturas generadas (#58). */
class GrungeTest {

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
        // Grunge era contraste 0,5 + saturacion 0,2 + grano 0,5 escalados por la
        // intensidad. Con la textura y el desenfoque apagados, que es como vienen, el
        // render tiene que ser el de antes.
        val w = 48
        val h = 48
        val px = foto(w, h)
        for (t in listOf(0.25f, 0.5f, 1f)) {
            val receta = render(
                px, w, h,
                listOf(Edit.Contrast(0.5f * t), Edit.Saturation(0.2f * t), Edit.Grain(0.5f * t))
            )
            val capa = render(px, w, h, listOf(Edit.Grunge(strength = t)))
            assertTrue(receta.contentEquals(capa), "la intensidad $t no da el render de antes")
        }
    }

    @Test
    fun `a intensidad cero y sin retoques no toca nada`() {
        val w = 32
        val h = 32
        val px = foto(w, h)
        assertTrue(px.contentEquals(render(px, w, h, listOf(Edit.Grunge()))))
    }

    @Test
    fun `los ocho estilos dan ocho renders distintos`() {
        val w = 40
        val h = 40
        val px = foto(w, h)
        val renders = GrungeStyle.ids.associateWith {
            render(px, w, h, listOf(Edit.Grunge(strength = 0.8f, texture = 0.8f, style = it)))
        }
        for (a in GrungeStyle.ids) {
            for (b in GrungeStyle.ids) {
                if (a >= b) continue
                assertTrue(
                    !renders.getValue(a).contentEquals(renders.getValue(b)),
                    "los estilos $a y $b pintan lo mismo"
                )
            }
        }
    }

    @Test
    fun `la misma semilla da siempre la misma mancha`() {
        val w = 48
        val h = 48
        val px = IntArray(w * h) { pixel(130, 130, 130) }
        val a = render(px, w, h, listOf(Edit.Grunge(strength = 1f, texture = 1f, seed = 9)))
        val b = render(px, w, h, listOf(Edit.Grunge(strength = 1f, texture = 1f, seed = 9)))
        assertTrue(a.contentEquals(b))
    }

    @Test
    fun `barajar cambia la mancha`() {
        val w = 48
        val h = 48
        val px = IntArray(w * h) { pixel(130, 130, 130) }
        val a = render(px, w, h, listOf(Edit.Grunge(strength = 1f, texture = 1f, seed = 9)))
        val b = render(
            px, w, h,
            listOf(Edit.Grunge(strength = 1f, texture = 1f, seed = 9 * 31 + 11))
        )
        assertTrue(!a.contentEquals(b))
    }

    @Test
    fun `la textura no se deforma con el tamano de la foto`() {
        // Se genera en una rejilla pequena y se estira: una mancha que caiga a la mitad
        // del ancho tiene que seguir cayendo a la mitad del ancho al exportar, o la foto
        // guardada no seria la que se estaba viendo.
        val spec = GrungeStyle.spec(GrungeStyle.DAMP).texture
        fun perfil(n: Int): List<Float> {
            val px = IntArray(n * n) { pixel(130, 130, 130) }
            Textures.apply(px, n, n, 1f, seed = 4, spec = spec)
            // Media por columnas, normalizada, para poder comparar tamanos distintos.
            return (0 until n).map { x ->
                (0 until n).sumOf { y -> luma(px[y * n + x]) }.toFloat() / n / 255f
            }
        }
        val chico = perfil(64)
        val grande = perfil(256)
        var peor = 0f
        for (i in chico.indices) {
            val g = grande[(i * 255f / 63f).toInt().coerceIn(0, 255)]
            peor = maxOf(peor, kotlin.math.abs(chico[i] - g))
        }
        assertTrue(peor < 0.06f, "la mancha se mueve al cambiar de tamano: $peor")
    }

    @Test
    fun `la humedad solo ensucia y el quemado solo aclara`() {
        // No son el mismo defecto: una mancha de humedad oscurece el papel y el calor lo
        // levanta. Si la textura fuese siempre simetrica, los dos darian lo mismo.
        val w = 64
        val h = 64
        val base = pixel(130, 130, 130)
        val px = IntArray(w * h) { base }
        fun balance(style: String): Pair<Int, Int> {
            val out = px.copyOf()
            Textures.apply(out, w, h, 1f, seed = 6, spec = GrungeStyle.spec(style).texture)
            return out.count { luma(it) < luma(base) - 3 } to out.count { luma(it) > luma(base) + 3 }
        }
        val (damOsc, damCla) = balance(GrungeStyle.DAMP)
        val (burOsc, burCla) = balance(GrungeStyle.BURNT)
        assertTrue(damOsc > damCla * 4, "la humedad tiene que oscurecer: $damOsc contra $damCla")
        assertTrue(burCla > burOsc * 4, "el quemado tiene que aclarar: $burCla contra $burOsc")
    }

    @Test
    fun `la mancha de oxido tiene color y la de hormigon no`() {
        val w = 64
        val h = 64
        val px = IntArray(w * h) { pixel(130, 130, 130) }
        fun desviacionDeColor(style: String): Double {
            val out = px.copyOf()
            Textures.apply(out, w, h, 1f, seed = 6, spec = GrungeStyle.spec(style).texture)
            return out.sumOf {
                kotlin.math.abs(((it ushr 16) and 0xFF) - (it and 0xFF)).toDouble()
            } / out.size
        }
        assertTrue(
            desviacionDeColor(GrungeStyle.RUST) > desviacionDeColor(GrungeStyle.CONCRETE) * 3,
            "el oxido tiene que tenir y el hormigon no"
        )
    }

    @Test
    fun `una mancha que oscurece deja la zona de su color`() {
        // Un pigmento se ve del color que NO absorbe: el oxido se come el azul y por eso
        // se ve naranja. Restando el color a secas pasaba lo contrario, una mancha de
        // oxido quitaba rojo de la foto y salia azulada.
        val w = 64
        val h = 64
        val base = pixel(130, 130, 130)
        val px = IntArray(w * h) { base }
        Textures.apply(px, w, h, 1f, seed = 6, spec = GrungeStyle.spec(GrungeStyle.RUST).texture)
        val manchados = px.filter { luma(it) < luma(base) - 10 }
        assertTrue(manchados.size > 50, "no salieron manchas: ${manchados.size}")
        // El fondo es gris, asi que todo el rojo de mas que haya viene de la mancha.
        val calidez = manchados.sumOf {
            (((it ushr 16) and 0xFF) - (it and 0xFF)).toDouble()
        } / manchados.size
        assertTrue(calidez > 30, "la mancha de oxido no sale calida: $calidez")
        assertTrue(
            manchados.count { ((it ushr 16) and 0xFF) < (it and 0xFF) } == 0,
            "hay pixeles de la mancha que salen azules"
        )
    }

    @Test
    fun `el desenfoque suaviza la foto`() {
        val w = 256
        val h = 256
        // Tablero de ajedrez: el detalle esta en el contraste entre vecinos.
        val px = IntArray(w * h) { i ->
            if (((i / w) / 4 + (i % w) / 4) % 2 == 0) pixel(230, 230, 230) else pixel(30, 30, 30)
        }
        fun detalle(arr: IntArray): Double {
            var s = 0.0
            for (y in 0 until h) for (x in 1 until w) {
                s += kotlin.math.abs(luma(arr[y * w + x]) - luma(arr[y * w + x - 1]))
            }
            return s
        }
        val nitido = render(px, w, h, listOf(Edit.Grunge(strength = 0.3f)))
        val borroso = render(px, w, h, listOf(Edit.Grunge(strength = 0.3f, blur = 1f)))
        assertTrue(
            detalle(borroso) < detalle(nitido) / 2,
            "no difumina: ${detalle(borroso)} contra ${detalle(nitido)}"
        )
    }

    @Test
    fun `el desenfoque va debajo de la textura`() {
        // La suciedad esta en otro plano, sobre la copia: difuminarla junto a la foto la
        // convertiria en una nube y dejaria de leerse como algo pegado al papel.
        val w = 64
        val h = 64
        val px = IntArray(w * h) { pixel(130, 130, 130) }
        fun contrasteLocal(arr: IntArray): Double {
            var s = 0.0
            for (y in 0 until h) for (x in 1 until w) {
                s += kotlin.math.abs(luma(arr[y * w + x]) - luma(arr[y * w + x - 1]))
            }
            return s
        }
        // Sobre un gris plano, lo unico que puede dar contraste local es la textura (el
        // grano va aparte y es igual en los dos). Si la textura se difuminase, el
        // contraste caeria al subir el desenfoque.
        val sinBlur = render(
            px, w, h,
            listOf(Edit.Grunge(strength = 1f, texture = 1f, style = GrungeStyle.RUST))
        )
        val conBlur = render(
            px, w, h,
            listOf(Edit.Grunge(strength = 1f, texture = 1f, blur = 0.9f, style = GrungeStyle.RUST))
        )
        assertTrue(
            contrasteLocal(conBlur) > contrasteLocal(sinBlur) * 0.9,
            "la textura se esta difuminando con la foto"
        )
    }

    @Test
    fun `el deslizador de textura manda sobre la cantidad`() {
        val w = 48
        val h = 48
        val px = IntArray(w * h) { pixel(130, 130, 130) }
        fun desvio(arr: IntArray): Double {
            val m = arr.sumOf { luma(it) } / arr.size
            return arr.sumOf { (luma(it) - m) * (luma(it) - m) } / arr.size
        }
        val poca = render(px, w, h, listOf(Edit.Grunge(strength = 1f, texture = 0.1f)))
        val mucha = render(px, w, h, listOf(Edit.Grunge(strength = 1f, texture = 1f)))
        assertTrue(desvio(mucha) > desvio(poca), "${desvio(poca)} contra ${desvio(mucha)}")
    }

    @Test
    fun `todo sobrevive a guardar y cargar`() {
        val stack = EditStack().apply {
            apply(
                Edit.Grunge(
                    strength = 0.7f, brightness = -0.2f, contrast = 0.3f,
                    texture = 0.6f, blur = 0.4f, seed = 99, style = GrungeStyle.TOXIC
                )
            )
        }
        val g = EditStack.fromJson(stack.toJson()).edits.first() as Edit.Grunge
        assertEquals(0.7f, g.strength, 1e-6f)
        assertEquals(0.6f, g.texture, 1e-6f)
        assertEquals(0.4f, g.blur, 1e-6f)
        assertEquals(99, g.seed)
        assertEquals(GrungeStyle.TOXIC, g.style)
    }

    @Test
    fun `un grunge guardado sin los campos nuevos se lee con los de fabrica`() {
        val json = """{"edits":[{"type":"grunge","strength":0.4}]}"""
        val g = EditStack.fromJson(json).edits.first() as Edit.Grunge
        assertEquals(0.4f, g.strength, 1e-6f)
        assertEquals(0f, g.texture, 1e-6f, "la textura viene apagada")
        assertEquals(0f, g.blur, 1e-6f)
        assertEquals(GrungeStyle.DEFAULT, g.style)
    }

    @Test
    fun `un estilo desconocido cae en el de fabrica`() {
        val w = 24
        val h = 24
        val px = foto(w, h)
        val raro = render(px, w, h, listOf(Edit.Grunge(strength = 0.7f, style = "loquesea")))
        val fabrica = render(px, w, h, listOf(Edit.Grunge(strength = 0.7f)))
        assertTrue(raro.contentEquals(fabrica))
    }
}

package app.revela.core

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * HDR, brillo glamuroso, proteccion del contraste tonal y forma del desenfoque (#40).
 *
 * Cuatro herramientas que solo tenian un deslizador. Lo que se protege aqui es que cada
 * control nuevo haga lo que dice su etiqueta y SOLO eso, y que los valores de fabrica
 * revelen igual que antes del cambio.
 */
class HdrGlowLensTest {

    private fun pixel(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    private fun canal(p: Int, shift: Int) = (p ushr shift) and 0xFF

    private fun croma(p: Int): Int {
        val r = canal(p, 16)
        val g = canal(p, 8)
        val b = canal(p, 0)
        return maxOf(r, g, b) - minOf(r, g, b)
    }

    /** Imagen con detalle en todas las escalas: sin textura no se puede medir el radio. */
    private fun textura(w: Int = 48, h: Int = 48): IntArray {
        val px = IntArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                // Una rampa grande (masas) mas un damero de 1 px (detalle fino).
                val base = 60 + (x * 120 / w)
                val fino = if ((x + y) % 2 == 0) 30 else -30
                val v = (base + fino).coerceIn(0, 255)
                px[y * w + x] = pixel(v, v, v)
            }
        }
        return px
    }

    /** Energia de alta frecuencia: media de la diferencia con el vecino de la derecha. */
    private fun altaFrecuencia(px: IntArray, w: Int, h: Int): Double {
        var sum = 0L
        var n = 0
        for (y in 0 until h) {
            for (x in 0 until w - 1) {
                sum += abs(canal(px[y * w + x], 8) - canal(px[y * w + x + 1], 8))
                n++
            }
        }
        return sum.toDouble() / n
    }

    // --- Proteccion del contraste tonal -------------------------------------

    @Test
    fun `la proteccion de sombras clava el negro y suelta el blanco`() {
        assertEquals(0f, ColorMath.protection(0f, 1f, 0f), 1e-5f, "el negro queda clavado")
        assertEquals(1f, ColorMath.protection(1f, 1f, 0f), 1e-5f, "el blanco no se toca")
        assertTrue(
            ColorMath.protection(0.5f, 1f, 0f) > 0.5f,
            "a medio camino deberia quedar mas de la mitad del efecto"
        )
    }

    @Test
    fun `la proteccion de luces clava el blanco`() {
        assertEquals(0f, ColorMath.protection(1f, 0f, 1f), 1e-5f, "el blanco queda clavado")
        assertEquals(1f, ColorMath.protection(0f, 0f, 1f), 1e-5f, "el negro no se toca")
    }

    @Test
    fun `sin proteccion no hay freno`() {
        for (v in listOf(0f, 0.25f, 0.5f, 1f)) {
            assertEquals(1f, ColorMath.protection(v, 0f, 0f), 1e-6f, "en $v")
        }
    }

    @Test
    fun `la proteccion frena el delta tonal solo en su extremo`() {
        val libre = ColorMath.tonalDelta(0f, 0f, 1f)!!.delta
        val frenado = ColorMath.tonalDelta(0f, 0f, 1f, highlightProtect = 1f)!!.delta
        assertEquals(0f, frenado[255], 1e-4f, "el blanco deja de moverse")
        assertTrue(libre[255] > 1f, "sin proteccion si se movia")
        assertTrue(
            abs(frenado[128] - libre[128]) < abs(frenado[255] - libre[255]),
            "el centro tiene que notarlo mucho menos que el extremo"
        )
    }

    @Test
    fun `la proteccion no inventa efecto donde no lo habia`() {
        // Un contraste tonal a cero sigue sin existir aunque se pida proteccion: la
        // proteccion resta, nunca suma.
        assertTrue(
            ColorMath.tonalDelta(0f, 0f, 0f, 1f, 1f) == null,
            "sin zonas movidas no deberia haber tabla"
        )
    }

    @Test
    fun `la proteccion evita el recorte del blanco en el render`() {
        val p = pixel(250, 250, 250)
        fun render(a: ColorMath.Adjustments): Int {
            val px = intArrayOf(p)
            ColorMath.applyInPlace(px, ColorMath.buildLuts(a), a.saturation, a.ambiance)
            return px[0]
        }
        val sinProteger = render(ColorMath.Adjustments(tonalHighlights = 1f))
        val protegido = render(
            ColorMath.Adjustments(tonalHighlights = 1f, tonalHighlightProtect = 1f)
        )
        assertEquals(255, canal(sinProteger, 16), "sin proteccion se va al tope")
        assertTrue(
            canal(protegido, 16) < 255,
            "protegido no deberia tocar el tope, quedo en ${canal(protegido, 16)}"
        )
    }

    @Test
    fun `las protecciones viajan por la pila y el json`() {
        val a = EffectiveAdjustments.fromEdits(
            listOf(Edit.TonalContrast(0.4f, 0f, 0.5f, shadowProtect = 0.6f, highlightProtect = 0.7f))
        )
        assertEquals(0.6f, a.tonalShadowProtect, 1e-6f)
        assertEquals(0.7f, a.tonalHighlightProtect, 1e-6f)
        val stack = EditStack().apply { apply(Edit.TonalContrast(0.4f, 0f, 0.5f, 0.6f, 0.7f)) }
        val back = EditStack.fromJson(stack.toJson()).edits.first() as Edit.TonalContrast
        assertEquals(0.6f, back.shadowProtect, 1e-6f)
    }

    @Test
    fun `un contraste tonal guardado antes del cambio no lleva proteccion`() {
        val json = """{"edits":[{"type":"tonalContrast","shadows":0.5,"highlights":-0.25}]}"""
        val e = EditStack.fromJson(json).edits.first() as Edit.TonalContrast
        assertEquals(0.5f, e.shadows, 1e-6f)
        assertEquals(0f, e.shadowProtect, 1e-6f, "sin el campo, no hay freno")
        assertEquals(0f, e.highlightProtect, 1e-6f)
    }

    // --- HDR ----------------------------------------------------------------

    @Test
    fun `el estilo de fabrica del hdr no cambia nada`() {
        val s = HdrStyle.spec(HdrStyle.DEFAULT)
        assertEquals(1f, s.radiusScale, 1e-6f, "el render anterior a #40 es este")
        assertEquals(1f, s.gainScale, 1e-6f)
        assertEquals(1f, s.liftScale, 1e-6f)
    }

    @Test
    fun `el brillo del hdr sube la imagen entera`() {
        val w = 16
        val plano = IntArray(w * w) { pixel(100, 100, 100) }
        val claro = plano.copyOf()
        FrameMath.applyHdr(plano, w, w, 0.5f)
        FrameMath.applyHdr(claro, w, w, 0.5f, brightness = 1f)
        val i = w * w / 2
        val subida = canal(claro[i], 8) - canal(plano[i], 8)
        val esperado = (FrameMath.HDR_BRIGHTNESS_RANGE * 255f).toInt()
        assertTrue(
            abs(subida - esperado) <= 2,
            "deberia subir unos $esperado niveles, subio $subida"
        )
    }

    @Test
    fun `el brillo negativo del hdr baja la imagen`() {
        val w = 16
        val px = IntArray(w * w) { pixel(120, 120, 120) }
        FrameMath.applyHdr(px, w, w, 0.5f, brightness = -1f)
        assertTrue(canal(px[w * w / 2], 8) < 120, "deberia oscurecer")
    }

    @Test
    fun `la saturacion del hdr carga el color sin tocar el gris`() {
        val w = 16
        val color = IntArray(w * w) { pixel(180, 120, 90) }
        val gris = IntArray(w * w) { pixel(130, 130, 130) }
        val i = w * w / 2
        val cromaAntes = croma(color[i])
        FrameMath.applyHdr(color, w, w, 0.5f, saturation = 1f)
        FrameMath.applyHdr(gris, w, w, 0.5f, saturation = 1f)
        assertTrue(croma(color[i]) > cromaAntes, "el color tiene que cargarse")
        assertEquals(0, croma(gris[i]), "un gris no tiene color que saturar")
    }

    @Test
    fun `el suavizado del hdr deja de reforzar el detalle fino`() {
        val w = 48
        val duro = textura(w, w)
        val suave = textura(w, w)
        val base = altaFrecuencia(textura(w, w), w, w)
        FrameMath.applyHdr(duro, w, w, 1f)
        FrameMath.applyHdr(suave, w, w, 1f, smoothing = 1f)
        val hfDuro = altaFrecuencia(duro, w, w)
        val hfSuave = altaFrecuencia(suave, w, w)
        assertTrue(hfDuro > base, "sin suavizado el HDR refuerza el detalle: $base -> $hfDuro")
        assertTrue(
            hfSuave < hfDuro,
            "con suavizado deberia reforzarlo menos: $hfDuro contra $hfSuave"
        )
    }

    @Test
    fun `las dos bandas del hdr suman la banda unica`() {
        // Con suavizado 0 se toma el atajo de una sola banda. Si la descomposicion en
        // detalle mas masas no sumase lo mismo, habria un salto al mover el deslizador
        // una milesima: aqui se comprueba que ese salto no existe.
        val w = 48
        val unaBanda = textura(w, w)
        val dosBandas = textura(w, w)
        FrameMath.applyHdr(unaBanda, w, w, 1f)
        FrameMath.applyHdr(dosBandas, w, w, 1f, smoothing = 0.001f)
        var peor = 0
        for (i in unaBanda.indices) {
            peor = maxOf(peor, abs(canal(unaBanda[i], 8) - canal(dosBandas[i], 8)))
        }
        assertTrue(peor <= 1, "el salto maximo deberia ser de redondeo, fue de $peor niveles")
    }

    @Test
    fun `el estilo fino refuerza mas el detalle que el de personas`() {
        val w = 48
        val fino = textura(w, w)
        val gente = textura(w, w)
        FrameMath.applyHdr(fino, w, w, 1f, style = HdrStyle.FINE)
        FrameMath.applyHdr(gente, w, w, 1f, style = HdrStyle.PEOPLE)
        assertTrue(
            altaFrecuencia(fino, w, w) > altaFrecuencia(gente, w, w),
            "radio corto contra radio largo"
        )
    }

    @Test
    fun `el estilo fuerte pega mas que el de naturaleza`() {
        val w = 48
        val fuerte = textura(w, w)
        val natural = textura(w, w)
        FrameMath.applyHdr(fuerte, w, w, 0.5f, style = HdrStyle.STRONG)
        FrameMath.applyHdr(natural, w, w, 0.5f, style = HdrStyle.NATURE)
        val i = w * 3 + 3
        assertTrue(
            canal(fuerte[i], 8) != canal(natural[i], 8),
            "con mas ganancia y mas relleno no puede salir el mismo pixel"
        )
        assertTrue(
            altaFrecuencia(fuerte, w, w) > altaFrecuencia(natural, w, w),
            "fuerte deberia marcar mas el contraste local"
        )
    }

    @Test
    fun `un estilo desconocido cae en el de naturaleza`() {
        val s = HdrStyle.spec("loquesea")
        assertEquals(HdrStyle.spec(HdrStyle.NATURE), s)
        assertEquals(4, HdrStyle.ids.size, "deberian ser cuatro")
    }

    @Test
    fun `un hdr guardado antes del cambio sigue siendo solo intensidad`() {
        val json = """{"edits":[{"type":"hdr","strength":0.6}]}"""
        val e = EditStack.fromJson(json).edits.first() as Edit.Hdr
        assertEquals(0.6f, e.strength, 1e-6f)
        assertEquals(0f, e.brightness, 1e-6f)
        assertEquals(0f, e.saturation, 1e-6f)
        assertEquals(0f, e.smoothing, 1e-6f)
        assertEquals(HdrStyle.NATURE, e.style, "el estilo de fabrica es el render de entonces")
    }

    // --- Brillo glamuroso ---------------------------------------------------

    @Test
    fun `el estilo de fabrica del brillo no tine ni reescala`() {
        val s = GlowStyle.spec(GlowStyle.DEFAULT)
        assertEquals(1f, s.radiusScale, 1e-6f)
        assertEquals(1f, s.tintR, 1e-6f)
        assertEquals(1f, s.tintB, 1e-6f)
        assertEquals(5, GlowStyle.ids.size, "deberian ser cinco")
    }

    @Test
    fun `la calidez del brillo sube el rojo y baja el azul`() {
        val w = 16
        val px = IntArray(w * w) { pixel(120, 120, 120) }
        FrameMath.applyGlow(px, w, w, 0.5f, warmth = 1f)
        val p = px[w * w / 2]
        assertTrue(canal(p, 16) > canal(p, 8), "el rojo por encima del verde")
        assertTrue(canal(p, 0) < canal(p, 8), "el azul por debajo")
    }

    @Test
    fun `la calidez negativa del brillo enfria`() {
        val w = 16
        val px = IntArray(w * w) { pixel(120, 120, 120) }
        FrameMath.applyGlow(px, w, w, 0.5f, warmth = -1f)
        val p = px[w * w / 2]
        assertTrue(canal(p, 0) > canal(p, 16), "el azul deberia mandar")
    }

    @Test
    fun `la saturacion del brillo actua sobre el resultado`() {
        val w = 16
        val plano = IntArray(w * w) { pixel(170, 110, 80) }
        val cargado = plano.copyOf()
        val i = w * w / 2
        FrameMath.applyGlow(plano, w, w, 0.6f)
        FrameMath.applyGlow(cargado, w, w, 0.6f, saturation = 1f)
        assertTrue(
            croma(cargado[i]) > croma(plano[i]),
            "la saturacion tiene que cargar el color del halo ya mezclado"
        )
    }

    @Test
    fun `el estilo calido tine el halo mas que el frio`() {
        val w = 32
        val calido = IntArray(w * w) { pixel(120, 120, 120) }
        val frio = IntArray(w * w) { pixel(120, 120, 120) }
        FrameMath.applyGlow(calido, w, w, 1f, style = GlowStyle.WARM)
        FrameMath.applyGlow(frio, w, w, 1f, style = GlowStyle.COOL)
        val a = calido[w * w / 2]
        val b = frio[w * w / 2]
        assertTrue(canal(a, 16) > canal(b, 16), "el calido tiene mas rojo")
        assertTrue(canal(a, 0) < canal(b, 0), "y menos azul")
    }

    @Test
    fun `el halo ancho y el fino no dan el mismo resultado`() {
        val w = 48
        val ancho = textura(w, w)
        val fino = textura(w, w)
        FrameMath.applyGlow(ancho, w, w, 1f, style = GlowStyle.WIDE)
        FrameMath.applyGlow(fino, w, w, 1f, style = GlowStyle.FINE)
        var distintos = 0
        for (i in ancho.indices) if (ancho[i] != fino[i]) distintos++
        assertTrue(
            distintos > ancho.size / 4,
            "el radio del halo tiene que notarse, solo cambiaron $distintos pixeles"
        )
    }

    @Test
    fun `un brillo guardado antes del cambio sigue siendo solo intensidad`() {
        val json = """{"edits":[{"type":"glow","strength":0.4}]}"""
        val e = EditStack.fromJson(json).edits.first() as Edit.Glow
        assertEquals(0.4f, e.strength, 1e-6f)
        assertEquals(0f, e.warmth, 1e-6f)
        assertEquals(GlowStyle.SOFT, e.style)
    }

    // --- Desenfoque de lente ------------------------------------------------

    @Test
    fun `el perfil de fabrica es la rampa lineal de antes del cambio`() {
        // radio 0 y transicion 1 tienen que dar la identidad: era literalmente
        // r = strength * maxR * d.
        for (d in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
            assertEquals(d, FrameMath.blurProfile(d, 0f, 1f), 1e-5f, "en d=$d")
        }
    }

    @Test
    fun `dentro de la zona nitida no hay desenfoque`() {
        assertEquals(0f, FrameMath.blurProfile(0.2f, 0.35f, 0.3f), 1e-6f)
        assertEquals(0f, FrameMath.blurProfile(0.35f, 0.35f, 0.3f), 1e-6f, "justo en el borde")
        assertTrue(FrameMath.blurProfile(0.5f, 0.35f, 0.3f) > 0f, "pasado el borde si")
    }

    @Test
    fun `la transicion se satura y nunca pasa de uno`() {
        assertEquals(1f, FrameMath.blurProfile(1f, 0.35f, 0.3f), 1e-6f)
        assertEquals(1f, FrameMath.blurProfile(0.9f, 0.2f, 0.1f), 1e-6f)
        // Transicion cero es un corte limpio, no una division por cero.
        assertEquals(1f, FrameMath.blurProfile(0.36f, 0.35f, 0f), 1e-6f)
        assertEquals(0f, FrameMath.blurProfile(0.34f, 0.35f, 0f), 1e-6f)
    }

    @Test
    fun `una transicion estrecha sube mas rapido que una ancha`() {
        val estrecha = FrameMath.blurProfile(0.5f, 0.3f, 0.25f)
        val ancha = FrameMath.blurProfile(0.5f, 0.3f, 0.7f)
        assertTrue(estrecha > ancha, "$estrecha deberia superar a $ancha")
    }

    @Test
    fun `la banda lineal ignora el eje largo`() {
        // Sin girar, la banda es horizontal: moverse en x no acerca ni aleja del foco.
        val lejosEnX = FrameMath.shapeDistance(100f, 0f, 1f, 0f, BlurShape.LINEAR)
        val lejosEnY = FrameMath.shapeDistance(0f, 100f, 1f, 0f, BlurShape.LINEAR)
        assertEquals(0f, lejosEnX, 1e-4f, "a lo largo de la banda todo sigue nitido")
        assertEquals(100f, lejosEnY, 1e-4f, "perpendicular si cuenta")
    }

    @Test
    fun `la banda lineal gira con el angulo`() {
        val rad = Math.toRadians(90.0)
        val cos = kotlin.math.cos(rad).toFloat()
        val sin = kotlin.math.sin(rad).toFloat()
        assertEquals(
            100f, FrameMath.shapeDistance(100f, 0f, cos, sin, BlurShape.LINEAR), 1e-3f,
            "girada 90 grados, ahora cuenta la x"
        )
        assertEquals(
            0f, FrameMath.shapeDistance(0f, 100f, cos, sin, BlurShape.LINEAR), 1e-3f,
            "y deja de contar la y"
        )
    }

    @Test
    fun `la elipse llega mas lejos a lo ancho que a lo alto`() {
        val ancho = FrameMath.shapeDistance(100f, 0f, 1f, 0f, BlurShape.ELLIPTICAL)
        val alto = FrameMath.shapeDistance(0f, 100f, 1f, 0f, BlurShape.ELLIPTICAL)
        assertTrue(ancho < alto, "a la misma distancia, el eje largo cuenta menos")
        assertEquals(100f / BlurShape.ELLIPSE_ASPECT, ancho, 1e-3f)
    }

    @Test
    fun `el circulo mide igual en todas las direcciones`() {
        val a = FrameMath.shapeDistance(100f, 0f, 1f, 0f, BlurShape.CIRCULAR)
        val b = FrameMath.shapeDistance(0f, 100f, 1f, 0f, BlurShape.CIRCULAR)
        assertEquals(a, b, 1e-4f)
        assertEquals(a, FrameMath.shapeDistance(100f, 0f, 0.5f, 0.86f, BlurShape.CIRCULAR), 1f)
    }

    @Test
    fun `la zona nitida se queda nitida y el borde se difumina`() {
        val w = 64
        val original = textura(w, w)
        val px = original.copyOf()
        FrameMath.applyLensBlur(px, w, w, 1f, radius = 0.3f, transition = 0.3f)
        val centro = w * (w / 2) + w / 2
        assertEquals(
            canal(original[centro], 8), canal(px[centro], 8),
            "el centro de la zona nitida no se toca"
        )
        val borde = w * 2 + 2
        assertTrue(
            canal(original[borde], 8) != canal(px[borde], 8),
            "la esquina tiene que haberse movido"
        )
    }

    @Test
    fun `mover el centro mueve la zona nitida`() {
        val w = 64
        val original = textura(w, w)
        val px = original.copyOf()
        FrameMath.applyLensBlur(
            px, w, w, 1f, centerX = 0.15f, centerY = 0.15f, radius = 0.25f, transition = 0.25f
        )
        val arriba = w * (w * 15 / 100) + (w * 15 / 100)
        val centro = w * (w / 2) + w / 2
        assertEquals(
            canal(original[arriba], 8), canal(px[arriba], 8),
            "el nuevo centro queda nitido"
        )
        assertTrue(
            canal(original[centro], 8) != canal(px[centro], 8),
            "y el centro del marco deja de estarlo"
        )
    }

    @Test
    fun `la vineta del desenfoque oscurece el borde y no el centro`() {
        val w = 48
        val plano = IntArray(w * w) { pixel(200, 200, 200) }
        FrameMath.applyLensBlur(plano, w, w, 0.5f, radius = 0.3f, transition = 0.3f, vignette = 1f)
        assertEquals(200, canal(plano[w * (w / 2) + w / 2], 8), "el centro aguanta")
        assertTrue(canal(plano[0], 8) < 120, "la esquina tiene que caer, quedo en ${canal(plano[0], 8)}")
    }

    @Test
    fun `la vineta del desenfoque funciona sin desenfoque`() {
        // El oscurecido es parte de la herramienta, asi que tiene que valer tambien con la
        // intensidad a cero: si no, habria que meter desenfoque para poder oscurecer.
        val w = 48
        val plano = IntArray(w * w) { pixel(200, 200, 200) }
        FrameMath.applyLensBlur(plano, w, w, 0f, vignette = 1f)
        assertTrue(canal(plano[0], 8) < 120, "la esquina deberia caer igual")
        assertEquals(200, canal(plano[w * (w / 2) + w / 2], 8), "y el centro quedarse")
    }

    @Test
    fun `un desenfoque guardado antes del cambio sigue siendo la rampa de siempre`() {
        val json = """{"edits":[{"type":"lensBlur","strength":0.8}]}"""
        val e = EditStack.fromJson(json).edits.first() as Edit.LensBlur
        assertEquals(0.8f, e.strength, 1e-6f)
        assertEquals(BlurShape.CIRCULAR, e.shape)
        assertEquals(0f, e.radius, 1e-6f, "sin zona nitida, como era")
        assertEquals(1f, e.transition, 1e-6f, "y con la transicion abierta de par en par")
        assertEquals(0.5f, e.centerX, 1e-6f)
        assertEquals(0f, e.vignette, 1e-6f)
    }

    @Test
    fun `las cuatro herramientas sobreviven a la serializacion`() {
        val stack = EditStack().apply {
            apply(Edit.Hdr(0.5f, brightness = 0.2f, saturation = -0.3f, smoothing = 0.7f, style = HdrStyle.FINE))
            apply(Edit.Glow(0.4f, saturation = 0.1f, warmth = -0.6f, style = GlowStyle.COOL))
            apply(
                Edit.LensBlur(
                    0.9f, shape = BlurShape.LINEAR, centerX = 0.2f, centerY = 0.8f,
                    radius = 0.4f, transition = 0.2f, angleDeg = 45f, vignette = 0.3f
                )
            )
        }
        val back = EditStack.fromJson(stack.toJson()).edits
        val hdr = back.filterIsInstance<Edit.Hdr>().single()
        assertEquals(HdrStyle.FINE, hdr.style)
        assertEquals(0.7f, hdr.smoothing, 1e-6f)
        val glow = back.filterIsInstance<Edit.Glow>().single()
        assertEquals(-0.6f, glow.warmth, 1e-6f)
        assertEquals(GlowStyle.COOL, glow.style)
        val blur = back.filterIsInstance<Edit.LensBlur>().single()
        assertEquals(BlurShape.LINEAR, blur.shape)
        assertEquals(45f, blur.angleDeg, 1e-6f)
        assertEquals(0.3f, blur.vignette, 1e-6f)
        assertEquals(0.8f, blur.centerY, 1e-6f)
    }

    @Test
    fun `el pipeline pasa los parametros nuevos`() {
        val w = 32
        fun render(e: Edit): IntArray {
            val px = IntArray(w * w) { pixel(120, 110, 100) }
            FramePipeline.apply(px, w, w, EditStack(), listOf(e))
            return px
        }
        val i = w * w / 2
        val hdrPlano = render(Edit.Hdr(0.5f))
        val hdrClaro = render(Edit.Hdr(0.5f, brightness = 1f))
        assertTrue(
            canal(hdrClaro[i], 8) > canal(hdrPlano[i], 8),
            "el brillo del HDR tiene que llegar al render"
        )
        val glowPlano = render(Edit.Glow(0.5f))
        val glowCalido = render(Edit.Glow(0.5f, warmth = 1f))
        assertTrue(
            canal(glowCalido[i], 16) > canal(glowPlano[i], 16),
            "la calidez del brillo tambien"
        )
        val blurCentrado = render(Edit.LensBlur(1f, radius = 0.3f, transition = 0.3f))
        val blurMovido = render(
            Edit.LensBlur(1f, radius = 0.3f, transition = 0.3f, vignette = 1f)
        )
        assertTrue(
            canal(blurMovido[0], 8) < canal(blurCentrado[0], 8),
            "y la vineta del desenfoque igual"
        )
    }
}

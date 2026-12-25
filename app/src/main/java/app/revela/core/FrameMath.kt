package app.revela.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Rotacion por cuartos de 90 grados como remapeo de indices (barato, sin GPU). */
object FrameMath {

    /**
     * Gira pixels ARGB quarterTurns x 90 grados en sentido horario.
     * SIEMPRE devuelve un array nuevo (el de entrada no se toca).
     */
    fun rotateQuarter(
        pixels: IntArray,
        w: Int,
        h: Int,
        quarterTurns: Int
    ): Triple<IntArray, Int, Int> {
        val turns = ((quarterTurns % 4) + 4) % 4
        if (turns == 0) return Triple(pixels.copyOf(), w, h)
        val outW = if (turns % 2 == 0) w else h
        val outH = if (turns % 2 == 0) h else w
        val out = IntArray(pixels.size)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val p = pixels[y * w + x]
                val (nx, ny) = when (turns) {
                    1 -> Pair(h - 1 - y, x)          // 90 horario
                    2 -> Pair(w - 1 - x, h - 1 - y)  // 180
                    else -> Pair(y, w - 1 - x)       // 270 horario (90 antihorario)
                }
                out[ny * outW + nx] = p
            }
        }
        return Triple(out, outW, outH)
    }

    /** Espejo horizontal en el sitio (columna x <-> columna w-1-x). */
    fun mirrorHorizontalInPlace(pixels: IntArray, w: Int, h: Int) {
        val half = w / 2
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until half) {
                val a = row + x
                val b = row + (w - 1 - x)
                val tmp = pixels[a]
                pixels[a] = pixels[b]
                pixels[b] = tmp
            }
        }
    }

    /**
     * Aplica sobre pixels la lista de puntos de control selectivos (espacio de marco).
     * Cada punto ajusta brillo/contraste/saturacion en su zona por similitud de color
     * y decaimiento con la distancia. El radio se normaliza contra min(w, h).
     */
    fun applySelective(
        pixels: IntArray,
        w: Int,
        h: Int,
        points: List<ControlPoint>
    ) {
        if (points.isEmpty()) return
        val minSide = min(w, h).toFloat()
        for (pt in points) {
            applyPoint(pixels, w, h, pt, minSide)
        }
    }

    private fun applyPoint(pixels: IntArray, w: Int, h: Int, pt: ControlPoint, minSide: Float) {
        val cx = pt.x * w
        val cy = pt.y * h
        val rPix = max(8f, pt.radius * minSide)
        val sat = 1f + pt.saturation
        val contrastMul = 1f + pt.contrast
        val exposureMul = 2f.pow(pt.brightness * 0.5f)

        val x0 = max(0, (cx - rPix).toInt())
        val x1 = min(w - 1, (cx + rPix).toInt())
        val y0 = max(0, (cy - rPix).toInt())
        val y1 = min(h - 1, (cy + rPix).toInt())
        if (x1 < x0 || y1 < y0) return

        // Estructura = contraste local, asi que necesita saber contra que comparar: una
        // luminancia desenfocada del recuadro del punto. Solo se calcula si se usa.
        val blur = if (abs(pt.structure) > 1e-4f) {
            blurredLuma(pixels, w, x0, y0, x1, y1, max(2, (rPix / 6f).toInt()))
        } else {
            null
        }
        val bw = x1 - x0 + 1

        // color de referencia: pixel del centro (redondeado, dentro de rango)
        val refX = cx.toInt().coerceIn(0, w - 1)
        val refY = cy.toInt().coerceIn(0, h - 1)
        val ref = pixels[refY * w + refX]
        val rr = ((ref ushr 16) and 0xFF) / 255f
        val rg = ((ref ushr 8) and 0xFF) / 255f
        val rb = (ref and 0xFF) / 255f

        for (y in y0..y1) {
            for (x in x0..x1) {
                val i = y * w + x
                val p = pixels[i]
                val pr = ((p ushr 16) and 0xFF) / 255f
                val pg = ((p ushr 8) and 0xFF) / 255f
                val pb = (p and 0xFF) / 255f

                val weight = selectiveWeight(x - cx, y - cy, rPix, pr, pg, pb, rr, rg, rb)
                if (weight <= 0f) continue

                // ajuste del punto sobre el valor actual
                var ar = pr * exposureMul
                var ag = pg * exposureMul
                var ab = pb * exposureMul
                ar = (ar - 0.5f) * contrastMul + 0.5f
                ag = (ag - 0.5f) * contrastMul + 0.5f
                ab = (ab - 0.5f) * contrastMul + 0.5f
                if (abs(sat - 1f) > 1e-4f) {
                    val luma = 0.2126f * ar + 0.7152f * ag + 0.0722f * ab
                    ar = luma + (ar - luma) * sat
                    ag = luma + (ag - luma) * sat
                    ab = luma + (ab - luma) * sat
                }
                if (blur != null) {
                    // La diferencia con el desenfoque es el detalle: amplificarla marca
                    // la textura sin tocar el tono medio de la zona.
                    val luma = 0.2126f * ar + 0.7152f * ag + 0.0722f * ab
                    val detail = luma - blur[(y - y0) * bw + (x - x0)]
                    val lift = pt.structure * detail * STRUCTURE_GAIN
                    ar += lift
                    ag += lift
                    ab += lift
                }

                pixels[i] = blendPixel(p, pr, pg, pb, ar, ag, ab, weight)
            }
        }
    }

    const val COLOR_SIGMA = 0.6f

    /**
     * Peso de un pixel bajo un punto selectivo: decaimiento por la distancia al centro
     * multiplicado por la similitud de color con el pixel de referencia (#424).
     *
     * Es LA MISMA cuenta que usaba el render inline, extraida para que la superposicion
     * roja del alcance la comparta y muestre exactamente el area que el punto va a tocar.
     * El valor es 0..1 y vale 0 fuera del radio o con un color demasiado lejano.
     */
    fun selectiveWeight(
        dx: Float,
        dy: Float,
        rPix: Float,
        pr: Float,
        pg: Float,
        pb: Float,
        rr: Float,
        rg: Float,
        rb: Float
    ): Float {
        val dist = sqrt(dx * dx + dy * dy) / rPix
        if (dist >= 1f) return 0f
        val distW = (1f - dist) * (1f - dist)
        val colorDist = sqrt(
            (pr - rr) * (pr - rr) + (pg - rg) * (pg - rg) + (pb - rb) * (pb - rb)
        )
        var colorW = 1f - colorDist / COLOR_SIGMA
        if (colorW <= 0f) return 0f
        colorW *= colorW
        return distW * colorW
    }

    /** Cuanto se amplifica el detalle local con estructura al maximo. */
    const val STRUCTURE_GAIN = 3.5f

    /**
     * Luminancia desenfocada del recuadro [x0,y0]-[x1,y1] con una caja separable.
     *
     * Dos pasadas de una dimension en vez de una ventana cuadrada: el coste deja de
     * depender del radio, que en un punto grande son miles de muestras por pixel.
     */
    fun blurredLuma(
        pixels: IntArray,
        w: Int,
        x0: Int,
        y0: Int,
        x1: Int,
        y1: Int,
        radius: Int
    ): FloatArray {
        val bw = x1 - x0 + 1
        val bh = y1 - y0 + 1
        val luma = FloatArray(bw * bh)
        for (y in 0 until bh) {
            for (x in 0 until bw) {
                val p = pixels[(y0 + y) * w + (x0 + x)]
                luma[y * bw + x] = (
                    0.2126f * ((p ushr 16) and 0xFF) +
                        0.7152f * ((p ushr 8) and 0xFF) +
                        0.0722f * (p and 0xFF)
                    ) / 255f
            }
        }
        val tmp = FloatArray(bw * bh)
        boxPass(luma, tmp, bw, bh, radius, horizontal = true)
        boxPass(tmp, luma, bw, bh, radius, horizontal = false)
        return luma
    }

    private fun boxPass(src: FloatArray, dst: FloatArray, w: Int, h: Int, radius: Int, horizontal: Boolean) {
        val outer = if (horizontal) h else w
        val inner = if (horizontal) w else h
        for (o in 0 until outer) {
            for (i in 0 until inner) {
                var sum = 0f
                var n = 0
                for (k in -radius..radius) {
                    val j = i + k
                    if (j < 0 || j >= inner) continue
                    sum += if (horizontal) src[o * w + j] else src[j * w + o]
                    n++
                }
                val v = sum / n
                if (horizontal) dst[o * w + i] = v else dst[i * w + o] = v
            }
        }
    }

    private fun blendPixel(
        orig: Int,
        pr: Float,
        pg: Float,
        pb: Float,
        ar: Float,
        ag: Float,
        ab: Float,
        weight: Float
    ): Int {
        val fr = pr + (ar - pr) * weight
        val fg = pg + (ag - pg) * weight
        val fb = pb + (ab - pb) * weight
        var ri = (fr * 255f + 0.5f).toInt()
        var gi = (fg * 255f + 0.5f).toInt()
        var bi = (fb * 255f + 0.5f).toInt()
        if (ri > 255) ri = 255 else if (ri < 0) ri = 0
        if (gi > 255) gi = 255 else if (gi < 0) gi = 0
        if (bi > 255) bi = 255 else if (bi < 0) bi = 0
        val a = orig and 0xFF000000.toInt()
        return a or (ri shl 16) or (gi shl 8) or bi
    }

    /**
     * Aplica vineta radial (strength 0..1): el centro donde lo dejo el usuario, la caida
     * medida contra el encuadre.
     *
     * [window] trae los dos marcos de referencia (ver [FrameWindow]). Sin ella, el lienzo
     * entero hace de los dos, que es lo que se hacia siempre. Medir la caida contra el
     * lienzo con un recorte de por medio dejaba el encuadre sin vineta donde tocaba, y en la
     * exportacion la medida ni siquiera coincidia con la de la pantalla: a 30 grados de
     * enderezado, 36 en el fichero y 128 en pantalla, de 255 (#137).
     */
    fun applyVignette(
        pixels: IntArray,
        w: Int,
        h: Int,
        strength: Float,
        inner: Float = 0f,
        centerX: Float = 0.5f,
        centerY: Float = 0.5f,
        window: FrameWindow? = null,
        /**
         * Donde acaba el centro y empieza la caida, en fraccion del camino a la esquina mas
         * lejana (#303). Era [VIGNETTE_START] a secas, y los looks que traen vineta propia
         * (Vintage, Retrolux, Grunge, Noir) la siguen usando sin pasar nada: su vineta es
         * parte del look, no un ajuste del usuario.
         */
        start: Float = VIGNETTE_START
    ) {
        if (strength == 0f && inner == 0f) return
        val win = window ?: FrameWindow.whole(w, h)
        // El centro va en coordenadas del LIENZO, que es como lo guarda el editor y como lo
        // dibuja en pantalla: medirlo contra el encuadre lo movia respecto al dedo en cuanto
        // habia un recorte. La caida si se mide contra el encuadre, mas abajo.
        val cx = win.canvasX(centerX)
        val cy = win.canvasY(centerY)
        // Con el centro movido las cuatro esquinas ya no equidistan: se normaliza contra
        // la mas lejana para que d siga acabando en 1 y el borde del encuadre quede
        // cubierto. Las esquinas que cuentan son las de la ventana, no las del lienzo:
        // normalizar contra el lienzo entero con un recorte de por medio dejaba la caida
        // a medio camino y el encuadre sin vineta donde tocaba.
        val maxD = sqrt(
            max(cx - win.left, win.right - cx).let { it * it } +
                max(cy - win.top, win.bottom - cy).let { it * it }
        )
        for (y in 0 until h) {
            for (x in 0 until w) {
                val dx = x - cx
                val dy = y - cy
                val d = sqrt(dx * dx + dy * dy) / maxD
                val fall = smoothstep(start, 1f, d)
                // El interior es el complementario: manda donde la caida exterior aun no
                // ha empezado, asi que los dos controles no se pisan en la misma zona.
                val core = 1f - smoothstep(0f, start, d)
                if (fall <= 0f && core <= 0f) continue
                val factor = (1f - strength * fall) * (1f + inner * core * INNER_RANGE)
                val i = y * w + x
                val p = pixels[i]
                var r = ((p ushr 16) and 0xFF) * factor
                var g = ((p ushr 8) and 0xFF) * factor
                var b = (p and 0xFF) * factor
                var ri = r.toInt()
                var gi = g.toInt()
                var bi = b.toInt()
                if (ri > 255) ri = 255 else if (ri < 0) ri = 0
                if (gi > 255) gi = 255 else if (gi < 0) gi = 0
                if (bi > 255) bi = 255 else if (bi < 0) bi = 0
                pixels[i] = (p and 0xFF000000.toInt()) or (ri shl 16) or (gi shl 8) or bi
            }
        }
    }

    const val VIGNETTE_START = 0.35f

    /** Cuanto puede aclarar u oscurecer el centro el brillo interior, como factor. */
    const val INNER_RANGE = 0.60f

    fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /**
     * Desenfoque de caja separable (dos pasadas: horizontal y vertical) sobre los canales RGB.
     * El alpha NO se propaga al resultado (el llamador conserva el alpha original).
     * Devuelve SIEMPRE un array nuevo; no toca la entrada.
     */
    fun boxBlur(pixels: IntArray, w: Int, h: Int, radius: Int): IntArray {
        if (radius <= 0 || w <= 1 || h <= 1) return pixels.copyOf()
        val window = 2 * radius + 1
        val tmp = IntArray(pixels.size)
        val out = IntArray(pixels.size)

        // pasada horizontal
        for (y in 0 until h) {
            val row = y * w
            var sumR = 0L
            var sumG = 0L
            var sumB = 0L
            for (x in -radius..radius) {
                val xx = x.coerceIn(0, w - 1)
                val p = pixels[row + xx]
                sumR += (p ushr 16) and 0xFF
                sumG += (p ushr 8) and 0xFF
                sumB += p and 0xFF
            }
            for (x in 0 until w) {
                tmp[row + x] =
                    ((sumR / window).toInt() shl 16) or ((sumG / window).toInt() shl 8) or (sumB / window).toInt()
                val addX = (x + radius + 1).coerceAtMost(w - 1)
                val remX = (x - radius).coerceAtLeast(0)
                val pAdd = pixels[row + addX]
                val pRem = pixels[row + remX]
                sumR += ((pAdd ushr 16) and 0xFF) - ((pRem ushr 16) and 0xFF)
                sumG += ((pAdd ushr 8) and 0xFF) - ((pRem ushr 8) and 0xFF)
                sumB += (pAdd and 0xFF) - (pRem and 0xFF)
            }
        }

        // pasada vertical
        for (x in 0 until w) {
            var sumR = 0L
            var sumG = 0L
            var sumB = 0L
            for (y in -radius..radius) {
                val yy = y.coerceIn(0, h - 1)
                val p = tmp[yy * w + x]
                sumR += (p ushr 16) and 0xFF
                sumG += (p ushr 8) and 0xFF
                sumB += p and 0xFF
            }
            for (y in 0 until h) {
                val i = y * w + x
                out[i] = (pixels[i] and 0xFF000000.toInt()) or
                    ((sumR / window).toInt() shl 16) or ((sumG / window).toInt() shl 8) or (sumB / window).toInt()
                val addY = (y + radius + 1).coerceAtMost(h - 1)
                val remY = (y - radius).coerceAtLeast(0)
                val pAdd = tmp[addY * w + x]
                val pRem = tmp[remY * w + x]
                sumR += ((pAdd ushr 16) and 0xFF) - ((pRem ushr 16) and 0xFF)
                sumG += ((pAdd ushr 8) and 0xFF) - ((pRem ushr 8) and 0xFF)
                sumB += (pAdd and 0xFF) - (pRem and 0xFF)
            }
        }
        return out
    }

    /** Detalles: estructura (unsharp de radio grande) + enfoque (unsharp de radio pequeno). */
    fun applyDetails(pixels: IntArray, w: Int, h: Int, structure: Float, sharpening: Float) {
        val minSide = min(w, h)
        if (structure != 0f) {
            val radius = max(2, minSide / 20)
            val blurred = boxBlur(pixels, w, h, radius)
            unsharp(pixels, blurred, w, h, structure)
        }
        if (sharpening != 0f) {
            // Un filo mide lo mismo en la foto se mire al tamano que se mire, asi que el
            // radio va con la imagen igual que el de la estructura de aqui arriba.
            val radius = scaledToImage(w, h, 1f)
            val blurred = boxBlur(pixels, w, h, radius)
            unsharp(pixels, blurred, w, h, sharpening)
        }
    }

    /**
     * Drama (#54): el contraste y la saturacion caben en una LUT, la estructura no.
     *
     * El orden es el mismo que tenia la receta cuando eran tres edits sueltos en la
     * pila (contraste -> saturacion -> estructura), asi que el estilo de fabrica sin
     * saturacion extra da pixel a pixel el render de antes.
     */
    fun applyDrama(
        pixels: IntArray,
        w: Int,
        h: Int,
        strength: Float,
        saturation: Float,
        style: String
    ) {
        if (strength <= 0f && saturation == 0f) return
        val s = DramaStyle.spec(style)
        val t = strength.coerceIn(0f, 1f)
        val adj = ColorMath.Adjustments(
            exposureStops = s.exposure * t,
            contrast = DramaStyle.BASE_CONTRAST * s.contrast * t,
            saturation = (DramaStyle.BASE_SATURATION * s.saturation * t + saturation).coerceIn(-1f, 1f),
            shadows = s.shadows * t,
            highlights = s.highlights * t
        )
        ColorMath.applyInPlace(pixels, ColorMath.buildLuts(adj), adj.saturation)
        val structure = DramaStyle.BASE_STRUCTURE * s.structure * t
        if (structure != 0f) {
            val radius = max(2, (max(1, min(w, h) / 20) * s.radiusScale).toInt())
            unsharp(pixels, boxBlur(pixels, w, h, radius), w, h, structure)
        }
    }

    /**
     * Vintage (#55): viraje por rango tonal + lavado + vineta + grano.
     *
     * El orden es el que tenia la receta cuando eran cuatro edits sueltos en la pila
     * (color -> vineta -> grano), de modo que el estilo de fabrica sin brillo ni
     * saturacion extra da el render de antes pixel a pixel. El viraje va entre el color
     * y la vineta, y con el estilo de fabrica no toca nada.
     */
    @Suppress("LongParameterList")
    fun applyVintage(
        pixels: IntArray,
        w: Int,
        h: Int,
        strength: Float,
        brightness: Float,
        saturation: Float,
        vignette: Float,
        centerX: Float,
        centerY: Float,
        style: String,
        window: FrameWindow? = null,
        vignetteBlur: Boolean = false
    ) {
        if (strength <= 0f && brightness == 0f && saturation == 0f) return
        val sp = VintageStyle.spec(style)
        val t = strength.coerceIn(0f, 1f)
        val adj = ColorMath.Adjustments(
            exposureStops = brightness,
            temperature = (VintageStyle.BASE_TEMPERATURE * sp.temperature * t).coerceIn(-1f, 1f),
            saturation = (VintageStyle.BASE_SATURATION * sp.saturation * t + saturation).coerceIn(-1f, 1f)
        )
        ColorMath.applyInPlace(pixels, ColorMath.buildLuts(adj), adj.saturation)
        applyToneCast(pixels, sp.shadows, sp.mids, sp.highs, sp.fade, t)
        val v = vignette.coerceIn(0f, 1f) * t
        // El desenfoque va antes de oscurecer, con la misma caida y el mismo centro (#400).
        if (vignetteBlur) blurEdges(pixels, w, h, min(1f, v * EDGE_BLUR_GAIN), centerX, centerY, window)
        applyVignette(pixels, w, h, v, 0f, centerX, centerY, window)
        applyGrain(pixels, w, h, VintageStyle.BASE_GRAIN * sp.grain * t)
    }

    /** Fraccion del lado corto del encuadre que mide el radio del desenfoque de bordes. */
    const val EDGE_BLUR_RADIUS = 0.02f

    /** Fuerza de vineta a partir de la cual los bordes se desenfocan del todo. */
    private const val EDGE_BLUR_GAIN = 4f

    /**
     * Mezcla la foto con su version desenfocada siguiendo la caida de [applyVignette]: nitida
     * en el centro y desenfocada hacia los bordes, en proporcion [amount] (0..1).
     *
     * El radio se mide contra el encuadre, no contra los pixeles, para que la vista previa y
     * el fichero exportado se desenfoquen lo mismo.
     */
    @Suppress("LongParameterList")
    fun blurEdges(
        pixels: IntArray,
        w: Int,
        h: Int,
        amount: Float,
        centerX: Float = 0.5f,
        centerY: Float = 0.5f,
        window: FrameWindow? = null,
        start: Float = VIGNETTE_START
    ) {
        if (amount <= 0f) return
        val win = window ?: FrameWindow.whole(w, h)
        val radius = max(1, (min(win.width, win.height) * EDGE_BLUR_RADIUS).roundToInt())
        val blurred = boxBlur(pixels, w, h, radius)
        val cx = win.canvasX(centerX)
        val cy = win.canvasY(centerY)
        val maxD = sqrt(
            max(cx - win.left, win.right - cx).let { it * it } +
                max(cy - win.top, win.bottom - cy).let { it * it }
        )
        for (y in 0 until h) {
            for (x in 0 until w) {
                val dx = x - cx
                val dy = y - cy
                val k = smoothstep(start, 1f, sqrt(dx * dx + dy * dy) / maxD) * amount
                if (k <= 0f) continue
                val i = y * w + x
                val a = pixels[i]
                val b = blurred[i]
                fun c(s: Int) = (((a ushr s) and 0xFF) + (((b ushr s) and 0xFF) - ((a ushr s) and 0xFF)) * k)
                    .roundToInt().coerceIn(0, 255)
                pixels[i] = (a and 0xFF000000.toInt()) or (c(16) shl 16) or (c(8) shl 8) or c(0)
            }
        }
    }

    /** Cuanto puede desplazar una dominante un canal, en niveles de 0..255. */
    private const val CAST_RANGE = 46f

    /** A que nivel sube el negro con el lavado a tope. */
    private const val FADE_FLOOR = 72f

    /**
     * Dominante distinta en sombras, medios y luces, mas lavado del negro.
     *
     * Los pesos se normalizan para que sumen uno: sin normalizar, un medio recibia mas
     * desplazamiento total que un negro o un blanco solo por estar en el centro, y una
     * dominante igual en los tres rangos no salia plana.
     *
     * @param amount escala global, para que la fuerza del filtro arrastre tambien esto.
     */
    fun applyToneCast(
        pixels: IntArray,
        shadows: Cast,
        mids: Cast,
        highs: Cast,
        fade: Float,
        amount: Float
    ) {
        val a = amount.coerceIn(0f, 1f)
        if (a <= 0f) return
        if (shadows.isEmpty && mids.isEmpty && highs.isEmpty && fade == 0f) return
        val f = fade.coerceIn(0f, 1f) * a
        val floor = FADE_FLOOR * f
        val keep = 1f - floor / 255f
        for (i in pixels.indices) {
            val p = pixels[i]
            val r = (p ushr 16) and 0xFF
            val g = (p ushr 8) and 0xFF
            val b = p and 0xFF
            val v = (r * 77 + g * 150 + b * 29) / 256f / 255f
            val wS = (1f - v) * (1f - v)
            val wM = 4f * v * (1f - v)
            val wH = v * v
            val sum = wS + wM + wH
            val dr = (shadows.r * wS + mids.r * wM + highs.r * wH) / sum * CAST_RANGE * a
            val dg = (shadows.g * wS + mids.g * wM + highs.g * wH) / sum * CAST_RANGE * a
            val db = (shadows.b * wS + mids.b * wM + highs.b * wH) / sum * CAST_RANGE * a
            // El lavado conserva el blanco y levanta el negro: en 255 el resultado sigue
            // siendo 255, que es lo que diferencia lavar de subir la exposicion.
            val nr = (r * keep + floor + dr).toInt().coerceIn(0, 255)
            val ng = (g * keep + floor + dg).toInt().coerceIn(0, 255)
            val nb = (b * keep + floor + db).toInt().coerceIn(0, 255)
            pixels[i] = (p and 0xFF000000.toInt()) or (nr shl 16) or (ng shl 8) or nb
        }
    }

    /**
     * Pelicula granulada (#56): respuesta de color de una emulsion + su grano.
     *
     * El grano va AL FINAL y no entre el color, que es donde lo dejaba la receta. En una
     * pelicula el grano es la propia emulsion: lo que se revela encima pasa por el, no
     * antes que el.
     */
    fun applyGrainyFilm(
        pixels: IntArray,
        w: Int,
        h: Int,
        strength: Float,
        grain: Float,
        style: String,
        grainAlone: Boolean = false
    ) {
        if (strength <= 0f && (!grainAlone || grain <= 0f)) return
        val sp = GrainyFilmStyle.spec(style)
        val t = strength.coerceIn(0f, 1f)
        val adj = ColorMath.Adjustments(
            contrast = (GrainyFilmStyle.BASE_CONTRAST * sp.contrast * t).coerceIn(-1f, 1f),
            saturation = (GrainyFilmStyle.BASE_SATURATION * sp.saturation * t).coerceIn(-1f, 1f)
        )
        ColorMath.applyInPlace(pixels, ColorMath.buildLuts(adj), adj.saturation)
        applyToneCast(pixels, sp.shadows, sp.mids, sp.highs, sp.fade, t)
        // Con grainAlone el grano no depende de la intensidad, como en Snapseed: a 0 "no
        // additional style is added, allowing only grain to be applied" (#399).
        val g = grain.coerceIn(0f, 1f) * (if (grainAlone) 1f else t)
        applyGrain(
            pixels, w, h, (g * sp.grainScale).coerceIn(0f, 1f), sp.grainSize,
            colour = sp.colourGrain, modulate = true
        )
    }

    /**
     * Retrolux (#57): camara barata completa, con sus defectos.
     *
     * El orden es el de la receta (color -> vineta -> grano) y despues los defectos,
     * que es donde van: un rozon esta en el carrete, encima de la imagen ya revelada,
     * y una fuga de luz entra por la tapa, no por el objetivo.
     */
    @Suppress("LongParameterList")
    fun applyRetrolux(
        pixels: IntArray,
        w: Int,
        h: Int,
        strength: Float,
        brightness: Float,
        saturation: Float,
        scratches: Float,
        leaks: Float,
        seed: Int,
        style: String,
        window: FrameWindow? = null,
        contrast: Float = 0f
    ) {
        if (strength <= 0f && brightness == 0f && saturation == 0f && contrast == 0f &&
            scratches <= 0f && leaks <= 0f
        ) return
        val sp = RetroluxStyle.spec(style)
        val t = strength.coerceIn(0f, 1f)
        val adj = ColorMath.Adjustments(
            exposureStops = brightness,
            contrast = (RetroluxStyle.BASE_CONTRAST * sp.contrast * t + contrast).coerceIn(-1f, 1f),
            temperature = (RetroluxStyle.BASE_TEMPERATURE * sp.temperature * t).coerceIn(-1f, 1f),
            saturation = (sp.saturation * t + saturation).coerceIn(-1f, 1f)
        )
        ColorMath.applyInPlace(pixels, ColorMath.buildLuts(adj), adj.saturation)
        applyToneCast(pixels, sp.shadows, sp.mids, sp.highs, sp.fade, t)
        applyVignette(
            pixels, w, h, (RetroluxStyle.BASE_VIGNETTE * sp.vignette * t).coerceIn(0f, 1f),
            0f, 0.5f, 0.5f, window
        )
        applyGrain(pixels, w, h, (RetroluxStyle.BASE_GRAIN * sp.grain * t).coerceIn(0f, 1f))
        // Los defectos no dependen de la intensidad del estilo, como en Snapseed: "Scratches
        // can apply even with a Style Strength value of 0", y lo mismo las fugas (#381).
        FilmDefects.applyScratches(pixels, w, h, scratches.coerceIn(0f, 1f), seed)
        FilmDefects.applyLightLeak(pixels, w, h, leaks.coerceIn(0f, 1f), seed, sp.leak)
    }

    /**
     * Grunge (#58): color de la receta + desenfoque + suciedad encima.
     *
     * El desenfoque va DEBAJO de la textura, no encima: la suciedad esta sobre la copia,
     * en otro plano, asi que difuminarla junto a la foto la convertiria en una nube y
     * dejaria de leerse como algo pegado al papel.
     */
    @Suppress("LongParameterList")
    fun applyGrunge(
        pixels: IntArray,
        w: Int,
        h: Int,
        strength: Float,
        brightness: Float,
        contrast: Float,
        texture: Float,
        blur: Float,
        seed: Int,
        style: String,
        saturation: Float = 0f,
        styleNumber: Int = 0
    ) {
        if (strength <= 0f && brightness == 0f && contrast == 0f && saturation == 0f && blur <= 0f) return
        // Con numero, el tinte y la tonalidad salen de la variacion numerada; sin el (0),
        // del estilo con nombre, que es el camino de las capas guardadas antes (#425).
        val sp = if (styleNumber in 1..1500) GrungeStyle.specFromNumber(styleNumber) else GrungeStyle.spec(style)
        val t = strength.coerceIn(0f, 1f)
        val adj = ColorMath.Adjustments(
            exposureStops = brightness,
            contrast = (GrungeStyle.BASE_CONTRAST * sp.contrast * t + contrast).coerceIn(-1f, 1f),
            saturation = (GrungeStyle.BASE_SATURATION * sp.saturation * t + saturation).coerceIn(-1f, 1f)
        )
        ColorMath.applyInPlace(pixels, ColorMath.buildLuts(adj), adj.saturation)
        applyToneCast(pixels, sp.shadows, sp.mids, sp.highs, sp.fade, t)
        // Minimo uno: si el radio se redondease a cero, subir el deslizador en una foto
        // pequena (o en la vista previa, que va reducida) no haria absolutamente nada.
        val b = blur.coerceIn(0f, 1f)
        val radius = if (b > 0f) max(1, (b * min(w, h) / 60f).toInt()) else 0
        if (radius > 0) {
            val soft = boxBlur(pixels, w, h, radius)
            soft.copyInto(pixels)
        }
        Textures.apply(pixels, w, h, texture.coerceIn(0f, 1f) * t, seed, sp.texture)
        applyGrain(pixels, w, h, (GrungeStyle.BASE_GRAIN * sp.grain * t).coerceIn(0f, 1f))
    }

    /**
     * Noir (#59): pelicula en blanco y negro, con su mezcla de canales y su curva.
     */
    @Suppress("LongParameterList")
    fun applyNoir(
        pixels: IntArray,
        w: Int,
        h: Int,
        strength: Float,
        brightness: Float,
        wash: Float,
        grain: Float,
        style: String
    ) {
        if (strength <= 0f) return
        val sp = NoirStyle.spec(style)
        val t = strength.coerceIn(0f, 1f)
        val wr = sp.weights[0]
        val wg = sp.weights[1]
        val wb = sp.weights[2]
        // La curva del estilo entra con la fuerza: a media fuerza, media curva.
        val toe = sp.toe * t
        val shoulder = sp.shoulder * t
        for (i in pixels.indices) {
            val p = pixels[i]
            val r = (p ushr 16) and 0xFF
            val g = (p ushr 8) and 0xFF
            val b = p and 0xFF
            val v = filmCurve((r * wr + g * wg + b * wb) / 255f, toe, shoulder)
            val grey = (v * 255f).toInt().coerceIn(0, 255)
            pixels[i] = (p and 0xFF000000.toInt()) or (grey shl 16) or (grey shl 8) or grey
        }
        val adj = ColorMath.Adjustments(
            exposureStops = brightness,
            contrast = (NoirStyle.BASE_CONTRAST * sp.contrast * t).coerceIn(-1f, 1f)
        )
        ColorMath.applyInPlace(pixels, ColorMath.buildLuts(adj), adj.saturation)
        applyWash(pixels, wash.coerceIn(0f, 1f) * t, sp.wash)
        applyGrain(pixels, w, h, grain.coerceIn(0f, 1f) * t)
    }

    /**
     * Curva de la pelicula: pie y hombro.
     *
     * El pie hunde las sombras sin tocar el blanco y el hombro frena las luces antes de
     * llegar a el. Es lo que separa una pelicula de otra cuando las dos ven el mismo
     * gris: el contraste a secas estira los dos extremos por igual.
     */
    fun filmCurve(v: Float, toe: Float, shoulder: Float): Float {
        var x = v.coerceIn(0f, 1f)
        if (toe > 0f) x = x.pow(1f + toe)
        if (shoulder > 0f) {
            // Acotado a un tercio: por encima la curva deja de ser monotona y dos grises
            // distintos acabarian en el mismo nivel.
            val s = shoulder.coerceIn(0f, 0.33f)
            x -= s * x * x * x
        }
        return x.coerceIn(0f, 1f)
    }

    /** Cuanto levanta el lavado a tope, en niveles. */
    private const val WASH_LIFT = 60f

    /** Cuanto vira el lavado a tope, en niveles. */
    private const val WASH_TINT = 45f

    /**
     * Lavado: un tinte PLANO sobre todo el fotograma.
     *
     * El mismo desplazamiento en cada pixel, que es lo que separa lavar una copia de
     * virar las sombras: al sumar igual en todas partes, el negro sube mucho en
     * proporcion y el blanco no puede subir, asi que el contraste baja solo.
     */
    fun applyWash(pixels: IntArray, amount: Float, tint: Cast) {
        val a = amount.coerceIn(0f, 1f)
        if (a <= 0f) return
        val mean = (tint.r + tint.g + tint.b) / 3f
        fun delta(c: Float): Int {
            val rel = if (mean <= 0.0001f) 1f else c / mean
            return (a * (WASH_LIFT + WASH_TINT * (rel - 1f))).toInt()
        }
        val dr = delta(tint.r)
        val dg = delta(tint.g)
        val db = delta(tint.b)
        for (i in pixels.indices) {
            val p = pixels[i]
            val r = (((p ushr 16) and 0xFF) + dr).coerceIn(0, 255)
            val g = (((p ushr 8) and 0xFF) + dg).coerceIn(0, 255)
            val b = ((p and 0xFF) + db).coerceIn(0, 255)
            pixels[i] = (p and 0xFF000000.toInt()) or (r shl 16) or (g shl 8) or b
        }
    }

    /**
     * Retrato (#66).
     *
     * El orden de la receta se respeta (estructura -> saturacion -> brillo) y lo nuevo
     * va detras: primero se alisa la piel, luego se aclaran los ojos y al final el foco.
     * Los ojos despues del alisado a proposito, porque el alisado es justo lo que se los
     * come si se deja suelto.
     */
    @Suppress("LongParameterList")
    fun applyPortrait(
        pixels: IntArray,
        w: Int,
        h: Int,
        strength: Float,
        smoothing: Float,
        eyes: Float,
        spotlight: Float,
        face: PortraitMath.Face,
        style: String,
        skinTone: String = PortraitStyle.SKIN_FROM_STYLE
    ) {
        if (strength <= 0f) return
        val sp = PortraitStyle.spec(style)
        val t = strength.coerceIn(0f, 1f)
        applyDetails(pixels, w, h, PortraitStyle.BASE_STRUCTURE * sp.structure * t, 0f)
        val adj = ColorMath.Adjustments(
            saturation = (PortraitStyle.BASE_SATURATION * sp.saturation * t).coerceIn(-1f, 1f)
        )
        ColorMath.applyInPlace(pixels, ColorMath.buildLuts(adj), adj.saturation)
        applyGlow(pixels, w, h, (PortraitStyle.BASE_GLOW * sp.glow * t).coerceIn(0f, 1f))
        PortraitMath.smoothSkin(pixels, w, h, smoothing.coerceIn(0f, 1f) * sp.smoothing * t, face)
        PortraitMath.tintSkin(pixels, w, h, t, face, PortraitStyle.skinCast(style, skinTone))
        PortraitMath.clarifyEyes(pixels, w, h, eyes.coerceIn(0f, 1f) * t, face)
        PortraitMath.spotlight(
            pixels, w, h,
            ((spotlight.coerceIn(0f, 1f) + sp.spotlight * 0.35f) * t).coerceIn(0f, 1f), face
        )
    }

    /** v' = v + amount * (v - blur(v)); conserva el alpha. */
    private fun unsharp(pixels: IntArray, blurred: IntArray, w: Int, h: Int, amount: Float) {
        for (i in pixels.indices) {
            val p = pixels[i]
            val b = blurred[i]
            val r = (p ushr 16) and 0xFF
            val g = (p ushr 8) and 0xFF
            val bl = p and 0xFF
            val br = (b ushr 16) and 0xFF
            val bg = (b ushr 8) and 0xFF
            val bb = b and 0xFF
            val nr = (r + amount * (r - br)).toInt().coerceIn(0, 255)
            val ng = (g + amount * (g - bg)).toInt().coerceIn(0, 255)
            val nb = (bl + amount * (bl - bb)).toInt().coerceIn(0, 255)
            pixels[i] = (p and 0xFF000000.toInt()) or (nr shl 16) or (ng shl 8) or nb
        }
    }

    /**
     * HDR-scape: refuerzo del contraste local (diferencia con un blur grande) + ligera
     * subida de sombras. strength 0..1.
     */
    fun applyHdr(
        pixels: IntArray,
        w: Int,
        h: Int,
        strength: Float,
        brightness: Float = 0f,
        saturation: Float = 0f,
        smoothing: Float = 0f,
        style: String = HdrStyle.DEFAULT
    ) {
        if (strength <= 0f) return
        val spec = HdrStyle.spec(style)
        val radius = max(2, (min(w, h) / 15f * spec.radiusScale).toInt())
        val blurred = boxBlur(pixels, w, h, radius)
        // El suavizado parte el refuerzo en dos bandas y baja SOLO la fina.
        //
        // Agrandar el radio no sirve: medido sobre un damero de 1 px, pasar de radio 3 a
        // radio 12 dejaba la energia de alta frecuencia igual (86,1 contra 86,3), porque
        // a partir de un radio pequeno el difuminado ya se ha comido el detalle entero y
        // la diferencia conserva su amplitud completa. Lo que hay que atenuar es la banda,
        // no la escala a la que se mide.
        val smooth = smoothing.coerceIn(0f, 1f)
        val fineBlur = if (smooth > 0f) boxBlur(pixels, w, h, max(1, radius / HDR_FINE_DIV)) else null
        val fineGain = 1f - smooth
        val k = 0.6f * spec.gainScale
        val lightShift = brightness * HDR_BRIGHTNESS_RANGE * 255f
        val satMul = 1f + saturation
        val useSat = abs(satMul - 1f) > 1e-4f
        for (i in pixels.indices) {
            val p = pixels[i]
            val b = blurred[i]
            var r = (p ushr 16) and 0xFF
            var g = (p ushr 8) and 0xFF
            var bl = p and 0xFF
            val br = (b ushr 16) and 0xFF
            val bg = (b ushr 8) and 0xFF
            val bb = b and 0xFF
            if (fineBlur == null) {
                // Sin suavizado es la banda unica de siempre: fina + masas sumadas.
                r = (r + strength * k * (r - br)).toInt().coerceIn(0, 255)
                g = (g + strength * k * (g - bg)).toInt().coerceIn(0, 255)
                bl = (bl + strength * k * (bl - bb)).toInt().coerceIn(0, 255)
            } else {
                val f = fineBlur[i]
                val fr = (f ushr 16) and 0xFF
                val fg = (f ushr 8) and 0xFF
                val fb = f and 0xFF
                // detalle = pixel - difuminado corto; masas = difuminado corto - largo.
                // Sumadas dan exactamente (pixel - difuminado largo), que es la banda
                // unica, asi que con suavizado 0 el render no se mueve ni un nivel.
                r = (r + strength * k * ((fr - br) + (r - fr) * fineGain)).toInt().coerceIn(0, 255)
                g = (g + strength * k * ((fg - bg) + (g - fg) * fineGain)).toInt().coerceIn(0, 255)
                bl = (bl + strength * k * ((fb - bb) + (bl - fb) * fineGain)).toInt().coerceIn(0, 255)
            }
            // subida de sombras leve: mas en las zonas oscuras
            val luma = (r * 54 + g * 183 + bl * 19) / 256
            val lift = strength * 0.10f * spec.liftScale * (1f - luma / 255f) * 255f
            var rf = r + lift + lightShift
            var gf = g + lift + lightShift
            var bf = bl + lift + lightShift
            if (useSat) {
                // La saturacion del HDR va DESPUES del refuerzo local: el tono mapeado es
                // el que hay que saturar, no el de partida.
                val y = 0.2126f * rf + 0.7152f * gf + 0.0722f * bf
                rf = y + (rf - y) * satMul
                gf = y + (gf - y) * satMul
                bf = y + (bf - y) * satMul
            }
            pixels[i] = (p and 0xFF000000.toInt()) or
                (rf.toInt().coerceIn(0, 255) shl 16) or
                (gf.toInt().coerceIn(0, 255) shl 8) or
                bf.toInt().coerceIn(0, 255)
        }
    }

    /** Cuanto puede desplazar el brillo del HDR, en fraccion del rango. */
    const val HDR_BRIGHTNESS_RANGE = 0.30f

    /** Divisor del radio largo que da el radio con el que se separa el detalle fino. */
    const val HDR_FINE_DIV = 4

    /** Grano determinista: ruido de hash entero sobre la luminancia. strength 0..1. */
    /**
     * @param modulate grano de pelicula en vez de ruido parejo (#56): la cantidad de
     *   grano depende de lo expuesto que este el pixel. Apagado por defecto, que es
     *   como lo quiere la herramienta Grano.
     */
    fun applyGrain(
        pixels: IntArray,
        w: Int,
        h: Int,
        strength: Float,
        size: Float = 0f,
        colour: Boolean = false,
        modulate: Boolean = false
    ) {
        if (strength <= 0f) return
        val amplitude = 60f
        // El tamano es el lado del grumo: el ruido se muestrea en una rejilla mas gruesa,
        // que es lo que separa un grano fino de pelicula de uno de 400 ISO. En pixeles de
        // ESTA imagen, para que el grumo ocupe lo mismo en la pantalla y en el fichero.
        val block = grainBlock(size, w, h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val i = y * w + x
                val p = pixels[i]
                val r = (p ushr 16) and 0xFF
                val g = (p ushr 8) and 0xFF
                val bl = p and 0xFF
                val gx = x / block
                val gy = y / block
                val gain = if (modulate) {
                    filmGrainWeight((r * 77 + g * 150 + bl * 29) / 256f / 255f)
                } else {
                    1f
                }
                if (colour) {
                    // Un hash por canal: el grano deja de ser una sombra gris y pasa a
                    // ser moteado de color, como una emulsion en color revelada forzada.
                    val nr = (r + (hashNoise(gx, gy, 0) * strength * gain * amplitude).toInt()).coerceIn(0, 255)
                    val ng = (g + (hashNoise(gx, gy, 1) * strength * gain * amplitude).toInt()).coerceIn(0, 255)
                    val nb = (bl + (hashNoise(gx, gy, 2) * strength * gain * amplitude).toInt()).coerceIn(0, 255)
                    pixels[i] = (p and 0xFF000000.toInt()) or (nr shl 16) or (ng shl 8) or nb
                } else {
                    val luma = (r * 54 + g * 183 + bl * 19) / 256
                    val n = hashNoise(gx, gy, 0)
                    val delta = (n * strength * gain * amplitude).toInt()
                    val nl = (luma + delta).coerceIn(0, 255)
                    val diff = nl - luma
                    val nr = (r + diff).coerceIn(0, 255)
                    val ng = (g + diff).coerceIn(0, 255)
                    val nb = (bl + diff).coerceIn(0, 255)
                    pixels[i] = (p and 0xFF000000.toInt()) or (nr shl 16) or (ng shl 8) or nb
                }
            }
        }
    }

    /** Donde tiene el grano de pelicula su maximo, en luminancia 0..1. */
    private const val GRAIN_PEAK = 0.45f

    /**
     * Cuanto grano le toca a un pixel segun lo expuesto que este (#56).
     *
     * El ruido parejo delata que es digital: en una pelicula el grano es plata
     * revelada, asi que no hay nada que granular donde no se expuso (el negro) ni donde
     * se expuso del todo (una luz quemada), y el maximo cae algo por debajo del medio.
     * La caida hacia el blanco es mas rapida que hacia el negro porque una alta luz
     * quemada se queda lisa de golpe, mientras que una sombra densa todavia conserva
     * algo de estructura.
     */
    fun filmGrainWeight(v: Float): Float {
        val x = v.coerceIn(0f, 1f)
        return if (x <= GRAIN_PEAK) {
            (x / GRAIN_PEAK).pow(0.75f)
        } else {
            ((1f - x) / (1f - GRAIN_PEAK)).pow(1.5f)
        }
    }

    /**
     * Lado largo contra el que se miden los efectos que se cuentan en pixeles (#123, #124).
     *
     * El grano y el enfoque tienen un tamano propio: el grumo de una pelicula de 400 ISO,
     * el ancho del filo que realza el enfoque. Escrito en pixeles pelados, ese tamano deja
     * de significar lo mismo en cuanto cambia la resolucion, y la app renderiza la misma
     * foto a tres tamanos: la vista previa a 1440 de lado largo como mucho, la miniatura de
     * la biblioteca a 220 y el fichero al tamano de la foto (#160). El mismo ajuste salia distinto en cada
     * uno, asi que lo que se juzgaba en pantalla no era lo que se guardaba.
     *
     * La referencia es el tope de la vista previa porque el valor que el usuario eligio lo
     * eligio mirandola. Medido ahi, el resto se deduce.
     */
    const val REFERENCE_SIDE = 1440f

    /**
     * Un tamano en pixeles medido sobre [REFERENCE_SIDE], llevado a la imagen que toque.
     *
     * El suelo de un pixel no es un detalle: por debajo de la referencia el tamano ideal
     * baja de la unidad y no hay rejilla mas fina que el pixel, asi que una miniatura de 220
     * sigue saliendo mas marcada de la cuenta. A ese tamano es inevitable, y una miniatura
     * ni se exporta ni se juzga a tamano completo.
     */
    fun scaledToImage(w: Int, h: Int, atReference: Float): Int =
        max(1, (atReference * max(w, h) / REFERENCE_SIDE).roundToInt())

    /**
     * Lado del grumo de grano en pixeles para un tamano 0..1 sobre una imagen de w x h.
     *
     * El salto por escalones es el de siempre, para que a la resolucion de referencia el
     * grumo salga con el mismo numero de pixeles que antes de #123: lo que cambia no es lo
     * que se ve en la vista previa, sino que el fichero por fin se le parezca.
     */
    fun grainBlock(size: Float, w: Int, h: Int): Int =
        scaledToImage(w, h, (1 + (size.coerceIn(0f, 1f) * GRAIN_MAX_BLOCK).toInt()).toFloat())

    /** Grumo maximo que puede pedir el tamano a la resolucion de referencia, menos uno. */
    const val GRAIN_MAX_BLOCK = 5f

    /** Hash entero determinista (x, y, canal) -> ruido -1..1 con semilla fija. */
    private fun hashNoise(x: Int, y: Int, channel: Int): Float {
        var h = x * 374761393 + y * 668265263 + channel * 2147483647 + GRAIN_SEED
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        val u = (h and 0x7FFFFFFF).toDouble() / 2147483647.0
        return (u * 2.0 - 1.0).toFloat()
    }

    private const val GRAIN_SEED = 0x1a2b3c4d

    /**
     * Brillo glamuroso (glamour glow): screen-blend con una copia difuminada,
     * mezclado por strength. v' = 255 - (255-v)*(255-blur(v))/255.
     */
    fun applyGlow(
        pixels: IntArray,
        w: Int,
        h: Int,
        strength: Float,
        saturation: Float = 0f,
        warmth: Float = 0f,
        style: String = GlowStyle.DEFAULT
    ) {
        if (strength <= 0f) return
        val spec = GlowStyle.spec(style)
        val radius = max(2, (min(w, h) / 25f * spec.radiusScale).toInt())
        val blurred = boxBlur(pixels, w, h, radius)
        val satMul = 1f + saturation
        val useSat = abs(satMul - 1f) > 1e-4f
        // El calor se aplica al resultado entero, no solo al halo: un retrato glamuroso
        // se calienta en la copia, no solo en las luces.
        val warmR = 1f + warmth * GLOW_WARMTH_RANGE
        val warmB = 1f - warmth * GLOW_WARMTH_RANGE
        val useWarm = abs(warmth) > 1e-4f
        for (i in pixels.indices) {
            val p = pixels[i]
            val b = blurred[i]
            val r = (p ushr 16) and 0xFF
            val g = (p ushr 8) and 0xFF
            val bl = p and 0xFF
            // El tinte del estilo va sobre la capa difuminada ANTES de mezclar: asi tine
            // el halo y deja en paz lo que ya estaba nitido.
            val br = (((b ushr 16) and 0xFF) * spec.tintR).toInt().coerceIn(0, 255)
            val bg = (b ushr 8) and 0xFF
            val bb = ((b and 0xFF) * spec.tintB).toInt().coerceIn(0, 255)
            val sr = 255 - (255 - r) * (255 - br) / 255
            val sg = 255 - (255 - g) * (255 - bg) / 255
            val sb = 255 - (255 - bl) * (255 - bb) / 255
            var rf = r + (sr - r) * strength
            var gf = g + (sg - g) * strength
            var bf = bl + (sb - bl) * strength
            if (useSat) {
                val y = 0.2126f * rf + 0.7152f * gf + 0.0722f * bf
                rf = y + (rf - y) * satMul
                gf = y + (gf - y) * satMul
                bf = y + (bf - y) * satMul
            }
            if (useWarm) {
                rf *= warmR
                bf *= warmB
            }
            pixels[i] = (p and 0xFF000000.toInt()) or
                (rf.toInt().coerceIn(0, 255) shl 16) or
                (gf.toInt().coerceIn(0, 255) shl 8) or
                bf.toInt().coerceIn(0, 255)
        }
    }

    /** Cuanto mueve el calor del brillo glamuroso los canales rojo y azul. */
    const val GLOW_WARMTH_RANGE = 0.25f

    /**
     * Desenfoque de lente: una zona nitida con la forma elegida y desenfoque creciente
     * alrededor.
     *
     * Con [radius] 0 y [transition] 1 la caida es la rampa lineal que habia antes de #40,
     * sin zona nitida, asi que una sesion guardada entonces se revela igual.
     */
    fun applyLensBlur(
        pixels: IntArray,
        w: Int,
        h: Int,
        strength: Float,
        shape: String = BlurShape.CIRCULAR,
        centerX: Float = 0.5f,
        centerY: Float = 0.5f,
        radius: Float = 0f,
        transition: Float = 1f,
        angleDeg: Float = 0f,
        vignette: Float = 0f,
        window: FrameWindow? = null,
        highlightShape: String = HighlightShape.NONE
    ) {
        if (strength <= 0f) {
            if (vignette > 0f) applyVignette(pixels, w, h, vignette, 0f, centerX, centerY, window)
            return
        }
        // Igual que la vineta: el centro en coordenadas del lienzo, que es donde lo puso el
        // dedo, y la transicion medida contra el encuadre.
        val win = window ?: FrameWindow.whole(w, h)
        val cx = win.canvasX(centerX)
        val cy = win.canvasY(centerY)
        // Con el centro movido se normaliza contra la esquina mas lejana del encuadre, para
        // que la transicion acabe de cubrirlo y no deje una banda sin desenfocar.
        val maxDist = sqrt(
            max(cx - win.left, win.right - cx).let { it * it } +
                max(cy - win.top, win.bottom - cy).let { it * it }
        )
        if (maxDist <= 0f) return
        val rad = Math.toRadians(angleDeg.toDouble())
        val cos = kotlin.math.cos(rad).toFloat()
        val sin = kotlin.math.sin(rad).toFloat()
        val maxR = max(2, min(w, h) / 12)
        val levels = 4
        // Con forma de brillos los niveles son bokeh (#393); sin ella, la caja de siempre.
        val bokeh = if (highlightShape == HighlightShape.NONE) null else BokehMath.levels(
            pixels, w, h, IntArray(levels) { max(1, maxR * (it + 1) / levels) }, highlightShape
        )
        val blurs = Array(levels + 1) { k ->
            if (k == 0) pixels.copyOf() else bokeh?.get(k - 1) ?: boxBlur(pixels, w, h, max(1, maxR * k / levels))
        }
        val step = maxR.toFloat() / levels
        for (y in 0 until h) {
            for (x in 0 until w) {
                val dx = x - cx
                val dy = y - cy
                val d = shapeDistance(dx, dy, cos, sin, shape) / maxDist
                val r = strength * maxR * blurProfile(d, radius, transition)
                val kf = (r / step).coerceIn(0f, levels.toFloat())
                val k0 = kf.toInt()
                val k1 = min(k0 + 1, levels)
                val frac = kf - k0
                val i = y * w + x
                val p = pixels[i]
                val b0 = blurs[k0][i]
                val b1 = blurs[k1][i]
                val r0 = (b0 ushr 16) and 0xFF
                val g0 = (b0 ushr 8) and 0xFF
                val b0c = b0 and 0xFF
                val r1 = (b1 ushr 16) and 0xFF
                val g1 = (b1 ushr 8) and 0xFF
                val b1c = b1 and 0xFF
                val nr = (r0 + (r1 - r0) * frac).toInt().coerceIn(0, 255)
                val ng = (g0 + (g1 - g0) * frac).toInt().coerceIn(0, 255)
                val nb = (b0c + (b1c - b0c) * frac).toInt().coerceIn(0, 255)
                pixels[i] = (p and 0xFF000000.toInt()) or (nr shl 16) or (ng shl 8) or nb
            }
        }
        // La vineta del desenfoque va DESPUES: oscurecer antes y difuminar luego
        // emborronaria el propio oscurecido y el borde dejaria de verse limpio.
        if (vignette > 0f) applyVignette(pixels, w, h, vignette, 0f, centerX, centerY, window)
    }

    /**
     * Distancia a la zona nitida segun la forma, en pixeles y sin normalizar.
     *
     * La lineal mide solo la distancia PERPENDICULAR a la banda, asi que a lo largo de
     * ella todo queda nitido hasta el borde del marco: es el plano inclinado de una
     * basculante, no un circulo estirado.
     */
    fun shapeDistance(dx: Float, dy: Float, cos: Float, sin: Float, shape: String): Float {
        val u = dx * cos + dy * sin
        val v = -dx * sin + dy * cos
        return when (shape) {
            BlurShape.LINEAR -> abs(v)
            BlurShape.ELLIPTICAL -> sqrt((u / BlurShape.ELLIPSE_ASPECT).let { it * it } + v * v)
            else -> sqrt(u * u + v * v)
        }
    }

    /**
     * Cuanto desenfoque toca a una distancia normalizada: 0 dentro de la zona nitida y 1
     * pasada la transicion.
     *
     * La rampa es lineal a proposito. Con radio 0 y transicion 1 sale la identidad, que
     * es exactamente la formula anterior a #40.
     */
    fun blurProfile(d: Float, radius: Float, transition: Float): Float {
        val width = max(transition, 1e-3f)
        return ((d - radius) / width).coerceIn(0f, 1f)
    }

    /**
     * Doble exposicion: mezcla overlay (dimensiones ow x oh, cualquier aspecto) sobre
     * pixels (w x h) in situ, con cover + transformacion de la 2a capa
     * (escala, rotacion en grados y offset normalizado al marco).
     * blend en {normal, screen, multiply, lighten, darken, add, subtract, overlay}; opacity 0..1.
     */
    fun applyDoubleExpo(
        pixels: IntArray,
        overlay: IntArray,
        ow: Int,
        oh: Int,
        w: Int,
        h: Int,
        blend: String,
        opacity: Float,
        scale: Float = 1f,
        rotationDeg: Float = 0f,
        offsetX: Float = 0f,
        offsetY: Float = 0f,
        window: FrameWindow? = null
    ) {
        if (opacity <= 0f) return
        // El marco de la 2a foto es el ENCUADRE, no el lienzo entero (#282).
        //
        // Es la misma regla que la vineta, el desenfoque, Retrolux, el marco y el texto: una
        // capa con centro y tamano propios se mide contra el trozo que sobrevive al recorte,
        // que es lo que ve quien mira la foto. Medida contra el lienzo, la 2a foto se
        // centraba donde el recorte ya no estaba: con un recorte cuadrado a un lado de una
        // foto de 1200x800, el circulo del centro de la 2a foto caia a 745 px en pantalla en
        // vez de a 540, el centro de lo que se veia. Con un recorte mas cerrado se iba fuera
        // del encuadre entero.
        //
        // Fuera de la ventana no se toca nada: eso se va a recortar de todas formas, y la
        // previa solo dibuja la ventana.
        val win = window ?: FrameWindow.whole(w, h)
        val fw = win.width
        val fh = win.height
        // Cuanto de la 2a foto entra en el marco, en pixeles suyos por pixel de marco.
        //
        // Con el MAYOR de los dos cocientes el marco pedia un rectangulo MAS GRANDE que la
        // propia foto, asi que la foto entera cabia dentro y todo lo de alrededor se
        // muestreaba fuera de rango: el muestreo lo recorta al borde, o sea que la ultima
        // fila o columna de la 2a foto se embadurnaba por el resto del marco (#279). Con
        // una foto de 400x1200 en un marco de 996x664 la foto ocupaba 222 px de 996 y el
        // 78% restante era su columna del borde estirada.
        //
        // Con el MENOR, el marco pide el recorte centrado mas grande que cabe en la 2a
        // foto y la llena entera, que es cubrir. Cuando las dos fotos tienen la misma
        // proporcion los dos cocientes son el mismo numero y no cambia nada.
        val cover = minOf(ow.toFloat() / fw, oh.toFloat() / fh)
        val covX = (ow - fw * cover) / 2f
        val covY = (oh - fh * cover) / 2f
        val rad = Math.toRadians(-rotationDeg.toDouble()).toFloat()
        val cos = kotlin.math.cos(rad)
        val sin = kotlin.math.sin(rad)
        val invScale = 1f / scale.coerceIn(0.1f, 5f)
        for (y in win.top until win.bottom) {
            val v = (y - win.top + 0.5f) / fh - 0.5f
            var i = y * w + win.left
            for (x in win.left until win.right) {
                val u = (x - win.left + 0.5f) / fw - 0.5f
                // transformacion inversa del punto destino
                val tx = (u - offsetX) * invScale
                val ty = (v - offsetY) * invScale
                val rx = tx * cos - ty * sin
                val ry = tx * sin + ty * cos
                val oxF = (rx + 0.5f) * fw * cover + covX
                val oyF = (ry + 0.5f) * fh * cover + covY
                // Donde la capa no llega, la foto de abajo se queda como esta (#283).
                //
                // Los tres mandos del panel la sacan del marco a proposito: la escala baja
                // hasta 0.5, la rotacion llega a 45 grados y se puede arrastrar medio marco.
                // Antes el muestreo recortaba las coordenadas al borde de la 2a foto, asi que
                // el hueco que dejaba se llenaba con su ultima fila o columna repetida: con
                // la escala a 0.5 los dos lados solos ocupaban 341.296 px de 661.344.
                //
                // A escala 1 esto no cambia nada: `cover` pide el recorte centrado mas grande
                // que cabe en la 2a foto, asi que todos los puntos del marco caen dentro de
                // ella y la guarda no descarta ninguno (#279, #280).
                // El limite es el BORDE de la 2a foto, no el centro de su ultimo pixel: el
                // muestreo bilineal ya trata ese medio pixel de los lados clavando el del
                // borde, que es lo correcto dentro de la imagen. Con `ow - 0.5f` se perdia
                // justo la ultima columna del marco cuando las proporciones no coinciden,
                // porque el recorte de `cover` la deja en 399.8 de 400.
                if (oxF < 0f || oxF > ow || oyF < 0f || oyF > oh) {
                    i++
                    continue
                }
                val o = PerspectiveMath.sampleBilinear(overlay, ow, oh, oxF / ow, oyF / oh)
                val p = pixels[i]
                val r = BlendModes.mix((p ushr 16) and 0xFF, (o ushr 16) and 0xFF, blend, opacity)
                val g = BlendModes.mix((p ushr 8) and 0xFF, (o ushr 8) and 0xFF, blend, opacity)
                val b = BlendModes.mix(p and 0xFF, o and 0xFF, blend, opacity)
                pixels[i] = (p and 0xFF000000.toInt()) or (r shl 16) or (g shl 8) or b
                i++
            }
        }
    }
}

/** Modos de mezcla por canal (0..255) para doble exposicion, testables de forma exacta. */
object BlendModes {
    fun channel(a: Int, b: Int, mode: String): Int = when (mode) {
        "screen" -> 255 - (255 - a) * (255 - b) / 255
        "multiply" -> a * b / 255
        "lighten" -> maxOf(a, b)
        "darken" -> minOf(a, b)
        "add" -> minOf(255, a + b)
        "subtract" -> maxOf(0, a - b)
        "overlay" -> if (a < 128) 2 * a * b / 255 else 255 - 2 * (255 - a) * (255 - b) / 255
        else -> b // normal (default en Snapseed)
    }

    fun mix(a: Int, b: Int, mode: String, opacity: Float): Int {
        val blended = channel(a, b, mode)
        return (a + (blended - a) * opacity).toInt().coerceIn(0, 255)
    }
}

/**
 * Pesos de filtro B/N: el cristal de color que se enroscaba en el objetivo.
 *
 * El filtro decide COMO se vuelve gris cada color, y eso no lo deshace ninguna curva
 * de despues: una vez que el rojo y el verde han caido en el mismo gris, ya no hay
 * nada que los separe. Por eso es una fila aparte de los preajustes de [BnwStyle],
 * que solo mueven el gris ya hecho.
 */
object BnwFilters {
    val NEUTRAL = floatArrayOf(0.299f, 0.587f, 0.114f)
    val RED = floatArrayOf(0.60f, 0.35f, 0.05f)
    /** El de retrato: hunde el cielo como el rojo pero sin dejar la piel de tiza. */
    val ORANGE = floatArrayOf(0.52f, 0.41f, 0.07f)
    val YELLOW = floatArrayOf(0.45f, 0.45f, 0.10f)
    val GREEN = floatArrayOf(0.30f, 0.50f, 0.20f)
    val BLUE = floatArrayOf(0.15f, 0.25f, 0.60f)

    fun byName(name: String): FloatArray = when (name) {
        "red" -> RED
        "orange" -> ORANGE
        "yellow" -> YELLOW
        "green" -> GREEN
        "blue" -> BLUE
        else -> NEUTRAL
    }
}

/**
 * Convierte el marco a blanco y negro con los pesos del filtro elegido y, despues,
 * aplica el brillo, el contraste y el grano propios de la herramienta.
 *
 * El orden importa: brillo y contraste van SOBRE el gris, no sobre el color de
 * partida, porque en una copia en papel el filtro va en la camara y el revelado
 * despues. Si se hicieran antes serian los de Ajustar, que ya existen aparte.
 */
fun applyBnw(
    pixels: IntArray,
    filter: String,
    brightness: Float = 0f,
    contrast: Float = 0f,
    grain: Float = 0f,
    w: Int = 0,
    h: Int = 0
) {
    val wts = BnwFilters.byName(filter)
    val wr = wts[0]
    val wg = wts[1]
    val wb = wts[2]
    val lift = brightness * BNW_BRIGHTNESS_RANGE
    val contrastMul = 1f + contrast
    val plain = brightness == 0f && contrast == 0f
    for (i in pixels.indices) {
        val p = pixels[i]
        val r = (p shr 16) and 0xFF
        val g = (p shr 8) and 0xFF
        val b = p and 0xFF
        var v = (r * wr + g * wg + b * wb) / 255f
        if (!plain) {
            v += lift
            v = (v - 0.5f) * contrastMul + 0.5f
        }
        val gray = (v * 255f).toInt().coerceIn(0, 255)
        pixels[i] = (p and 0xFF000000.toInt()) or (gray shl 16) or (gray shl 8) or gray
    }
    if (grain > 0f && w > 0 && h > 0) {
        FrameMath.applyGrain(pixels, w, h, grain)
    }
}

/** Cuanto sube o baja el nivel el brillo del blanco y negro al maximo, en 0..1. */
const val BNW_BRIGHTNESS_RANGE = 0.35f

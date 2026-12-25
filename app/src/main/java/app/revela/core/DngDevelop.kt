package app.revela.core

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.pow

/**
 * Revelado neutral de un DNG (#429, fase 1): normaliza, aplica GainMap y balance de
 * blancos, desmosaica (o reduce a mitad), convierte el color de la camara a sRGB y
 * aplica la curva base y la gamma sRGB, a 8 bits ARGB.
 *
 * Todo en [Double]/[Float] puro, sin tipos de Android, para poder probarse en la JVM.
 * Las filas salen hacia [sink] una a una, y el decodificador nunca guarda la imagen
 * completa en memoria.
 */
internal object DngDevelop {

    /** Enganche de la fase 2 para los controles lineales; null es el revelado neutro. */
    fun interface LinearHook {
        /** Recibe una fila de pixeles como floats sRGB lineales intercalados (r,g,b). */
        fun apply(rgb: FloatArray, pixels: Int)
    }

    /**
     * Revela [info] a un sumidero de filas ARGB. [half] da la salida de pantalla (la
     * mitad de lado). Devuelve false si los datos salen corruptos a mitad de camino.
     */
    fun develop(
        src: Tiff.ByteSource,
        info: DngRaw.Info,
        half: Boolean,
        sink: (y: Int, argb: IntArray) -> Unit,
        linear: LinearHook? = null
    ): Boolean = developReference(src, info, half, reference = false, sink, linear)

    /**
     * Como [develop], pero en modo referencia para la comparacion con LibRaw: sin
     * GainMap, sin BaselineExposure y sin el hombro de la curva.
     */
    internal fun developReference(
        src: Tiff.ByteSource,
        info: DngRaw.Info,
        half: Boolean,
        reference: Boolean,
        sink: (y: Int, argb: IntArray) -> Unit,
        linear: LinearHook? = null
    ): Boolean = try {
        val matrices = colorMatrices(info) ?: return false
        val wb = matrices.wb
        val m = matrices.matrix
        val exposure = if (reference) 0.0 else info.baselineExposure
        val exposureMul = 2.0.pow(exposure)
        val w = 2.0.pow(max(exposure, 0.0))
        val lut = buildLut(w, tone = !reference)
        if (info.linearRaw) {
            developLinearRaw(src, info, half, reference, wb, m, exposureMul, w, lut, sink, linear)
        } else {
            developCfa(src, info, half, reference, wb, m, exposureMul, w, lut, sink, linear)
        }
        true
    } catch (e: DngRaw.NotDecodable) {
        false
    } catch (e: LosslessJpeg.NotDecodable) {
        false
    } catch (e: IndexOutOfBoundsException) {
        false
    }

    /** Multiplicadores de balance de blancos a partir de AsShotNeutral. */
    internal fun wbMultipliers(asn: DoubleArray): DoubleArray {
        val minInv = minOf(1.0 / asn[0], 1.0 / asn[1], 1.0 / asn[2])
        return doubleArrayOf(
            (1.0 / asn[0]) / minInv,
            (1.0 / asn[1]) / minInv,
            (1.0 / asn[2]) / minInv
        )
    }

    internal data class ColorMatrices(val wb: DoubleArray, val matrix: DoubleArray)

    /** Multiplicadores de WB y matriz camara -> sRGB lineal, o null si es singular. */
    internal fun colorMatrices(info: DngRaw.Info): ColorMatrices? {
        val asn = info.asShotNeutral
        val wb = wbMultipliers(asn)
        val cm2 = info.colorMatrix2
        val t1 = tempOf(info.calibrationIlluminant1)
        val t2 = tempOf(info.calibrationIlluminant2)
        val interpolate = cm2 != null && t1 != null && t2 != null && t1 != t2

        var xy = doubleArrayOf(0.3457, 0.3585) // D50
        var g = 0.0
        for (iter in 0 until 30) {
            val t = cct(xy[0], xy[1])
            // weight() es el peso de la matriz 1 (spec DNG), y lerp9(m1, m2, g) da m2 con
            // g = 1: g tiene que ser el peso de la matriz 2 (#431).
            g = if (interpolate) 1.0 - weight(t, t1!!, t2!!) else 0.0
            val inv = inverse3(xyzToCamera(info, g)) ?: return null
            val xyz = mulVec3(inv, asn)
            val sum = xyz[0] + xyz[1] + xyz[2]
            if (!sum.isFinite() || sum <= 0.0) return null
            val nx = xyz[0] / sum
            val ny = xyz[1] / sum
            if (abs(nx - xy[0]) < 1e-7 && abs(ny - xy[1]) < 1e-7) {
                xy = doubleArrayOf(nx, ny)
                break
            }
            xy = doubleArrayOf(nx, ny)
        }

        val cameraToPcs = if (info.forwardMatrix1 != null) {
            forwardPath(info, g, asn) ?: return null
        } else {
            bradfordPath(info, g, xy) ?: return null
        }

        val m = mul3(XYZ_D50_TO_SRGB, mul3(cameraToPcs, diag3(asn)))
        for (i in 0 until 3) {
            val s = m[i * 3] + m[i * 3 + 1] + m[i * 3 + 2]
            if (abs(s) < 1e-12) return null
            m[i * 3] /= s
            m[i * 3 + 1] /= s
            m[i * 3 + 2] /= s
        }
        return ColorMatrices(wb, m)
    }

    /** Temperatura correlacionada de color (McCamy) a partir de cromaticidad xy. */
    internal fun cct(x: Double, y: Double): Double {
        val n = (x - 0.3320) / (y - 0.1858)
        return -449.0 * n * n * n + 3525.0 * n * n - 6823.3 * n + 5520.33
    }

    internal fun weight(t: Double, t1: Double, t2: Double): Double {
        val g = (1.0 / t - 1.0 / t2) / (1.0 / t1 - 1.0 / t2)
        return g.coerceIn(0.0, 1.0)
    }

    private fun tempOf(lightSource: Int): Double? = when (lightSource) {
        1, 4, 9 -> 5500.0
        2 -> 4150.0
        3 -> 2850.0
        10 -> 6500.0
        11 -> 7500.0
        12 -> 6430.0
        13 -> 5000.0
        14 -> 4150.0
        15 -> 3450.0
        17 -> 2856.0
        18 -> 4874.0
        19 -> 6774.0
        20 -> 5503.0
        21 -> 6504.0
        22 -> 7504.0
        23 -> 5003.0
        24 -> 3200.0
        else -> null
    }

    private fun xyzToCamera(info: DngRaw.Info, g: Double): DoubleArray {
        val cm = if (info.colorMatrix2 != null) {
            lerp9(info.colorMatrix1, info.colorMatrix2, g)
        } else {
            info.colorMatrix1
        }
        val cc = when {
            info.cameraCalibration1 != null && info.cameraCalibration2 != null ->
                lerp9(info.cameraCalibration1, info.cameraCalibration2, g)
            info.cameraCalibration1 != null -> info.cameraCalibration1
            else -> IDENTITY9
        }
        val ab = diag3(info.analogBalance)
        return mul3(ab, mul3(cc, cm))
    }

    private fun bradfordPath(info: DngRaw.Info, g: Double, xy: DoubleArray): DoubleArray? {
        val inv = inverse3(xyzToCamera(info, g)) ?: return null
        return mul3(bradford(xy, D50_XY), inv)
    }

    private fun forwardPath(info: DngRaw.Info, g: Double, asn: DoubleArray): DoubleArray? {
        val fm = when {
            info.forwardMatrix1 != null && info.forwardMatrix2 != null ->
                lerp9(info.forwardMatrix1, info.forwardMatrix2, g)
            info.forwardMatrix1 != null -> info.forwardMatrix1
            else -> return null
        }
        val cc = when {
            info.cameraCalibration1 != null && info.cameraCalibration2 != null ->
                lerp9(info.cameraCalibration1, info.cameraCalibration2, g)
            info.cameraCalibration1 != null -> info.cameraCalibration1
            else -> IDENTITY9
        }
        val ab = diag3(info.analogBalance)
        val abcc = mul3(ab, cc)
        val inv = inverse3(abcc) ?: return null
        val refNeutral = mulVec3(inv, asn)
        if (refNeutral.any { abs(it) < 1e-12 }) return null
        val d = doubleArrayOf(1.0 / refNeutral[0], 1.0 / refNeutral[1], 1.0 / refNeutral[2])
        return mul3(fm, mul3(diag3(d), inv))
    }

    // ------------------------------------------------------------ pipeline CFA/LinearRaw

    private fun developCfa(
        src: Tiff.ByteSource,
        info: DngRaw.Info,
        half: Boolean,
        reference: Boolean,
        wb: DoubleArray,
        m: DoubleArray,
        exposureMul: Double,
        w: Double,
        lut: IntArray,
        sink: (Int, IntArray) -> Unit,
        linear: LinearHook?
    ) {
        if (half) developCfaHalf(src, info, reference, wb, m, exposureMul, w, lut, sink, linear)
        else developCfaFull(src, info, reference, wb, m, exposureMul, w, lut, sink, linear)
    }

    private fun developLinearRaw(
        src: Tiff.ByteSource,
        info: DngRaw.Info,
        half: Boolean,
        reference: Boolean,
        wb: DoubleArray,
        m: DoubleArray,
        exposureMul: Double,
        w: Double,
        lut: IntArray,
        sink: (Int, IntArray) -> Unit,
        linear: LinearHook?
    ) {
        val cropW = info.cropWidth
        val cropH = info.cropHeight
        val outW = if (half) cropW / 2 else cropW
        val rgbRow = FloatArray(outW * 3)
        val argb = IntArray(outW)

        if (half) {
            var prev: ShortArray? = null
            DngRaw.rows(src, info) { activeRow, samples ->
                if (activeRow < info.cropY || activeRow >= info.cropY + cropH) return@rows
                val rel = activeRow - info.cropY
                if (rel % 2 == 0) {
                    prev = samples.copyOf()
                } else {
                    val p = prev ?: return@rows
                    val y = rel / 2
                    var x = 0
                    while (x < outW) {
                        val c0 = info.cropX + 2 * x
                        var r = 0.0
                        var g = 0.0
                        var b = 0.0
                        for (dy in 0 until 2) {
                            val row = if (dy == 0) p else samples
                            for (dx in 0 until 2) {
                                val c = c0 + dx
                                val base = c * 3
                                val rv = normalizeSample(row[base].toInt() and 0xFFFF, activeRow - 1 + dy, c, 0, info, reference, wb)
                                val gv = normalizeSample(row[base + 1].toInt() and 0xFFFF, activeRow - 1 + dy, c, 1, info, reference, wb)
                                val bv = normalizeSample(row[base + 2].toInt() and 0xFFFF, activeRow - 1 + dy, c, 2, info, reference, wb)
                                r += rv
                                g += gv
                                b += bv
                            }
                        }
                        rgbRow[x * 3] = (r / 4).toFloat()
                        rgbRow[x * 3 + 1] = (g / 4).toFloat()
                        rgbRow[x * 3 + 2] = (b / 4).toFloat()
                        x++
                    }
                    emitRow(rgbRow, outW, m, exposureMul, w, lut, argb, linear, sink, y)
                    prev = null
                }
            }
        } else {
            DngRaw.rows(src, info) { activeRow, samples ->
                if (activeRow < info.cropY || activeRow >= info.cropY + cropH) return@rows
                val y = activeRow - info.cropY
                var x = 0
                while (x < outW) {
                    val c = info.cropX + x
                    val base = c * 3
                    rgbRow[x * 3] = normalizeSample(samples[base].toInt() and 0xFFFF, activeRow, c, 0, info, reference, wb).toFloat()
                    rgbRow[x * 3 + 1] = normalizeSample(samples[base + 1].toInt() and 0xFFFF, activeRow, c, 1, info, reference, wb).toFloat()
                    rgbRow[x * 3 + 2] = normalizeSample(samples[base + 2].toInt() and 0xFFFF, activeRow, c, 2, info, reference, wb).toFloat()
                    x++
                }
                emitRow(rgbRow, outW, m, exposureMul, w, lut, argb, linear, sink, y)
            }
        }
    }

    private fun developCfaHalf(
        src: Tiff.ByteSource,
        info: DngRaw.Info,
        reference: Boolean,
        wb: DoubleArray,
        m: DoubleArray,
        exposureMul: Double,
        w: Double,
        lut: IntArray,
        sink: (Int, IntArray) -> Unit,
        linear: LinearHook?
    ) {
        val cropW = info.cropWidth
        val cropH = info.cropHeight
        val outW = cropW / 2
        val rgbRow = FloatArray(outW * 3)
        val argb = IntArray(outW)
        var prev: ShortArray? = null

        DngRaw.rows(src, info) { activeRow, samples ->
            if (activeRow < info.cropY || activeRow >= info.cropY + cropH) return@rows
            val rel = activeRow - info.cropY
            if (rel % 2 == 0) {
                prev = samples.copyOf()
                return@rows
            }
            val p = prev ?: return@rows
            val y = rel / 2
            val r0 = activeRow - 1
            for (x in 0 until outW) {
                val c0 = info.cropX + 2 * x
                var r = 0.0
                var gSum = 0.0
                var b = 0.0
                val v00 = sampleAt(p, c0, r0, info, reference, wb)
                val v01 = sampleAt(p, c0 + 1, r0, info, reference, wb)
                val v10 = sampleAt(samples, c0, r0 + 1, info, reference, wb)
                val v11 = sampleAt(samples, c0 + 1, r0 + 1, info, reference, wb)
                when (colorAt(info, r0, c0)) {
                    0 -> r = v00
                    1 -> gSum += v00
                    else -> b = v00
                }
                when (colorAt(info, r0, c0 + 1)) {
                    0 -> r = v01
                    1 -> gSum += v01
                    else -> b = v01
                }
                when (colorAt(info, r0 + 1, c0)) {
                    0 -> r = v10
                    1 -> gSum += v10
                    else -> b = v10
                }
                when (colorAt(info, r0 + 1, c0 + 1)) {
                    0 -> r = v11
                    1 -> gSum += v11
                    else -> b = v11
                }
                rgbRow[x * 3] = r.toFloat()
                rgbRow[x * 3 + 1] = (gSum / 2.0).toFloat()
                rgbRow[x * 3 + 2] = b.toFloat()
            }
            emitRow(rgbRow, outW, m, exposureMul, w, lut, argb, linear, sink, y)
            prev = null
        }
    }

    private class PhysRow(val index: Int, val mosaic: FloatArray)

    private fun developCfaFull(
        src: Tiff.ByteSource,
        info: DngRaw.Info,
        reference: Boolean,
        wb: DoubleArray,
        m: DoubleArray,
        exposureMul: Double,
        w: Double,
        lut: IntArray,
        sink: (Int, IntArray) -> Unit,
        linear: LinearHook?
    ) {
        val cropW = info.cropWidth
        val cropH = info.cropHeight
        val margin = 2
        val winW = cropW + 2 * margin
        val ring = arrayOfNulls<PhysRow>(5)
        var ringCount = 0
        var ringWrite = 0
        var outY = 0
        val rgbRow = FloatArray(cropW * 3)
        val argb = IntArray(cropW)

        DngRaw.rows(src, info) { activeRow, samples ->
            if (activeRow < info.cropY - margin || activeRow >= info.cropY + cropH + margin) {
                return@rows
            }
            val mosaic = FloatArray(winW)
            for (x in 0 until winW) {
                val c0 = info.cropX - margin + x
                val c = mirrorIndex(c0, info.activeWidth)
                mosaic[x] = sampleAt(samples, c, activeRow, info, reference, wb).toFloat()
            }
            ring[ringWrite] = PhysRow(activeRow, mosaic)
            ringWrite = (ringWrite + 1) % 5
            if (ringCount < 5) ringCount++

            while (outY < cropH) {
                val center = info.cropY + outY
                if (mirrorIndex(center + margin, info.activeHeight) > activeRow) break
                val win = arrayOfNulls<FloatArray>(5)
                for (k in 0 until 5) {
                    val p = mirrorIndex(center - margin + k, info.activeHeight)
                    win[k] = findRow(ring, ringCount, p)
                }
                for (x in 0 until cropW) {
                    val (r, g, b) = demosaicPixel(win, x, center, info.cropX + x, info)
                    rgbRow[x * 3] = r.toFloat()
                    rgbRow[x * 3 + 1] = g.toFloat()
                    rgbRow[x * 3 + 2] = b.toFloat()
                }
                emitRow(rgbRow, cropW, m, exposureMul, w, lut, argb, linear, sink, outY)
                outY++
            }
        }
    }

    private fun findRow(ring: Array<PhysRow?>, count: Int, index: Int): FloatArray {
        for (i in 0 until count) {
            val r = ring[i]
            if (r != null && r.index == index) return r.mosaic
        }
        throw DngRaw.NotDecodable("fila fuera de la ventana de demosaicing")
    }

    /** Valor de una muestra CFA ya normalizada (linealizacion, GainMap, WB y recorte). */
    private fun sampleAt(
        samples: ShortArray,
        c: Int,
        r: Int,
        info: DngRaw.Info,
        reference: Boolean,
        wb: DoubleArray
    ): Double {
        return normalizeSample(samples[c].toInt() and 0xFFFF, r, c, 0, info, reference, wb)
    }

    private fun normalizeSample(
        raw: Int,
        r: Int,
        c: Int,
        plane: Int,
        info: DngRaw.Info,
        reference: Boolean,
        wb: DoubleArray
    ): Double {
        val planes = if (info.linearRaw) 3 else 1
        var v = linearize(info, raw)
        val black = blackAt(info, r, c, plane)
        val white = info.whiteLevel[plane]
        var n = (v - black) / (white - black)
        if (!reference) n *= gainAt(info, r, c, plane)
        val color = if (info.linearRaw) plane else colorAt(info, r, c)
        n *= wb[color]
        return n.coerceIn(0.0, 1.0)
    }

    private fun linearize(info: DngRaw.Info, raw: Int): Double {
        val t = info.linearization ?: return raw.toDouble()
        return if (raw < t.size) t[raw] else t[t.size - 1]
    }

    private fun blackAt(info: DngRaw.Info, r: Int, c: Int, plane: Int): Double {
        val planes = if (info.linearRaw) 3 else 1
        val rr = r % info.blackRepeatR
        val cc = c % info.blackRepeatC
        val idx = (rr * info.blackRepeatC + cc) * planes + plane
        val base = info.blackLevel[minOf(idx, info.blackLevel.size - 1)]
        val dv = info.blackDeltaV?.let { if (r < it.size) it[r] else 0.0 } ?: 0.0
        val dh = info.blackDeltaH?.let { if (c < it.size) it[c] else 0.0 } ?: 0.0
        return base + dv + dh
    }

    private fun gainAt(info: DngRaw.Info, r: Int, c: Int, plane: Int): Double {
        var g = 1.0
        for (gm in info.gainMaps) {
            if (plane < gm.plane || plane >= gm.plane + gm.planes) continue
            if (r < gm.top || r >= gm.bottom || c < gm.left || c >= gm.right) continue
            if ((r - gm.top) % gm.rowPitch != 0 || (c - gm.left) % gm.colPitch != 0) continue
            val relV = (r + 0.5) / info.activeHeight
            val relH = (c + 0.5) / info.activeWidth
            val mapV = (relV - gm.mapOriginV) / gm.mapSpacingV
            val mapH = (relH - gm.mapOriginH) / gm.mapSpacingH
            val v0 = floor(mapV).toInt().coerceIn(0, gm.mapPointsV - 1)
            val h0 = floor(mapH).toInt().coerceIn(0, gm.mapPointsH - 1)
            val v1 = (v0 + 1).coerceAtMost(gm.mapPointsV - 1)
            val h1 = (h0 + 1).coerceAtMost(gm.mapPointsH - 1)
            val fv = (mapV - v0).coerceIn(0.0, 1.0)
            val fh = (mapH - h0).coerceIn(0.0, 1.0)
            val mp = minOf(plane - gm.plane, gm.mapPlanes - 1)
            fun at(v: Int, h: Int): Double =
                gm.gains[(v * gm.mapPointsH + h) * gm.mapPlanes + mp].toDouble()
            val g00 = at(v0, h0)
            val g01 = at(v0, h1)
            val g10 = at(v1, h0)
            val g11 = at(v1, h1)
            val top = g00 + (g01 - g00) * fh
            val bot = g10 + (g11 - g10) * fh
            g *= top + (bot - top) * fv
        }
        return g
    }

    private fun colorAt(info: DngRaw.Info, r: Int, c: Int): Int {
        val rr = ((r % 2) + 2) % 2
        val cc = ((c % 2) + 2) % 2
        return info.cfaPattern[rr * 2 + cc]
    }

    // ---------------------------------------------------------------- demosaic MHC

    private fun demosaicPixel(
        win: Array<FloatArray?>,
        x: Int,
        r: Int,
        c: Int,
        info: DngRaw.Info
    ): Triple<Double, Double, Double> {
        val center = win[2]!![x + 2].toDouble()
        val color = colorAt(info, r, c)
        val green: Double
        if (color == 1) {
            green = center
        } else {
            green = (4.0 * center +
                2.0 * (win[2]!![x + 1] + win[2]!![x + 3] + win[1]!![x + 2] + win[3]!![x + 2]) -
                (win[2]!![x] + win[2]!![x + 4] + win[0]!![x + 2] + win[4]!![x + 2])) / 8.0
        }
        val red: Double
        val blue: Double
        if (color == 0) {
            red = center
            blue = redAtBlue(win, x)
        } else if (color == 2) {
            blue = center
            red = redAtBlue(win, x)
        } else {
            // centro verde: R y B en direcciones perpendiculares
            val redHorizontal = colorAt(info, r, c - 1) == 0
            red = atGreen(win, x, horizontal = redHorizontal)
            blue = atGreen(win, x, horizontal = !redHorizontal)
        }
        return Triple(
            red.coerceIn(0.0, 1.0),
            green.coerceIn(0.0, 1.0),
            blue.coerceIn(0.0, 1.0)
        )
    }

    /** R en una posicion B, o B en una posicion R (kernel simetrico). */
    private fun redAtBlue(win: Array<FloatArray?>, x: Int): Double {
        return (6.0 * win[2]!![x + 2] +
            2.0 * (win[1]!![x + 1] + win[1]!![x + 3] + win[3]!![x + 1] + win[3]!![x + 3]) -
            1.5 * (win[0]!![x + 2] + win[4]!![x + 2] + win[2]!![x] + win[2]!![x + 4])) / 8.0
    }

    /** R o B en una posicion verde; [horizontal] dice si ese color esta a los lados. */
    private fun atGreen(win: Array<FloatArray?>, x: Int, horizontal: Boolean): Double {
        val ctr = win[2]!![x + 2]
        val diag = win[1]!![x + 1] + win[1]!![x + 3] + win[3]!![x + 1] + win[3]!![x + 3]
        return if (horizontal) {
            (5.0 * ctr + 4.0 * (win[2]!![x + 1] + win[2]!![x + 3]) -
                (win[2]!![x] + win[2]!![x + 4]) - diag +
                0.5 * (win[0]!![x + 2] + win[4]!![x + 2])) / 8.0
        } else {
            (5.0 * ctr + 4.0 * (win[1]!![x + 2] + win[3]!![x + 2]) -
                (win[0]!![x + 2] + win[4]!![x + 2]) - diag +
                0.5 * (win[2]!![x] + win[2]!![x + 4])) / 8.0
        }
    }

    private fun mirrorIndex(i: Int, n: Int): Int = when {
        i < 0 -> -i
        i >= n -> 2 * (n - 1) - i
        else -> i
    }

    // ---------------------------------------------------------------- salida ARGB

    private fun emitRow(
        rgbRow: FloatArray,
        outW: Int,
        m: DoubleArray,
        exposureMul: Double,
        w: Double,
        lut: IntArray,
        argb: IntArray,
        linear: LinearHook?,
        sink: (Int, IntArray) -> Unit,
        y: Int
    ) {
        // matriz de color + exposicion sobre la fila
        for (x in 0 until outW) {
            val r = rgbRow[x * 3].toDouble()
            val g = rgbRow[x * 3 + 1].toDouble()
            val b = rgbRow[x * 3 + 2].toDouble()
            val sr = (m[0] * r + m[1] * g + m[2] * b) * exposureMul
            val sg = (m[3] * r + m[4] * g + m[5] * b) * exposureMul
            val sb = (m[6] * r + m[7] * g + m[8] * b) * exposureMul
            rgbRow[x * 3] = sr.toFloat()
            rgbRow[x * 3 + 1] = sg.toFloat()
            rgbRow[x * 3 + 2] = sb.toFloat()
        }
        linear?.apply(rgbRow, outW)
        toneRow(rgbRow, outW, w, lut, argb)
        sink(y, argb)
    }

    /** El margen de luces: 2^max(BaselineExposure, 0). Es el tope al que se recorta. */
    internal fun headroom(info: DngRaw.Info): Double = 2.0.pow(max(info.baselineExposure, 0.0))

    /**
     * Recorta a [0, w], pasa por la LUT de tono y empaqueta a ARGB de 8 bits.
     *
     * Separado de [emitRow] para que el cache de Revelar pueda repetir solo esta cola sobre
     * filas lineales ya capturadas, sin volver a revelar el raw entero en cada movimiento.
     */
    internal fun toneRow(rgbRow: FloatArray, outW: Int, w: Double, lut: IntArray, argb: IntArray) {
        val scale = 16383.0 / w
        for (x in 0 until outW) {
            val sr = rgbRow[x * 3].coerceIn(0f, w.toFloat()).toDouble()
            val sg = rgbRow[x * 3 + 1].coerceIn(0f, w.toFloat()).toDouble()
            val sb = rgbRow[x * 3 + 2].coerceIn(0f, w.toFloat()).toDouble()
            val ri = lutAt(lut, sr * scale)
            val gi = lutAt(lut, sg * scale)
            val bi = lutAt(lut, sb * scale)
            argb[x] = (0xFF shl 24) or (ri shl 16) or (gi shl 8) or bi
        }
    }

    private fun lutAt(lut: IntArray, f: Double): Int {
        val i = f.toInt().coerceIn(0, 16382)
        val frac = (f - i).coerceIn(0.0, 1.0)
        val a = lut[i]
        val b = lut[i + 1]
        return (a + (b - a) * frac + 0.5).toInt().coerceIn(0, 255)
    }

    /**
     * LUT de salida: hombro hasta [w], curva de tono base ([ToneCurve]) y gamma sRGB. Con
     * [tone] a false se salta la curva (modo referencia, para comparar con LibRaw).
     */
    internal fun buildLut(w: Double, tone: Boolean = true): IntArray {
        val lut = IntArray(16384)
        for (i in 0 until 16384) {
            val x = i.toDouble() / 16383.0 * w
            val shoulder = x * (1.0 + x / (w * w)) / (1.0 + x)
            val t = if (tone) ToneCurve.apply(shoulder) else shoulder
            lut[i] = (srgb(t) * 255.0 + 0.5).toInt().coerceIn(0, 255)
        }
        return lut
    }

    internal fun srgb(t: Double): Double =
        if (t <= 0.0031308) 12.92 * t else 1.055 * t.pow(1.0 / 2.4) - 0.055

    // ---------------------------------------------------------------- matrices

    private fun lerp9(a: DoubleArray, b: DoubleArray, g: Double): DoubleArray {
        val out = DoubleArray(9)
        for (i in 0 until 9) out[i] = a[i] + (b[i] - a[i]) * g
        return out
    }

    private fun diag3(v: DoubleArray): DoubleArray {
        val m = DoubleArray(9)
        m[0] = v[0]
        m[4] = v[1]
        m[8] = v[2]
        return m
    }

    private fun mul3(a: DoubleArray, b: DoubleArray): DoubleArray {
        val out = DoubleArray(9)
        for (i in 0 until 3) {
            for (j in 0 until 3) {
                out[i * 3 + j] = a[i * 3] * b[j] + a[i * 3 + 1] * b[3 + j] + a[i * 3 + 2] * b[6 + j]
            }
        }
        return out
    }

    private fun mulVec3(m: DoubleArray, v: DoubleArray): DoubleArray {
        val out = DoubleArray(3)
        for (i in 0 until 3) out[i] = m[i * 3] * v[0] + m[i * 3 + 1] * v[1] + m[i * 3 + 2] * v[2]
        return out
    }

    private fun inverse3(m: DoubleArray): DoubleArray? {
        val a = m[0]
        val b = m[1]
        val c = m[2]
        val d = m[3]
        val e = m[4]
        val f = m[5]
        val g = m[6]
        val h = m[7]
        val i = m[8]
        val det = a * (e * i - f * h) - b * (d * i - f * g) + c * (d * h - e * g)
        if (abs(det) < 1e-12) return null
        val inv = 1.0 / det
        return doubleArrayOf(
            (e * i - f * h) * inv,
            (c * h - b * i) * inv,
            (b * f - c * e) * inv,
            (f * g - d * i) * inv,
            (a * i - c * g) * inv,
            (c * d - a * f) * inv,
            (d * h - e * g) * inv,
            (b * g - a * h) * inv,
            (a * e - b * d) * inv
        )
    }

    private fun bradford(xySrc: DoubleArray, xyDst: DoubleArray): DoubleArray {
        val src = xyToXyz(xySrc)
        val dst = xyToXyz(xyDst)
        val rhoSrc = mulVec3(BRADFORD, src)
        val rhoDst = mulVec3(BRADFORD, dst)
        val s = doubleArrayOf(
            rhoDst[0] / rhoSrc[0],
            rhoDst[1] / rhoSrc[1],
            rhoDst[2] / rhoSrc[2]
        )
        return mul3(BRADFORD_INV, mul3(diag3(s), BRADFORD))
    }

    private fun xyToXyz(xy: DoubleArray): DoubleArray {
        val x = xy[0]
        val y = xy[1]
        return doubleArrayOf(x / y, 1.0, (1.0 - x - y) / y)
    }

    private val D50_XY = doubleArrayOf(0.3457, 0.3585)

    private val IDENTITY9 = doubleArrayOf(
        1.0, 0.0, 0.0,
        0.0, 1.0, 0.0,
        0.0, 0.0, 1.0
    )

    private val BRADFORD = doubleArrayOf(
        0.8951, 0.2664, -0.1614,
        -0.7502, 1.7135, 0.0367,
        0.0389, -0.0685, 1.0296
    )

    private val BRADFORD_INV = doubleArrayOf(
        0.9869929, -0.1470543, 0.1599627,
        0.4323053, 0.5183603, 0.0492912,
        -0.0085287, 0.0400428, 0.9684867
    )

    private val XYZ_D50_TO_SRGB = doubleArrayOf(
        3.1338561, -1.6168667, -0.4906146,
        -0.9787684, 1.9161415, 0.0334540,
        0.0719453, -0.2289914, 1.4052427
    )
}

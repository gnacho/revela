package app.revela.core

import org.junit.Assume
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs

/**
 * Comparacion opt-in del revelado contra renderes de LibRaw (#429).
 *
 * Se activa con la variable de entorno REVELA_DNG_SAMPLES apuntando a un directorio con
 * <name>.dng y su ref_<name>.ppm. Los renderes se regeneran con:
 *   dcraw_emu -w -o 1 -h -W -g 2.4 12.92 -H 0 ref_<name>.ppm <name>.dng
 */
class DngRealFilesTest {

    // Umbrales fijados por medicion (ver plan develop-raw, fase 1).
    private val maxMad = 4 // peor caso tras #431: 3,35 (Pixel 4a, ruta ForwardMatrix)
    private val maxFullVsHalfMad = 12

    private val expectedCrop = mapOf(
        "pixel4a" to (4016 to 3008),
        "Samsung_G935F" to (4032 to 2268),
        "ricoh_gr3" to (6000 to 4000),
        "leica_m240c" to (5976 to 3992)
    )

    @Test
    fun `desarrollo cercano a LibRaw`() {
        val dir = System.getenv("REVELA_DNG_SAMPLES")
        if (dir.isNullOrEmpty()) {
            Assume.assumeTrue("REVELA_DNG_SAMPLES no definida", false)
            return
        }
        val d = File(dir)
        if (!d.isDirectory) {
            Assume.assumeTrue("REVELA_DNG_SAMPLES no es un directorio", false)
            return
        }

        val lines = mutableListOf<String>()
        for ((name, crop) in expectedCrop) {
            val dngFile = File(d, "$name.dng")
            val refFile = File(d, "ref_$name.ppm")
            if (!dngFile.exists() || !refFile.exists()) continue

            val src = DngFixture.Bytes(dngFile.readBytes())
            val info = DngRaw.inspect(src) ?: run {
                lines += "$name: no decodable"
                continue
            }
            check(info.cropWidth == crop.first && info.cropHeight == crop.second) {
                "$name: crop ${info.cropWidth}x${info.cropHeight}, esperado ${crop.first}x${crop.second}"
            }

            // 1. Half en modo referencia contra el render half de LibRaw.
            val devHalf = develop(src, info, half = true, reference = true)
            val w = info.cropWidth / 2
            val h = info.cropHeight / 2
            val (ref, rw, rh) = readPpm(refFile.readBytes())
            val refCropX = info.cropX / 2
            val refCropY = info.cropY / 2

            val madBias = madPerChannel(devHalf, w, h, ref, rw, refCropX, refCropY)
            val framing = framingOffset(devHalf, w, h, ref, rw, rh, refCropX, refCropY)

            lines += "$name half vs LibRaw: MAD R=${fmt(madBias[0])} G=${fmt(madBias[1])} B=${fmt(madBias[2])} " +
                "bias R=${fmt(madBias[3])} G=${fmt(madBias[4])} B=${fmt(madBias[5])} framing=(${framing.first},${framing.second})"

            check(framing.first == 0 && framing.second == 0) {
                "$name: encuadre desplazado (${framing.first},${framing.second})"
            }
            check(madBias[0] <= maxMad && madBias[1] <= maxMad && madBias[2] <= maxMad) {
                "$name: MAD por encima del umbral (R=${fmt(madBias[0])} G=${fmt(madBias[1])} B=${fmt(madBias[2])})"
            }

            // 2. Full en modo referencia, promediado 2x2 contra el half.
            val devFull = develop(src, info, half = false, reference = true)
            val fw = info.cropWidth
            val boxMad = boxAverageMad(devFull, fw, info.cropHeight, devHalf, w, h)
            lines += "$name full(2x2) vs half: MAD R=${fmt(boxMad[0])} G=${fmt(boxMad[1])} B=${fmt(boxMad[2])}"
            check(boxMad[0] <= maxFullVsHalfMad && boxMad[1] <= maxFullVsHalfMad && boxMad[2] <= maxFullVsHalfMad) {
                "$name: full vs half por encima del umbral"
            }

            // 3. Neutral (con BaselineExposure y hombro), reportado sin assert.
            val devNeutral = develop(src, info, half = true, reference = false)
            val neutralMean = meanPerChannel(devNeutral, w, h)
            lines += "$name neutral half: media R=${fmt(neutralMean[0])} G=${fmt(neutralMean[1])} B=${fmt(neutralMean[2])}"

            // 4. Neutral Develop == fase 1: el enganche neutro es nulo, mismo camino de codigo.
            val neutralHook = DevelopControls.hookFor(
                Edit.Develop(), DngDevelop.headroom(info).toFloat()
            )
            lines += "$name Develop neutro sin enganche: ${neutralHook == null}"

            // 4. GainMap: ratio esquina/centro frente a la previa incrustada (solo pixel4a).
            if (name == "pixel4a") {
                val ratio = gainMapRatio(src, info)
                lines += "$name GainMap esquina/centro vs previa: ${fmt(ratio)}"
            }
        }

        val report = lines.joinToString("\n")
        println(report)
        File("build/reports/dng-compare.txt").parentFile?.mkdirs()
        File("build/reports/dng-compare.txt").writeText(report + "\n")
    }

    // ---------------------------------------------------------------- helpers

    private fun develop(
        src: Tiff.ByteSource,
        info: DngRaw.Info,
        half: Boolean,
        reference: Boolean
    ): IntArray {
        val w = if (half) info.cropWidth / 2 else info.cropWidth
        val h = if (half) info.cropHeight / 2 else info.cropHeight
        val out = IntArray(w * h)
        var y = 0
        val ok = DngDevelop.developReference(src, info, half, reference, { _, argb ->
            System.arraycopy(argb, 0, out, y * w, w)
            y++
        }, null)
        check(ok)
        return out
    }

    /** Devuelve (rgbIntArray, width, height); rgb empaquetado 0xRRGGBB. */
    private fun readPpm(bytes: ByteArray): Triple<IntArray, Int, Int> {
        var p = 0
        fun ws(c: Int) = c == 32 || c == 10 || c == 13 || c == 9
        fun nextToken(): String {
            while (p < bytes.size) {
                if (ws(bytes[p].toInt())) {
                    p++
                } else if (bytes[p].toInt() == 35) { // '#'
                    while (p < bytes.size && bytes[p].toInt() != 10) p++
                } else break
            }
            val start = p
            while (p < bytes.size && !ws(bytes[p].toInt())) p++
            return String(bytes, start, p - start)
        }
        check(nextToken() == "P6")
        val w = nextToken().toInt()
        val h = nextToken().toInt()
        check(nextToken().toInt() == 255)
        p++ // el unico espacio en blanco tras el maxval
        val out = IntArray(w * h)
        for (i in 0 until w * h) {
            val r = bytes[p + i * 3].toInt() and 0xFF
            val g = bytes[p + i * 3 + 1].toInt() and 0xFF
            val b = bytes[p + i * 3 + 2].toInt() and 0xFF
            out[i] = (r shl 16) or (g shl 8) or b
        }
        return Triple(out, w, h)
    }

    /** MAD (0..2) y bias (3..5) por canal. */
    private fun madPerChannel(
        dev: IntArray,
        w: Int,
        h: Int,
        ref: IntArray,
        rw: Int,
        refCropX: Int,
        refCropY: Int
    ): DoubleArray {
        val sums = DoubleArray(6)
        var n = 0
        for (y in 0 until h) {
            for (x in 0 until w) {
                val d = dev[y * w + x]
                val r = ref[(refCropY + y) * rw + refCropX + x]
                for (ch in 0 until 3) {
                    val dv = (d shr (16 - ch * 8)) and 0xFF
                    val rv = (r shr (16 - ch * 8)) and 0xFF
                    sums[ch] += abs(dv - rv)
                    sums[3 + ch] += (dv - rv).toDouble()
                }
                n++
            }
        }
        for (i in 0 until 6) sums[i] /= n
        return sums
    }

    /** Desplazamiento (dx,dy) con menor MAD total; debe ser (0,0). */
    private fun framingOffset(
        dev: IntArray,
        w: Int,
        h: Int,
        ref: IntArray,
        rw: Int,
        rh: Int,
        refCropX: Int,
        refCropY: Int
    ): Pair<Int, Int> {
        var bestDx = 0
        var bestDy = 0
        var bestMad = Double.MAX_VALUE
        for (dy in -1..1) {
            for (dx in -1..1) {
                var sum = 0.0
                var n = 0
                for (y in 0 until h) {
                    val ry = refCropY + y + dy
                    if (ry < 0 || ry >= rh) continue
                    for (x in 0 until w) {
                        val rx = refCropX + x + dx
                        if (rx < 0 || rx >= rw) continue
                        val d = dev[y * w + x]
                        val r = ref[ry * rw + rx]
                        sum += abs(((d shr 16) and 0xFF) - ((r shr 16) and 0xFF))
                        sum += abs(((d shr 8) and 0xFF) - ((r shr 8) and 0xFF))
                        sum += abs((d and 0xFF) - (r and 0xFF))
                        n += 3
                    }
                }
                val mad = sum / n
                if (mad < bestMad) {
                    bestMad = mad
                    bestDx = dx
                    bestDy = dy
                }
            }
        }
        return bestDx to bestDy
    }

    /** MAD por canal entre el full promediado 2x2 y el half. */
    private fun boxAverageMad(
        full: IntArray,
        fw: Int,
        fh: Int,
        half: IntArray,
        w: Int,
        h: Int
    ): DoubleArray {
        val sums = DoubleArray(3)
        for (y in 0 until h) {
            for (x in 0 until w) {
                var sr = 0
                var sg = 0
                var sb = 0
                for (dy in 0 until 2) {
                    for (dx in 0 until 2) {
                        val p = full[(y * 2 + dy) * fw + x * 2 + dx]
                        sr += (p shr 16) and 0xFF
                        sg += (p shr 8) and 0xFF
                        sb += p and 0xFF
                    }
                }
                val h = half[y * w + x]
                sums[0] += abs(sr / 4.0 - ((h shr 16) and 0xFF))
                sums[1] += abs(sg / 4.0 - ((h shr 8) and 0xFF))
                sums[2] += abs(sb / 4.0 - (h and 0xFF))
            }
        }
        val n = w * h
        return doubleArrayOf(sums[0] / n, sums[1] / n, sums[2] / n)
    }

    private fun meanPerChannel(pixels: IntArray, w: Int, h: Int): DoubleArray {
        val sums = DoubleArray(3)
        for (p in pixels) {
            sums[0] += (p shr 16) and 0xFF
            sums[1] += (p shr 8) and 0xFF
            sums[2] += p and 0xFF
        }
        val n = pixels.size
        return doubleArrayOf(sums[0] / n, sums[1] / n, sums[2] / n)
    }

    /** Ratio esquina/centro del revelado con GainMap frente al de la previa incrustada. */
    private fun gainMapRatio(src: Tiff.ByteSource, info: DngRaw.Info): Double {
        val w = info.cropWidth / 2
        val h = info.cropHeight / 2
        val dev = develop(src, info, half = true, reference = false)
        val devRatio = patchRatio(dev, w, h)

        val previews = Tiff.previews(src)
        val jpeg = previews.maxByOrNull { it.pixels } ?: return Double.NaN
        val buf = ByteArray(jpeg.length)
        if (src.read(jpeg.offset, buf, jpeg.length) < jpeg.length) return Double.NaN
        val img = ImageIO.read(ByteArrayInputStream(buf)) ?: return Double.NaN
        val prev = img.getRGB(0, 0, img.width, img.height, null, 0, img.width)
        val prevRatio = patchRatio(prev, img.width, img.height)
        return devRatio / prevRatio
    }

    /** Luma media de las cuatro esquinas entre la del centro. */
    private fun patchRatio(pixels: IntArray, w: Int, h: Int): Double {
        val patch = maxOf(1, minOf(w, h) / 40)
        fun luma(x0: Int, y0: Int): Double {
            var sum = 0.0
            var n = 0
            for (y in y0 until minOf(y0 + patch, h)) {
                for (x in x0 until minOf(x0 + patch, w)) {
                    val p = pixels[y * w + x]
                    sum += 0.2126 * ((p shr 16) and 0xFF) +
                        0.7152 * ((p shr 8) and 0xFF) +
                        0.0722 * (p and 0xFF)
                    n++
                }
            }
            return sum / n
        }
        val corners = (luma(0, 0) + luma(w - patch, 0) + luma(0, h - patch) + luma(w - patch, h - patch)) / 4.0
        val centre = luma((w - patch) / 2, (h - patch) / 2)
        return corners / centre
    }

    private fun fmt(v: Double): String = "%.2f".format(v)
}

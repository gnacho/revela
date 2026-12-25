package app.revela.core

import kotlin.math.pow
import kotlin.math.tanh

/**
 * Controles lineales de Revelar (#429, fase 2).
 *
 * Un [DngDevelop.LinearHook] puro que actua sobre filas de sRGB lineal. Seis controles van
 * aqui (los que actuan sobre datos lineales). La Estructura se aplica despues, en
 * [FramePipeline], sobre el resultado a 8 bits.
 *
 * El orden por pixel es el de Snapseed: balance de blancos (Temperatura, Matiz) como
 * ganancias diagonales, Exposicion como ganancia 2^ev, y despues Contraste, Sombras y
 * Altas luces como un unico cociente de luminancia Y'/Y. El cociente conserva el tono y no
 * recorta por canal.
 */
internal object DevelopControls {

    /**
     * El enganche para [d], o null si los seis campos lineales estan a cero: asi el Revelar
     * neutro pasa por exactamente el mismo camino de codigo que la fase 1 (salida identica).
     */
    fun hookFor(d: Edit.Develop, headroom: Float): DngDevelop.LinearHook? {
        if (d.exposure == 0f && d.shadows == 0f && d.highlights == 0f && d.contrast == 0f &&
            d.temperature == 0f && d.tint == 0f
        ) {
            return null
        }
        val wb = wbGains(d.temperature, d.tint)
        val expMul = 2.0.pow(d.exposure.toDouble()).toFloat()
        val shadows = d.shadows
        val highlights = d.highlights
        val contrast = d.contrast
        val h = headroom
        return DngDevelop.LinearHook { rgb, pixels ->
            var i = 0
            while (i < pixels * 3) {
                var r = rgb[i] * wb[0] * expMul
                var g = rgb[i + 1] * wb[1] * expMul
                var b = rgb[i + 2] * wb[2] * expMul
                val y = 0.2126f * r + 0.7152f * g + 0.0722f * b
                if (y > 1e-4f) {
                    val ratio = contrastRatio(y, contrast) *
                        shadowsRatio(y, shadows) *
                        highlightsRatio(y, highlights, h)
                    r *= ratio
                    g *= ratio
                    b *= ratio
                }
                rgb[i] = r
                rgb[i + 1] = g
                rgb[i + 2] = b
                i += 3
            }
        }
    }

    /** Ganancias diagonales de Temperatura y Matiz, renormalizadas para no mover la luma. */
    private fun wbGains(temperature: Float, tint: Float): FloatArray {
        var tr = 1f
        var tg = 1f
        var tb = 1f
        if (temperature != 0f) {
            // mired = 1e6 / K. v = +1 da unos 18 600 K (luz fria), v = -1 unos 3 900 K (calida).
            val mired = 153.8 - 100.0 * temperature
            val kelvin = 1_000_000.0 / mired
            val whiteT = planckianRgb(kelvin)
            val whiteD65 = planckianRgb(6504.0)
            tr = (whiteD65[0] / whiteT[0]).toFloat()
            tg = (whiteD65[1] / whiteT[1]).toFloat()
            tb = (whiteD65[2] / whiteT[2]).toFloat()
        }
        if (tint != 0f) {
            tg *= 2.0.pow(-0.35 * tint).toFloat()
        }
        val s = 0.2126f * tr + 0.7152f * tg + 0.0722f * tb
        if (s > 0f) {
            tr /= s
            tg /= s
            tb /= s
        }
        return floatArrayOf(tr, tg, tb)
    }

    /** sRGB lineal del blanco a [kelvin] sobre el lugar de luz diurna CIE (aproximado). */
    private fun planckianRgb(kelvin: Double): DoubleArray {
        val (x, y) = cctToXy(kelvin)
        val bigX = x / y
        val bigZ = (1.0 - x - y) / y
        // XYZ (D65, Y = 1) a sRGB lineal. Solo importa el cociente entre dos temperaturas.
        val r = 3.2406 * bigX - 1.5372 - 0.4986 * bigZ
        val g = -0.9689 * bigX + 1.8758 + 0.0415 * bigZ
        val b = 0.0557 * bigX - 0.2040 + 1.0570 * bigZ
        return doubleArrayOf(maxOf(r, 1e-4), maxOf(g, 1e-4), maxOf(b, 1e-4))
    }

    /** Temperatura correlacionada -> cromaticidad xy del iluminante diurno CIE. */
    private fun cctToXy(t: Double): Pair<Double, Double> {
        val x = if (t in 4000.0..7000.0) {
            -4.6070e9 / (t * t * t) + 2.9678e6 / (t * t) + 0.09911e3 / t + 0.244063
        } else {
            -2.0064e9 / (t * t * t) + 1.9018e6 / (t * t) + 0.24748e3 / t + 0.237040
        }
        val y = -3.000 * (x * x) + 2.870 * x - 0.275
        return x to y
    }

    /** Curva S sobre la luminancia en log2 alrededor del gris medio 0.18. */
    private fun contrastRatio(y: Float, contrast: Float): Float {
        val logY = kotlin.math.log2(y / 0.18f)
        return 2.0.pow(contrast * tanh(logY.toDouble())).toFloat()
    }

    /** Gana por debajo del gris medio: sube las sombras sin tocar lo de arriba. */
    private fun shadowsRatio(y: Float, shadows: Float): Float {
        val w = (1f - y / 0.18f).coerceIn(0f, 1f)
        return 1f + shadows * w
    }

    /** Comprime o expande entre 0.5 y el margen de luces; el negativo recupera ese rango. */
    private fun highlightsRatio(y: Float, highlights: Float, headroom: Float): Float {
        val span = (headroom - 0.5f).coerceAtLeast(0.5f)
        val w = ((y - 0.5f) / span).coerceIn(0f, 1f)
        return 1f + highlights * w
    }
}

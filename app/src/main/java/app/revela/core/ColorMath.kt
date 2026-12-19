package app.revela.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Matematica de color compartida por preview y export (UNA sola implementacion).
 * Orden de operaciones: exposicion -> balance de blancos -> contraste -> curva -> contraste
 * tonal -> sombras/luces (todo eso cabe en una LUT por canal), y despues saturacion y
 * ambiente, que miran el pixel entero y no caben en una tabla por canal.
 */
object ColorMath {
    const val LUT_SIZE = 256

    /** Rango de ajustes efectivos usado por UI y render. */
    data class Adjustments(
        val exposureStops: Float = 0f,   // -2..2
        val contrast: Float = 0f,        // -1..1
        val saturation: Float = 0f,      // -1..1
        val temperature: Float = 0f,     // -1..1 (frio->calido)
        val tint: Float = 0f,            // -1..1 (verde->magenta)
        val tonalShadows: Float = 0f,    // -1..1 (contraste tonal por zonas)
        val tonalMidtones: Float = 0f,   // -1..1
        val tonalHighlights: Float = 0f, // -1..1
        val tonalShadowProtect: Float = 0f,    // 0..1 (frena el contraste tonal en el negro)
        val tonalHighlightProtect: Float = 0f, // 0..1 (idem en el blanco)
        val highlights: Float = 0f,      // -1..1 (recuperar / abrir luces)
        val shadows: Float = 0f,         // -1..1 (hundir / levantar sombras)
        val ambiance: Float = 0f,        // -1..1 (relleno de luz + color en zonas apagadas)
        val curve: List<CurvePoint>? = null,
        val curveR: List<CurvePoint>? = null,
        val curveG: List<CurvePoint>? = null,
        val curveB: List<CurvePoint>? = null,
        val curveLuma: List<CurvePoint>? = null
    )

    /** Construye 3 LUTs (R, G, B) de 256 entradas para todos los ajustes por canal. */
    fun buildLuts(a: Adjustments): List<FloatArray> {
        val exposureMul = 2f.pow(a.exposureStops)
        // WB aproximada: calido sube R y baja B; tinte mueve G (verde negativo, magenta positivo)
        val mulR = exposureMul * (1f + a.temperature * 0.25f)
        val mulG = exposureMul * (1f - a.tint * 0.15f)
        val mulB = exposureMul * (1f - a.temperature * 0.25f)
        val contrastMul = 1f + a.contrast
        val curveLut = a.curve?.let { CurveMath.lut(it) }
        // Las de canal se multiplican encima de la compartida: la RGB da la forma y
        // cada canal corrige su dominante sin tener que repetir el gesto tres veces.
        val lutCR = CurveMath.lutOrNull(a.curveR)
        val lutCG = CurveMath.lutOrNull(a.curveG)
        val lutCB = CurveMath.lutOrNull(a.curveB)
        val tonal = tonalDelta(
            a.tonalShadows, a.tonalMidtones, a.tonalHighlights,
            a.tonalShadowProtect, a.tonalHighlightProtect
        )
        val ends = endsDelta(a.shadows, a.highlights)
        return listOf(
            lutFor(mulR, contrastMul, curveLut, tonal, ends, lutCR),
            lutFor(mulG, contrastMul, curveLut, tonal, ends, lutCG),
            lutFor(mulB, contrastMul, curveLut, tonal, ends, lutCB)
        )
    }

    private fun lutFor(
        mul: Float,
        contrastMul: Float,
        curveLut: FloatArray?,
        tonal: TonalDelta?,
        ends: FloatArray?,
        channelLut: FloatArray? = null
    ): FloatArray {
        val out = FloatArray(LUT_SIZE)
        for (i in 0 until LUT_SIZE) {
            var v = (i / 255f) * mul
            v = (v - 0.5f) * contrastMul + 0.5f
            if (curveLut != null) {
                var idx = (v * 255f).toInt()
                if (idx < 0) idx = 0
                if (idx > 255) idx = 255
                v = curveLut[idx]
            }
            if (tonal != null) {
                v = (v + tonal.delta[i] / 255f).coerceIn(0f, 1f)
            }
            if (ends != null) {
                // el peso se toma del nivel YA corregido: mover la exposicion arrastra
                // consigo que es luz y que es sombra, en vez de fijarlo en la entrada
                v = (v + endsAt(ends, v)).coerceIn(0f, 1f)
            }
            if (channelLut != null) {
                v = channelLut[levelOf(v)]
            }
            out[i] = v.coerceIn(0f, 1f)
        }
        return out
    }

    /** Nivel 0..255 de un valor normalizado, recortado a la tabla. */
    private fun levelOf(v: Float): Int {
        var idx = (v * 255f).toInt()
        if (idx < 0) idx = 0
        if (idx > 255) idx = 255
        return idx
    }

    /**
     * Deltas de sombras y luces: cada extremo tira solo de su lado.
     *
     * El peso es cuadratico contra el extremo contrario, asi que subir las sombras no
     * toca el blanco y recuperar las luces no ensucia el negro. Separado del contraste
     * tonal, que reparte en tres zonas y si se solapa consigo mismo.
     */
    fun endsDelta(shadows: Float, highlights: Float): FloatArray? {
        if (shadows == 0f && highlights == 0f) return null
        val d = FloatArray(LUT_SIZE)
        for (i in 0 until LUT_SIZE) {
            val v = i / 255f
            val wS = (1f - v) * (1f - v)
            val wH = v * v
            d[i] = (shadows * wS + highlights * wH) * END_RANGE
        }
        return d
    }

    private fun endsAt(d: FloatArray, v: Float): Float {
        var idx = (v * 255f).toInt()
        if (idx < 0) idx = 0
        if (idx > 255) idx = 255
        return d[idx]
    }

    /** Cuanto puede desplazar un extremo al maximo, en unidades de 0..1. */
    const val END_RANGE = 0.30f

    /** Cuanto sube el ambiente la saturacion de un pixel totalmente plano. */
    const val AMB_SAT = 0.80f

    /** Cuanto relleno de luz mete el ambiente en negro puro. */
    const val AMB_LIFT = 0.18f

    /** Deltas de nivel (0..255) por zona tonal; 0 = sin cambio. */
    data class TonalDelta(val delta: FloatArray)

    fun tonalDelta(
        shadows: Float,
        midtones: Float,
        highlights: Float,
        shadowProtect: Float = 0f,
        highlightProtect: Float = 0f
    ): TonalDelta? {
        if (shadows == 0f && midtones == 0f && highlights == 0f) return null
        val d = FloatArray(LUT_SIZE)
        for (i in 0 until LUT_SIZE) {
            val v = i / 255f
            // pesos de zona con caida coseno suave; centros: sombras 0.0, medios 0.5, luces 1.0
            val wS = zoneWeight(v, 0.0f, 0.5f)
            val wM = zoneWeight(v, 0.5f, 0.5f)
            val wH = zoneWeight(v, 1.0f, 0.5f)
            d[i] = (shadows * wS + midtones * wM + highlights * wH) * 60f * protection(
                v, shadowProtect, highlightProtect
            )
        }
        return TonalDelta(d)
    }

    /**
     * Freno del contraste tonal en los extremos (#40).
     *
     * Las zonas de [tonalDelta] se solapan a proposito, asi que un ajuste de sombras
     * tambien empuja el negro y uno de luces tambien empuja el blanco, que es justo
     * donde se recorta. La proteccion multiplica el delta por un peso cuadratico contra
     * su extremo: al maximo deja el extremo clavado y suelta el efecto hacia el centro.
     */
    fun protection(v: Float, shadowProtect: Float, highlightProtect: Float): Float {
        if (shadowProtect == 0f && highlightProtect == 0f) return 1f
        val wS = (1f - v) * (1f - v)
        val wH = v * v
        val f = (1f - shadowProtect.coerceIn(0f, 1f) * wS) *
            (1f - highlightProtect.coerceIn(0f, 1f) * wH)
        return f.coerceIn(0f, 1f)
    }

    private fun zoneWeight(v: Float, center: Float, halfSpan: Float): Float {
        val dist = abs(v - center) / halfSpan
        if (dist >= 1f) return 0f
        return 0.5f * (1f + kotlin.math.cos(Math.PI * dist).toFloat())
    }

    fun saturationFactor(amount: Float): Float = 1f + amount

    /**
     * Aplica LUTs + saturacion EN SITU sobre pixeles ARGB (alpha preservada).
     * Devuelve el mismo IntArray por rendimiento; el llamador decide si clona.
     */
    fun applyInPlace(
        pixels: IntArray,
        luts: List<FloatArray>,
        saturation: Float,
        ambiance: Float = 0f,
        lumaCurve: FloatArray? = null
    ) {
        val lutR = luts[0]
        val lutG = luts[1]
        val lutB = luts[2]
        val sat = saturationFactor(saturation)
        val useSat = abs(sat - 1f) > 1e-4f
        val useAmb = abs(ambiance) > 1e-4f
        for (i in pixels.indices) {
            val p = pixels[i]
            var r = lutR[(p ushr 16) and 0xFF]
            var g = lutG[(p ushr 8) and 0xFF]
            var b = lutB[p and 0xFF]
            if (useSat) {
                val luma = 0.2126f * r + 0.7152f * g + 0.0722f * b
                r = luma + (r - luma) * sat
                g = luma + (g - luma) * sat
                b = luma + (b - luma) * sat
            }
            if (useAmb) {
                val luma = 0.2126f * r + 0.7152f * g + 0.0722f * b
                val mx = max(r, max(g, b))
                val mn = min(r, min(g, b))
                // Lo que distingue a ambiente de saturacion: pesa por lo apagado que ya
                // esta el pixel, asi que levanta el color plano y deja en paz lo que ya
                // va cargado, que es justo donde saturar revienta.
                val ampSat = 1f + ambiance * (1f - (mx - mn)) * AMB_SAT
                r = luma + (r - luma) * ampSat
                g = luma + (g - luma) * ampSat
                b = luma + (b - luma) * ampSat
                // y un relleno de luz que se concentra en las sombras
                val lift = ambiance * (1f - luma) * (1f - luma) * AMB_LIFT
                r += lift
                g += lift
                b += lift
            }
            if (lumaCurve != null) {
                // La curva de luminancia no cabe en la tabla por canal: mira el pixel
                // entero. El desplazamiento se suma igual a los tres canales, que es
                // mover Y dejando Cb y Cr quietos, asi que el tono no se va.
                val luma = 0.2126f * r + 0.7152f * g + 0.0722f * b
                var idx = (luma * 255f).toInt()
                if (idx < 0) idx = 0
                if (idx > 255) idx = 255
                val shift = lumaCurve[idx] - luma
                r += shift
                g += shift
                b += shift
            }
            var ri = (r * 255f + 0.5f).toInt()
            var gi = (g * 255f + 0.5f).toInt()
            var bi = (b * 255f + 0.5f).toInt()
            if (ri > 255) ri = 255 else if (ri < 0) ri = 0
            if (gi > 255) gi = 255 else if (gi < 0) gi = 0
            if (bi > 255) bi = 255 else if (bi < 0) bi = 0
            pixels[i] = (p and 0xFF000000.toInt()) or (ri shl 16) or (gi shl 8) or bi
        }
    }
}

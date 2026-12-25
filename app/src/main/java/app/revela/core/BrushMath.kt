package app.revela.core

import app.revela.R
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Pincel multi-parametro: rasteriza los trazos a una densidad 0..1 con borde suave
 * (gaussiano) y aplica el parametro elegido solo donde se pinto.
 */
object BrushMath {

    const val EXPOSURE = "exposure"
    const val SATURATION = "saturation"
    const val TEMPERATURE = "temperature"
    const val DODGE_BURN = "dodgeBurn"

    val PARAMS = listOf(
        EXPOSURE to R.string.exposure,
        SATURATION to R.string.saturation,
        TEMPERATURE to R.string.temperature,
        DODGE_BURN to R.string.dodge_burn
    )

    /**
     * Pasos de intensidad del pincel, como los de opacidad de la mascara (#408) pero en el
     * rango con signo -1..1: cuatro negativos, la goma en el 0 y cuatro positivos (#428). El
     * 0 es el borrador: deja a cero lo que toca, la misma cuenta que ya hacia [BrushStrokes].
     */
    val INTENSITY_STEPS = listOf(-1f, -0.75f, -0.5f, -0.25f, 0f, 0.25f, 0.5f, 0.75f, 1f)

    /**
     * El paso siguiente ([dir] = 1) o anterior ([dir] = -1) a [amount], topando en los
     * extremos. Un valor que no esta en la lista salta al paso mas cercano en esa direccion.
     */
    fun stepIntensity(amount: Float, dir: Int): Float =
        if (dir > 0) INTENSITY_STEPS.firstOrNull { it > amount + 1e-4f } ?: INTENSITY_STEPS.last()
        else INTENSITY_STEPS.lastOrNull { it < amount - 1e-4f } ?: INTENSITY_STEPS.first()

    /**
     * Densidad acumulada de los trazos (1 dentro, 0 fuera, caida gaussiana en el borde).
     *
     * [window] es el trozo que sobrevive al recorte, contra el que se mide el TAMANO del
     * pincel; el sitio de cada pincelada sigue siendo del lienzo entero (#292). Null = el
     * lienzo, que es como se media antes.
     */
    fun buildDensity(
        strokes: List<HealStroke>,
        w: Int,
        h: Int,
        window: FrameWindow? = null
    ): FloatArray {
        val density = FloatArray(w * h)
        val minSide = min(window?.width ?: w, window?.height ?: h).toFloat()
        for (stroke in strokes) {
            val rPix = (stroke.radiusNorm * minSide).coerceAtLeast(2f)
            val sigma = rPix * 0.6f
            val n = stroke.xs.size
            if (n == 0) continue
            for (i in 0 until n) {
                val cx = stroke.xs[i] * w
                val cy = stroke.ys[i] * h
                stamp(density, w, h, cx, cy, rPix, sigma)
                if (i > 0) {
                    val px = stroke.xs[i - 1] * w
                    val py = stroke.ys[i - 1] * h
                    val dist = sqrt((cx - px) * (cx - px) + (cy - py) * (cy - py))
                    val steps = (dist / (rPix * 0.3f)).toInt().coerceIn(1, 96)
                    for (s in 1 until steps) {
                        val t = s.toFloat() / steps
                        stamp(density, w, h, px + (cx - px) * t, py + (cy - py) * t, rPix, sigma)
                    }
                }
            }
        }
        return density
    }

    /**
     * Intensidad por pixel de una capa con varias pinceladas (#270).
     *
     * Las pinceladas se componen EN ORDEN, cada una mezclando hacia su propio valor con el
     * peso de su borde suave: `v = v + (amount - v) * d`. Dos consecuencias, las dos
     * buscadas: repasar una zona la lleva al valor de la ultima pasada en vez de sumar sin
     * freno, y una pasada a cero deja a cero justo lo que toca, que es el borrador.
     *
     * Con una sola pincelada el resultado es `amount * d`, que es exactamente lo que
     * calculaba la version anterior, asi que las fotos ya guardadas no se mueven.
     */
    fun buildValue(
        dabs: List<BrushStrokes.Dab>,
        w: Int,
        h: Int,
        window: FrameWindow? = null
    ): FloatArray {
        val value = FloatArray(w * h)
        for (dab in dabs) {
            val d = buildDensity(listOf(dab.stroke), w, h, window)
            for (i in value.indices) {
                val peso = d[i]
                if (peso <= 0f) continue
                value[i] += (dab.amount - value[i]) * peso
            }
        }
        return value
    }

    /** Aplica el parametro con la intensidad que tenga cada pixel (-1..1). */
    fun applyValue(pixels: IntArray, w: Int, h: Int, param: String, value: FloatArray) {
        for (i in pixels.indices) {
            val v = value[i]
            if (v == 0f) continue
            apply1(pixels, i, param, v)
        }
    }

    /** Aplica el parametro con amount -1..1 ponderado por densidad. */
    fun apply(pixels: IntArray, w: Int, h: Int, param: String, amount: Float, density: FloatArray) {
        if (amount == 0f) return
        for (i in pixels.indices) {
            val d = density[i]
            if (d <= 0f) continue
            apply1(pixels, i, param, amount * d)
        }
    }

    /**
     * El parametro sobre UN pixel con la intensidad ya resuelta.
     *
     * Antes la cuenta estaba escrita con `amount * d` repartido por dentro de cada rama.
     * Separarlo deja una sola copia de la formula de cada parametro: la version por capa y
     * la version por pincelada no pueden derivar.
     */
    private fun apply1(pixels: IntArray, i: Int, param: String, amount: Float) {
        val p = pixels[i]
        val r = (p shr 16) and 0xFF
        val g = (p shr 8) and 0xFF
        val b = p and 0xFF
        val a = when (param) {
            // +2..-2 pasos EV escalados por la intensidad
            EXPOSURE -> ganancia(r, g, b, exp2(amount * 1.5f))
            DODGE_BURN -> ganancia(r, g, b, exp2(amount * 2.5f))
            SATURATION -> {
                val l = (r * 299 + g * 587 + b * 114) / 1000
                val rr = (l + (r - l) * (1f + amount)).toInt().coerceIn(0, 255)
                val gg = (l + (g - l) * (1f + amount)).toInt().coerceIn(0, 255)
                val bb = (l + (b - l) * (1f + amount)).toInt().coerceIn(0, 255)
                (rr shl 16) or (gg shl 8) or bb
            }
            TEMPERATURE -> {
                val t = amount * 60f
                val rr = (r + t).toInt().coerceIn(0, 255)
                val bb = (b - t).toInt().coerceIn(0, 255)
                (rr shl 16) or (g shl 8) or bb
            }
            else -> p
        }
        pixels[i] = (p and 0xFF000000.toInt()) or a
    }

    /** Multiplica los tres canales por el mismo factor, acotando. */
    private fun ganancia(r: Int, g: Int, b: Int, f: Float): Int {
        val rr = (r * f).toInt().coerceIn(0, 255)
        val gg = (g * f).toInt().coerceIn(0, 255)
        val bb = (b * f).toInt().coerceIn(0, 255)
        return (rr shl 16) or (gg shl 8) or bb
    }

    private fun exp2(x: Float): Float {
        // 2^x = e^(x*ln2); serie o via exp de kotlin
        return exp(x * 0.6931472f)
    }

    private fun stamp(density: FloatArray, w: Int, h: Int, cx: Float, cy: Float, r: Float, sigma: Float) {
        val x0 = (cx - r).toInt().coerceIn(0, w - 1)
        val x1 = (cx + r).toInt().coerceIn(0, w - 1)
        val y0 = (cy - r).toInt().coerceIn(0, h - 1)
        val y1 = (cy + r).toInt().coerceIn(0, h - 1)
        val inv2s2 = 1f / (2f * sigma * sigma)
        // El gaussiano se cortaba en el radio cuando todavia valia la cuarta parte de su
        // altura, asi que el contorno de cada pincelada era un escalon de 0,25 de densidad
        // en un pixel y no la caida suave que promete (#272). Restarle lo que vale JUSTO en
        // el radio y reescalar lo deja llegando a cero ahi mismo, sin mover el 1 del centro
        // y sin dejar de ser un gaussiano.
        val borde = exp(-r * r * inv2s2)
        val escala = 1f / (1f - borde).coerceAtLeast(1e-4f)
        for (y in y0..y1) {
            for (x in x0..x1) {
                val dx = x - cx; val dy = y - cy
                val d2 = dx * dx + dy * dy
                if (d2 > r * r) continue
                val v = (exp(-d2 * inv2s2) - borde) * escala
                val idx = y * w + x
                if (v > density[idx]) density[idx] = v
            }
        }
    }
}

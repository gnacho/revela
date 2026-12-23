package app.revela.core

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Forma de los brillos dentro del desenfoque de lente (#393). Vacio = sin bokeh. */
object HighlightShape {
    const val NONE = ""
    const val DISC = "disc"
    const val HEXAGON = "hexagon"

    val ids = listOf(NONE, DISC, HEXAGON)
}

/**
 * Bokeh: los brillos se abren en discos (o hexagonos) en vez de apagarse (#393).
 *
 * El desenfoque de caja promedia un punto de luz con todo lo oscuro de alrededor y lo hace
 * desaparecer. Aqui se pasa a luz casi lineal (cuadrado), se realzan los brillos y se
 * reparte cada pixel en la forma elegida, que es lo que hace un objetivo de verdad.
 *
 * Se trabaja a 1/[DOWNSCALE] de resolucion: el desenfoque es de baja frecuencia y asi el
 * coste es asumible en el movil. Medido en la JVM a 1440x1080 con radio 90: 29-34 ms
 * frente a 130-141 ms a 1/2, con el desenfoque actual entero en 80-84 ms.
 */
object BokehMath {

    const val DOWNSCALE = 4

    /** Luminancia a partir de la cual un pixel empieza a contar como brillo. */
    const val HIGHLIGHT_FROM = 0.75f

    /** Luminancia a la que el realce es completo. */
    const val HIGHLIGHT_FULL = 0.95f

    /** Cuanto pesa un brillo completo frente a un pixel normal. */
    const val HIGHLIGHT_GAIN = 8f

    /**
     * Media anchura de cada fila de la forma, desde dy = -[r] hasta [r]. Fraccionaria, para
     * que el borde salga suave y no en escalones. Negativa = la fila no entra.
     */
    fun halfWidths(shape: String, r: Int): FloatArray = FloatArray(2 * r + 1) { d ->
        val dy = (d - r).toFloat()
        when (shape) {
            // Hexagono de lado r con los lados planos arriba y abajo.
            HighlightShape.HEXAGON -> {
                val top = r * SQRT3 / 2f
                if (kotlin.math.abs(dy) > top) -1f else r - kotlin.math.abs(dy) / SQRT3
            }
            else -> {
                val q = r.toFloat() * r - dy * dy
                if (q < 0f) -1f else sqrt(q)
            }
        }
    }

    /** Peso de un brillo segun su luminancia [l]: 1 normal, [HIGHLIGHT_GAIN] en lo mas claro. */
    fun gain(l: Float): Float {
        val t = ((l - HIGHLIGHT_FROM) / (HIGHLIGHT_FULL - HIGHLIGHT_FROM)).coerceIn(0f, 1f)
        return 1f + (HIGHLIGHT_GAIN - 1f) * t * t * (3f - 2f * t)
    }

    /**
     * Una version desenfocada de [src] por cada radio de [radii] (en pixeles de [src]),
     * con la forma [shape]. La reduccion se hace una sola vez para todos.
     */
    fun levels(src: IntArray, w: Int, h: Int, radii: IntArray, shape: String): Array<IntArray> {
        val ds = DOWNSCALE
        val sw = max(1, (w + ds - 1) / ds)
        val sh = max(1, (h + ds - 1) / ds)
        val small = Array(3) { FloatArray(sw * sh) }
        for (sy in 0 until sh) for (sx in 0 until sw) {
            var rr = 0f
            var gg = 0f
            var bb = 0f
            var n = 0
            for (yy in sy * ds until min(h, sy * ds + ds)) for (xx in sx * ds until min(w, sx * ds + ds)) {
                val p = src[yy * w + xx]
                val fr = ((p ushr 16) and 0xFF) / 255f
                val fg = ((p ushr 8) and 0xFF) / 255f
                val fb = (p and 0xFF) / 255f
                val k = gain(0.299f * fr + 0.587f * fg + 0.114f * fb)
                rr += fr * fr * k
                gg += fg * fg * k
                bb += fb * fb * k
                n++
            }
            val i = sy * sw + sx
            if (n > 0) {
                small[0][i] = rr / n
                small[1][i] = gg / n
                small[2][i] = bb / n
            }
        }
        return Array(radii.size) { li ->
            val sr = max(1, (radii[li].toFloat() / ds).roundToInt())
            val blurred = Array(3) { c -> spread(small[c], sw, sh, halfWidths(shape, sr)) }
            upscale(blurred, sw, sh, w, h)
        }
    }

    /**
     * Media de cada pixel sobre la forma [half] con sumas prefijas por fila: cuesta lo
     * proporcional al radio y no a su cuadrado. Los extremos de cada fila cuentan solo la
     * parte fraccionaria que les toca.
     */
    internal fun spread(a: FloatArray, w: Int, h: Int, half: FloatArray): FloatArray {
        val r = half.size / 2
        val sum = FloatArray(w * h)
        val cnt = FloatArray(w * h)
        val pre = FloatArray(w + 1)
        for (y in 0 until h) {
            for (x in 0 until w) pre[x + 1] = pre[x] + a[y * w + x]
            for (d in half.indices) {
                val hw = half[d]
                if (hw < 0f) continue
                val ty = y + (d - r)
                if (ty < 0 || ty >= h) continue
                val n = floor(hw).toInt()
                val f = hw - n
                for (x in 0 until w) {
                    val x0 = max(0, x - n)
                    val x1 = min(w - 1, x + n)
                    var s = pre[x1 + 1] - pre[x0]
                    var c = (x1 - x0 + 1).toFloat()
                    if (f > 0f) {
                        if (x - n - 1 >= 0) { s += f * a[y * w + x - n - 1]; c += f }
                        if (x + n + 1 < w) { s += f * a[y * w + x + n + 1]; c += f }
                    }
                    val o = ty * w + x
                    sum[o] += s
                    cnt[o] += c
                }
            }
        }
        for (i in sum.indices) if (cnt[i] > 0f) sum[i] /= cnt[i]
        return sum
    }

    /** Vuelta al tamano original, bilineal, y de luz lineal a valores de pantalla. */
    private fun upscale(c: Array<FloatArray>, sw: Int, sh: Int, w: Int, h: Int): IntArray {
        val ds = DOWNSCALE.toFloat()
        val out = IntArray(w * h)
        for (y in 0 until h) {
            val fy = ((y + 0.5f) / ds - 0.5f).coerceIn(0f, (sh - 1).toFloat())
            val y0 = fy.toInt()
            val y1 = min(sh - 1, y0 + 1)
            val ay = fy - y0
            for (x in 0 until w) {
                val fx = ((x + 0.5f) / ds - 0.5f).coerceIn(0f, (sw - 1).toFloat())
                val x0 = fx.toInt()
                val x1 = min(sw - 1, x0 + 1)
                val ax = fx - x0
                var rgb = 0xFF shl 24
                for (k in 0 until 3) {
                    val a = c[k]
                    val v = (a[y0 * sw + x0] * (1 - ax) + a[y0 * sw + x1] * ax) * (1 - ay) +
                        (a[y1 * sw + x0] * (1 - ax) + a[y1 * sw + x1] * ax) * ay
                    rgb = rgb or ((sqrt(v.coerceIn(0f, 1f)) * 255f + 0.5f).toInt().coerceIn(0, 255) shl (16 - 8 * k))
                }
                out[y * w + x] = rgb
            }
        }
        return out
    }

    private const val SQRT3 = 1.7320508f
}

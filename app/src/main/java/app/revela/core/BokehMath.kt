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
 *
 * En un movil real la cuenta era otra (#490): HONOR MBH-N49 (Snapdragon 8 Elite), build no
 * depurable y compilada AOT, 1440x1080: sin bokeh 202 ms, disco 627 ms, hexagono 602 ms.
 * Tras recorrer [spreadAll] por fila de destino y sacar de cada pixel la mezcla horizontal
 * y la raiz: disco 438 ms, hexagono 424 ms, con los mismos pixeles.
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
        val cols = Bilinear(w, sw)
        val rows = Bilinear(h, sh)
        return Array(radii.size) { li ->
            val sr = max(1, (radii[li].toFloat() / ds).roundToInt())
            upscale(spreadAll(small, sw, sh, halfWidths(shape, sr)), sw, cols, rows, w, h)
        }
    }

    /**
     * Media de cada pixel sobre la forma [half] con sumas prefijas por fila: cuesta lo
     * proporcional al radio y no a su cuadrado. Los extremos de cada fila cuentan solo la
     * parte fraccionaria que les toca.
     */
    internal fun spread(a: FloatArray, w: Int, h: Int, half: FloatArray): FloatArray =
        spreadAll(arrayOf(a), w, h, half)[0]

    /**
     * [spread] de varios canales de una vez (#490).
     *
     * Se recorre por fila de DESTINO, con un acumulador de una fila que vive en la cache, en
     * vez de esparcir cada fila de origen sobre la pila entera. Para una fila de destino las
     * aportaciones llegan en el mismo orden que antes (fila de origen ascendente), y cada
     * canal hace las mismas operaciones, asi que el resultado es identico bit a bit (lo
     * comprueba BokehMathTest contra BokehReference). Cuantos pixeles cubre la forma no
     * depende del canal, y en las filas donde la forma cabe entera ni de la fila: se cuenta
     * una vez.
     */
    internal fun spreadAll(chans: Array<FloatArray>, w: Int, h: Int, half: FloatArray): Array<FloatArray> {
        val r = half.size / 2
        val nc = chans.size
        // Sumas prefijas de todas las filas, una vez.
        val pres = Array(nc) { c ->
            val a = chans[c]
            val pre = FloatArray(h * (w + 1))
            for (y in 0 until h) {
                val o = y * (w + 1)
                val row = y * w
                for (x in 0 until w) pre[o + x + 1] = pre[o + x] + a[row + x]
            }
            pre
        }
        val sums = Array(nc) { FloatArray(w * h) }
        val cnt = FloatArray(w)
        var cntInterior: FloatArray? = null
        val acc = FloatArray(w)
        for (ty in 0 until h) {
            val interior = ty - r >= 0 && ty + r < h
            val cntRow = if (interior && cntInterior != null) cntInterior!! else {
                java.util.Arrays.fill(cnt, 0f)
                for (d in 2 * r downTo 0) {
                    val y = ty - (d - r)
                    if (y < 0 || y >= h) continue
                    val hw = half[d]
                    if (hw < 0f) continue
                    val n = floor(hw).toInt()
                    val f = hw - n
                    for (x in 0 until w) {
                        val x0 = max(0, x - n)
                        val x1 = min(w - 1, x + n)
                        var cc = (x1 - x0 + 1).toFloat()
                        if (f > 0f) {
                            if (x - n - 1 >= 0) cc += f
                            if (x + n + 1 < w) cc += f
                        }
                        cnt[x] += cc
                    }
                }
                if (interior) cnt.copyOf().also { cntInterior = it } else cnt
            }
            for (c in 0 until nc) {
                val a = chans[c]
                val pre = pres[c]
                java.util.Arrays.fill(acc, 0f)
                for (d in 2 * r downTo 0) {
                    val y = ty - (d - r)
                    if (y < 0 || y >= h) continue
                    val hw = half[d]
                    if (hw < 0f) continue
                    val n = floor(hw).toInt()
                    val f = hw - n
                    val row = y * w
                    val po = y * (w + 1)
                    // Tramo central: la forma entera (con sus fracciones) cae dentro de la fila.
                    val lo = min(w, n + 1)
                    val hi = max(lo, w - n - 1)
                    for (x in 0 until lo) acc[x] += edgeSum(a, pre, po, row, x, n, f, w)
                    if (f > 0f) {
                        for (x in lo until hi) {
                            var v = pre[po + x + n + 1] - pre[po + x - n]
                            v += f * a[row + x - n - 1]
                            v += f * a[row + x + n + 1]
                            acc[x] += v
                        }
                    } else {
                        for (x in lo until hi) acc[x] += pre[po + x + n + 1] - pre[po + x - n]
                    }
                    for (x in hi until w) acc[x] += edgeSum(a, pre, po, row, x, n, f, w)
                }
                val sum = sums[c]
                val out = ty * w
                for (x in 0 until w) sum[out + x] = if (cntRow[x] > 0f) acc[x] / cntRow[x] else acc[x]
            }
        }
        return sums
    }

    /** Suma de un pixel cerca del borde de la fila, con las comprobaciones de siempre. */
    private fun edgeSum(a: FloatArray, pre: FloatArray, po: Int, row: Int, x: Int, n: Int, f: Float, w: Int): Float {
        val x0 = max(0, x - n)
        val x1 = min(w - 1, x + n)
        var s = pre[po + x1 + 1] - pre[po + x0]
        if (f > 0f) {
            if (x - n - 1 >= 0) s += f * a[row + x - n - 1]
            if (x + n + 1 < w) s += f * a[row + x + n + 1]
        }
        return s
    }

    /**
     * Coeficientes bilineales de un eje, calculados una vez por render y no por pixel y
     * nivel (#490). Misma cuenta que antes, asi que los mismos valores.
     */
    private class Bilinear(n: Int, small: Int) {
        val i0 = IntArray(n)
        val i1 = IntArray(n)
        val t = FloatArray(n)

        init {
            val ds = DOWNSCALE.toFloat()
            for (i in 0 until n) {
                val f = ((i + 0.5f) / ds - 0.5f).coerceIn(0f, (small - 1).toFloat())
                i0[i] = f.toInt()
                i1[i] = min(small - 1, i0[i] + 1)
                t[i] = f - i0[i]
            }
        }
    }

    /**
     * Vuelta al tamano original, bilineal, y de luz lineal a valores de pantalla.
     *
     * La mezcla horizontal de cada fila pequena es la misma para las [DOWNSCALE] filas
     * grandes que la usan: se calcula una vez por fila pequena (#490). Es la misma
     * expresion en float que antes, asi que da los mismos valores.
     */
    private fun upscale(c: Array<FloatArray>, sw: Int, cols: Bilinear, rows: Bilinear, w: Int, h: Int): IntArray {
        val sh = c[0].size / sw
        val out = IntArray(w * h)
        java.util.Arrays.fill(out, 0xFF shl 24)
        val hz = FloatArray(sh * w)
        for (k in 0 until 3) {
            val a = c[k]
            for (sy in 0 until sh) {
                val src = sy * sw
                val dst = sy * w
                for (x in 0 until w) {
                    val ax = cols.t[x]
                    hz[dst + x] = a[src + cols.i0[x]] * (1 - ax) + a[src + cols.i1[x]] * ax
                }
            }
            val shift = 16 - 8 * k
            for (y in 0 until h) {
                val r0 = rows.i0[y] * w
                val r1 = rows.i1[y] * w
                val ay = rows.t[y]
                val o = y * w
                for (x in 0 until w) {
                    val v = hz[r0 + x] * (1 - ay) + hz[r1 + x] * ay
                    out[o + x] = out[o + x] or (Gamma.toByte(v) shl shift)
                }
            }
        }
        return out
    }

    /**
     * `(sqrt(v.coerceIn(0, 1)) * 255 + 0.5).toInt()` sin la raiz por pixel (#490).
     *
     * Esa cuenta es monotona en v, asi que cada valor de salida empieza en un umbral: el
     * menor float que ya da ese byte. Los umbrales se buscan una vez, por biseccion sobre
     * los bits del float, con la MISMA formula; una tabla da el punto de partida y como
     * mucho un par de comparaciones lo ajustan. Mismo byte que la raiz, para todo float.
     */
    internal object Gamma {
        private const val BUCKETS = 4096

        private fun exact(v: Float): Int =
            (sqrt(v.coerceIn(0f, 1f)) * 255f + 0.5f).toInt().coerceIn(0, 255)

        /** start[n] = menor float en [0, 1] con exact >= n (start[0] = 0). */
        private val start = FloatArray(257).also { st ->
            for (n in 1..255) {
                var lo = 0 // bits de 0f: exact < n
                var hi = 1f.toRawBits() // exact(1f) = 255 >= n
                while (hi - lo > 1) {
                    val mid = (lo + hi) ushr 1
                    if (exact(Float.fromBits(mid)) >= n) hi = mid else lo = mid
                }
                st[n] = Float.fromBits(hi)
            }
            st[256] = Float.POSITIVE_INFINITY
        }

        private val guess = IntArray(BUCKETS + 1).also { g ->
            var n = 0
            for (b in 0..BUCKETS) {
                val v = b.toFloat() / BUCKETS
                while (n < 255 && start[n + 1] <= v) n++
                g[b] = n
            }
        }

        fun toByte(v: Float): Int {
            if (!(v > 0f)) return 0 // 0, negativos y NaN, como exact
            if (v >= 1f) return 255
            var n = guess[(v * BUCKETS).toInt()]
            while (start[n + 1] <= v) n++
            return n
        }
    }

    private const val SQRT3 = 1.7320508f
}

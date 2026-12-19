package app.revela.core

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/**
 * Defectos de carrete: rozones (aranazos) y fugas de luz (#57).
 *
 * Todo sale de una semilla y de coordenadas NORMALIZADAS, nunca de pixeles ni de un
 * generador al azar. Si los rozones se sortearan en pixeles, la vista previa (que
 * trabaja a tamano reducido) y la exportacion colocarian unos rozones distintos, y
 * barajar dejaria de ser repetible: la foto exportada no seria la que se estaba viendo.
 */
object FilmDefects {

    /** Cuantos rozones llegan a salir con el deslizador a tope. */
    private const val MAX_SCRATCHES = 36

    /** Hasta donde puede aclarar u oscurecer un rozon, en niveles. */
    private const val SCRATCH_RANGE = 150f

    /** Que parte del lado corto alcanza la fuga de luz como maximo. */
    private const val LEAK_REACH = 0.85f

    /** Cuanta luz mete la fuga a tope, en niveles. */
    private const val LEAK_RANGE = 210f

    /** Generador repetible: la misma semilla da siempre la misma tirada. */
    private class Rng(seed: Int) {
        private var s: Int = if (seed == 0) 0x5EED else seed

        fun next(): Float {
            s = s * 1103515245 + 12345
            s = s xor (s ushr 15)
            return ((s ushr 8) and 0xFFFFFF) / 16777216f
        }

        fun between(a: Float, b: Float): Float = a + (b - a) * next()
    }

    /**
     * Rayas verticales de carrete rozado.
     *
     * Casi todas aclaran: en un negativo el rozon quita emulsion, y donde no hay
     * emulsion pasa la luz, asi que en el positivo sale una linea clara. Alguna sale
     * oscura, que es lo que ocurre cuando lo rozado es el propio positivo.
     */
    fun applyScratches(pixels: IntArray, w: Int, h: Int, amount: Float, seed: Int) {
        val a = amount.coerceIn(0f, 1f)
        if (a <= 0f) return
        val rng = Rng(seed * 31 + 7)
        val count = (MAX_SCRATCHES * a).toInt()
        val thickness = max(1, w / 600)
        repeat(count) {
            // Posicion y largo en fraccion del lado, para que no dependan del tamano.
            val fx = rng.next()
            val fy0 = rng.between(-0.1f, 0.9f)
            val fLen = rng.between(0.15f, 1.1f)
            val dark = rng.next() < 0.25f
            val opacity = rng.between(0.25f, 1f) * a
            val x0 = (fx * w).toInt()
            val y0 = (fy0 * h).toInt()
            val y1 = min(h, y0 + (fLen * h).toInt())
            val delta = (if (dark) -SCRATCH_RANGE else SCRATCH_RANGE) * opacity
            for (y in max(0, y0) until y1) {
                // Los extremos se desvanecen: una raya que empieza y acaba de golpe se
                // lee como una linea dibujada encima, no como un rozon.
                val t = (y - y0).toFloat() / max(1, y1 - y0)
                val fade = min(1f, min(t, 1f - t) * 6f)
                for (dx in 0 until thickness) {
                    val x = x0 + dx
                    if (x !in 0 until w) continue
                    val i = y * w + x
                    val p = pixels[i]
                    val d = (delta * fade).toInt()
                    val r = (((p ushr 16) and 0xFF) + d).coerceIn(0, 255)
                    val g = (((p ushr 8) and 0xFF) + d).coerceIn(0, 255)
                    val b = ((p and 0xFF) + d).coerceIn(0, 255)
                    pixels[i] = (p and 0xFF000000.toInt()) or (r shl 16) or (g shl 8) or b
                }
            }
        }
    }

    /**
     * Fuga de luz: la claridad entra por un borde y se apaga hacia dentro.
     *
     * Se suma en vez de mezclarse porque una fuga es luz que llega de mas al negativo,
     * no una capa de pintura: donde la foto ya estaba clara, se quema; donde estaba
     * oscura, se levanta sin tapar lo que habia.
     */
    fun applyLightLeak(pixels: IntArray, w: Int, h: Int, amount: Float, seed: Int, colour: Cast) {
        val a = amount.coerceIn(0f, 1f)
        if (a <= 0f) return
        val rng = Rng(seed * 131 + 17)
        val edge = (rng.next() * 4f).toInt().coerceIn(0, 3)
        // Donde se centra la fuga a lo largo del borde, y hasta donde llega hacia dentro.
        val along = rng.between(0.15f, 0.85f)
        val reach = rng.between(0.35f, LEAK_REACH)
        val spread = rng.between(0.25f, 0.7f)
        val amp = LEAK_RANGE * a
        for (y in 0 until h) {
            for (x in 0 until w) {
                val fx = x / w.toFloat()
                val fy = y / h.toFloat()
                // Distancia al borde (hacia dentro) y distancia a lo largo de el.
                val depth: Float
                val side: Float
                when (edge) {
                    0 -> { depth = fx; side = fy }           // izquierda
                    1 -> { depth = 1f - fx; side = fy }      // derecha
                    2 -> { depth = fy; side = fx }           // arriba
                    else -> { depth = 1f - fy; side = fx }   // abajo
                }
                val dIn = exp((-depth / reach).toDouble() * 2.5).toFloat()
                val dAlong = exp((-abs(side - along) / spread).toDouble() * 2.0).toFloat()
                val f = dIn * dAlong
                if (f < 0.004f) continue
                val p = pixels[i(x, y, w)]
                val k = amp * f
                val r = (((p ushr 16) and 0xFF) + (colour.r * k)).toInt().coerceIn(0, 255)
                val g = (((p ushr 8) and 0xFF) + (colour.g * k)).toInt().coerceIn(0, 255)
                val b = ((p and 0xFF) + (colour.b * k)).toInt().coerceIn(0, 255)
                pixels[i(x, y, w)] = (p and 0xFF000000.toInt()) or (r shl 16) or (g shl 8) or b
            }
        }
    }

    private fun i(x: Int, y: Int, w: Int) = y * w + x
}

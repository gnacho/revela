package app.revela.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Texturas de suciedad generadas por ruido (#58).
 *
 * No hay imagenes empaquetadas. Una coleccion de texturas de grunge en condiciones son
 * megas de JPEG que habria que meter en el APK y que ademas se repetirian en cuanto se
 * mirasen dos veces; generarlas significa que barajar es gratis y que el APK no crece.
 *
 * La textura se construye en una rejilla pequena y se estira al tamano real con
 * interpolacion bilineal. Evaluar un fBm de cuatro octavas por pixel sobre una foto de
 * 12 MP son casi cincuenta millones de evaluaciones, que es inaceptable al exportar; y
 * de paso la vista previa y la exportacion ven exactamente la misma mancha, cosa que no
 * pasaria evaluando el ruido en coordenadas de pixel.
 */
object Textures {

    /** Lado de la rejilla en la que se genera la textura, antes de estirarla. */
    private const val GRID = 192

    /** Manchas grandes y blandas, de humedad. */
    const val BLOTCHES = "blotches"

    /** Veteado fino y alargado, de superficie rozada. */
    const val SCRATCHED = "scratched"

    /** Grano de papel: alta frecuencia, poco contraste. */
    const val PAPER = "paper"

    /** Manchas duras de borde marcado, de emulsion levantada. */
    const val SPOTS = "spots"

    /**
     * Parametros de una textura.
     *
     * @param kind familia de textura.
     * @param scale cuantas manchas entran a lo ancho; mas escala, grano mas menudo.
     * @param bias hacia donde tira la textura: 1 solo ensucia (oscurece), -1 solo
     *   desgasta (aclara), 0 las dos cosas. Una mancha de humedad oscurece y una
     *   rozadura levanta la emulsion, asi que no son el mismo defecto.
     * @param colour tinte de la suciedad; gris si los tres canales van igual.
     */
    data class Spec(
        val kind: String,
        val scale: Float,
        val bias: Float,
        val colour: Cast
    )

    /** Cuanto puede mover la textura un canal a tope, en niveles. */
    private const val RANGE = 150f

    /**
     * Pinta la textura sobre la foto.
     *
     * @param amount 0..1.
     */
    fun apply(pixels: IntArray, w: Int, h: Int, amount: Float, seed: Int, spec: Spec) {
        val a = amount.coerceIn(0f, 1f)
        if (a <= 0f) return
        // El color se usa como tinte RELATIVO, no como factor: asi "gris claro" y "gris
        // oscuro" ensucian igual y solo cambia el tono, en vez de que un color oscuro
        // apenas se note.
        val tint = relative(spec.colour)
        val gw = min(GRID, max(8, w))
        val gh = min(GRID, max(8, h))
        val grid = build(gw, gh, seed, spec)
        for (y in 0 until h) {
            // Coordenada en la rejilla, en punto flotante, para interpolar.
            val gy = if (h <= 1) 0f else y * (gh - 1f) / (h - 1f)
            val y0 = gy.toInt().coerceIn(0, gh - 1)
            val y1 = min(gh - 1, y0 + 1)
            val fy = gy - y0
            for (x in 0 until w) {
                val gx = if (w <= 1) 0f else x * (gw - 1f) / (w - 1f)
                val x0 = gx.toInt().coerceIn(0, gw - 1)
                val x1 = min(gw - 1, x0 + 1)
                val fx = gx - x0
                val top = grid[y0 * gw + x0] * (1f - fx) + grid[y0 * gw + x1] * fx
                val bot = grid[y1 * gw + x0] * (1f - fx) + grid[y1 * gw + x1] * fx
                val n = top * (1f - fy) + bot * fy
                if (abs(n) < 0.002f) continue
                val i = y * w + x
                val p = pixels[i]
                val k = n * RANGE * a
                // Una mancha que oscurece es pigmento, y un pigmento se ve del color que
                // NO absorbe: el oxido se come el azul y por eso se ve naranja. Restando
                // el color a secas pasaba lo contrario, una mancha de oxido quitaba rojo
                // y salia azul. Una mancha que aclara es luz, y ahi si entra de su color.
                val kr: Float
                val kg: Float
                val kb: Float
                if (k < 0f) {
                    kr = k * absorption(tint.r)
                    kg = k * absorption(tint.g)
                    kb = k * absorption(tint.b)
                } else {
                    kr = k * tint.r
                    kg = k * tint.g
                    kb = k * tint.b
                }
                val r = (((p ushr 16) and 0xFF) + kr).toInt().coerceIn(0, 255)
                val g = (((p ushr 8) and 0xFF) + kg).toInt().coerceIn(0, 255)
                val b = ((p and 0xFF) + kb).toInt().coerceIn(0, 255)
                pixels[i] = (p and 0xFF000000.toInt()) or (r shl 16) or (g shl 8) or b
            }
        }
    }

    /** El tinte, normalizado a media uno: solo importa que canal domina. */
    private fun relative(c: Cast): Cast {
        val mean = (c.r + c.g + c.b) / 3f
        if (mean <= 0.0001f) return Cast(r = 1f, g = 1f, b = 1f)
        return Cast(r = c.r / mean, g = c.g / mean, b = c.b / mean)
    }

    /** Cuanto absorbe un canal: el dominante del color casi nada, los otros mucho. */
    private fun absorption(relative: Float): Float = (2f - relative).coerceIn(0f, 2f)

    /** La textura, en -1..1 y con media cerca de cero salvo que el sesgo diga otra cosa. */
    internal fun build(gw: Int, gh: Int, seed: Int, spec: Spec): FloatArray {
        val out = FloatArray(gw * gh)
        // El eje mas corto marca la unidad, para que la mancha no salga estirada en una
        // foto apaisada.
        val unit = min(gw, gh).toFloat()
        val stretch = if (spec.kind == SCRATCHED) 6f else 1f
        for (y in 0 until gh) {
            for (x in 0 until gw) {
                val u = x / unit * spec.scale
                val v = y / unit * spec.scale / stretch
                var n = when (spec.kind) {
                    PAPER -> fbm(u * 3f, v * 3f, seed, octaves = 2) * 0.55f
                    SPOTS -> {
                        // Umbral duro: o hay mancha o no la hay, que es como se levanta
                        // la emulsion. Un degradado suave aqui parece una sombra.
                        val f = fbm(u, v, seed, octaves = 3)
                        if (abs(f) < 0.28f) 0f else (f - 0.28f * kotlin.math.sign(f)) * 1.8f
                    }
                    SCRATCHED -> fbm(u, v, seed, octaves = 4) * 0.8f
                    else -> fbm(u, v, seed, octaves = 4)
                }
                if (spec.bias > 0f) n = -abs(n) * spec.bias + n * (1f - spec.bias)
                if (spec.bias < 0f) n = abs(n) * -spec.bias + n * (1f + spec.bias)
                out[y * gw + x] = n.coerceIn(-1f, 1f)
            }
        }
        return out
    }

    /** Ruido fractal: varias octavas de ruido de valor, cada una mas menuda y mas floja. */
    private fun fbm(x: Float, y: Float, seed: Int, octaves: Int): Float {
        var sum = 0f
        var amp = 1f
        var norm = 0f
        var fx = x
        var fy = y
        for (o in 0 until octaves) {
            sum += valueNoise(fx, fy, seed + o * 1013) * amp
            norm += amp
            amp *= 0.5f
            fx *= 2f
            fy *= 2f
        }
        return sum / norm
    }

    /** Ruido de valor en -1..1, con los nodos suavizados para que no se vea la rejilla. */
    private fun valueNoise(x: Float, y: Float, seed: Int): Float {
        val xi = kotlin.math.floor(x).toInt()
        val yi = kotlin.math.floor(y).toInt()
        val xf = x - xi
        val yf = y - yi
        // Smoothstep: con interpolacion lineal a secas se ven las aristas de la rejilla
        // del ruido, que delatan que esto es un generador y no una mancha.
        val sx = xf * xf * (3f - 2f * xf)
        val sy = yf * yf * (3f - 2f * yf)
        val n00 = hash(xi, yi, seed)
        val n10 = hash(xi + 1, yi, seed)
        val n01 = hash(xi, yi + 1, seed)
        val n11 = hash(xi + 1, yi + 1, seed)
        val top = n00 * (1f - sx) + n10 * sx
        val bot = n01 * (1f - sx) + n11 * sx
        return top * (1f - sy) + bot * sy
    }

    private fun hash(x: Int, y: Int, seed: Int): Float {
        var h = x * 374761393 + y * 668265263 + seed * 1442695041
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return ((h and 0x7FFFFFFF).toFloat() / 1073741823.5f) - 1f
    }
}

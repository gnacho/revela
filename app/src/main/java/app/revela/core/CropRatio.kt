package app.revela.core

import kotlin.math.max
import kotlin.math.min

/**
 * Tiradores del recorte. Mismos nombres que usaba la UI para no mapear nada al cruzar la
 * frontera core/UI (#446).
 */
enum class CropHandle {
    TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT, LEFT, RIGHT, TOP, BOTTOM
}

/**
 * Proporcion de recorte seleccionada, en relacion ancho/alto en PIXELES (#446).
 *
 * FREE desbloquea: cada tirador se mueve libre y el encuadre se queda como esta. ORIGINAL es
 * la proporcion de la foto tal cual esta girada (los cuartos de vuelta ya cuentan en
 * [pixelRatio] a traves de frameAspect). El resto son valores fijos de Snapseed. La relacion
 * es de PIXELES a proposito: el recorte se guarda normalizado 0..1, asi que un 1:1 en pixeles
 * no es un 1:1 en unidades normalizadas salvo que el lienzo sea cuadrado.
 */
enum class CropRatio(val ratio: Float?) {
    FREE(null),
    ORIGINAL(null),
    SQUARE(1f),
    THREE_TWO(3f / 2f),
    TWO_THREE(2f / 3f),
    FOUR_THREE(4f / 3f),
    THREE_FOUR(3f / 4f),
    SIXTEEN_NINE(16f / 9f),
    NINE_SIXTEEN(9f / 16f);

    /** Proporcion en pixeles, o null para Libre. ORIGINAL usa la del lienzo girado. */
    fun pixelRatio(frameAspect: Float): Float? = when (this) {
        FREE -> null
        ORIGINAL -> frameAspect
        else -> ratio
    }
}

/**
 * Redimensionado del recorte con la proporcion bloqueada (#446). Todo lo que hay aqui es
 * matematico y determinista para poder probarlo sin UI: recibe el rectangulo normalizado, el
 * tirador arrastrado y la posicion del dedo (tambien normalizada), y devuelve el rectangulo
 * nuevo con la proporcion de pixeles exacta.
 *
 * Reglas de comportamiento elegidas y documentadas:
 * - Esquinas: la esquina opuesta queda anclada y la arrastrada se proyecta sobre su diagonal,
 *   asi el encuadre crece o mengua proporcional a la distancia al ancla.
 * - Bordes: el borde opuesto queda fijo y la dimension perpendicular se ajusta simetricamente
 *   alrededor de la linea central del encuadre.
 * - Todo se recorta a 0..1 y respeta un tamano minimo por lado. Si el rango valido queda vacio
 *   (proporcion extrema sin espacio), se devuelve el encuadre mas grande que aun cabe.
 */
object CropRatioMath {

    /** Menor escala (alto) que respeta [minSize] en las dos dimensiones con ancho/alto = q. */
    private fun minK(q: Float, minSize: Float): Float = max(minSize, minSize / q)

    /** Ajusta v a [lo, hi]; si el rango esta vacio devuelve hi, el mayor que aun cabe. */
    private fun clamp(v: Float, lo: Float, hi: Float): Float =
        if (lo <= hi) v.coerceIn(lo, hi) else hi

    /** Escala k (alto) para que la esquina arrastrada quede lo mas cerca de (u, v) desde el ancla. */
    private fun cornerK(u: Float, v: Float, q: Float): Float = (q * u + v) / (q * q + 1f)

    fun resizeLocked(
        g: GeometryModel,
        handle: CropHandle,
        dx: Float,
        dy: Float,
        ratio: Float,
        frameAspect: Float,
        minSize: Float
    ): GeometryModel {
        // Ancho/alto NORMALIZADO que produce `ratio` en pixeles: (w_norm/h_norm) * frameAspect = ratio.
        val q = ratio / frameAspect
        val l = g.cropLeft
        val t = g.cropTop
        val r = g.cropRight
        val b = g.cropBottom
        val cx = (l + r) / 2f
        val cy = (t + b) / 2f
        val kMin = minK(q, minSize)
        var nl = l
        var nt = t
        var nr = r
        var nb = b
        when (handle) {
            CropHandle.TOP_LEFT -> {
                val k = clamp(cornerK(r - dx, b - dy, q), kMin, min(r / q, b))
                nl = r - q * k
                nt = b - k
            }
            CropHandle.TOP_RIGHT -> {
                val k = clamp(cornerK(dx - l, b - dy, q), kMin, min((1f - l) / q, b))
                nr = l + q * k
                nt = b - k
            }
            CropHandle.BOTTOM_LEFT -> {
                val k = clamp(cornerK(r - dx, dy - t, q), kMin, min(r / q, 1f - t))
                nl = r - q * k
                nb = t + k
            }
            CropHandle.BOTTOM_RIGHT -> {
                val k = clamp(cornerK(dx - l, dy - t, q), kMin, min((1f - l) / q, 1f - t))
                nr = l + q * k
                nb = t + k
            }
            CropHandle.LEFT -> {
                val w = clamp(r - dx, max(minSize, minSize * q), min(r, q * 2f * min(cy, 1f - cy)))
                val h = w / q
                nl = r - w
                nt = cy - h / 2f
                nb = cy + h / 2f
            }
            CropHandle.RIGHT -> {
                val w = clamp(dx - l, max(minSize, minSize * q), min(1f - l, q * 2f * min(cy, 1f - cy)))
                val h = w / q
                nr = l + w
                nt = cy - h / 2f
                nb = cy + h / 2f
            }
            CropHandle.TOP -> {
                val h = clamp(b - dy, minK(q, minSize), min(b, 2f * min(cx, 1f - cx) / q))
                val w = h * q
                nt = b - h
                nl = cx - w / 2f
                nr = cx + w / 2f
            }
            CropHandle.BOTTOM -> {
                val h = clamp(dy - t, minK(q, minSize), min(1f - t, 2f * min(cx, 1f - cx) / q))
                val w = h * q
                nb = t + h
                nl = cx - w / 2f
                nr = cx + w / 2f
            }
        }
        return g.copy(cropLeft = nl, cropTop = nt, cropRight = nr, cropBottom = nb)
    }
}

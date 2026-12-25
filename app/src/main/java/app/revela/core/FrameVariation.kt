package app.revela.core

/**
 * Variaciones de cada estilo de marco (#426).
 *
 * Cada estilo tiene un numero pequeno de variaciones: el mismo look con un parametro suyo
 * cambiado (la distancia de la linea interior, el radio de las esquinas, la longitud de los
 * brazos, la anchura de la banda de pelicula, el alto del pie de la instantanea). La
 * variacion 0 es SIEMPRE la de fabrica: los mismos numeros que dibujaba el marco antes de
 * que existiera esto, para que una sesion vieja se renderice pixel a pixel igual.
 *
 * El ciclo es puro y vive aqui para poder medirlo sin dispositivo: tocar el chip elegido
 * pasa a la variacion siguiente y al llegar al final vuelve a la 0. Elegir otro estilo
 * vuelve a la 0 (lo hace la interfaz al copiar el edit).
 */
object FrameVariation {

    /** Cuantas variaciones tiene un estilo. */
    fun count(style: String): Int = when (style) {
        FrameStyle.SOLID -> 2
        FrameStyle.INSET, FrameStyle.DOUBLE, FrameStyle.ROUNDED, FrameStyle.CORNERS,
        FrameStyle.FILM, FrameStyle.POLAROID, FrameStyle.HAIRLINE -> 3
        else -> 1
    }

    /**
     * La variacion guardada, llevada a rango: lo que venga de una sesion vieja (sin el
     * campo) es 0, y un numero fuera de rango envuelve como el ciclo en vez de romper el
     * render.
     */
    fun normalise(style: String, variation: Int): Int {
        val c = count(style)
        return if (c <= 0) 0 else ((variation % c) + c) % c
    }

    /** La variacion siguiente, envolviendo a 0 despues de la ultima. */
    fun cycle(style: String, current: Int): Int {
        val c = count(style)
        return if (c <= 0) 0 else (normalise(style, current) + 1) % c
    }
}

/**
 * Los numeros de una variacion. Cada campo es el parametro que una variacion cambia, con el
 * valor de fabrica por defecto: construir [FrameSpec] a secas es exactamente lo que dibujaba
 * el marco antes de #426.
 */
data class FrameSpec(
    /** Distancia de la linea interior del Inserto, en unidades del grosor. */
    val insetGap: Float = 1.6f,
    /** Cuanto se corre la linea interior del Doble, en unidades del grosor. */
    val doubleShift: Float = 0f,
    /** Radio de las esquinas del Redondeado, en unidades del grosor. */
    val cornerRadius: Float = 2f,
    /** Longitud de los brazos de Esquinas, en fraccion del lado menor. */
    val cornerLen: Float = 0.12f,
    /** Anchura de la banda de Pelicula, en unidades del grosor. */
    val filmBand: Float = 2.5f,
    /** En cuantas perforaciones se reparte el ancho de Pelicula. */
    val filmHoles: Float = 16f,
    /** Alto del pie de Instantanea, en unidades del grosor. */
    val polaroidPie: Float = 3f,
    /** Donde cae la linea de Filigrana, en unidades del grosor. */
    val hairlineOffset: Float = 1f,
    /** Si el Solido anade una linea interior fina de eco. */
    val solidInner: Boolean = false
)

/**
 * Una figura del marco en numeros puros, sin android.graphics. La dibuja TextCompositor con
 * su Canvas y la rasteriza el test de golden con su propio pintor de cobertura.
 */
sealed interface FrameShape {
    data class RectStroke(val l: Float, val t: Float, val r: Float, val b: Float, val width: Float) : FrameShape
    data class RectFill(val l: Float, val t: Float, val r: Float, val b: Float) : FrameShape
    data class RoundRectStroke(
        val l: Float, val t: Float, val r: Float, val b: Float,
        val rx: Float, val ry: Float, val width: Float
    ) : FrameShape
    data class RoundRectClear(
        val l: Float, val t: Float, val r: Float, val b: Float,
        val rx: Float, val ry: Float
    ) : FrameShape
    data class Line(val x0: Float, val y0: Float, val x1: Float, val y1: Float, val width: Float) : FrameShape
}

/** La geometria del marco para un estilo y una variacion, en numeros puros. */
object FrameGeometry {

    /** La variacion de [style] llevada a rango y traducida a sus numeros. */
    fun spec(style: String, variation: Int): FrameSpec {
        val v = FrameVariation.normalise(style, variation)
        return when (style) {
            FrameStyle.SOLID -> FrameSpec(solidInner = v == 1)
            FrameStyle.INSET -> FrameSpec(insetGap = when (v) { 0 -> 1.6f; 1 -> 1.2f; else -> 2.4f })
            FrameStyle.DOUBLE -> FrameSpec(doubleShift = when (v) { 0 -> 0f; 1 -> -0.3f; else -> 0.2f })
            FrameStyle.ROUNDED -> FrameSpec(cornerRadius = when (v) { 0 -> 2f; 1 -> 4f; else -> 8f })
            FrameStyle.CORNERS -> FrameSpec(cornerLen = when (v) { 0 -> 0.12f; 1 -> 0.20f; else -> 0.07f })
            FrameStyle.FILM -> FrameSpec(
                filmBand = if (v == 2) 3.4f else 2.5f,
                filmHoles = if (v == 1) 22f else 16f
            )
            FrameStyle.POLAROID -> FrameSpec(polaroidPie = when (v) { 0 -> 3f; 1 -> 4.2f; else -> 2.2f })
            FrameStyle.HAIRLINE -> FrameSpec(hairlineOffset = when (v) { 0 -> 1f; 1 -> 0.6f; else -> 1.4f })
            else -> FrameSpec()
        }
    }

    /** Las figuras que dibujan [style] y [variation] sobre una caja w x h con grosor t. */
    fun shapes(style: String, variation: Int, w: Float, h: Float, t: Float): List<FrameShape> {
        val s = spec(style, variation)
        return when (style) {
            FrameStyle.INSET -> {
                val d = t * s.insetGap
                listOf(
                    FrameShape.RectStroke(t / 2f, t / 2f, w - t / 2f, h - t / 2f, t),
                    FrameShape.RectStroke(d, d, w - d, h - d, (t * 0.12f).coerceAtLeast(1f))
                )
            }

            FrameStyle.DOUBLE -> {
                val line = (t * 0.35f).coerceAtLeast(1f)
                val outer = line / 2f
                val inner = t - line / 2f + t * s.doubleShift
                listOf(
                    FrameShape.RectStroke(outer, outer, w - outer, h - outer, line),
                    FrameShape.RectStroke(inner, inner, w - inner, h - inner, line)
                )
            }

            FrameStyle.ROUNDED -> {
                val r = t * s.cornerRadius
                listOf(FrameShape.RoundRectStroke(t / 2f, t / 2f, w - t / 2f, h - t / 2f, r, r, t))
            }

            FrameStyle.CORNERS -> {
                val len = minOf(w, h) * s.cornerLen
                val o = t / 2f
                listOf(
                    FrameShape.Line(o, o, o + len, o, t),
                    FrameShape.Line(o, o, o, o + len, t),
                    FrameShape.Line(w - o, o, w - o - len, o, t),
                    FrameShape.Line(w - o, o, w - o, o + len, t),
                    FrameShape.Line(o, h - o, o + len, h - o, t),
                    FrameShape.Line(o, h - o, o, h - o - len, t),
                    FrameShape.Line(w - o, h - o, w - o - len, h - o, t),
                    FrameShape.Line(w - o, h - o, w - o, h - o - len, t)
                )
            }

            FrameStyle.FILM -> {
                val band = minOf(t * s.filmBand, h * 0.14f)
                val holeW = w / s.filmHoles
                val holeH = minOf(band * 0.45f, holeW * 0.8f)
                val gap = holeW * 0.6f
                val out = ArrayList<FrameShape>(16)
                out.add(FrameShape.RectFill(0f, 0f, w, band))
                out.add(FrameShape.RectFill(0f, h - band, w, h))
                out.add(FrameShape.RectFill(0f, 0f, t, h))
                out.add(FrameShape.RectFill(w - t, 0f, w, h))
                var x = gap
                while (x + holeW < w - gap) {
                    val r = holeH * 0.25f
                    out.add(FrameShape.RoundRectClear(x, (band - holeH) / 2f, x + holeW, (band + holeH) / 2f, r, r))
                    out.add(FrameShape.RoundRectClear(x, h - (band + holeH) / 2f, x + holeW, h - (band - holeH) / 2f, r, r))
                    x += holeW + gap
                }
                out
            }

            FrameStyle.POLAROID -> {
                val pie = minOf(t * s.polaroidPie, h * 0.22f)
                listOf(
                    FrameShape.RectFill(0f, 0f, w, t),
                    FrameShape.RectFill(0f, 0f, t, h),
                    FrameShape.RectFill(w - t, 0f, w, h),
                    FrameShape.RectFill(0f, h - pie, w, h)
                )
            }

            FrameStyle.HAIRLINE -> {
                val off = t * s.hairlineOffset
                val thin = (t * 0.15f).coerceAtLeast(1f)
                listOf(FrameShape.RectStroke(off, off, w - off, h - off, thin))
            }

            else -> {
                val out = ArrayList<FrameShape>(2)
                out.add(FrameShape.RectStroke(t / 2f, t / 2f, w - t / 2f, h - t / 2f, t))
                if (s.solidInner) {
                    val d = t * 2f
                    out.add(FrameShape.RectStroke(d, d, w - d, h - d, (t * 0.12f).coerceAtLeast(1f)))
                }
                out
            }
        }
    }
}

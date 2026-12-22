package app.revela.core

import app.revela.render.BaseImage
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Balance de blancos automatico y por cuentagotas (#73).
 *
 * Una dominante de color es la unica correccion que el ojo no sabe marcar a mano, porque
 * el ojo se adapta a ella: moviendo la temperatura a pulso en una foto bajo bombillas
 * calidas uno se pasa siempre, la foto parece bien de camino y mal al volver a ella al
 * dia siguiente.
 *
 * LIMITE del modelo, que conviene saber antes de culpar al estimador: la herramienta
 * mueve el verde con un factor 1 - 0,15 * tinte, asi que una dominante verde de mas del
 * 15 % deja el tinte en el tope y no se corrige del todo. Ese coeficiente NO se toca
 * aqui: cambiarlo cambiaria el render de todas las pilas ya guardadas.
 *
 * Lo que sale de aqui NO es una correccion aplicada: son la temperatura y el tinte que
 * la producen, que el usuario sigue pudiendo mover despues. Por eso no hace falta
 * guardar el punto que se toco: el resultado ya esta en los dos parametros, que no
 * dependen del tamano con el que se este mirando la foto, y la vista previa y la
 * exportacion no pueden discrepar.
 */
object WhiteBalanceMath {

    /** Lo que hay que poner en la herramienta para neutralizar la dominante medida. */
    data class Neutral(val temperature: Float, val tint: Float)

    /** Por que un punto no sirve para medir la dominante. */
    enum class Problem {
        /** Algun canal esta al tope: ya no se sabe de que color era. */
        CLIPPED,

        /** Tan oscuro que lo que se mide es ruido, no luz. */
        TOO_DARK,

        /**
         * El punto cae en el relleno que metio Expand, que no es foto: su color lo invento
         * el relleno copiando el borde, asi que leerle una dominante no dice nada (#285).
         */
        NOT_PHOTO
    }

    sealed interface Pick {
        data class Ok(val neutral: Neutral) : Pick
        data class Failed(val problem: Problem) : Pick
    }

    /** Por encima de esto un canal esta al tope y el pixel no dice nada del iluminante. */
    private const val CLIPPED = 250

    /** Por debajo de esto el pixel es ruido. */
    private const val FLOOR = 16

    /** Lado del cuadrado que promedia el cuentagotas, en fraccion del lado menor. */
    private const val PICK_SIDE = 0.03f

    /**
     * Lado minimo del cuadrado del cuentagotas, en pixeles.
     *
     * Sin este suelo, en una vista previa pequena el cuadrado se queda en un pixel y un
     * pixel de ruido arrastra la medida entera.
     */
    private const val PICK_MIN = 9

    /**
     * Temperatura y tinte que vuelven neutro un iluminante medido (r, g, b en 0..255).
     *
     * Se resuelve contra el modelo que ya usa [ColorMath.buildLuts], donde la temperatura
     * sube el rojo y baja el azul en la misma proporcion y el tinte mueve el verde:
     * no es un modelo fisico de temperatura de color, pero es el que aplica la
     * herramienta, y calcular contra otro daria numeros que al aplicarse no corrigen.
     */
    fun fromIlluminant(r: Float, g: Float, b: Float): Neutral {
        val er = max(r, 1f)
        val eg = max(g, 1f)
        val eb = max(b, 1f)
        // mulR / mulB tiene que compensar la razon del iluminante, al reves.
        val ratio = eb / er
        val t = (4f * (ratio - 1f) / (ratio + 1f)).coerceIn(-1f, 1f)
        // El tinte se calcula con la temperatura YA recortada, no con la ideal: si la
        // dominante es tan fuerte que la temperatura se queda en el tope, el verde tiene
        // que corregirse contra lo que de verdad se va a aplicar.
        val rbGain = sqrt(1f - 0.0625f * t * t)
        val q = sqrt(er * eb) / eg
        val tint = ((1f - q * rbGain) / 0.15f).coerceIn(-1f, 1f)
        return Neutral(t, tint)
    }

    /**
     * Estima la dominante de la imagen entera.
     *
     * Mundo gris por si solo es mal estimador justo en las fotos mas frecuentes: en un
     * plato de comida, en un cesped o en un cielo, el color dominante es el del sujeto y
     * no el de la luz, y mundo gris lo quita. Punto blanco por si solo se juega todo a
     * los pixeles mas claros, que en un contraluz son una nube quemada. Se combinan en
     * su media geometrica, que es lo que sostiene cada uno donde el otro falla.
     */
    fun auto(image: BaseImage): Neutral {
        val stepX = maxOf(1, image.width / 256)
        val stepY = maxOf(1, image.height / 256)
        var sr = 0.0
        var sg = 0.0
        var sb = 0.0
        var n = 0L
        val lumHist = IntArray(256)
        var y = 0
        while (y < image.height) {
            val row = y * image.width
            var x = 0
            while (x < image.width) {
                val p = image.pixels[row + x]
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                if (usable(r, g, b)) {
                    sr += r
                    sg += g
                    sb += b
                    n++
                    lumHist[luma(r, g, b)]++
                }
                x += stepX
            }
            y += stepY
        }
        // Una foto entera quemada o entera negra no tiene de donde medir: mejor no tocar
        // nada que inventarse una correccion.
        if (n < MIN_SAMPLES) return Neutral(0f, 0f)

        val gwR = (sr / n).toFloat()
        val gwG = (sg / n).toFloat()
        val gwB = (sb / n).toFloat()

        // Punto blanco: el 5 % mas claro de lo que vale, no el pixel mas claro, que en
        // una foto con ruido es un pixel cualquiera.
        val want = maxOf(1L, n / 20)
        var acc = 0L
        var cut = 255
        for (v in 255 downTo 0) {
            acc += lumHist[v]
            if (acc >= want) {
                cut = v
                break
            }
        }
        var wr = 0.0
        var wg = 0.0
        var wb = 0.0
        var wn = 0L
        y = 0
        while (y < image.height) {
            val row = y * image.width
            var x = 0
            while (x < image.width) {
                val p = image.pixels[row + x]
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                if (usable(r, g, b) && luma(r, g, b) >= cut) {
                    wr += r
                    wg += g
                    wb += b
                    wn++
                }
                x += stepX
            }
            y += stepY
        }
        if (wn == 0L) return fromIlluminant(gwR, gwG, gwB)
        val wpR = (wr / wn).toFloat()
        val wpG = (wg / wn).toFloat()
        val wpB = (wb / wn).toFloat()

        return fromIlluminant(
            sqrt(gwR * wpR),
            sqrt(gwG * wpG),
            sqrt(gwB * wpB)
        )
    }

    /**
     * Mide la dominante en el punto que toco el usuario (coordenadas 0..1 sobre la foto).
     *
     * Esto no es un estimador, es una medida: el usuario senala algo que sabe que es
     * neutro (una pared blanca, un folio, una carta de grises) y la correccion sale de
     * ese pixel. Por eso gana a la automatica siempre que haya algo neutro en el encuadre.
     *
     * Se promedia un cuadrado pequeno y no un pixel suelto, porque un pixel solo trae
     * tanto ruido como senal.
     */
    fun pick(image: BaseImage, nx: Float, ny: Float): Pick {
        if (image.width <= 0 || image.height <= 0) return Pick.Failed(Problem.TOO_DARK)
        val side = max(PICK_MIN, (min(image.width, image.height) * PICK_SIDE).toInt())
        val cx = (nx * image.width).toInt().coerceIn(0, image.width - 1)
        val cy = (ny * image.height).toInt().coerceIn(0, image.height - 1)
        val x0 = (cx - side / 2).coerceIn(0, image.width - 1)
        val x1 = (cx + side / 2).coerceIn(0, image.width - 1)
        val y0 = (cy - side / 2).coerceIn(0, image.height - 1)
        val y1 = (cy + side / 2).coerceIn(0, image.height - 1)
        var sr = 0.0
        var sg = 0.0
        var sb = 0.0
        var n = 0L
        var clipped = 0L
        var dark = 0L
        var total = 0L
        for (y in y0..y1) {
            val row = y * image.width
            for (x in x0..x1) {
                val p = image.pixels[row + x]
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                total++
                when {
                    max(r, max(g, b)) > CLIPPED -> clipped++
                    max(r, max(g, b)) < FLOOR -> dark++
                    else -> {
                        sr += r
                        sg += g
                        sb += b
                        n++
                    }
                }
            }
        }
        // Un punto quemado o negro se rechaza con su motivo en vez de devolver una
        // correccion disparatada: el usuario tiene que saber que tocar otra cosa.
        if (n * 2 < total) {
            return Pick.Failed(if (clipped >= dark) Problem.CLIPPED else Problem.TOO_DARK)
        }
        return Pick.Ok(fromIlluminant((sr / n).toFloat(), (sg / n).toFloat(), (sb / n).toFloat()))
    }

    /** Minimo de muestras utiles para que la media signifique algo. */
    private const val MIN_SAMPLES = 64L

    private fun usable(r: Int, g: Int, b: Int): Boolean {
        val mx = max(r, max(g, b))
        return mx in FLOOR..CLIPPED
    }

    private fun luma(r: Int, g: Int, b: Int): Int = (r * 299 + g * 587 + b * 114) / 1000
}

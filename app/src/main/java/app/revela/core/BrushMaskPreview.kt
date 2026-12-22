package app.revela.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * La capa que se dibuja encima de la foto para ENSENAR lo que ya se ha pintado con el
 * pincel (#271).
 *
 * No vale con repintar los circulos de los trazos: desde #270 cada pincelada lleva su
 * propia intensidad y una a cero es un borrador, asi que la unica forma honesta de
 * ensenarlo es componerlas igual que las compone el render y pintar el RESULTADO. Lo
 * borrado sale transparente, que es justo lo que hace.
 *
 * Se calcula en pequeno: es una ayuda visual, no la foto, y asi mover el dedo no cuesta
 * nada. El tinte se escala al tamano del lienzo al dibujarlo.
 */
object BrushMaskPreview {

    /** Lado mayor del tinte. Por encima de esto no se gana nada que se vea. */
    const val MAX_SIDE = 320

    /**
     * Color del tinte, 0xRRGGBB. Rojo porque el azul ya es el trazo en curso y el verde
     * son las mascaras de capa: tres cosas distintas, tres colores distintos.
     */
    const val TINT = 0xF44336

    /** Lo opaco que llega a ponerse una zona pintada al maximo. */
    const val MAX_ALPHA = 0.55f

    /** Tamano del tinte para un lienzo, conservando la proporcion y sin pasar de 1 px. */
    fun size(w: Int, h: Int): Pair<Int, Int> {
        if (w <= 0 || h <= 0) return Pair(0, 0)
        val mayor = max(w, h)
        if (mayor <= MAX_SIDE) return Pair(w, h)
        val escala = MAX_SIDE.toFloat() / mayor
        return Pair(max(1, (w * escala).roundToInt()), max(1, (h * escala).roundToInt()))
    }

    /**
     * Tinte ARGB de una capa de pincel: transparente donde no hay nada y cada vez mas
     * opaco cuanto mas fuerte este pintado. [color] va en 0xRRGGBB.
     *
     * El signo no se dibuja: aclarar un 50% y oscurecer un 50% se ven igual de pintados,
     * porque la pregunta que responde esto es DONDE y CUANTO, y de si sube o baja ya
     * informa el mando.
     */
    fun argb(
        edit: Edit.Brush?,
        w: Int,
        h: Int,
        color: Int,
        geometry: GeometryModel? = null
    ): IntArray {
        val (tw, th) = size(w, h)
        val out = IntArray(max(0, tw * th))
        if (edit == null || out.isEmpty() || BrushStrokes.isEmpty(edit)) return out
        // El tamano del pincel se mide contra el encuadre, igual que en el render (#292):
        // [w] x [h] es el lienzo, y el recorte dice que parte de el se ve.
        val value = BrushMath.buildValue(
            BrushStrokes.dabs(edit), tw, th,
            geometry?.let { FrameWindow.of(it, tw, th) }
        )
        val rgb = color and 0xFFFFFF
        for (i in out.indices) {
            val fuerza = min(1f, abs(value[i]))
            if (fuerza <= 0f) continue
            val a = (fuerza * MAX_ALPHA * 255f).roundToInt().coerceIn(0, 255)
            out[i] = (a shl 24) or rgb
        }
        return out
    }
}

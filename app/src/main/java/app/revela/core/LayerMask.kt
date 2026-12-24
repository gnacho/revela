package app.revela.core

import kotlinx.serialization.Serializable

/**
 * Mascara de una capa: donde se aplica esa edicion concreta.
 *
 * Sin trazos la capa se aplica entera, que es el comportamiento de siempre. Con trazos
 * se aplica solo donde se pinto (o justo al reves si [inverted]), con el mismo borde
 * suave del pincel, asi que el limite no se ve como un recorte.
 */
@Serializable
data class LayerMask(
    val strokes: List<HealStroke> = emptyList(),
    val inverted: Boolean = false,
    /**
     * Opacidad 0..1 de cada trazo, en el orden de [strokes] (#408). La que falte vale 1, asi
     * que una mascara guardada antes, sin este campo, se pinta igual que siempre. Un trazo a
     * 0 es la goma del pincel de Pilas de Snapseed: quita lo pintado antes debajo de el.
     */
    val opacities: List<Float> = emptyList()
) {
    /** Una mascara sin trazos no restringe nada: la capa se pinta completa. */
    val isEmpty: Boolean get() = strokes.isEmpty()

    companion object {
        /** Niveles del pincel de Pilas de Snapseed: 0 (goma), 25, 50, 75 y 100. */
        val OPACITY_STEPS = listOf(0f, 0.25f, 0.5f, 0.75f, 1f)

        /**
         * Mascara con opacidades, sin guardar la lista si todas son 1: asi una mascara
         * pintada solo a 100 se serializa exactamente como antes.
         */
        fun of(strokes: List<HealStroke>, inverted: Boolean, opacities: List<Float>): LayerMask =
            LayerMask(strokes, inverted, if (opacities.all { it >= 1f }) emptyList() else opacities)
    }

    /** Opacidad del trazo [i]: la guardada, o 1 si no hay. */
    fun opacityOf(i: Int): Float = opacities.getOrElse(i) { 1f }.coerceIn(0f, 1f)
}

object MaskMath {

    /**
     * Densidad 0..1 de la mascara en el tamano del marco, o null si no restringe nada.
     *
     * Invertida: el trazo marca lo que se EXCLUYE. Se calcula igual y se resta de 1, de
     * forma que el borde suave sigue siendo suave por los dos lados.
     */
    fun density(mask: LayerMask?, w: Int, h: Int, window: FrameWindow? = null): FloatArray? {
        if (mask == null || mask.isEmpty) return null
        val d = if (mask.strokes.indices.all { mask.opacityOf(it) >= 1f }) {
            BrushMath.buildDensity(mask.strokes, w, h, window)
        } else {
            compose(mask, w, h, window)
        }
        if (mask.inverted) {
            for (i in d.indices) d[i] = 1f - d[i]
        }
        return d
    }

    /**
     * Trazos con opacidad, en orden (#408). Donde el trazo sube la mascara se queda con el
     * mayor, `max(v, opacidad * d)`: con todo a 1 es la misma union de siempre. Donde la
     * baja, se acerca a su opacidad segun lo que pese el trazo, `v + (opacidad - v) * d`:
     * a 0 es una goma con el mismo borde suave que el pincel.
     */
    private fun compose(mask: LayerMask, w: Int, h: Int, window: FrameWindow?): FloatArray {
        val v = FloatArray(w * h)
        for ((n, stroke) in mask.strokes.withIndex()) {
            val op = mask.opacityOf(n)
            val d = BrushMath.buildDensity(listOf(stroke), w, h, window)
            for (i in v.indices) {
                val peso = d[i]
                if (peso <= 0f) continue
                v[i] = if (op >= v[i]) maxOf(v[i], op * peso) else v[i] + (op - v[i]) * peso
            }
        }
        return v
    }

    /**
     * Mezcla el resultado de una capa con la imagen que habia antes, segun la densidad.
     *
     * [after] es el buffer donde ya se aplico la capa y queda con la mezcla; [before] es
     * la copia de como estaba. Alfa intacto: la mascara no hace transparente nada.
     */
    fun blendInPlace(after: IntArray, before: IntArray, density: FloatArray) {
        for (i in after.indices) {
            val d = density[i]
            if (d >= 1f) continue
            if (d <= 0f) {
                after[i] = before[i]
                continue
            }
            val a = after[i]
            val b = before[i]
            val r = lerp((b shr 16) and 0xFF, (a shr 16) and 0xFF, d)
            val g = lerp((b shr 8) and 0xFF, (a shr 8) and 0xFF, d)
            val bl = lerp(b and 0xFF, a and 0xFF, d)
            after[i] = (a and 0xFF000000.toInt()) or (r shl 16) or (g shl 8) or bl
        }
    }

    private fun lerp(from: Int, to: Int, t: Float): Int =
        (from + (to - from) * t).toInt().coerceIn(0, 255)
}

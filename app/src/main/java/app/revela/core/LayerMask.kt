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
    val inverted: Boolean = false
) {
    /** Una mascara sin trazos no restringe nada: la capa se pinta completa. */
    val isEmpty: Boolean get() = strokes.isEmpty()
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
        val d = BrushMath.buildDensity(mask.strokes, w, h, window)
        if (mask.inverted) {
            for (i in d.indices) d[i] = 1f - d[i]
        }
        return d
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

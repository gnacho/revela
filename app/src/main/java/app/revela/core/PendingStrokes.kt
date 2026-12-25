package app.revela.core

/**
 * Las pasadas que Pincel y Sanacion acumulan antes de "Aplicar" (#391).
 *
 * Los puntos de todas las pasadas van en una sola lista, y [breaks] guarda donde empieza cada
 * pasada a partir de la segunda. Antes todas acababan en UN trazo, y como el render rellena
 * el hueco entre puntos seguidos, el final de una pasada se unia con el principio de la
 * siguiente: curar dos manchas curaba tambien la franja entre ellas.
 */
object PendingStrokes {

    /** Un trazo por pasada, en orden. Los cortes fuera de rango o repetidos se ignoran. */
    fun split(xs: List<Float>, ys: List<Float>, breaks: List<Int>, radius: Float): List<HealStroke> {
        val n = minOf(xs.size, ys.size)
        val cuts = (listOf(0) + breaks.filter { it in 1 until n }.sorted() + n).distinct()
        return cuts.zipWithNext { a, b -> HealStroke(radius, xs.subList(a, b).toList(), ys.subList(a, b).toList()) }
    }

    /**
     * Capa de Pincel con las pasadas en curso ya sumadas a la que hay de ese parametro: la
     * misma cuenta que hace "Aplicar pincelada" (#270, #391), para que la previa en vivo
     * (#455) ensene exactamente lo que va a quedar. Null si no hay nada pendiente.
     */
    @Suppress("LongParameterList")
    fun brushLayer(
        previous: Edit.Brush?,
        param: String,
        xs: List<Float>,
        ys: List<Float>,
        breaks: List<Int>,
        radius: Float,
        amount: Float
    ): Edit.Brush? {
        if (xs.isEmpty() || ys.isEmpty()) return null
        val pasadas = split(xs, ys, breaks, radius)
        return pasadas.drop(1).fold(BrushStrokes.with(previous, param, pasadas.first(), amount)) { acc, st ->
            BrushStrokes.with(acc, param, st, amount)
        }
    }
}

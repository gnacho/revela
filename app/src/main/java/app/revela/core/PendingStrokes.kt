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
}

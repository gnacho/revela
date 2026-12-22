package app.revela.core

/**
 * Como se acumulan las pinceladas de una capa de pincel (#270).
 *
 * El pincel pinta UN parametro sobre la zona que elijas, y hasta ahora la capa solo
 * sabia guardar una brochada: la siguiente sustituia a la anterior y la intensidad era
 * de la capa entera, no de cada pasada. De ahi salian dos cosas raras a la vez: pintar
 * una segunda zona borraba la primera, y pintar con la intensidad a cero no borraba lo
 * tocado sino el parametro completo.
 *
 * La intensidad es de la PINCELADA. Cada pasada se queda con el valor que tenia el mando
 * cuando se dio, asi que el mismo parametro puede ir fuerte en un sitio y flojo en otro, y
 * una pasada a cero es exactamente el borrador: deja a cero lo que toca y no toca el
 * resto.
 */
object BrushStrokes {

    /** Una pincelada con la intensidad que tenia el mando al darla. */
    data class Dab(val stroke: HealStroke, val amount: Float)

    /**
     * Las pinceladas de una capa, cada una con su intensidad.
     *
     * Las sesiones guardadas antes de #270 no tienen la lista de intensidades: llevan una
     * sola para toda la capa. Esas se leen como "todas las pinceladas de esta capa van con
     * ese valor", que es justo lo que hacian, asi que la foto sale igual que antes.
     */
    fun dabs(edit: Edit.Brush): List<Dab> =
        edit.strokes.mapIndexed { i, s -> Dab(s, edit.amounts.getOrElse(i) { edit.amount }) }

    /**
     * La capa con una pincelada mas al final.
     *
     * Al final y no al principio porque el orden importa: lo ultimo que pintas manda sobre
     * lo que ya habia, igual que al pintar de verdad. Es lo que permite repasar una zona
     * para subirla, bajarla o borrarla.
     *
     * [previous] nulo es la primera pincelada de esa capa.
     */
    fun with(previous: Edit.Brush?, param: String, stroke: HealStroke, amount: Float): Edit.Brush {
        val base = previous?.takeIf { it.param == param }
        val old = base?.let { dabs(it) }.orEmpty()
        val all = old + Dab(stroke, amount)
        return Edit.Brush(
            param = param,
            // `amount` deja de mandar, pero se conserva con el de la ultima pincelada: es
            // lo que leeria una version anterior de la app al abrir esta sesion, y asi al
            // menos ve el valor con el que se dejo y no un cero.
            amount = amount,
            strokes = all.map { it.stroke },
            amounts = all.map { it.amount }
        )
    }

    /** Si la capa no pinta nada: sin pinceladas, o todas a cero. */
    fun isEmpty(edit: Edit.Brush): Boolean =
        edit.strokes.isEmpty() || dabs(edit).all { it.amount == 0f }
}

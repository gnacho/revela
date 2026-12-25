package app.revela.core

/**
 * Historial de la visita a Sanacion (#421).
 *
 * Cada trazo o toque se sana en cuanto se levanta el dedo, y los botones de deshacer y
 * rehacer de DENTRO de la herramienta se mueven por los trazos de uno en uno. Esto es solo
 * el estado de la visita: la pila no se toca hasta Aplicar, que mete todos los trazos
 * visibles de una vez como un unico paso de deshacer, como antes.
 *
 * [strokes] guarda la lista completa y [cursor] cuantos de ellos cuentan. Deshacer baja el
 * cursor, rehacer lo sube, y un trazo nuevo descarta el rehacer pendiente (trunca lo que
 * habia despues del cursor). [visible] es lo que se ve y lo que Aplicar confirma: los
 * trazos [0, cursor).
 */
data class HealSession(
    val strokes: List<HealStroke> = emptyList(),
    /** Cuantos trazos de [strokes] cuentan: undo y redo mueven este indice. */
    val cursor: Int = strokes.size
) {

    val canUndo: Boolean get() = cursor > 0
    val canRedo: Boolean get() = cursor < strokes.size

    /** Los trazos que se ven y que Aplicar confirma. */
    val visible: List<HealStroke> get() = strokes.take(cursor)

    /** Anade un trazo al final; si habia rehacer pendiente, se descarta (trunca redo). */
    fun add(stroke: HealStroke): HealSession {
        val next = strokes.take(cursor) + stroke
        return HealSession(next, next.size)
    }

    fun undo(): HealSession = if (canUndo) copy(cursor = cursor - 1) else this

    fun redo(): HealSession = if (canRedo) copy(cursor = cursor + 1) else this
}

package app.revela.core

/**
 * Las pasadas de una visita a Pincel (#466), igual que [HealSession] para Sanacion (#421).
 *
 * Snapseed no tiene boton de aplicar pincelada: cada pasada entra al levantar el dedo, las
 * flechas de dentro de la herramienta se mueven por ellas de una en una, el tick confirma la
 * visita entera y la X la descarta. Antes Revela tenia "Aplicar pincelada" y "Descartar", y
 * cada pincelada aplicada iba directa a la pila, asi que la X ya no podia deshacerla.
 *
 * La pila no se toca hasta el tick: [applyTo] hace sobre una copia la misma cuenta que hacia
 * el boton por cada pasada, con el parametro y la intensidad que tenia el mando al pintarla.
 */
data class BrushSession(
    val passes: List<Pass> = emptyList(),
    /** Cuantas pasadas de [passes] cuentan: deshacer y rehacer mueven este indice. */
    val cursor: Int = passes.size
) {
    /** Una pasada: un trazo con el parametro y la intensidad del momento (#270, #391). */
    data class Pass(val param: String, val stroke: HealStroke, val amount: Float)

    val canUndo: Boolean get() = cursor > 0
    val canRedo: Boolean get() = cursor < passes.size

    /** Las pasadas que se ven y que el tick confirma. */
    val visible: List<Pass> get() = passes.take(cursor)

    /** Anade una pasada al final; si habia rehacer pendiente, se descarta. */
    fun add(pass: Pass): BrushSession {
        val next = passes.take(cursor) + pass
        return BrushSession(next, next.size)
    }

    fun undo(): BrushSession = if (canUndo) copy(cursor = cursor - 1) else this

    fun redo(): BrushSession = if (canRedo) copy(cursor = cursor + 1) else this

    /**
     * Mete las pasadas visibles en [stack], una a una y con la cuenta de siempre: se suman a
     * la capa que ya tenga su parametro y, si borrarlas lo deja todo a cero, la capa se va
     * (una capa que no pinta nada no pinta nada en la lista). Pensado para una copia: cada
     * pasada gasta un paso de deshacer en la pila que recibe.
     */
    fun applyTo(stack: EditStack) {
        for (p in visible) {
            // La capa que [EditStack.apply] va a sustituir, no la ultima del parametro (#470).
            val previa = stack.targetOf(Edit.Brush(param = p.param).toolId) as? Edit.Brush
            val capa = BrushStrokes.with(previa, p.param, p.stroke, p.amount)
            if (BrushStrokes.isEmpty(capa)) stack.removeTool(capa.toolId) else stack.apply(capa)
        }
    }
}

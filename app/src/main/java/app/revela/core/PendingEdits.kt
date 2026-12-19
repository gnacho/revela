package app.revela.core

/**
 * Como se mezcla lo que esta EN CURSO con lo que ya esta en la pila para pintar el
 * preview.
 *
 * El editor ensena siempre el resultado de la pila mas lo que el panel abierto este
 * tocando ahora mismo, que todavia no se ha confirmado con Aplicar. Hay dos formas de
 * estar tocando algo: poner o cambiar una herramienta (un [Edit] en curso) y quitarla
 * (el id de la herramienta que se va). La segunda existe porque "Color" en Blanco y
 * negro no es un ajuste, es deshacer la conversion, y tambien tiene que poder
 * previsualizarse y descartarse al cerrar (#81).
 *
 * Vive aqui y no dentro del Composable para poder fijarla con tests: es la cuenta de
 * la que sale cada fotograma del preview.
 */
object PendingEdits {

    /**
     * @param edits pila guardada, en su orden.
     * @param removalToolId herramienta que se esta quitando sin confirmar, o null.
     * @param working edit en curso sin confirmar, o null.
     */
    fun resolve(edits: List<Edit>, removalToolId: String?, working: Edit?): List<Edit> {
        var list = edits
        if (removalToolId != null) {
            list = list.filterNot { it.toolId == removalToolId }
        }
        if (working != null) {
            // Reemplaza por herramienta, igual que EditStack.apply: una herramienta
            // aparece una sola vez y lo que se toca ahora pasa al final de la pila.
            list = list.filterNot { it.toolId == working.toolId } + working
        }
        return list
    }
}

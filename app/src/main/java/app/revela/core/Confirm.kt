package app.revela.core

/**
 * Que pasa con lo que hay en curso cuando se confirma una herramienta (#164).
 *
 * La regla es una sola, y es la que estaba rota: CONFIRMAR NO CAMBIA LO QUE SE VE. El
 * editor ensena [PendingEdits.resolve] de la pila mas lo que el panel esta tocando, asi
 * que al pulsar el tick la pila tiene que quedarse exactamente con esa lista. Antes el
 * tick descartaba, y de ahi que abrir Noir y confirmar devolviese la foto a color.
 *
 * Vive aqui y no dentro del Composable para poder fijar esa igualdad con un test.
 *
 * Con pasos (#409), [EditStack.apply] y [EditStack.removeTool] ya saben si estan dentro de
 * una visita, asi que esta misma regla coloca la capa nueva en su paso sin saberlo.
 */
object Confirm {

    /**
     * Mete en [stack] lo que el panel tenia en curso.
     *
     * @param removalToolId herramienta que se estaba quitando sin confirmar, o null.
     * @param working edit en curso sin confirmar, o null.
     * @return si la pila ha cambiado, para saber si hay que repintar y guardar.
     */
    fun applyTo(stack: EditStack, removalToolId: String?, working: Edit?): Boolean {
        var changed = false
        if (removalToolId != null) {
            stack.removeTool(removalToolId)
            changed = true
        }
        if (working != null) {
            stack.apply(working)
            changed = true
        }
        return changed
    }
}

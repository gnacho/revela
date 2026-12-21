package app.revela.core

/**
 * Que significa "atras" en el editor (#227).
 *
 * Antes no significaba nada: no habia manejo del gesto, asi que terminaba la actividad
 * desde cualquier sitio y se llevaba por delante lo que hubiera sin confirmar en la
 * herramienta abierta. El orden es de dentro hacia fuera, que es lo que hace el resto de
 * la app con sus botones: primero se cierra la herramienta, luego el panel de abajo,
 * luego se vuelve a la biblioteca, y solo entonces se sale.
 *
 * La decision vive aqui, y no suelta en el `BackHandler`, porque lo unico que tiene este
 * arreglo es justamente ese orden y hay que poder probarlo sin pantalla.
 */
enum class BackAction {
    /** Salir de la herramienta activa descartando lo que estuviera en curso. */
    CLOSE_TOOL,

    /** Cerrar el panel inferior (rejilla de herramientas, carrusel de estilos). */
    CLOSE_PANEL,

    /** Dejar el editor y volver a la biblioteca. */
    GO_HOME
}

object EditorBack {

    /**
     * [toolOpen] hay una herramienta activa; [panelOpen] el panel inferior esta desplegado.
     *
     * Hoy no pueden ser ciertos los dos a la vez - abrir una herramienta cierra el panel -
     * pero el orden se decide aqui igualmente para que no dependa de que eso siga siendo
     * verdad manana.
     */
    fun next(toolOpen: Boolean, panelOpen: Boolean): BackAction = when {
        toolOpen -> BackAction.CLOSE_TOOL
        panelOpen -> BackAction.CLOSE_PANEL
        else -> BackAction.GO_HOME
    }
}

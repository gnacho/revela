package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * El orden del boton atras en el editor (#227).
 *
 * Medido en API 37 antes del arreglo: atras terminaba la actividad con la herramienta
 * abierta y un arrastre sin confirmar, asi que el trabajo en curso desaparecia con la
 * app. Aqui se fija el orden de dentro hacia fuera que cumple el resto de la pantalla.
 */
class EditorBackTest {

    @Test
    fun `con una herramienta abierta se cierra la herramienta`() {
        assertEquals(BackAction.CLOSE_TOOL, EditorBack.next(toolOpen = true, panelOpen = false))
    }

    @Test
    fun `la herramienta manda sobre el panel de abajo`() {
        assertEquals(
            BackAction.CLOSE_TOOL,
            EditorBack.next(toolOpen = true, panelOpen = true),
            "lo de dentro se cierra antes que lo de fuera"
        )
    }

    @Test
    fun `sin herramienta pero con el panel abierto se cierra el panel`() {
        assertEquals(BackAction.CLOSE_PANEL, EditorBack.next(toolOpen = false, panelOpen = true))
    }

    @Test
    fun `sin nada abierto se vuelve a la biblioteca`() {
        assertEquals(
            BackAction.GO_HOME,
            EditorBack.next(toolOpen = false, panelOpen = false),
            "nunca se sale de la app directamente desde el editor"
        )
    }

    @Test
    fun `los niveles son tres y ninguno es salir de la app`() {
        // Salir no es una opcion que decida esta funcion: lo hace el sistema cuando ya no
        // queda nada que cerrar, y eso solo pasa en la biblioteca, que no tiene handler.
        assertEquals(
            listOf(BackAction.CLOSE_TOOL, BackAction.CLOSE_PANEL, BackAction.GO_HOME),
            BackAction.entries.toList(),
            "si se anade un nivel hay que colocarlo en el orden a proposito"
        )
    }
}

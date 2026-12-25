package app.revela.core

/**
 * Comparar dentro de una herramienta abierta (#370).
 *
 * Fuera de una herramienta, el ojo de la barra ensena la foto tal como entro. Dentro, la
 * pregunta es otra: "¿esto queda mejor que antes de abrir el panel?". Por eso lo que se
 * pinta mientras se mantiene pulsado es la pila tal como estaba AL ABRIR la herramienta, y
 * no la pila confirmada: Pincel, Selectivo y Corrector escriben en la pila mientras siguen
 * abiertos, asi que la pila "confirmada" ya llevaria media visita dentro.
 */
object ToolCompare {

    /**
     * Ids de herramienta (`EditorTool.id`) en los que el ojo no se ofrece.
     *
     * Recortar y Girar cambian el encuadre, que no viaja en la lista de edits: comparar ahi
     * pintaria lo mismo y el boton pareceria roto. En Mascara lo que se ve es el velo de la
     * mascara, no el efecto, asi que "antes" no significa nada visible.
     */
    val NOT_OFFERED: Set<String> = setOf(Tool.CROP, "rotate", "mask")

    fun offered(toolId: String?): Boolean = toolId != null && toolId !in NOT_OFFERED

    /**
     * Herramientas donde el dedo quieto sobre la foto ya hace algo: pinta o sana nada mas
     * bajar. Ahi un manten pulsado no puede ser "ver el antes" (#441), porque el trazo ya
     * ha empezado; el ojo de la barra sigue disponible.
     */
    val HOLD_BLOCKED: Set<String> = setOf(Tool.BRUSH, Tool.HEAL)

    /**
     * Si mantener pulsada la foto dentro de [toolId] ensena la imagen de antes de abrirla.
     * Snapseed (answer/6155517): "Tap and hold within a Tool or Filter to reveal the before
     * image." Vale donde se ofrece el ojo, menos donde el dedo quieto ya pinta.
     */
    fun holdOffered(toolId: String?): Boolean = offered(toolId) && toolId !in HOLD_BLOCKED

    /**
     * Pila a pintar. Sin comparar, o sin instantanea, lo de siempre: [live]. Comparando, la
     * instantanea con las capas ocultas fuera, igual que [live] ya viene filtrada.
     */
    fun stack(
        live: EditStack,
        atOpen: EditStack?,
        comparing: Boolean,
        hidden: Set<String>
    ): EditStack =
        if (comparing && atOpen != null) LayerList.visibleStack(atOpen, hidden) else live
}

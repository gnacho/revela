package app.revela.core

/**
 * Capa visible en el editor de capas: un edit del stack con su etiqueta y su estado.
 * El stack sigue siendo la unica fuente de verdad de la imagen; las capas ocultas viven
 * aparte (ver [HiddenLayers]) para no ensuciar la serializacion de las ediciones.
 */
data class LayerRow(
    val toolId: String,
    val label: String,
    val hidden: Boolean,
    val tool: String,
    /** Hay una mascara pintada para esta capa. */
    val masked: Boolean = false,
    /** La capa admite mascara (ver [FramePipeline.isMaskable]). */
    val maskable: Boolean = true
)

object LayerList {

    /** Orden de presentacion: el orden real del stack (de la primera a la ultima aplicada). */
    fun rows(
        edits: List<Edit>,
        hidden: Set<String>,
        masks: Map<String, LayerMask> = emptyMap(),
        labelFor: (Edit) -> String
    ): List<LayerRow> =
        edits.map { edit ->
            LayerRow(
                toolId = edit.toolId,
                label = labelFor(edit),
                hidden = edit.toolId in hidden,
                tool = edit.toolId,
                masked = masks[edit.toolId]?.isEmpty == false,
                maskable = FramePipeline.isMaskable(edit)
            )
        }

    /** Edits que se deben renderizar: los que no estan ocultos y no son de valor neutro. */
    fun visibleEdits(edits: List<Edit>, hidden: Set<String>): List<Edit> =
        edits.filterNot { it.toolId in hidden }

    /**
     * La pila tal y como se esta viendo: sin las capas ocultas.
     *
     * Ocultar una capa es como se compara con y sin un ajuste, asi que lo que se pinta es
     * esto y lo que se guarda en el fichero tambien. Las capas ocultas siguen en la pila
     * que se persiste, que es justo lo que permite volver a mostrarlas con sus valores.
     */
    fun visibleStack(stack: EditStack, hidden: Set<String>): EditStack =
        if (hidden.isEmpty()) stack else EditStack(visibleEdits(stack.edits, hidden), stack.masks)
}

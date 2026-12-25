package app.revela.core

/**
 * Capa visible en el editor de capas: un edit del stack con su etiqueta y su estado.
 * El stack sigue siendo la unica fuente de verdad de la imagen; las capas ocultas viven
 * aparte (ver [HiddenLayers]) para no ensuciar la serializacion de las ediciones.
 */
data class LayerRow(
    /** Id de la capa ([EditStack.layerIds]): sobre el actuan ocultar, mascara y borrar. */
    val layerId: String,
    val label: String,
    val hidden: Boolean,
    val tool: String,
    /** Hay una mascara pintada para esta capa. */
    val masked: Boolean = false,
    /** La capa admite mascara (ver [FramePipeline.isMaskable]). */
    val maskable: Boolean = true,
    /**
     * La capa se puede ocultar con el ojo. El encuadre no: "ocultar el recorte" seria
     * devolver la foto entera, y eso no es comparar un ajuste, es otra foto (#205).
     */
    val hideable: Boolean = true,
    /**
     * Parametro que distingue esta capa de sus hermanas de la misma herramienta, o vacio.
     * Ajustar imagen y Pincel dejan una capa por parametro, y sin esto dos filas decian
     * "Ajustar imagen" con papeleras que borraban cosas distintas (#368). Va aparte de
     * [label] y no pegado a el para pintarse como subtitulo: pegado, "Ajustar imagen ·
     * Ambiente" se partia en tres lineas contra los tres botones de la fila.
     */
    val detail: String = "",
    /**
     * La capa va detras del punto de insercion pendiente (#474): no se pinta en la previa
     * mientras se inserta y la hoja la atenua. Se vuelve a aplicar al confirmar.
     */
    val pending: Boolean = false,
    /** Es la capa tras la que caera la proxima edicion ("Insertar despues", #474). */
    val insertionPoint: Boolean = false
)

object LayerList {

    /**
     * Orden de presentacion: el orden real del stack (de la primera a la ultima aplicada).
     *
     * El encuadre va DELANTE de todas y solo si se ha tocado. Delante porque es el marco en
     * cuyas fracciones estan escritas las demas: recortar no se aplica encima de una vineta,
     * define el rectangulo contra el que esa vineta se mide. Y aparece porque antes no
     * aparecia: con la foto recortada y girada 41,7 grados la hoja decia "ninguna edicion"
     * (#205). [geometryLabel] vacio = no ponerla, que es lo que necesitan las llamadas que
     * no tienen de donde sacar el texto traducido.
     */
    fun rows(
        stack: EditStack,
        hidden: Set<String>,
        geometry: GeometryModel = GeometryModel(),
        geometryLabel: String = "",
        detailFor: (Edit) -> String = { "" },
        labelFor: (Edit) -> String
    ): List<LayerRow> {
        val pendientes = afterSlot(stack.layerIds, stack.insertAfter)
        return geometryRow(geometry, geometryLabel) +
            stack.edits.mapIndexed { i, edit ->
                val id = stack.layerIds[i]
                LayerRow(
                    layerId = id,
                    label = labelFor(edit),
                    hidden = id in hidden,
                    tool = edit.toolId,
                    masked = stack.layerMasks[id]?.isEmpty == false,
                    maskable = FramePipeline.isMaskable(edit),
                    detail = detailFor(edit),
                    pending = id in pendientes,
                    insertionPoint = id == stack.insertAfter
                )
            }
    }

    /**
     * Capas que van detras del punto de insercion [slot], o ninguna si no hay slot o ya no
     * esta en la pila (#474).
     *
     * Snapseed, al insertar en mitad de la pila, ensena la foto tal y como estaba en ese
     * paso y pone en gris lo posterior, que se vuelve a aplicar al terminar. Sin esto la
     * previa seguia mostrando las capas de despues y no se veia donde caia la nueva. Es
     * solo cosa de la previa y de la hoja: la pila no cambia, y exportar o la miniatura
     * siguen pintandola entera.
     */
    fun afterSlot(layerIds: List<String>, slot: String?): Set<String> {
        val i = slot?.let { layerIds.indexOf(it) } ?: -1
        return if (i < 0) emptySet() else layerIds.subList(i + 1, layerIds.size).toSet()
    }

    /**
     * Numero de filas que muestra la hoja de ediciones con estos datos: el encuadre (una
     * fila, solo si se toco y hay [geometryLabel]) mas una por cada capa del stack. Las
     * capas ocultas y la capa Develop cuentan: tambien son filas de la hoja, y asi el
     * numero del icono de la barra coincide siempre con lo que se ve al abrirla (#449).
     */
    fun rowCount(
        stack: EditStack,
        geometry: GeometryModel = GeometryModel(),
        geometryLabel: String = ""
    ): Int {
        val geometryRows = if (geometryLabel.isEmpty() || geometry == GeometryModel()) 0 else 1
        return geometryRows + stack.edits.size
    }

    /** Id de la fila del encuadre: la misma herramienta que se abre al tocarla. */
    const val GEOMETRY_ROW = Tool.CROP

    private fun geometryRow(geometry: GeometryModel, label: String): List<LayerRow> =
        if (label.isEmpty() || geometry == GeometryModel()) emptyList()
        else listOf(
            LayerRow(
                layerId = GEOMETRY_ROW,
                label = label,
                hidden = false,
                tool = GEOMETRY_ROW,
                masked = false,
                maskable = false,
                hideable = false
            )
        )

    /**
     * La pila tal y como se esta viendo: sin las capas ocultas.
     *
     * Ocultar una capa es como se compara con y sin un ajuste, asi que lo que se pinta es
     * esto y lo que se guarda en el fichero tambien. Las capas ocultas siguen en la pila
     * que se persiste, que es justo lo que permite volver a mostrarlas con sus valores.
     *
     * [hidden] va por id de capa (#409), no por herramienta: con una herramienta repetida,
     * ocultar una visita no puede llevarse por delante las otras.
     */
    fun visibleStack(stack: EditStack, hidden: Set<String>): EditStack =
        if (hidden.isEmpty()) stack
        else {
            val indices = stack.edits.indices.filter { stack.layerIds[it] !in hidden }
            EditStack(
                indices.map { stack.edits[it] },
                stack.layerMasks,
                indices.map { stack.layerIds[it] }
            )
                // El encuadre viaja con ella aunque hoy nadie se lo pregunte a esta copia: una
                // pila que dice tener el marco entero cuando la de verdad esta recortada es una
                // trampa esperando al siguiente que la lea.
                .also { it.adoptGeometry(stack.geometry) }
        }

    /**
     * Las capas ocultas que siguen teniendo capa.
     *
     * Ocultar no borra el edit, solo deja de pintarlo, asi que una capa oculta es SIEMPRE
     * una capa que existe y cualquier id que no este en la pila sobra. Mantener eso es lo
     * que evita que deshacer, revertir o aplicar un estilo dejen atras la ocultacion de la
     * pila anterior y la siguiente capa de esa herramienta nazca oculta (#118).
     */
    fun prunedHidden(layerIds: List<String>, hidden: Set<String>): Set<String> {
        if (hidden.isEmpty()) return hidden
        val present = layerIds.toHashSet()
        return if (hidden.all { it in present }) hidden else hidden.filterTo(HashSet()) { it in present }
    }
}

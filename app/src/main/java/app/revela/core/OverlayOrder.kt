package app.revela.core

/**
 * Pinta una capa de texto o de marco sobre el lienzo, EN su sitio de la pila (#420).
 *
 * El pase de marco es de core y no sabe dibujar letras ni marcos: eso es Canvas de android.
 * Quien renderiza le pasa este pintor y el pase lo llama cuando le toca a la capa, con el
 * lienzo y la ventana del recorte que hay en ese punto de la pila.
 */
fun interface OverlayPainter {
    fun paint(pixels: IntArray, w: Int, h: Int, edit: Edit, window: FrameWindow)
}

/**
 * Donde se componen el texto y el marco (#420).
 *
 * Antes iban SIEMPRE encima de todo, despues del pase de marco, asi que un marco puesto
 * antes de un desenfoque salia nitido. Snapseed los compone en su sitio: "adding Frames
 * before adding Lens Blur will blur the frame". Las capas nuevas lo hacen asi, las de
 * sesiones viejas siguen encima de todo para que se vean igual que el dia que se guardaron.
 */
object OverlayOrder {

    fun isOverlay(e: Edit): Boolean = e is Edit.Frame || e is Edit.TextOverlay

    /** Se compone en su sitio de la pila, dentro del pase de marco. */
    fun isPositional(e: Edit): Boolean = when (e) {
        is Edit.Frame -> e.positional
        is Edit.TextOverlay -> e.positional
        else -> false
    }

    /** Las que se componen encima de todo, al final, en el orden de la pila. */
    fun onTop(edits: List<Edit>): List<Edit> = edits.filter { isOverlay(it) && !isPositional(it) }

    /**
     * La capa con la que arranca la herramienta cuando crea una capa NUEVA: esa va en su
     * sitio. Retocar una capa que ya existe parte de ella y conserva lo que tuviera, y lo
     * mismo copiar y pegar, que lleva la capa tal cual.
     */
    fun newLayer(e: Edit.Frame): Edit.Frame = e.copy(positional = true)

    fun newLayer(e: Edit.TextOverlay): Edit.TextOverlay = e.copy(positional = true)
}

package app.revela.core

/**
 * Ancho de una fila de la vista de lista de la biblioteca en una ventana de [windowDp]
 * (#239).
 *
 * La fila lleva una miniatura y dos lineas de texto a la izquierda y el boton de borrar a
 * la derecha. A lo ancho de una ventana de tableta eso son 2520px para unos 250px de
 * contenido, con el boton a dos mil pixeles del nombre al que pertenece.
 *
 * Se acota a [MAX_ROW_DP] y la lista centra lo que sobra. Un telefono no llega a ese tope,
 * asi que se queda exactamente igual: la fila sigue siendo el ancho de la ventana menos los
 * margenes de la lista.
 */
object LibraryList {
    /** Margen horizontal de la lista, 10dp a cada lado. */
    const val SIDE_PADDING_DP = 20f

    /**
     * Tope de la fila. 640 es el ancho de una tableta pequena en vertical: suficiente para
     * el nombre completo y cerca de lo que una tira de lista ocupa en cualquier app de
     * escritorio, sin dejar la lista en una cinta estrecha en medio de la pantalla.
     */
    const val MAX_ROW_DP = 640f

    /**
     * En dp sin redondear: redondeado a entero, un telefono perdia un pixel por cada lado
     * frente al ancho que la fila tenia antes, y la idea es que no cambie nada.
     */
    fun rowWidthDp(windowDp: Float): Float = minOf(windowDp - SIDE_PADDING_DP, MAX_ROW_DP)
}

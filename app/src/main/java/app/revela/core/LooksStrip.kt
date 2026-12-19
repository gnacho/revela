package app.revela.core

/**
 * Medidas de la franja inferior del editor (carrusel de Estilos, fila de favoritos y
 * cajon de Herramientas comparten banda).
 *
 * La banda tiene alto FIJO a proposito: con estilos propios y miniaturas que llegan
 * tarde, una franja que se adapta al contenido cambia de alto entre el primer
 * fotograma y el ultimo y la animacion de apertura rebota. El precio de fijarlo es
 * que el contenido tiene que caber, y cuando no cabe el recorte de la franja se come
 * lo de abajo, que son justamente los nombres de los estilos (#83).
 *
 * Las medidas viven aqui, y no sueltas en el Composable, para poder comprobar con un
 * test que la cuenta sigue cerrando. En pantalla no se ve un aviso: se ve media letra.
 */
object LooksStrip {
    /** Alto de la banda. */
    const val BAND_DP = 104f

    /** Aire arriba y abajo de la fila entera. */
    const val ROW_PAD_V_DP = 4f

    /** Aire arriba y abajo de cada estilo. */
    const val ITEM_PAD_V_DP = 2f

    /** Lado de la miniatura. */
    const val THUMB_DP = 64f

    /** Separacion entre la miniatura y su nombre. */
    const val LABEL_TOP_DP = 4f

    /**
     * Alto de una linea de nombre a 11sp, con holgura. No es exacto porque depende de
     * la fuente, por eso se cuenta de mas: la cuenta tiene que cerrar tambien en el
     * movil de otro.
     */
    const val LABEL_LINE_DP = 15f

    /** Lo que pide el contenido de la franja. */
    fun contentHeightDp(labelLineDp: Float = LABEL_LINE_DP): Float =
        2f * ROW_PAD_V_DP + 2f * ITEM_PAD_V_DP + THUMB_DP + LABEL_TOP_DP + labelLineDp

    /** Si lo que pide el contenido cabe en la banda. */
    fun fits(labelLineDp: Float = LABEL_LINE_DP): Boolean =
        contentHeightDp(labelLineDp) <= BAND_DP
}

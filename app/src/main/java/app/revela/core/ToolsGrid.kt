package app.revela.core

/**
 * La rejilla de herramientas del editor (#255).
 *
 * Las filas se reparten el ancho a partes iguales, asi que una fila con menos herramientas
 * que columnas tiene que rellenar los huecos: si no, sus celdas salen mas anchas y no se
 * alinean con las de arriba. Con 24 herramientas y 5 columnas la ultima fila lleva cuatro,
 * y se notaba.
 */
object ToolsGrid {
    /** Columnas de la rejilla. Las mismas en vertical y en la columna lateral. */
    const val COLUMNS = 5

    /** Celdas vacias que hay que anadir a una fila de [rowSize] para completarla. */
    fun fillers(rowSize: Int): Int = (COLUMNS - rowSize).coerceAtLeast(0)
}

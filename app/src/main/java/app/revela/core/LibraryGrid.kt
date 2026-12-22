package app.revela.core

import kotlin.math.roundToInt

/**
 * Cuantas columnas lleva la rejilla de la biblioteca en una ventana de [widthDp] de ancho
 * (#236).
 *
 * Antes eran tres fijas, un numero elegido para un telefono: en una ventana de tableta esas
 * tres daban tarjetas de un tercio de pantalla para una miniatura de 256px, estirada y con
 * la biblioteca pidiendo scroll sin motivo.
 *
 * La cuenta busca una tarjeta de [TARGET_CELL_DP] y redondea al numero de columnas mas
 * cercano, con un suelo de [MIN_COLUMNS] que es lo que un telefono tiene hoy: por debajo de
 * unos 600dp la cuenta nunca llega a cuatro, asi que cualquier telefono se queda
 * exactamente como estaba.
 */
object LibraryGrid {
    /** Lo que hay hoy en un telefono, y el suelo para no quitarle columnas a nadie. */
    const val MIN_COLUMNS = 3

    /**
     * Ancho al que se apunta por tarjeta. 170 deja la celda entre 125dp y 190dp en todo el
     * rango util, o sea del tamano que ya tiene en un telefono para arriba, nunca menor.
     */
    const val TARGET_CELL_DP = 170

    fun columns(widthDp: Int): Int =
        maxOf(MIN_COLUMNS, (widthDp / TARGET_CELL_DP.toFloat()).roundToInt())
}

package app.revela.core

/**
 * Lado del cuadro de la curva segun lo alta que sea la ventana (#254).
 *
 * El cuadro era de 280dp fijos. En un telefono en pie sobra sitio y no pasaba nada, pero en
 * una ventana baja (apaisado, 411dp de alto, o pantalla partida) se comia la columna
 * entera: los presets y los botones "Reset" y "Apply" se quedaban fuera de la pantalla, y
 * encima no habia por donde desplazar, porque el cuadro atiende el arrastre para mover los
 * puntos y el gesto no llegaba nunca al scroll del panel.
 *
 * Asi que el cuadro se encoge en vez de empujar lo demas fuera. Hay un suelo: por debajo de
 * [MIN_SIDE_DP] colocar un punto con el dedo deja de ser posible, y a partir de ahi lo que
 * sobra se alcanza desplazando el panel, que ya tiene sitio libre donde agarrarlo.
 */
object CurveBox {
    /** Lo que medía siempre, y lo que sigue midiendo cuando hay sitio. */
    const val MAX_SIDE_DP = 280

    /** Lo que ocupa el resto del panel: canales, presets, la linea de ayuda y los botones. */
    const val CHROME_DP = 270

    /** Por debajo de esto el cuadro deja de servir para poner un punto con el dedo. */
    const val MIN_SIDE_DP = 130

    fun sideDp(windowHeightDp: Int): Int =
        minOf(MAX_SIDE_DP, windowHeightDp - CHROME_DP).coerceAtLeast(MIN_SIDE_DP)
}

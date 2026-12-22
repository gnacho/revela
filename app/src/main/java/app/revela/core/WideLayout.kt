package app.revela.core

/**
 * Cuando la ventana es ancha, el editor deja de ser una pila vertical y la franja de abajo
 * (favoritos, carrusel de estilos, rejilla de herramientas, panel de la herramienta abierta)
 * se va a una columna lateral, con las pestanas al pie de esa columna. La foto se queda con
 * el resto.
 *
 * El manifiesto pide vertical, pero a partir de API 36 Android ignora screenOrientation en
 * pantallas de ancho minimo >= 600dp, asi que en tableta, plegable abierto o ventana de
 * escritorio la app ya sale apaisada queramos o no (issue #225).
 *
 * Aqui solo esta la DECISION, sin nada de Compose, para poder probarla en la JVM.
 */
object WideLayout {

    /**
     * Por debajo de esto no hay sitio para una columna al lado sin ahogar la foto: con el
     * ancho minimo de columna, a la foto tiene que quedarle mas de la mitad de la ventana.
     */
    const val MIN_WIDTH_DP = 720

    /** Proporcion de la ventana que se lleva la columna lateral. */
    private const val SIDE_FRACTION = 0.32f

    /**
     * Ancho minimo de la columna: los paneles de herramienta se disenaron para un telefono,
     * y por debajo de esto empiezan a apretarse mas de lo que se aprietan ahi.
     */
    const val SIDE_MIN_DP = 320

    /** Ancho maximo: pasado esto la columna se come foto sin ganar nada. */
    const val SIDE_MAX_DP = 420

    /**
     * Mandan los dos: no basta con ser ancha, tiene que ser mas ancha que alta. Una
     * tableta en vertical tiene de sobra para la pila de siempre, y partirla en columnas
     * ahi dejaria la foto mas pequena, no mas grande.
     */
    fun isWide(widthDp: Int, heightDp: Int): Boolean =
        widthDp >= MIN_WIDTH_DP && widthDp > heightDp

    /** Ancho de la columna lateral para una ventana de [widthDp]. */
    fun sideColumnWidthDp(widthDp: Int): Int =
        (widthDp * SIDE_FRACTION).toInt().coerceIn(SIDE_MIN_DP, SIDE_MAX_DP)
}

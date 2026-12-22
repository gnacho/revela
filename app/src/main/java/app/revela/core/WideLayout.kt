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
     * Ancho minimo para plantearselo siquiera. No es el criterio: es el suelo de la columna
     * mas lo que la foto necesita para no quedarse en una tira. Por debajo de esto no hay
     * nada que comparar.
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

    /** Margen horizontal de la caja de la foto: 16dp a cada lado. */
    private const val PAD_H_DP = 32f

    /** Margen vertical de la caja de la foto: 14dp arriba y abajo. */
    private const val PAD_V_DP = 28f

    /**
     * Lo que la ventana gasta por encima y por debajo de la zona del editor: barra de
     * estado, barra superior del editor y las pestanas del pie.
     *
     * MEDIDO en el emulador (API 37, densidad 320): en una ventana de 640dp de alto la zona
     * mide 514dp, en las dos formas. Son las dos formas a proposito: las pestanas se mueven
     * al pie de la columna pero siguen fuera de la zona, asi que este numero NO depende de
     * la decision que se toma aqui y no hay realimentacion.
     */
    const val CHROME_DP = 126f

    /**
     * Relacion de aspecto que se supone cuando todavia no hay foto abierta. 3:2 apaisada es
     * el caso que mas castiga a la columna, asi que quien no sabe que foto va a abrir se
     * queda con la pila.
     */
    const val DEFAULT_ASPECT = 1.5f

    /**
     * Forma de lo que de verdad se dibuja: el bitmap de la previa (que ya trae los cuartos
     * de vuelta horneados) con el recorte aplicado.
     *
     * No vale el aspecto del bitmap a secas: una foto apaisada girada o recortada de pie se
     * dibuja de pie, y es esa forma la que decide si la columna le viene bien. Devuelve
     * null si todavia no hay nada que medir.
     */
    fun drawnAspect(bitmapW: Int, bitmapH: Int, cropWidthNorm: Float, cropHeightNorm: Float): Float? {
        if (bitmapW <= 0 || bitmapH <= 0) return null
        if (cropWidthNorm <= 0f || cropHeightNorm <= 0f) return null
        // Es el mismo `viewportAspect` que usa el editor: el aspecto del bitmap por la
        // proporcion del recorte. Multiplicando, no dividiendo: recortar a media ANCHURA
        // deja la foto mas estrecha, no mas ancha.
        val a = (bitmapW.toFloat() / bitmapH.toFloat()) * (cropWidthNorm / cropHeightNorm)
        return if (a.isFinite() && a > 0f) a else null
    }

    /**
     * Alto dibujado de una foto de relacion [aspect] contenida (fit, no recortada) en una
     * caja de [boxW] x [boxH]. El ancho sale de multiplicar por [aspect].
     */
    private fun fittedHeight(boxW: Float, boxH: Float, aspect: Float): Float =
        minOf(boxW / aspect, boxH).coerceAtLeast(0f)

    /** Alto de la zona del editor en una ventana de [heightDp] de alto. */
    private fun zoneHeightDp(heightDp: Int): Float =
        (heightDp - CHROME_DP).coerceAtLeast(0f)

    /**
     * Alto que le queda a la foto con la pila de siempre: la franja de abajo ocupa
     * [LooksStrip.BAND_DP] y sale del alto.
     */
    fun stackedPhotoHeightDp(widthDp: Int, heightDp: Int, aspect: Float): Float =
        fittedHeight(
            widthDp - PAD_H_DP,
            zoneHeightDp(heightDp) - PAD_V_DP - LooksStrip.BAND_DP,
            aspect
        )

    /**
     * Alto que le queda a la foto con la columna al lado: la columna sale del ancho y el
     * alto entero vuelve a ser de la foto.
     */
    fun columnPhotoHeightDp(widthDp: Int, heightDp: Int, aspect: Float): Float =
        fittedHeight(
            widthDp - PAD_H_DP - sideColumnWidthDp(widthDp),
            zoneHeightDp(heightDp) - PAD_V_DP,
            aspect
        )

    /**
     * Se pone la columna cuando con ella la foto se ve MAS GRANDE que con la pila.
     *
     * Contar solo el ancho de la ventana no vale, y eso fue el bug #241: la foto va
     * contenida en su caja, asi que lo que decide es la caja entera y la forma de la foto,
     * no el ancho. Con un umbral de ancho a secas, una ventana de 740dp se pasaba a la
     * columna y la foto ENCOGIA de 382dp de alto a 259dp, porque la columna se llevaba 320
     * de 740 mientras que la franja que sustituia solo costaba 104 de alto.
     *
     * Medido en el emulador con foto 3:2 y ventana de 640dp de alto, alto dibujado de la
     * foto en dp:
     *
     * ```
     * ancho   720  840  960  1080  1200  1280
     * pila    382  382  382   382   382   382
     * columna 246  326  406   468   486   486
     * ```
     *
     * La columna empieza a ganar entre 840 y 960, no en 720. Y el cruce se mueve con la
     * forma de la foto y con el alto de la ventana: un telefono tumbado en multiventana
     * (891x411dp) necesita la columna ya, porque ahi la pila deja la foto en una tira.
     */
    fun isWide(widthDp: Int, heightDp: Int, aspect: Float = DEFAULT_ASPECT): Boolean {
        if (widthDp < MIN_WIDTH_DP || widthDp <= heightDp) return false
        return columnPhotoHeightDp(widthDp, heightDp, aspect) >
            stackedPhotoHeightDp(widthDp, heightDp, aspect)
    }

    /** Ancho de la columna lateral para una ventana de [widthDp]. */
    fun sideColumnWidthDp(widthDp: Int): Int =
        (widthDp * SIDE_FRACTION).toInt().coerceIn(SIDE_MIN_DP, SIDE_MAX_DP)
}

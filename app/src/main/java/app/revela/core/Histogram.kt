package app.revela.core

/**
 * Los tramos de luminancia de lo que se VE de la foto (#297).
 *
 * El histograma recorria el bitmap de la previa entero, y ese bitmap es el LIENZO: el
 * recorte no se hornea nunca, lo aplica el visor con `requiredSize` y `clipToBounds`. Asi
 * que todo pixel que el recorte habia tirado seguia contando. Medido con una foto de cuatro
 * cuadrantes recortada a uno: cuatro barras de la misma altura donde tenia que haber una.
 *
 * El recorrido va DENTRO de la ventana y es lineal sobre ella, no una rejilla, para que con
 * la ventana entera salga exactamente el mismo muestreo de siempre: con `left` y `top` a
 * cero y la anchura del lienzo, el indice que se calcula aqui es el mismo indice del array
 * que se recorria antes.
 *
 * A diferencia de los dos AUTO ([FrameSampler], #290), aqui el relleno de Expand SI cuenta:
 * AUTO decide ajustes y promediar un color inventado arrastra la decision, mientras que el
 * histograma describe lo que va a salir en el fichero, y en el fichero el relleno esta.
 */
object Histogram {

    /** Tramos, los de siempre. */
    const val BINS = 48

    /** A lo sumo esto por histograma, que es el submuestreo que ya se hacia. */
    const val MAX_SAMPLES = 60000

    /**
     * Tramos de [pixels], un lienzo de [width] x [height] en ARGB, acotado a [window].
     *
     * Sin [window] mide el lienzo entero, que es lo que se hacia antes de #297: asi quien
     * todavia no sabe de ventanas mide exactamente lo mismo, muestra a muestra.
     */
    fun of(pixels: IntArray, width: Int, height: Int, window: FrameWindow? = null): IntArray {
        val bins = IntArray(BINS)
        if (width <= 0 || height <= 0) return bins
        val win = window ?: FrameWindow.whole(width, height)
        // La ventana llega en pixeles del lienzo que se esta midiendo, pero el bitmap de la
        // previa puede no ser el que la calculo: se acota antes de indexar el array.
        val left = win.left.coerceIn(0, width - 1)
        val top = win.top.coerceIn(0, height - 1)
        val right = win.right.coerceIn(left + 1, width)
        val bottom = win.bottom.coerceIn(top + 1, height)
        val w = right - left
        val h = bottom - top
        val total = w * h
        val stride = maxOf(1, total / MAX_SAMPLES)
        var i = 0
        while (i < total) {
            val p = pixels[(top + i / w) * width + (left + i % w)]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            val l = (r * 299 + g * 587 + b * 114) / 1000
            bins[l * BINS / 256]++
            i += stride
        }
        return bins
    }

    /**
     * La geometria que describe el bitmap de la previa que hay ahora mismo en pantalla.
     *
     * El recorte puede cambiar sin que la previa se rehaga: confirmar un encuadre no mueve
     * un solo pixel del render si ningun edit de la pila es sensible a la ventana, asi que
     * el histograma tiene que poder volver a medir el MISMO bitmap con el encuadre nuevo.
     * Por eso se usa [current] cuando el lienzo es el mismo.
     *
     * Y cuando no lo es - un cuarto de vuelta recien pulsado dentro de Recortar, que si
     * obliga a rehacer el render - la previa todavia es la de antes del giro, y el unico
     * encuadre coherente con ella es [baked], el que se horneo con ella. Medir el bitmap
     * viejo con el recorte ya girado señalaria otro trozo de foto.
     */
    fun measured(current: GeometryModel, baked: GeometryModel): GeometryModel =
        if (current.quarterTurns == baked.quarterTurns &&
            current.straightenDeg == baked.straightenDeg
        ) {
            current
        } else {
            baked
        }
}

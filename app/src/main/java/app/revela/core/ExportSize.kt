package app.revela.core

/**
 * A que tamano sale el fichero exportado (#160).
 *
 * Antes no habia eleccion: `ExportOptions.maxSide` valia 4096 y nadie podia cambiarlo, asi
 * que una foto de 6000x4000 salia a 3000x2000 sin avisar. Tres cuartas partes de los
 * pixeles a la basura por un techo que el usuario no habia pedido.
 *
 * Ahora el de fabrica es ORIGINAL, que es lo unico defendible en un editor de fotos: lo que
 * entra es lo que sale. Los topes siguen estando para quien los quiera, porque un fichero
 * de 50 MP para mandar por mensajeria no le hace falta a nadie.
 */
object ExportSize {

    /** Sin tope: el fichero sale con el tamano de la foto. */
    const val ORIGINAL = 0

    /** Topes ofrecidos, en pixeles del lado mayor. */
    val OPTIONS: List<Int> = listOf(ORIGINAL, 4096, 2048, 1080)

    /** El de fabrica. Si esto deja de ser ORIGINAL, la exportacion vuelve a perder pixeles. */
    const val DEFAULT = ORIGINAL

    /** Un valor leido de los ajustes que ya no este en la lista cae al de fabrica. */
    fun sanitise(maxSide: Int): Int = if (maxSide in OPTIONS) maxSide else DEFAULT

    /**
     * Tamano final de una foto de [w] x [h] con el tope [maxSide].
     *
     * Devuelve las dos medidas porque lo que se comprueba de verdad es que el lado mayor
     * acabe EXACTAMENTE en el tope, no en la potencia de dos de debajo, y que la proporcion
     * aguante.
     */
    fun fit(w: Int, h: Int, maxSide: Int): Pair<Int, Int> {
        if (maxSide <= 0 || w <= 0 || h <= 0) return w to h
        val mayor = maxOf(w, h)
        if (mayor <= maxSide) return w to h
        val escala = maxSide.toDouble() / mayor
        return maxOf(1, Math.round(w * escala).toInt()) to maxOf(1, Math.round(h * escala).toInt())
    }
}

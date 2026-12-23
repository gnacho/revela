package app.revela.core

/**
 * Enderezado con el dedo en Girar (#396), como en Snapseed: un arrastre horizontal sobre la
 * foto cambia el mismo [GeometryModel.straightenDeg] que el deslizador de Recortar.
 *
 * Hacia la derecha suma grados, que en pantalla es giro horario (`rotationZ` positivo).
 */
object StraightenSwipe {
    /** Limite del enderezado, el mismo que el deslizador de Recortar. */
    const val MAX_DEG = 45f

    /**
     * Grados que recorre un arrastre de lado a lado del visor. Medio recorrido: enderezar un
     * horizonte pide decimas de grado y con el recorrido entero el dedo no las acierta.
     */
    const val DEG_PER_WIDTH = 45f

    /** Angulo tras arrastrar [dxPx] desde [startDeg] en un visor de [viewportWpx] de ancho. */
    fun angle(startDeg: Float, dxPx: Float, viewportWpx: Float): Float {
        if (viewportWpx <= 0f) return startDeg.coerceIn(-MAX_DEG, MAX_DEG)
        return (startDeg + dxPx / viewportWpx * DEG_PER_WIDTH).coerceIn(-MAX_DEG, MAX_DEG)
    }
}

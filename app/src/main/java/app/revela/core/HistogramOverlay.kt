package app.revela.core

/**
 * Cuando se ensena el histograma sobre la foto (#412).
 *
 * Snapseed lo abre y lo cierra desde la pantalla principal. Con una herramienta abierta no
 * se pinta encima: Ajustar imagen ya lleva el suyo en el panel, y en las de pincel o puntos
 * taparia justo la esquina donde se esta trabajando.
 */
object HistogramOverlay {
    fun visible(enabled: Boolean, activeToolId: String?): Boolean = enabled && activeToolId == null
}

package app.revela.core

/**
 * Lo que hace el menu de un punto de Selectivo (#388), como en Snapseed: "The following
 * options will appear by tapping and holding the Control Point: Cut, Copy, Paste, Delete,
 * Reset all changes".
 *
 * Antes mantener pulsado un punto lo borraba sin mas. Copiar y pegar es la manera de dar a
 * dos zonas el mismo ajuste local (los dos ojos, dos ventanas) sin rehacer a ojo cuatro
 * deslizadores y un radio.
 */
object SelectivePointMenu {

    /**
     * A que apunta el menu abierto: el punto [index], o un hueco vacio si es -1 (entonces
     * solo ofrece Pegar). [x]/[y] en fracciones del marco, [px]/[py] en pixeles de la caja.
     */
    data class Target(val index: Int, val x: Float, val y: Float, val px: Float, val py: Float)

    /** Los puntos que caben en una capa de Selectivo; el overlay no deja poner mas. */
    const val MAX_POINTS = 8

    /** El punto copiado, con todos sus ajustes y su radio, en el sitio nuevo. */
    fun pasted(copied: ControlPoint, x: Float, y: Float): ControlPoint =
        copied.copy(x = x.coerceIn(0f, 1f), y = y.coerceIn(0f, 1f))

    /**
     * El punto con sus ajustes a cero. Se queda donde esta y con su radio: lo que se
     * deshace son los cambios, no la zona que el usuario ya habia marcado.
     */
    fun reset(point: ControlPoint): ControlPoint =
        ControlPoint(x = point.x, y = point.y, radius = point.radius)

    /** Pegar solo tiene sentido con algo copiado y sitio para un punto mas. */
    fun canPaste(clipboard: ControlPoint?, pointCount: Int): Boolean =
        clipboard != null && pointCount < MAX_POINTS
}

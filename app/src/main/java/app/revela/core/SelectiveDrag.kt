package app.revela.core

/**
 * Mover una marca de Selective con el dedo (#262).
 *
 * El gesto estaba escrito, el texto de ayuda lo anunciaba ("arrastra el punto para
 * moverlo") y no movia nada: `onDragStart` marcaba cual era la marca tocada pero no
 * copiaba la marca a la variable de trabajo, y `onDrag` empezaba con un
 * `workingPoint ?: return`, asi que se salia en el primer fotograma. Medido leyendo la
 * sesion guardada: tres arrastres seguidos y `x`/`y` sin cambiar ni un decimal.
 *
 * La cuenta se saca aqui para poder fijarla con pruebas, porque tiene dos trampas que no
 * se ven mirando el gesto:
 *
 * 1. La marca vive en **coordenadas de la foto entera** (0..1), no de lo que se ve. Con
 *    un encuadre aplicado, lo que se ve es una ventana de la foto, y recorrer la caja de
 *    lado a lado mueve la marca solo lo que mida esa ventana.
 * 2. Hay que partir SIEMPRE de la marca que habia al empezar el gesto. Acumular sobre la
 *    posicion anterior esta bien mientras el dedo esta abajo, pero si la variable de
 *    trabajo trae algo de otro gesto, la marca salta a un sitio que nadie ha tocado.
 */
object SelectiveDrag {

    /**
     * La marca [point] desplazada [dxPx]/[dyPx] pixeles de pantalla.
     *
     * @param boxWpx ancho de la caja donde se dibuja la foto.
     * @param boxHpx alto de esa misma caja.
     * @param cropWidthNorm que fraccion de la foto se ve a lo ancho (1 = entera).
     * @param cropHeightNorm lo mismo a lo alto.
     */
    @Suppress("LongParameterList")
    fun moved(
        point: ControlPoint,
        dxPx: Float,
        dyPx: Float,
        boxWpx: Float,
        boxHpx: Float,
        cropWidthNorm: Float,
        cropHeightNorm: Float
    ): ControlPoint {
        val dx = dxPx / boxWpx * cropWidthNorm
        val dy = dyPx / boxHpx * cropHeightNorm
        // Una caja de cero ancho (primer fotograma, antes de medir) deja el
        // desplazamiento en infinito o NaN, y una marca en NaN no es que no se mueva: es
        // que deja de dibujarse. Un solo filtro cubre las dos formas de romperlo.
        if (!dx.isFinite() || !dy.isFinite()) return point
        return point.copy(
            x = (point.x + dx).coerceIn(0f, 1f),
            y = (point.y + dy).coerceIn(0f, 1f)
        )
    }
}

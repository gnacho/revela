package app.revela.core

/**
 * Los dedos sobre una capa superpuesta: moverla, agrandarla y girarla (#316, #317).
 *
 * Colocar un texto o una segunda exposicion es una tarea de manipulacion directa: se ve
 * donde tiene que ir, de que tamano y con que inclinacion, y se pone ahi. Eso ya estaba
 * decidido en #75 para el texto, que se arrastra y se pellizca. Lo que faltaba era que el
 * gesto llegase entero: el detector de Compose entrega desplazamiento, factor y GIRO, y el
 * giro se tiraba a la basura en el texto, mientras que la doble exposicion ni siquiera
 * escuchaba el pellizco, solo el arrastre.
 *
 * ## Por que las cuentas viven aqui
 *
 * Porque el deslizador del panel y el dedo tienen que escribir en el mismo sitio y con los
 * mismos topes. Si el dedo pudiera llevar la escala a 3 y el deslizador solo llega a 2, el
 * panel diria "200 %%" encima de una foto al 300 %%, que es exactamente el defecto de #156
 * otra vez. Asi que el tope no se escribe a mano en el gesto: se le pasa el MISMO rango que
 * usa el deslizador.
 */
object OverlayGesture {

    /**
     * Desplaza una coordenada normalizada, con el arrastre medido en pixeles de la caja.
     *
     * [limit] es el tope en cada sentido. La capa se queda siempre dentro: si se pudiera
     * sacar del todo no habria forma de volver a agarrarla.
     */
    fun moved(current: Float, deltaPx: Float, sizePx: Float, limit: Float): Float {
        if (sizePx <= 0f) return current.coerceIn(-limit, limit)
        return (current + deltaPx / sizePx).coerceIn(-limit, limit)
    }

    /**
     * Lo mismo, pero para una posicion de 0 a 1 con margen en los bordes, que es como se
     * coloca el texto dentro del marco.
     */
    fun movedInFrame(current: Float, deltaPx: Float, sizePx: Float, margin: Float): Float {
        if (sizePx <= 0f) return current.coerceIn(margin, 1f - margin)
        return (current + deltaPx / sizePx).coerceIn(margin, 1f - margin)
    }

    /**
     * Agranda por el factor del pellizco, acotado al rango del deslizador.
     *
     * Un factor nulo o negativo no existe como pellizco: lo manda el detector cuando no hay
     * dos dedos, y ahi el tamano se queda como estaba.
     */
    fun scaled(current: Float, zoom: Float, min: Float, max: Float): Float {
        if (zoom <= 0f) return current.coerceIn(min, max)
        return (current * zoom).coerceIn(min, max)
    }

    /**
     * Gira dando la vuelta entera, que es lo que hace falta cuando el deslizador cubre el
     * circulo completo: pasado el medio giro se sale por el otro lado, igual que el propio
     * deslizador salta de un extremo al otro, y el texto sigue girando sin topar.
     *
     * Normaliza siempre al rango [-180, 180], tambien si el valor de partida venia de fuera
     * (un .json escrito a mano, una version anterior).
     */
    fun turnedWrapping(current: Float, deltaDeg: Float): Float {
        var a = (current + deltaDeg) % 360f
        if (a > 180f) a -= 360f
        if (a < -180f) a += 360f
        // -180 y 180 son el mismo angulo; se escoge el positivo para que el deslizador no
        // se vaya al extremo contrario por un giro de nada.
        return if (a == -180f) 180f else a
    }

    /**
     * Gira con tope duro, que es lo que hace falta cuando el deslizador solo cubre un trozo
     * del circulo: ahi dar la vuelta pondria un angulo que el panel no sabe ensenar.
     */
    fun turnedClamped(current: Float, deltaDeg: Float, min: Float, max: Float): Float =
        (current + deltaDeg).coerceIn(min, max)

    /** Los topes del texto, los mismos que el deslizador de su panel. */
    object Text {
        const val SIZE_MIN = 0.02f
        const val SIZE_MAX = 0.6f
        const val MARGIN = 0.02f
    }

    /** Los topes de la doble exposicion, los mismos que los deslizadores de su panel. */
    object DoubleExpo {
        const val OFFSET_LIMIT = 0.5f
        const val SCALE_MIN = 0.5f
        const val SCALE_MAX = 2f
        const val ROTATION_MIN = -45f
        const val ROTATION_MAX = 45f
    }
}

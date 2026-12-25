package app.revela.core

/**
 * Los dedos sobre el desenfoque de lente: mover, agrandar y girar la zona nitida (#422).
 *
 * La ayuda de Snapseed describe la herramienta asi: "usa un pellizco para cambiar el tamano,
 * la forma o la rotacion del foco". En revela el foco solo se movia con un toque y el tamano
 * y el angulo salian de los deslizadores del panel. Aqui estan las cuentas para que el dedo
 * haga lo mismo sobre la foto, con los MISMOS topes que los deslizadores, que es el pacto de
 * #156: si el dedo pudiera dejar un valor que el panel no sabe ensenar, el panel diria un
 * numero y la foto ensenaria otro.
 *
 * ## Por que vive aqui
 *
 * Porque tiene dos trampas que no se ven mirando el gesto:
 *
 * 1. El centro vive en coordenadas de la foto entera (0..1), no de lo que se ve. Con un
 *    recorte aplicado, lo que se ve es una ventana de la foto, y recorrer la caja de lado
 *    a lado mueve el centro solo lo que mida esa ventana (igual que [SelectiveDrag]).
 * 2. El angulo solo significa algo en una forma con orientacion: girar un circulo no cambia
 *    nada, y por eso ni el deslizador ni el gesto tocan el angulo en esa forma. Dejarlo
 *    escrito ensuciaria el campo para cuando el usuario cambie de forma.
 */
object LensBlurGesture {

    /** El radio de la zona nitida, de 0 a 1, igual que el deslizador del panel. */
    const val RADIUS_MIN = 0f
    const val RADIUS_MAX = 1f

    /**
     * El centro desplazado [panPx] pixeles de pantalla.
     *
     * [boxPx] es el lado de la caja donde se dibuja la foto y [cropSizeNorm] que fraccion de
     * la foto se ve en ese lado (1 = entera). Una caja sin medir no mueve nada: dividir por
     * cero dejaria el centro en infinito o NaN y dejaria de dibujarse.
     */
    fun movedCenter(center: Float, panPx: Float, boxPx: Float, cropSizeNorm: Float): Float {
        val delta = panPx / boxPx * cropSizeNorm
        if (!delta.isFinite()) return center.coerceIn(0f, 1f)
        return (center + delta).coerceIn(0f, 1f)
    }

    /**
     * La zona nitida despues de un pellizco de factor [zoom], acotada al deslizador.
     *
     * Multiplicativa: separar los dedos el doble dobla el radio, mida lo que mida. Un factor
     * nulo o negativo no existe como pellizco: lo manda el detector cuando no hay dos dedos,
     * y ahi el radio se queda como estaba.
     */
    fun scaledRadius(radius: Float, zoom: Float): Float {
        if (zoom <= 0f) return radius.coerceIn(RADIUS_MIN, RADIUS_MAX)
        val s = radius * zoom
        if (!s.isFinite()) return radius.coerceIn(RADIUS_MIN, RADIUS_MAX)
        return s.coerceIn(RADIUS_MIN, RADIUS_MAX)
    }

    /**
     * El angulo despues de girar [deltaDeg] grados, acotado al rango del deslizador.
     *
     * El panel ensena de 0 a 180 grados (medio giro), que es justo lo que hace falta para
     * una elipse o una banda lineal: pasado el medio giro la forma vuelve a ser la misma.
     */
    fun turnedAngle(angleDeg: Float, deltaDeg: Float): Float =
        (angleDeg + deltaDeg).coerceIn(0f, ToolParams.ANGLE_SPAN_DEG)

    /**
     * Si un toque en [downX]/[downY] (pixeles de la caja) cae sobre el centro de la zona
     * nitida, que es el tirador que se arrastra con un dedo (#422).
     *
     * El centro vive en coordenadas de la foto entera ([centerX]/[centerY], de 0 a 1) y se
     * dibuja en la caja de la foto ya con el recorte descontado. [touchRadiusPx] es el radio
     * del blanco, en pixeles de pantalla: por debajo el dedo agarra el tirador y por fuera el
     * gesto es el de parametros de siempre.
     */
    @Suppress("LongParameterList")
    fun grabsCenter(
        downX: Float,
        downY: Float,
        centerX: Float,
        centerY: Float,
        boxW: Float,
        boxH: Float,
        cropLeft: Float,
        cropTop: Float,
        cropWidthNorm: Float,
        cropHeightNorm: Float,
        touchRadiusPx: Float
    ): Boolean {
        val cx = if (cropWidthNorm > 0f) (centerX - cropLeft) / cropWidthNorm * boxW else centerX
        val cy = if (cropHeightNorm > 0f) (centerY - cropTop) / cropHeightNorm * boxH else centerY
        val dx = downX - cx
        val dy = downY - cy
        return dx * dx + dy * dy <= touchRadiusPx * touchRadiusPx
    }

    /**
     * Un fotograma del gesto entero: desplazamiento [panX]/[panY] en pixeles de la caja,
     * pellizco [zoom] y giro [rotationDeg] en grados, aplicados a [current].
     *
     * Devuelve la capa con el centro movido, el radio escalado y el angulo girado. El giro
     * solo se aplica en las formas con orientacion (elipse y lineal): en un circulo girar no
     * cambia el render.
     */
    @Suppress("LongParameterList")
    fun apply(
        current: Edit.LensBlur,
        panX: Float,
        panY: Float,
        zoom: Float,
        rotationDeg: Float,
        boxW: Float,
        boxH: Float,
        cropWidthNorm: Float,
        cropHeightNorm: Float
    ): Edit.LensBlur {
        val moved = current.copy(
            centerX = movedCenter(current.centerX, panX, boxW, cropWidthNorm),
            centerY = movedCenter(current.centerY, panY, boxH, cropHeightNorm),
            radius = scaledRadius(current.radius, zoom)
        )
        return if (current.shape == BlurShape.CIRCULAR) moved
        else moved.copy(angleDeg = turnedAngle(current.angleDeg, rotationDeg))
    }
}

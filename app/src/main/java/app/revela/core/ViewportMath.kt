package app.revela.core

/**
 * Aritmetica del visor: encajar la foto en lo que deja libre el panel de la
 * herramienta y traducir un toque a coordenada de imagen (#46).
 *
 * Vive en core y no dentro del Composable porque es justo donde se habia colado el
 * error: el toque se normalizaba contra el alto del AREA disponible en vez de contra
 * el de la caja de la foto, que es mas baja. Medido en el emulador, un toque al 11,8%
 * de la foto se guardaba como 9,1%: casi 30 px de imagen mas arriba, y nadie se
 * enteraba porque el marcador se dibujaba con el mismo error y quedaba bajo el dedo.
 */
object ViewportMath {

    /** Por debajo de esto no se encoge mas: una vista previa miniatura no sirve de nada. */
    const val MIN_FIT_SCALE = 0.2f

    /**
     * Escala que hace que una foto de alto [visibleH] entre en una banda de alto
     * [bandH]. Nunca agranda: si ya cabe, se queda como esta.
     */
    fun fitScale(visibleH: Float, bandH: Float): Float {
        if (visibleH <= 0f || bandH <= 0f) return 1f
        return (bandH / visibleH).coerceIn(MIN_FIT_SCALE, 1f)
    }

    /**
     * Desplazamiento vertical (positivo = hacia arriba) que devuelve el borde superior
     * de la foto a donde estaba antes de encogerla. La capa escala respecto al centro,
     * asi que al reducir, el borde de arriba baja la mitad de lo que se pierde.
     */
    fun fitShift(visibleH: Float, scale: Float): Float = (visibleH - visibleH * scale) / 2f

    /**
     * Toque sobre la caja de la foto -> coordenada normalizada de la IMAGEN completa.
     *
     * [boxW] y [boxH] son el tamano de la caja de la foto, que es el sistema de
     * coordenadas en el que llegan los toques (los overlays son matchParentSize de
     * ella). El encuadre se suma aparte: con un recorte aplicado, la caja ensena solo
     * un trozo de la imagen.
     */
    fun normalized(
        x: Float,
        y: Float,
        boxW: Float,
        boxH: Float,
        cropLeft: Float = 0f,
        cropTop: Float = 0f,
        cropWidthNorm: Float = 1f,
        cropHeightNorm: Float = 1f
    ): Pair<Float, Float> {
        val fx = if (boxW > 0f) cropLeft + x / boxW * cropWidthNorm else cropLeft
        val fy = if (boxH > 0f) cropTop + y / boxH * cropHeightNorm else cropTop
        return Pair(fx.coerceIn(0f, 1f), fy.coerceIn(0f, 1f))
    }
}

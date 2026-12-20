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
     * Desplazamiento vertical (positivo = hacia arriba) que centra la foto en la banda
     * libre que deja el panel.
     *
     * La capa escala respecto a su centro, asi que encoger por si solo deja la foto
     * centrada donde ya estaba. Antes se la devolvia a su borde superior de antes
     * ([fitShift]), que la pegaba al panel y amontonaba todo el aire sobrante arriba
     * (#79). Centrarla en la banda reparte ese aire.
     */
    fun fitShiftCentered(photoCenterY: Float, bandTop: Float, bandBottom: Float): Float =
        photoCenterY - (bandTop + bandBottom) / 2f

    /**
     * Desplazamiento que devuelve el borde superior de la foto a donde estaba antes de
     * encogerla. Queda porque es la cuenta de la que sale [fitShiftCentered] cuando la
     * banda empieza justo en el borde de la foto, y los tests la usan para fijarlo.
     */
    fun fitShift(visibleH: Float, scale: Float): Float = (visibleH - visibleH * scale) / 2f

    /**
     * Desplazamiento de la caja del encuadre dentro del visor para que se vea el trozo
     * recortado y no otro (#129).
     *
     * La caja mide el lienzo entero ([frameSide]) y el visor solo el recorte, asi que
     * la caja desborda; `Modifier.requiredSize` deja desbordar y CENTRA lo que sobra.
     * Partiendo de ahi centrado, lo que falta es la diferencia hasta el recorte pedido,
     * que es cero justo cuando el recorte ya esta centrado.
     *
     * Antes se sumaba `-cropStart * frameSide` sobre ese centrado, que es la cuenta de
     * colocar la caja pegada al borde, no centrada: con un 1:1 de una foto 4:3 el editor
     * ensenaba la imagen 375 px (el 12,5%) a la derecha de lo que acababa en el fichero.
     */
    fun cropOffset(frameSide: Float, cropStart: Float, cropSizeNorm: Float): Float =
        frameSide * ((1f - cropSizeNorm) / 2f - cropStart)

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

    /** Cuartos de vuelta que el bitmap que hay en pantalla todavia no lleva horneados. */
    fun pendingTurns(wanted: Int, baked: Int): Int = (((wanted - baked) % 4) + 4) % 4

    /**
     * Forma de la caja del encuadre, medida sobre el bitmap que hay en pantalla.
     *
     * No se deduce de la foto base a proposito: Expand agranda el lienzo por los lados que
     * pida el usuario, asi que la base y el lienzo dejan de tener la misma forma, y la foto
     * salia estirada en el editor mientras el fichero salia bien (#143). El bitmap de la
     * previa ya trae el Expand y el enderezado horneados; lo unico que puede faltarle son
     * los cuartos de vuelta que el render aun no ha alcanzado, y esos transponen la caja.
     */
    fun canvasAspect(bitmapW: Int, bitmapH: Int, pendingTurns: Int): Float {
        if (bitmapW <= 0 || bitmapH <= 0) return 1f
        val a = bitmapW.toFloat() / bitmapH.toFloat()
        return if (((pendingTurns % 4) + 4) % 4 % 2 == 1) 1f / a else a
    }
}

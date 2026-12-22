package app.revela.core

/**
 * El cambio de moneda entre el dedo y el lienzo (#292).
 *
 * La caja de la foto en pantalla es el ENCUADRE: lo que queda tras el recorte, y nada mas.
 * Los pases, en cambio, corren sobre el LIENZO entero, porque el recorte es lo ultimo que
 * se hace. Asi que una fraccion de la caja no es la misma fraccion para los dos, y lo que
 * se pinta con el dedo tiene que pasar por aqui.
 *
 * Sin esto, medido: con la foto recortada a su mitad derecha, un toque en el centro de lo
 * que se ve se guardaba como 0,5 y el pase lo curaba en el centro del lienzo, 300 px a la
 * izquierda en una foto de 1200, que es justo el borde del encuadre.
 *
 * La herramienta selectiva ya lo hacia, y de ella sale la cuenta; lo que no habia era un
 * sitio donde vivieran las dos direcciones juntas.
 */
object FrameTouch {

    /** Del dedo sobre la caja del encuadre a fracciones del lienzo. */
    fun toCanvas(fx: Float, fy: Float, g: GeometryModel): Pair<Float, Float> =
        Pair(
            g.cropLeft + fx * g.cropWidthNorm,
            g.cropTop + fy * g.cropHeightNorm
        )

    /** La vuelta: de fracciones del lienzo a la caja, para dibujar el trazo bajo el dedo. */
    fun toFrame(cx: Float, cy: Float, g: GeometryModel): Pair<Float, Float> =
        Pair(
            (cx - g.cropLeft) / g.cropWidthNorm,
            (cy - g.cropTop) / g.cropHeightNorm
        )

    /**
     * El primero de [pts] - puntos del lienzo - que cae a menos de [tol] del dedo, que
     * viene en fracciones de la caja. Ninguno, -1.
     *
     * La comparacion se hace EN LA CAJA a proposito: [tol] es el tamano de un dedo sobre la
     * pantalla, y en fracciones del lienzo se encogeria con el recorte, asi que agarrar un
     * punto seria mas dificil cuanto mas cerrado el encuadre.
     */
    fun firstWithin(
        fx: Float,
        fy: Float,
        pts: List<ControlPoint>,
        g: GeometryModel,
        tol: Float = 0.08f
    ): Int = pts.indexOfFirst {
        val f = toFrame(it.x, it.y, g)
        kotlin.math.abs(f.first - fx) < tol && kotlin.math.abs(f.second - fy) < tol
    }
}

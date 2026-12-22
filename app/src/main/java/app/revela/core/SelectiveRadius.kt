package app.revela.core

import kotlin.math.min

/**
 * El alcance de una marca de Selective (#263).
 *
 * `ControlPoint.radius` estaba en el modelo, se guardaba en la sesion y el render lo
 * respetaba, pero nadie lo escribia nunca: todas las marcas valian 0,25, un cuarto del
 * lado menor de la foto. Demasiado para un ojo y poco para un cielo, y encima invisible,
 * porque el lienzo solo pintaba el tirador.
 *
 * Aqui estan las tres cuentas que hacen falta para el pellizco, fuera de la vista para
 * poder fijarlas con pruebas.
 */
object SelectiveRadius {

    /**
     * Lo mas pequeno que se puede dejar una marca, en fraccion del lado menor.
     *
     * En una foto de 3000x2000 son 60 px de radio, que es la escala de un ojo o de una
     * matricula. Por debajo el render ya no afina mas: [FrameMath] no baja de 8 px.
     */
    const val MIN = 0.03f

    /** Lo mas grande: el lado menor entero de radio, o sea la foto entera y de sobra. */
    const val MAX = 1f

    /** El valor con el que nace una marca, el de siempre. */
    const val DEFAULT = 0.25f

    /**
     * El radio [current] despues de un pellizco de factor [zoom].
     *
     * Multiplicativo a proposito: separar los dedos el doble dobla el alcance mida lo que
     * mida la marca, que es como se comporta un pellizco en cualquier otro sitio. Sumar
     * pixeles haria que las marcas pequenas creciesen a saltos y las grandes no se
     * movieran.
     */
    fun scaled(current: Float, zoom: Float): Float {
        // Un factor de cero o negativo si hay que pararlo aqui: daria un radio finito y
        // absurdo que el tope de abajo convertiria en "la marca mas pequena posible", que
        // no es lo que ha pedido nadie. Lo no finito cae solo en la linea de despues.
        if (zoom <= 0f) return current
        val r = current * zoom
        if (!r.isFinite()) return current
        return r.coerceIn(MIN, MAX)
    }

    /**
     * El radio en pixeles de pantalla, para dibujar el anillo donde de verdad llega.
     *
     * El radio es una fraccion del lado menor de la foto ENTERA, no de lo que se ve: con
     * un encuadre puesto, la caja ensena solo [cropWidthNorm] de su ancho, asi que la
     * foto completa ocuparia `boxWpx / cropWidthNorm`. La escala es la misma en los dos
     * ejes porque la foto no se deforma, de modo que el lado menor en pantalla sale de
     * comparar esos dos tamanos completos.
     */
    @Suppress("LongParameterList")
    fun ringPx(
        radius: Float,
        boxWpx: Float,
        boxHpx: Float,
        cropWidthNorm: Float,
        cropHeightNorm: Float
    ): Float {
        val fullW = boxWpx / cropWidthNorm
        val fullH = boxHpx / cropHeightNorm
        val r = radius * min(fullW, fullH)
        return if (r.isFinite() && r > 0f) r else 0f
    }

    /**
     * Que marca cambia de tamano con el pellizco.
     *
     * La que este seleccionada, si hay alguna, porque es la que el usuario acaba de tocar
     * o de crear y la unica que lleva anillo. Si no hay ninguna, la mas cercana al centro
     * del pellizco, que es mejor que no hacer nada: un pellizco que no responde parece
     * una herramienta rota.
     *
     * Devuelve -1 si no hay marcas.
     */
    fun target(points: List<ControlPoint>, active: Int, cx: Float, cy: Float): Int {
        if (points.isEmpty()) return -1
        if (active in points.indices) return active
        var best = 0
        var bestD = Float.MAX_VALUE
        points.forEachIndexed { i, p ->
            val dx = p.x - cx
            val dy = p.y - cy
            val d = dx * dx + dy * dy
            if (d < bestD) {
                bestD = d
                best = i
            }
        }
        return best
    }
}

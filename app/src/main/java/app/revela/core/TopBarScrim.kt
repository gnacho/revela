package app.revela.core

/**
 * La sombra que va DETRAS de los controles de arriba del editor cuando la foto se mete
 * debajo de ellos (#250).
 *
 * La barra es un overlay dentro de la caja de la foto, a proposito: esconderla con el
 * cajon de Herramientas abierto no debe reencuadrar la foto. Lo que no tenia era fondo
 * ninguno, asi que sobre una foto clara los iconos se dibujaban casi encima del blanco.
 * Medido a 1080x2400, tema oscuro, con una foto blanca arriba: deshacer, rehacer y
 * comparar daban **1,88:1**, y WCAG pide 3:1 para el contorno de un control. Cualquier
 * foto mas alta que 1,71:1 llega a la barra en ese telefono, o sea las capturas de
 * pantalla y todo lo recortado a 9:16.
 *
 * El velo se dibuja SOLO donde hay foto debajo, que es la unica zona con problema: a los
 * lados y por encima la barra ya cae sobre el fondo de la app, que es el contraste que la
 * app eligio. Dibujarlo siempre pondria una banda fija sobre el borde superior de todas
 * las fotos, incluidas las que no la necesitan.
 */
object TopBarScrim {

    /**
     * Opacidad del velo, que va del color de FONDO de la app, no de negro.
     *
     * El primer intento fue negro, y en tema oscuro iba de maravilla: el icono `#BDBDBD`
     * sobre blanco pasaba de 1,88:1 a 5,5:1. Pero en tema claro los iconos NO son claros,
     * son `#616161`, y medido en el emulador un velo negro los dejaba en **1,67:1**, peor
     * que el problema original. Con el color del fondo el velo siempre empuja en la
     * direccion buena, porque es justo el fondo contra el que la app eligio sus iconos.
     *
     * Con 0,85 el peor caso de cada tema pasa el 3:1 que WCAG pide para un control:
     * tema oscuro sobre foto blanca **5,3:1** (era 1,88) y tema claro sobre foto negra
     * **3,4:1** (era 3,38, que ya rozaba el minimo).
     */
    const val ALPHA = 0.85f

    /** Lo que baja el degradado por debajo de la barra hasta desaparecer del todo. */
    const val TAIL_DP = 20

    /** Zona a oscurecer, en pixeles de ventana. */
    data class Band(val left: Float, val top: Float, val right: Float, val bottom: Float) {
        val width: Float get() = right - left
        val height: Float get() = bottom - top
    }

    /**
     * Donde pintar la sombra, o `null` si no hace falta.
     *
     * Devuelve `null` en cuanto una medida falta (`NaN`): mientras no se sepa donde esta
     * la foto, lo que se dibuja es lo de siempre, sin sombra.
     *
     * @param tailPx cuanto sigue el degradado por debajo del borde de la barra.
     */
    @Suppress("LongParameterList")
    fun band(
        barLeftPx: Float,
        barTopPx: Float,
        barRightPx: Float,
        barBottomPx: Float,
        photoLeftPx: Float,
        photoTopPx: Float,
        photoRightPx: Float,
        photoBottomPx: Float,
        tailPx: Float
    ): Band? {
        val medidas = floatArrayOf(
            barLeftPx, barTopPx, barRightPx, barBottomPx,
            photoLeftPx, photoTopPx, photoRightPx, photoBottomPx, tailPx
        )
        if (medidas.any { it.isNaN() || it.isInfinite() }) return null
        // La foto empieza por debajo de la barra: los controles estan sobre el fondo de
        // la app y no hay nada que arreglar.
        if (photoTopPx >= barBottomPx) return null

        val left = maxOf(barLeftPx, photoLeftPx)
        val right = minOf(barRightPx, photoRightPx)
        val top = maxOf(barTopPx, photoTopPx)
        // La cola solo llega hasta donde llegue la foto: en una foto apaisada que acaba a
        // media barra, seguir pintando por debajo seria una mancha sobre el fondo.
        val bottom = minOf(barBottomPx + maxOf(tailPx, 0f), photoBottomPx)
        if (right <= left || bottom <= top) return null
        return Band(left, top, right, bottom)
    }

    /**
     * Reparto del degradado dentro de la banda: hasta aqui va opaco del todo, de aqui
     * para abajo se desvanece. Es la fraccion que ocupa la barra dentro de la banda.
     */
    fun fadeStart(band: Band, barBottomPx: Float): Float {
        if (band.height <= 0f) return 1f
        return ((barBottomPx - band.top) / band.height).coerceIn(0f, 1f)
    }
}

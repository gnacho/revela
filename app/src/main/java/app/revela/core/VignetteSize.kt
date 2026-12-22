package app.revela.core

import kotlin.math.hypot
import kotlin.math.max

/**
 * El tamano del centro de la vineta (#303).
 *
 * La vineta tenia los dos brillos, el de fuera y el de dentro, y el centro se movia con un
 * toque, pero donde acababa ese centro y empezaba la caida era una constante dura:
 * [FrameMath.VIGNETTE_START], 0,35 del camino a la esquina mas lejana. Siempre el mismo
 * circulo, valiera para la foto o no. En Snapseed ese circulo se pellizca.
 *
 * Aqui estan las cuentas del pellizco y del anillo, fuera de la vista para poder fijarlas
 * con pruebas, igual que [SelectiveRadius] para las marcas de Selectivo (#263).
 */
object VignetteSize {

    /**
     * Lo mas pequeno que se puede dejar el centro, en fraccion del camino a la esquina.
     *
     * Por debajo de esto el centro deja de existir: el brillo interior no tendria donde
     * mandar y la caida exterior arrancaria pegada al centro, que es un degradado tan
     * brusco que se ve a bandas.
     */
    const val MIN = 0.1f

    /**
     * Lo mas grande: casi toda la ventana de centro, con un resto para que la caida
     * exterior siga teniendo sitio donde ocurrir. A 1 no habria vineta ninguna, y una
     * herramienta que se puede dejar sin efecto desde su propio gesto confunde.
     */
    const val MAX = 0.9f

    /** El valor de siempre, el que tenian todas las fotos hasta ahora. */
    const val DEFAULT = FrameMath.VIGNETTE_START

    /**
     * El tamano [current] despues de un pellizco de factor [zoom].
     *
     * Multiplicativo, como el de las marcas: separar los dedos el doble dobla el circulo
     * mida lo que mida, que es como se comporta un pellizco en cualquier otro sitio.
     */
    fun scaled(current: Float, zoom: Float): Float {
        // Un factor de cero o negativo se para aqui: daria un tamano absurdo que el tope de
        // abajo convertiria en "el centro mas pequeno posible", que no lo ha pedido nadie.
        if (zoom <= 0f) return current
        val s = current * zoom
        if (!s.isFinite()) return current
        return s.coerceIn(MIN, MAX)
    }

    /**
     * El radio en pixeles de pantalla del anillo que ensena hasta donde llega el centro.
     *
     * El tamano es una fraccion de la distancia del centro a la esquina MAS LEJANA de la
     * ventana, que es contra lo que [FrameMath.applyVignette] normaliza su caida: dibujar
     * el anillo contra cualquier otra cosa lo pondria donde el efecto no esta. Con el
     * centro movido las cuatro esquinas ya no equidistan, asi que la cuenta es la misma
     * que alli, hecha sobre la caja de la pantalla.
     *
     * [cx] y [cy] son el centro en pixeles de la caja, ya con el encuadre descontado.
     */
    fun ringPx(size: Float, cx: Float, cy: Float, boxWpx: Float, boxHpx: Float): Float {
        val maxD = hypot(max(cx, boxWpx - cx), max(cy, boxHpx - cy))
        val r = size * maxD
        return if (r.isFinite() && r > 0f) r else 0f
    }
}

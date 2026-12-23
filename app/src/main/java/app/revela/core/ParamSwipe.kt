package app.revela.core

import kotlin.math.abs

/**
 * El gesto de Snapseed: deslizar en VERTICAL sobre la foto elige el parametro, en
 * HORIZONTAL lo mueve (#318).
 *
 * Estas cuentas ya estaban escritas, pero dentro del bloque de Ajustar imagen en
 * `MainActivity`, asi que eran suyas y de nadie mas: el gesto existia en UNA herramienta de
 * las dieciseis que tienen parametros. Quien lo aprendia ahi lo encontraba muerto en las
 * demas. Sacarlas aqui es lo que permite que el resto lo use sin copiar el bloque quince
 * veces, y de paso que se puedan medir sin dispositivo.
 *
 * ## El reparto de los dedos
 *
 * Un dedo es del gesto de parametros. Dos dedos son del visor (ampliar y mover), con la
 * excepcion de las herramientas que ya reclaman el pellizco para lo suyo, que las decide
 * [ZoomNavigator.allowsViewportPinch]. Los toques sueltos tampoco se tocan: el que mueve el
 * centro de la vineta o el que escoge el pixel neutro del balance de blancos siguen siendo
 * toques, y un toque no es un arrastre.
 */
object ParamSwipe {

    /**
     * Lo que hay que recorrer antes de decidir si el gesto es de parametro o de valor.
     *
     * Con menos, un arrastre casi vertical cambiaba el valor por el temblor de la mano, y
     * uno casi horizontal saltaba de parametro.
     */
    const val SLOP_PX = 28f

    /** Cuanto hay que bajar para pasar al parametro siguiente. */
    const val PARAM_STEP_PX = 110f

    /**
     * Cuanto ancho de foto hay que recorrer para barrer el rango entero: 1,8 pantallas.
     *
     * Mas de una pantalla a proposito, porque el recorrido no es la precision: con el rango
     * entero en un solo ancho, un parametro de -1 a 1 se movia 0,05 por cada 27 px de dedo y
     * no habia forma de dejarlo donde se queria.
     */
    const val VALUE_WIDTH_FACTOR = 1.8f

    /** En que se ha convertido el arrastre. */
    enum class Mode {
        /** Todavia no ha recorrido lo bastante para saberlo. */
        UNDECIDED,

        /** Vertical: esta eligiendo parametro. */
        PARAM,

        /** Horizontal: esta moviendo el valor. */
        VALUE
    }

    /**
     * En que se convierte el arrastre acumulado.
     *
     * Se decide UNA vez y no se vuelve a mirar: a mitad de un barrido horizontal la mano
     * sube y baja sola, y si se reevaluase, el valor se quedaria a medias y el parametro
     * cambiaria debajo. Quien llama guarda el modo y solo pregunta mientras sea
     * [Mode.UNDECIDED].
     */
    fun decide(totalXpx: Float, totalYpx: Float): Mode {
        if (abs(totalXpx) <= SLOP_PX && abs(totalYpx) <= SLOP_PX) return Mode.UNDECIDED
        return if (abs(totalYpx) > abs(totalXpx)) Mode.PARAM else Mode.VALUE
    }

    /**
     * A que parametro de la lista lleva un arrastre vertical de [totalYpx] desde
     * [startIndex].
     *
     * Hacia abajo avanza en la lista, que es el orden en el que el panel los ensena. Cuenta
     * desde el principio del gesto, no por incrementos: asi subir y volver a bajar deja
     * donde estaba en vez de acumular error.
     */
    fun paramIndex(startIndex: Int, totalYpx: Float, count: Int): Int {
        if (count <= 0) return 0
        val step = (totalYpx / PARAM_STEP_PX).toInt()
        return (startIndex + step).coerceIn(0, count - 1)
    }

    /**
     * El valor tras mover [dxPx] el dedo, acotado al rango del parametro.
     *
     * [viewportWpx] es el ancho de la foto en pantalla, asi que el mismo gesto recorre lo
     * mismo en horizontal y en vertical de la pantalla, y en una tableta no se vuelve
     * nervioso.
     */
    fun nextValue(
        current: Float,
        dxPx: Float,
        viewportWpx: Float,
        min: Float,
        max: Float
    ): Float {
        if (viewportWpx <= 0f) return current.coerceIn(min, max)
        val span = max - min
        return (current + dxPx / (viewportWpx * VALUE_WIDTH_FACTOR) * span).coerceIn(min, max)
    }
}

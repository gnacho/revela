package app.revela.core

/**
 * Girar la cabeza arrastrando sobre la foto (#330).
 *
 * Pose de cabeza era la herramienta con mas mandos de la aplicacion y la unica en la que el
 * dedo no hacia nada: el arrastre solo contaba dentro de los tres circulos de los ojos y la
 * boca, y fuera de ellos se perdia. Quedo fuera del gesto de parametros de #318 junto a las
 * que tienen el dedo ocupado de verdad - trazos, esquinas, asas de recorte -, pero aqui solo
 * esta ocupado dentro de esos tres circulos.
 *
 * El arrastre gira la cabeza, que es lo que hace esta herramienta en Snapseed: a los lados
 * la vuelve y arriba y abajo la inclina, los dos a la vez, porque girar una cabeza no es
 * elegir entre dos mandos. Por eso no pasa por [ParamSwipe.decide], que existe para
 * separar "elegir parametro" de "mover valor" y aqui no hay nada que elegir.
 *
 * Los dos ejes van directos, sin invertir: en [HeadPoseMath] un giro horizontal positivo
 * desplaza la cara hacia el ojo derecho y uno vertical positivo hacia la barbilla, asi que
 * la cara sigue al dedo. Y la cuenta del recorrido es la de [ParamSwipe.nextValue], la misma
 * del resto de la aplicacion, para que el dedo no cambie de sensibilidad al entrar aqui.
 */
object HeadPoseDrag {

    /**
     * Cuanto llega a girar la herramienta a cada lado, en grados.
     *
     * Es el rango de los dos deslizadores del panel. Vive aqui porque el gesto y el
     * deslizador tienen que acabar en el mismo sitio: si el gesto llegara mas lejos que el
     * panel, el deslizador aparecería tocando el tope con la cabeza todavia girando.
     */
    const val MAX_DEG = 30f

    /** El giro horizontal tras mover el dedo [dxPx], acotado al rango del deslizador. */
    fun nextYaw(current: Float, dxPx: Float, viewportWpx: Float): Float =
        ParamSwipe.nextValue(current, dxPx, viewportWpx, -MAX_DEG, MAX_DEG)

    /**
     * El giro vertical tras mover el dedo [dyPx], acotado al rango del deslizador.
     *
     * El ancho de la foto tambien manda en el eje vertical, igual que en el gesto de
     * parametros: asi un arrastre en diagonal gira lo mismo en los dos ejes en vez de
     * inclinar mas que volver solo porque la foto sea mas alta que ancha.
     */
    fun nextPitch(current: Float, dyPx: Float, viewportWpx: Float): Float =
        ParamSwipe.nextValue(current, dyPx, viewportWpx, -MAX_DEG, MAX_DEG)
}

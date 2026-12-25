package app.revela.core

/**
 * Maquina de estados del "manten pulsado para ver la original" (#423).
 *
 * Snapseed (answer/6155517): desde la pantalla principal, mantener pulsada la foto revela
 * la imagen ANTES de los ajustes, igual que el boton del ojo, y la suelta al levantar el
 * dedo. El reconocedor de Compose no sirve aqui por la misma razon que el doble toque
 * (#306): `detectTapGestures` se queda el `down` nada mas verlo y dejaria sin tocar a la
 * herramienta. Asi que el dedo se cuenta a mano, sin consumir nada, y esta es la decision.
 *
 * La maquina vive en core para poder probarla sin un emulador delante: los cuatro estados
 * y sus transiciones son pura aritmetica de eventos y tiempo.
 */
object HoldOriginal {

    /** Por donde va el dedo de un manten pulsado. */
    enum class Phase { IDLE, WAITING, SHOWING, ABORTED }

    /**
     * Estado del reconocedor. [downAtMs] es el instante en que bajo el dedo, la referencia
     * contra la que se mide el timeout.
     */
    data class State(val phase: Phase = Phase.IDLE, val downAtMs: Long = 0L) {
        /** Si toca ensenar la original ahora mismo. */
        val showing: Boolean get() = phase == Phase.SHOWING
    }

    /** El dedo baja: arranca la espera del timeout. */
    fun down(nowMs: Long): State = State(Phase.WAITING, downAtMs = nowMs)

    /** El dedo sube: todo vuelve a empezar. */
    fun up(): State = State(Phase.IDLE)

    /**
     * El dedo se movio mas que el slop o llego un segundo dedo: el manten ya no puede
     * salir, y si estaba mostrando la original, hay que dejar de mostrarla.
     */
    fun abort(s: State): State = when (s.phase) {
        Phase.WAITING, Phase.SHOWING -> State(Phase.ABORTED, s.downAtMs)
        else -> s
    }

    /**
     * Aviso periodico del tiempo: si la espera ya cumplio [timeoutMs] sin salir del slop,
     * pasa a mostrar la original. Devuelve el estado nuevo, y el llamador compara la fase
     * para pintar el cambio una sola vez.
     */
    fun tick(s: State, nowMs: Long, timeoutMs: Long): State =
        if (s.phase == Phase.WAITING && nowMs - s.downAtMs >= timeoutMs) {
            State(Phase.SHOWING, s.downAtMs)
        } else {
            s
        }
}

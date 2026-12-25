package app.revela.core

/**
 * Los dedos sobre Perspectiva: pellizcar para escalar el plano, arrastrar para girarlo o
 * inclinarlo, y girar con dos dedos para rotarlo (#448).
 *
 * La ayuda de Snapseed lo dice asi: "ajusta la distorsion de perspectiva con los gestos de
 * siempre, pellizcar, ampliar y arrastrar". En revela la foto solo atendia el arrastre sobre
 * el tirador mas cercano, y en Girar no hay tiradores, asi que arrastrar la foto no hacia
 * nada y los tres angulos vivian solo en los deslizadores.
 *
 * Lo que hace cada modo con los dedos:
 *
 * - Libre, Escala e Inclinar: un dedo sobre un tirador lo arrastra, como siempre. Dos dedos
 *   que pellizcan escalan el plano entero alrededor de su centro, sin deformarlo.
 * - Inclinar: un dedo que empieza FUERA de los tiradores inclina el plano (en horizontal
 *   gira sobre el eje vertical, en vertical sobre el horizontal).
 * - Girar: un dedo en cualquier sitio escribe el angulo horizontal y el vertical, y dos dedos
 *   que giran escriben la rotacion. Son los MISMOS campos que los deslizadores, con los
 *   MISMOS topes, que es el pacto de #156: el panel nunca ensena un numero distinto del que
 *   el dedo ha dejado.
 *
 * ## El signo
 *
 * El plano se mueve como una bola de control: el dedo empuja la superficie y el lado hacia
 * el que va se aleja. Arrastrar a la derecha encoge el borde derecho y arrastrar hacia abajo
 * encoge el de abajo. Girar los dedos en el sentido de las agujas del reloj gira la foto en
 * ese mismo sentido.
 */
object PerspectiveGesture {

    const val MODE_FREE = "free"
    const val MODE_SCALE = "scale"
    const val MODE_TILT = "tilt"
    const val MODE_ROTATE = "rotate"

    /** Topes de los deslizadores de Girar: el gesto no puede pasar de aqui. */
    const val YAW_MAX_DEG = 30f
    const val PITCH_MAX_DEG = 30f
    const val ROLL_MAX_DEG = 20f

    /** Hasta donde puede ir una esquina, el mismo margen que el arrastre de los tiradores. */
    const val CORNER_MIN = -0.2f
    const val CORNER_MAX = 1.2f

    /** Lado mas pequeno al que se puede encoger el plano con el pellizco. */
    const val MIN_EXTENT = 0.1f

    /** Si un dedo que no agarra tirador gira el plano en este modo. */
    fun dragTurns(mode: String): Boolean = mode == MODE_ROTATE

    /** Si un dedo que no agarra tirador inclina las esquinas en este modo. */
    fun dragTilts(mode: String): Boolean = mode == MODE_TILT

    /** Si el pellizco escala el plano: en Girar no hay campo de escala que escribir. */
    fun pinchScales(mode: String): Boolean = mode != MODE_ROTATE

    /** Si el giro de dos dedos escribe la rotacion: solo Girar la tiene. */
    fun twistRolls(mode: String): Boolean = mode == MODE_ROTATE

    /**
     * Grados que recorre un arrastre de [dPx] pixeles sobre una caja de [boxPx].
     *
     * Recorrer la caja de lado a lado barre el deslizador entero, de tope a tope (dos veces
     * [maxDeg]). Una caja sin medir no gira nada: dividir por cero dejaria el angulo en NaN.
     */
    fun dragDegrees(dPx: Float, boxPx: Float, maxDeg: Float): Float {
        val d = dPx / boxPx * 2f * maxDeg
        return if (d.isFinite()) d else 0f
    }

    /** El angulo horizontal tras un arrastre de [dxPx]: a la derecha se aleja el borde derecho. */
    fun yawAfterDrag(yawDeg: Float, dxPx: Float, boxWpx: Float): Float =
        (yawDeg - dragDegrees(dxPx, boxWpx, YAW_MAX_DEG)).coerceIn(-YAW_MAX_DEG, YAW_MAX_DEG)

    /** El angulo vertical tras un arrastre de [dyPx]: hacia abajo se aleja el borde de abajo. */
    fun pitchAfterDrag(pitchDeg: Float, dyPx: Float, boxHpx: Float): Float =
        (pitchDeg + dragDegrees(dyPx, boxHpx, PITCH_MAX_DEG)).coerceIn(-PITCH_MAX_DEG, PITCH_MAX_DEG)

    /** La rotacion tras girar los dedos [rotationDeg] grados (positivo = agujas del reloj). */
    fun rollAfterTwist(rollDeg: Float, rotationDeg: Float): Float {
        val r = if (rotationDeg.isFinite()) rotationDeg else 0f
        return (rollDeg + r).coerceIn(-ROLL_MAX_DEG, ROLL_MAX_DEG)
    }

    /**
     * El plano escalado [zoom] veces alrededor del centro de sus cuatro esquinas.
     *
     * Escalar cada esquina por su cuenta y recortarla al margen deformaria el plano en
     * cuanto una tocara el tope, asi que lo que se acota es el FACTOR: tan grande como
     * deje la primera esquina que llega al margen, y tan pequeno como deje el lado mas
     * corto antes de bajar de [MIN_EXTENT]. Un plano que ya estaba fuera de esos limites no
     * se empuja mas alla, pero tampoco salta de golpe dentro.
     */
    fun scaled(c: PerspectiveCorners, zoom: Float): PerspectiveCorners {
        // Un fotograma sin pellizco llega con factor 1: devolver lo mismo evita que el
        // redondeo vaya moviendo las esquinas evento a evento.
        if (zoom <= 0f || !zoom.isFinite() || zoom == 1f) return c
        val xs = floatArrayOf(c.tlX, c.trX, c.brX, c.blX)
        val ys = floatArrayOf(c.tlY, c.trY, c.brY, c.blY)
        val cx = xs.average().toFloat()
        val cy = ys.average().toFloat()
        var hi = Float.MAX_VALUE
        fun limit(center: Float, v: Float) {
            val d = v - center
            if (d > 1e-6f) hi = minOf(hi, (CORNER_MAX - center) / d)
            if (d < -1e-6f) hi = minOf(hi, (CORNER_MIN - center) / d)
        }
        xs.forEach { limit(cx, it) }
        ys.forEach { limit(cy, it) }
        val extent = minOf(xs.max() - xs.min(), ys.max() - ys.min())
        val lo = if (extent > 1e-6f) MIN_EXTENT / extent else 1f
        val k = zoom.coerceIn(minOf(lo, 1f), maxOf(hi, 1f))
        fun sx(v: Float) = cx + (v - cx) * k
        fun sy(v: Float) = cy + (v - cy) * k
        return PerspectiveCorners(
            sx(c.tlX), sy(c.tlY), sx(c.trX), sy(c.trY),
            sx(c.brX), sy(c.brY), sx(c.blX), sy(c.blY)
        )
    }

    /**
     * Las esquinas [start] inclinadas [yawDeg] y [pitchDeg] grados.
     *
     * Se suma a cada esquina lo que se moveria la del rectangulo entero al inclinarlo con
     * [PerspectiveMath.rotatedPlane], asi la correccion que ya hubiera se conserva y la
     * inclinacion se pone encima. Cada esquina se queda dentro del mismo margen que el
     * arrastre de los tiradores.
     */
    fun tilted(start: PerspectiveCorners, yawDeg: Float, pitchDeg: Float): PerspectiveCorners {
        val r = PerspectiveMath.rotatedPlane(yawDeg, pitchDeg, 0f)
        val i = PerspectiveCorners.IDENTITY
        fun k(v: Float) = v.coerceIn(CORNER_MIN, CORNER_MAX)
        return PerspectiveCorners(
            k(start.tlX + (r.tlX - i.tlX)), k(start.tlY + (r.tlY - i.tlY)),
            k(start.trX + (r.trX - i.trX)), k(start.trY + (r.trY - i.trY)),
            k(start.brX + (r.brX - i.brX)), k(start.brY + (r.brY - i.brY)),
            k(start.blX + (r.blX - i.blX)), k(start.blY + (r.blY - i.blY))
        )
    }

    /**
     * Un arrastre de un dedo en curso: desde que el dedo baja hasta que se levanta.
     *
     * Se guarda lo que habia al empezar ([start]) y el recorrido acumulado, y cada evento se
     * calcula desde ahi. Acumular sobre el resultado del evento anterior arrastraria el
     * recorte de los topes de un evento al siguiente. [handle] es el tirador agarrado, o -1
     * si el dedo empezo fuera de ellos. [handleU]/[handleV] es donde estaba ese tirador.
     */
    data class Drag(
        val start: PerspectiveCorners,
        val handle: Int,
        val handleU: Float = 0f,
        val handleV: Float = 0f,
        val dxPx: Float = 0f,
        val dyPx: Float = 0f
    ) {
        fun moved(amountX: Float, amountY: Float): Drag = copy(dxPx = dxPx + amountX, dyPx = dyPx + amountY)

        /** Donde va el tirador: donde estaba mas lo que ha recorrido el dedo, en fraccion de la caja. */
        fun handleTarget(boxWpx: Float, boxHpx: Float): Pair<Float, Float> {
            val du = (dxPx / boxWpx).takeIf { it.isFinite() } ?: 0f
            val dv = (dyPx / boxHpx).takeIf { it.isFinite() } ?: 0f
            return (handleU + du) to (handleV + dv)
        }

        /** Las esquinas inclinadas por el recorrido entero, con los topes de los deslizadores. */
        fun tilted(boxWpx: Float, boxHpx: Float): PerspectiveCorners =
            PerspectiveGesture.tilted(start, yawAfterDrag(0f, dxPx, boxWpx), pitchAfterDrag(0f, dyPx, boxHpx))
    }
}

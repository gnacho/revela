package app.revela

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** Tiradores de la herramienta de perspectiva y encuadre al girar: geometria pura (#17). */
/** Manijas visibles de Perspectiva segun el modo (8 puntos: 4 esquinas + 4 puntos medios de borde). */
fun perspHandles(mode: String, c: app.revela.core.PerspectiveCorners): List<Pair<Float, Float>> = when (mode) {
    "scale" -> listOf(
        (c.tlX + c.trX) / 2f to minOf(c.tlY, c.trY),
        maxOf(c.trX, c.brX) to (c.trY + c.brY) / 2f,
        (c.blX + c.brX) / 2f to maxOf(c.blY, c.brY),
        minOf(c.tlX, c.blX) to (c.tlY + c.blY) / 2f
    )
    "rotate" -> emptyList()
    else -> listOf(c.tlX to c.tlY, c.trX to c.trY, c.brX to c.brY, c.blX to c.blY)
}

fun perspNearestHandle(mode: String, c: app.revela.core.PerspectiveCorners, u: Float, v: Float): Int {
    val hs = perspHandles(mode, c)
    var best = -1
    var bd = 0.09f
    hs.forEachIndexed { i, (hx, hy) ->
        val d = abs(hx - u) + abs(hy - v)
        if (d < bd) { bd = d; best = i }
    }
    return best
}

fun perspMoveHandle(
    mode: String,
    c: app.revela.core.PerspectiveCorners,
    idx: Int,
    u: Float,
    v: Float
): app.revela.core.PerspectiveCorners {
    val cu = u.coerceIn(-0.2f, 1.2f)
    val cv = v.coerceIn(-0.2f, 1.2f)
    return when (mode) {
        // scale: el punto medio mueve todo el borde perpendicularmente
        "scale" -> when (idx) {
            0 -> c.copy(tlY = cv, trY = cv)
            1 -> c.copy(trX = cu, brX = cu)
            2 -> c.copy(blY = cv, brY = cv)
            3 -> c.copy(tlX = cu, blX = cu)
            else -> c
        }
        // tilt: arrastrar una esquina mueve el borde al que pertenece (correccion de convergencia)
        "tilt" -> when (idx) {
            0 -> c.copy(tlY = cv, trY = cv)
            1 -> c.copy(trX = cu, brX = cu)
            2 -> c.copy(blY = cv, brY = cv)
            3 -> c.copy(tlX = cu, blX = cu)
            else -> c
        }
        else -> when (idx) {
            0 -> c.copy(tlX = cu, tlY = cv)
            1 -> c.copy(trX = cu, trY = cv)
            2 -> c.copy(brX = cu, brY = cv)
            3 -> c.copy(blX = cu, blY = cv)
            else -> c
        }
    }
}

/** Factor de escala para que el contenido girado cubra siempre la ventana (formula exacta de cover). */
fun coverScale(angleDeg: Float, contentAspect: Float): Float {
    val rad = Math.toRadians(angleDeg.toDouble())
    val c = abs(cos(rad)).toFloat()
    val s = abs(sin(rad)).toFloat()
    val w = contentAspect
    val h = 1f
    return max((w * c + h * s) / w, (w * s + h * c) / h)
}

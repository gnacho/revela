package app.revela.core

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Geometria no destructiva: giros de 90 grados, enderezado y recorte normalizado. */
@Serializable
data class GeometryModel(
    val quarterTurns: Int = 0,          // 0..3, sentido horario
    val straightenDeg: Float = 0f,      // -45..45
    // Recorte normalizado dentro del encuadre girado/enderezado
    val cropLeft: Float = 0f,
    val cropTop: Float = 0f,
    val cropRight: Float = 1f,
    val cropBottom: Float = 1f,
    /**
     * Espejo horizontal, aplicado DESPUES de los cuartos de vuelta y ANTES del enderezado,
     * que es el mismo orden que ya usa [ExifOrientation] para la orientacion del fichero
     * (#302). Por defecto false: una sesion guardada antes se lee igual que siempre.
     */
    val mirrorX: Boolean = false
) {
    val totalRotationDeg: Float
        get() = ((quarterTurns % 4) * 90f + straightenDeg)

    val cropWidthNorm: Float get() = (cropRight - cropLeft).coerceIn(0.01f, 1f)
    val cropHeightNorm: Float get() = (cropBottom - cropTop).coerceIn(0.01f, 1f)

    fun rotatedSize(w: Int, h: Int): Pair<Int, Int> =
        if ((quarterTurns % 4 + 4) % 4 % 2 == 0) Pair(w, h) else Pair(h, w)

    /**
     * Gira la foto [quarters] cuartos, recorte incluido (#188).
     *
     * Los cuatro bordes del recorte son fracciones del lienzo girado, asi que si solo cambian
     * los cuartos los mismos cuatro numeros pasan a describir otro trozo de la foto: medido,
     * con un recorte al cuadrante de arriba a la izquierda un punto que se veia desaparecia
     * del encuadre al girar.
     *
     * La permutacion no se inventa aqui, sale de [PointTurn.fraction], que es de donde sale
     * tambien el giro de los puntos colocados: las esquinas del recorte son dos puntos, y si
     * el recorte girase de otra manera que ellos, un punto puesto dentro del encuadre podria
     * acabar fuera. El rectangulo se reconstruye con min/max porque girar intercambia cual
     * de las dos esquinas es la de arriba a la izquierda.
     */
    fun turned(quarters: Int): GeometryModel {
        val t = ((quarters % 4) + 4) % 4
        if (t == 0) return copy(quarterTurns = quarterTurns + quarters)
        val (x1, y1) = PointTurn.fraction(cropLeft, cropTop, t)
        val (x2, y2) = PointTurn.fraction(cropRight, cropBottom, t)
        return copy(
            quarterTurns = quarterTurns + quarters,
            cropLeft = min(x1, x2),
            cropTop = min(y1, y2),
            cropRight = max(x1, x2),
            cropBottom = max(y1, y2)
        )
    }

    /**
     * Voltea la foto, recorte y enderezado incluidos (#302).
     *
     * Lo que el usuario espera al pulsar el espejo es que lo QUE SE VE se vuelque de lado a
     * lado, nada mas: el encuadre que habia elegido sigue encuadrando lo mismo y el horizonte
     * que habia enderezado sigue derecho. Eso obliga a tres cosas a la vez, no solo al flag:
     *
     * - el recorte se refleja en x, porque sus cuatro numeros son fracciones del lienzo que
     *   se ve y el espejo cambia cual de los dos bordes es el izquierdo;
     * - el enderezado cambia de signo, porque una inclinacion vista en un espejo se inclina
     *   al otro lado: sin esto, voltear una foto enderezada 5 grados la dejaba torcida 10;
     * - los puntos colocados se reflejan donde esten, que de eso se encarga
     *   [PointTurn.edit] con `mirror = true`, igual que [turned] se apoya en el para girarlos.
     *
     * El espejo va DESPUES del giro a proposito: asi su eje es siempre el vertical del lienzo
     * que se ve, y no depende de cuantos cuartos lleve la foto.
     */
    fun mirrored(): GeometryModel = copy(
        mirrorX = !mirrorX,
        straightenDeg = -straightenDeg,
        cropLeft = 1f - cropRight,
        cropRight = 1f - cropLeft
    )
}

object GeometryMath {

    /**
     * Mayor rectangulo axis-aligned de relacion aspecto (ancho/alto) que cabe dentro de un
     * rectangulo w x h girado angleRad radianes (busqueda binaria sobre la escala: robusta y
     * facil de verificar). Devuelve (ancho, alto).
     */
    fun largestInscribed(w: Float, h: Float, angleRad: Float, aspect: Float): Pair<Float, Float> {
        require(w > 0f && h > 0f && aspect > 0f)
        val a = angleRad.toDouble()
        val c = cos(-a).toFloat()
        val s = sin(-a).toFloat()
        val halfW = w / 2f
        val halfH = h / 2f

        fun fits(scale: Float): Boolean {
            val cw = scale * aspect / 2f
            val ch = scale / 2f
            val cornersX = floatArrayOf(-cw, cw, -cw, cw)
            val cornersY = floatArrayOf(-ch, -ch, ch, ch)
            for (i in 0 until 4) {
                val rx = cornersX[i] * c - cornersY[i] * s
                val ry = cornersX[i] * s + cornersY[i] * c
                if (abs(rx) > halfW + 1e-4f || abs(ry) > halfH + 1e-4f) return false
            }
            return true
        }

        var lo = 0f
        var hi = min(w, h) * 1.5f
        repeat(48) {
            val mid = (lo + hi) / 2f
            if (fits(mid)) lo = mid else hi = mid
        }
        return Pair(lo * aspect, lo)
    }

    /** Tamano de salida en pixeles para una fuente w x h con geometria g (y aspect opcional del recorte). */
    fun outputSize(srcW: Int, srcH: Int, g: GeometryModel, aspect: Float? = null): Pair<Int, Int> {
        val (rw, rh) = g.rotatedSize(srcW, srcH)
        val straightRad = Math.toRadians(g.straightenDeg.toDouble()).toFloat()
        var iw = rw.toFloat()
        var ih = rh.toFloat()
        if (straightRad != 0f) {
            val ratio = aspect ?: (rw.toFloat() / rh.toFloat())
            val (sw, sh) = largestInscribed(rw.toFloat(), rh.toFloat(), straightRad, ratio)
            iw = sw
            ih = sh
        }
        val cw = max(1, (g.cropWidthNorm * iw).roundToInt())
        val ch = max(1, (g.cropHeightNorm * ih).roundToInt())
        return Pair(cw, ch)
    }
}

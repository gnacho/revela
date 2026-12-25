package app.revela.core

/**
 * Curva de tono base del revelado de un raw (#429).
 *
 * Lleva el lineal de escena (0..1, ya con el hombro) a un lineal de salida con el contraste
 * que se espera de una foto: sombras profundas hundidas, medios tonos levantados y altas
 * luces suaves. Sin ella el revelado neutro sale unos 0,6 EV mas oscuro y plano que el que
 * Android ensena hoy para los DNG sin previa.
 *
 * Los nudos son propios. Salen de medir, por tramos de luminancia, la mediana de lo que
 * Android ensena en pantalla frente al lineal de este revelado, con el Samsung S7 y la Leica
 * M 240 de raw.pixls.us (25-Dic-2026). No se ha copiado ninguna tabla de terceros. La
 * interpolacion es monotona (PCHIP, Fritsch-Carlson), asi que la curva nunca invierte tonos.
 */
internal object ToneCurve {

    private val KX = doubleArrayOf(0.0, 0.004, 0.01, 0.02, 0.04, 0.08, 0.15, 0.29, 0.55, 1.0)
    private val KY = doubleArrayOf(0.0, 0.0008, 0.0049, 0.0157, 0.0504, 0.1396, 0.3066, 0.5604, 0.7969, 1.0)

    private val slopes: DoubleArray = run {
        val n = KX.size
        val h = DoubleArray(n - 1) { KX[it + 1] - KX[it] }
        val d = DoubleArray(n - 1) { (KY[it + 1] - KY[it]) / h[it] }
        val m = DoubleArray(n)
        m[0] = d[0]
        m[n - 1] = d[n - 2]
        for (i in 1 until n - 1) {
            if (d[i - 1] * d[i] > 0) {
                val w1 = 2 * h[i] + h[i - 1]
                val w2 = h[i] + 2 * h[i - 1]
                m[i] = (w1 + w2) / (w1 / d[i - 1] + w2 / d[i])
            }
        }
        m
    }

    /** La curva en [x], acotado a 0..1. */
    fun apply(x: Double): Double {
        val t = x.coerceIn(0.0, 1.0)
        var i = 0
        while (i < KX.size - 2 && t > KX[i + 1]) i++
        val h = KX[i + 1] - KX[i]
        val s = (t - KX[i]) / h
        val s2 = s * s
        val s3 = s2 * s
        return (2 * s3 - 3 * s2 + 1) * KY[i] + (s3 - 2 * s2 + s) * h * slopes[i] +
            (-2 * s3 + 3 * s2) * KY[i + 1] + (s3 - s2) * h * slopes[i + 1]
    }
}

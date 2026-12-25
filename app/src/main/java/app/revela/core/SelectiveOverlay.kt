package app.revela.core

import kotlin.math.max
import kotlin.math.min

/**
 * Superposicion roja del alcance de un punto selectivo (#424).
 *
 * El lienzo pinta un anillo azul con el radio del punto, pero el area que de verdad se
 * toca no es un circulo: depende de la similitud de color con el pixel de referencia.
 * Aqui se calcula ese area con la MISMA funcion de peso que usa el render, para que lo
 * que se ensena en rojo sea exactamente lo que el punto va a mover.
 */
object SelectiveOverlay {

    /** Alfa maximo del tinte rojo (0..255) sobre un pixel de peso 1. */
    const val MAX_ALPHA = 150

    /**
     * Mapa de pesos de [point] sobre [pixels] (w x h): un valor 0..1 por pixel.
     *
     * Devuelve un array nuevo del tamano de [pixels]; fuera del recuadro del punto queda
     * a cero. Reproduce la cuenta de [FrameMath.applySelective] (mismo pixel de referencia,
     * mismo radio en pixeles, misma funcion de peso), sin pintar nada.
     */
    fun weights(pixels: IntArray, w: Int, h: Int, point: ControlPoint): FloatArray {
        val out = FloatArray(pixels.size)
        val minSide = min(w, h).toFloat()
        val cx = point.x * w
        val cy = point.y * h
        val rPix = max(8f, point.radius * minSide)
        val x0 = max(0, (cx - rPix).toInt())
        val x1 = min(w - 1, (cx + rPix).toInt())
        val y0 = max(0, (cy - rPix).toInt())
        val y1 = min(h - 1, (cy + rPix).toInt())
        if (x1 < x0 || y1 < y0) return out

        val refX = cx.toInt().coerceIn(0, w - 1)
        val refY = cy.toInt().coerceIn(0, h - 1)
        val ref = pixels[refY * w + refX]
        val rr = ((ref ushr 16) and 0xFF) / 255f
        val rg = ((ref ushr 8) and 0xFF) / 255f
        val rb = (ref and 0xFF) / 255f

        for (y in y0..y1) {
            for (x in x0..x1) {
                val i = y * w + x
                val p = pixels[i]
                val pr = ((p ushr 16) and 0xFF) / 255f
                val pg = ((p ushr 8) and 0xFF) / 255f
                val pb = (p and 0xFF) / 255f
                out[i] = FrameMath.selectiveWeight(x - cx, y - cy, rPix, pr, pg, pb, rr, rg, rb)
            }
        }
        return out
    }

    /**
     * Convierte el mapa de pesos en pixeles ARGB de tinte rojo: canal rojo a tope, verde y
     * azul a cero, y alfa proporcional al peso. Los pixels sin peso quedan transparentes
     * (alfa 0) para no tapar la foto.
     */
    fun tint(weights: FloatArray, maxAlpha: Int = MAX_ALPHA): IntArray {
        val out = IntArray(weights.size)
        for (i in weights.indices) {
            val w = weights[i]
            if (w <= 0f) continue
            val a = (w * maxAlpha + 0.5f).toInt().coerceIn(1, maxAlpha)
            out[i] = (a shl 24) or 0xFF0000
        }
        return out
    }
}

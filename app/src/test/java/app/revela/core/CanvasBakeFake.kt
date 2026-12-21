package app.revela.core

import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * El horneado del enderezado, sin Android, para los tests que miden sobre pixeles.
 *
 * `StraightenBake` necesita un `Bitmap` y un `Matrix`, que en la JVM no existen, asi que
 * estos tests fabrican el lienzo enderezado a mano. Vive aqui y no dentro de una clase de
 * test porque lo usan [FaceStraightenTest] y [HeadPoseSeedStraightenTest], y dos copias de
 * un horneado de referencia pueden discrepar justo en lo que intentan fijar.
 *
 * El sentido del giro no es una eleccion de este fichero: es el de `Matrix.postRotate`, que
 * con la y hacia abajo gira en el sentido de las agujas para grados positivos, y queda
 * anclado por el caso que compara enderezar 90 grados un lienzo cuadrado contra
 * [FrameMath.rotateQuarter].
 */
object CanvasBakeFake {

    const val MARCA = 0xFF00FF00.toInt()

    /** Un lienzo con un disco de [radio] px marcado en la fraccion ([fx], [fy]). */
    fun conMarca(w: Int, h: Int, fx: Float, fy: Float, radio: Float = 4f, color: Int = MARCA): IntArray {
        val px = IntArray(w * h)
        val cx = fx * w
        val cy = fy * h
        for (y in 0 until h) {
            for (x in 0 until w) {
                if (hypot(x - cx + 0.5f, y - cy + 0.5f) <= radio) px[y * w + x] = color
            }
        }
        return px
    }

    /**
     * Lo que hace `StraightenBake.apply`: girar [deg] alrededor del centro y recortar al
     * inscrito, centrado. Se recorre el DESTINO y se busca de donde viene cada pixel, que es
     * la unica forma de no dejar agujeros.
     */
    fun endereza(px: IntArray, w: Int, h: Int, deg: Float): Triple<IntArray, Int, Int> {
        val rad = (deg * Math.PI / 180.0).toFloat()
        val (fiw, fih) = GeometryMath.largestInscribed(w.toFloat(), h.toFloat(), rad, w.toFloat() / h)
        val iw = fiw.roundToInt()
        val ih = fih.roundToInt()
        val c = cos(rad)
        val s = sin(rad)
        val out = IntArray(iw * ih)
        for (j in 0 until ih) {
            for (i in 0 until iw) {
                // Del destino al origen: el giro de vuelta.
                val dx = i - iw / 2f + 0.5f
                val dy = j - ih / 2f + 0.5f
                val ox = dx * c + dy * s + w / 2f - 0.5f
                val oy = -dx * s + dy * c + h / 2f - 0.5f
                val sx = ox.roundToInt()
                val sy = oy.roundToInt()
                out[j * iw + i] = if (sx in 0 until w && sy in 0 until h) px[sy * w + sx] else 0
            }
        }
        return Triple(out, iw, ih)
    }

    /** Centro de los pixeles de [color], en fracciones, o null si no queda ninguno. */
    fun centroDe(px: IntArray, w: Int, color: Int = MARCA): Pair<Float, Float>? {
        var sx = 0.0
        var sy = 0.0
        var n = 0
        px.forEachIndexed { i, c -> if (c == color) { sx += i % w; sy += i / w; n++ } }
        if (n == 0) return null
        val h = px.size / w
        return ((sx / n + 0.5) / w).toFloat() to ((sy / n + 0.5) / h).toFloat()
    }
}

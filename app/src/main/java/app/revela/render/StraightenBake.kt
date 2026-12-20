package app.revela.render

import android.graphics.Bitmap
import android.graphics.Matrix
import app.revela.core.GeometryMath
import kotlin.math.roundToInt

/**
 * El enderezado, horneado en el lienzo, en UN solo sitio (#139, #140).
 *
 * Existe porque la exportacion y la vista previa lo deducian cada una por su lado: la
 * exportacion giraba y recortaba al rectangulo inscrito ANTES de los pases, y la previa no
 * giraba nada y dejaba el giro al `rotationZ` del Composable. Con eso, cualquier pase con una
 * forma o un centro propios caia en un sitio distinto en la pantalla y en el fichero: un marco
 * del 8% salia con 55 px uniformes en el fichero y torcido y a trozos en pantalla, y una
 * mascara guardada en 0,25 se rasterizaba en 0,25 del fichero y aparecia en 0,173 en pantalla.
 *
 * Las dos llaman ahora aqui, asi que no pueden volver a derivar.
 */
object StraightenBake {

    /**
     * Recorta un lienzo YA girado [rotated] al mayor rectangulo inscrito, el que no lleva
     * esquinas vacias.
     *
     * [uprightW] x [uprightH] es el lienzo RECTO que giro, no la caja envolvente del giro: a
     * 15 grados la envolvente es un 16% mayor, y medir sobre ella dejaba un recorte igual de
     * generoso que conservaba las esquinas negras (#135).
     */
    fun trim(rotated: Bitmap, uprightW: Int, uprightH: Int, straightenDeg: Float): Bitmap {
        if (straightenDeg == 0f) return rotated
        val rad = Math.toRadians(straightenDeg.toDouble()).toFloat()
        val (iw, ih) = GeometryMath.largestInscribed(
            uprightW.toFloat(), uprightH.toFloat(), rad, uprightW.toFloat() / uprightH.toFloat()
        )
        val left = ((rotated.width - iw) / 2f).roundToInt().coerceAtLeast(0)
        val top = ((rotated.height - ih) / 2f).roundToInt().coerceAtLeast(0)
        return Bitmap.createBitmap(
            rotated, left, top,
            iw.roundToInt().coerceIn(1, rotated.width - left),
            ih.roundToInt().coerceIn(1, rotated.height - top)
        )
    }

    /**
     * Gira [upright] los grados del enderezado y lo recorta al inscrito. El resultado conserva
     * la relacion de aspecto del lienzo recto, que es lo que hace que la caja del encuadre del
     * editor case con el bitmap sin estirarlo.
     */
    fun apply(upright: Bitmap, straightenDeg: Float): Bitmap {
        if (straightenDeg == 0f) return upright
        val rotated = Bitmap.createBitmap(
            upright, 0, 0, upright.width, upright.height,
            Matrix().apply { postRotate(straightenDeg) }, true
        )
        val trimmed = trim(rotated, upright.width, upright.height, straightenDeg)
        if (trimmed != rotated) rotated.recycle()
        return trimmed
    }
}

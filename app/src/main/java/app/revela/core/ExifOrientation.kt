package app.revela.core

/**
 * Transformacion necesaria para enderezar una imagen segun su etiqueta EXIF Orientation.
 *
 * Convencion (la misma que usa android.graphics.Matrix en la tabla canonica):
 * PRIMERO se gira [quarterTurns] x 90 grados en sentido horario, DESPUES se aplica
 * el espejo horizontal si [mirrorX] es cierto.
 */
data class ExifTransform(val quarterTurns: Int, val mirrorX: Boolean) {
    val isIdentity: Boolean get() = quarterTurns == 0 && !mirrorX

    /** Cierto si el giro intercambia ancho y alto. */
    val swapsAxes: Boolean get() = quarterTurns % 2 != 0
}

/** Traduccion de la etiqueta EXIF Orientation (1..8) a giro + espejo. */
object ExifOrientation {
    const val NORMAL = 1
    const val FLIP_HORIZONTAL = 2
    const val ROTATE_180 = 3
    const val FLIP_VERTICAL = 4
    const val TRANSPOSE = 5
    const val ROTATE_90 = 6
    const val TRANSVERSE = 7
    const val ROTATE_270 = 8

    private val IDENTITY = ExifTransform(0, false)

    /** Cualquier valor fuera de 1..8 (o ausente/desconocido) se trata como identidad. */
    fun transformOf(tag: Int): ExifTransform = when (tag) {
        FLIP_HORIZONTAL -> ExifTransform(0, true)
        ROTATE_180 -> ExifTransform(2, false)
        FLIP_VERTICAL -> ExifTransform(2, true)
        TRANSPOSE -> ExifTransform(1, true)
        ROTATE_90 -> ExifTransform(1, false)
        TRANSVERSE -> ExifTransform(3, true)
        ROTATE_270 -> ExifTransform(3, false)
        else -> IDENTITY
    }

    /**
     * Aplica la transformacion a un buffer ARGB. Devuelve el buffer resultante
     * y sus dimensiones. Si es identidad devuelve el array de entrada sin copiar.
     */
    fun apply(pixels: IntArray, w: Int, h: Int, t: ExifTransform): Triple<IntArray, Int, Int> {
        if (t.isIdentity) return Triple(pixels, w, h)
        val (rotated, rw, rh) = FrameMath.rotateQuarter(pixels, w, h, t.quarterTurns)
        if (!t.mirrorX) return Triple(rotated, rw, rh)
        FrameMath.mirrorHorizontalInPlace(rotated, rw, rh)
        return Triple(rotated, rw, rh)
    }
}

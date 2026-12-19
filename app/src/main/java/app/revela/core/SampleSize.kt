package app.revela.core

/** Calculo del inSampleSize de BitmapFactory, separado para poder probarlo sin Android. */
object SampleSize {

    /**
     * Potencia de dos mas pequena que deja el lado mayor en [maxSide] o por debajo.
     *
     * BitmapFactory redondea inSampleSize a la potencia de dos inferior, asi que solo
     * tiene sentido devolver potencias de dos. [maxSide] <= 0 significa "sin limite".
     */
    fun forMaxSide(srcMax: Int, maxSide: Int): Int {
        if (maxSide <= 0 || srcMax <= 0) return 1
        var sample = 1
        while (srcMax / sample > maxSide) sample *= 2
        return sample
    }

    /** Lado mayor resultante de decodificar con [sample]. */
    fun resultingSide(srcMax: Int, sample: Int): Int =
        if (sample <= 1) srcMax else srcMax / sample

    /**
     * Pixeles del bitmap resultante, para estimar memoria.
     * Cada pixel ARGB_8888 ocupa 4 bytes en el bitmap y otros 4 en el IntArray del marco.
     */
    fun estimatedBytes(srcW: Int, srcH: Int, sample: Int): Long {
        val w = (srcW / maxOf(sample, 1)).toLong()
        val h = (srcH / maxOf(sample, 1)).toLong()
        return w * h * 4L
    }
}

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

    /**
     * Potencia de dos que deja el lado mayor en [target] O POR ENCIMA (#160).
     *
     * La diferencia con [forMaxSide] es por donde se redondea, y es la diferencia entre
     * exportar una foto de 6000 px a 4096 o a 3000. Como `inSampleSize` solo acepta
     * potencias de dos, respetar un techo de 4096 "por abajo" obliga a saltar a 3000, que
     * es tirar tres cuartas partes de los pixeles para cumplir un limite que sobraba por
     * 904 px. Pidiendo el lado por ENCIMA del techo se decodifica a 6000 y luego se escala
     * a 4096 exactos, que es lo que el usuario pidio.
     *
     * Decodificar de mas cuesta memoria mientras dura el escalado, y por eso quien llama
     * sigue teniendo su reintento a la mitad si no cabe.
     */
    fun forAtLeast(srcMax: Int, target: Int): Int {
        if (target <= 0 || srcMax <= 0) return 1
        var sample = 1
        while (srcMax / (sample * 2) >= target) sample *= 2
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

package app.revela.core

/**
 * Lector de los directorios de un TIFF, que es lo que por dentro es un DNG (#67).
 *
 * Esto NO revela un raw. Un revelado de verdad lleva demosaicing, nivel de negro,
 * matrices de color y curva, y eso es una aplicacion entera, no una funcion de un editor
 * de filtros. Lo que si tiene todo DNG escrito por una camara o un movil es una previa
 * JPEG incrustada, muchas veces a tamano completo, y esa si se puede abrir con lo que ya
 * hay. Aqui se busca la mas grande.
 *
 * Va con una fuente de bytes con posicionamiento en vez de con un array: un DNG puede
 * pasar de 50 MB y los directorios ocupan unos pocos kilobytes, asi que no hay por que
 * cargar el fichero entero en memoria para mirar la cabecera.
 */
object Tiff {

    /** De donde salen los bytes, sin obligar a tenerlos todos a la vez. */
    interface ByteSource {
        val size: Long

        /** Lee [len] bytes desde [offset]; devuelve cuantos pudo leer de verdad. */
        fun read(offset: Long, into: ByteArray, len: Int): Int
    }

    /** Una imagen incrustada en el fichero. */
    data class Preview(
        val offset: Long,
        val length: Int,
        val width: Int,
        val height: Int
    ) {
        val pixels: Long get() = width.toLong() * height.toLong()
    }

    // Etiquetas que hacen falta. El resto se ignora a proposito.
    private const val TAG_IMAGE_WIDTH = 0x0100
    private const val TAG_IMAGE_LENGTH = 0x0101
    private const val TAG_COMPRESSION = 0x0103
    private const val TAG_STRIP_OFFSETS = 0x0111
    private const val TAG_ORIENTATION = 0x0112
    private const val TAG_STRIP_BYTE_COUNTS = 0x0117
    private const val TAG_SUB_IFDS = 0x014A
    private const val TAG_JPEG_OFFSET = 0x0201
    private const val TAG_JPEG_LENGTH = 0x0202

    /** Compression = 7 es JPEG; 6 es el JPEG viejo, que tambien aparece en previas. */
    private val JPEG_COMPRESSIONS = setOf(6, 7)

    /** Tope de directorios que se recorren, por si un fichero roto encadena en circulo. */
    private const val MAX_IFDS = 32

    /** Cuantos directorios hijos se miran de cada uno. */
    private const val MAX_SUB_IFDS = 16

    /**
     * Todas las previas JPEG del fichero, de mayor a menor.
     *
     * Lista vacia si el fichero no es un TIFF o no lleva ninguna: quien llama puede
     * decirlo con todas las letras en vez de fallar con un error de decodificacion.
     */
    fun previews(src: ByteSource): List<Preview> {
        val header = ByteArray(8)
        if (src.read(0, header, 8) < 8) return emptyList()
        val little = when {
            header[0] == 0x49.toByte() && header[1] == 0x49.toByte() -> true
            header[0] == 0x4D.toByte() && header[1] == 0x4D.toByte() -> false
            else -> return emptyList()
        }
        val r = Reader(src, little)
        // El 42 de la cabecera: la comprobacion que separa un TIFF de cualquier fichero
        // que empiece por dos letras iguales.
        if (r.u16(header, 2) != 42) return emptyList()
        var next = r.u32(header, 4)
        val found = mutableListOf<Preview>()
        var seen = 0
        while (next > 0L && next < src.size && seen < MAX_IFDS) {
            seen++
            val entries = r.entries(next) ?: break
            collect(r, entries, found, depth = 0)
            next = r.nextIfd(next, entries.size)
        }
        return found
            .filter { it.length > 0 && it.offset >= 0 && it.offset + it.length <= src.size }
            .distinctBy { it.offset }
            .sortedByDescending { it.pixels }
    }

    /** La etiqueta Orientation del directorio principal, o 0 si no esta. */
    fun orientation(src: ByteSource): Int {
        val header = ByteArray(8)
        if (src.read(0, header, 8) < 8) return 0
        val little = when {
            header[0] == 0x49.toByte() && header[1] == 0x49.toByte() -> true
            header[0] == 0x4D.toByte() && header[1] == 0x4D.toByte() -> false
            else -> return 0
        }
        val r = Reader(src, little)
        if (r.u16(header, 2) != 42) return 0
        val entries = r.entries(r.u32(header, 4)) ?: return 0
        return entries.firstOrNull { it.tag == TAG_ORIENTATION }?.let { r.value(it) }?.toInt() ?: 0
    }

    private fun collect(r: Reader, entries: List<Entry>, out: MutableList<Preview>, depth: Int) {
        val byTag = entries.associateBy { it.tag }
        // Dos formas de guardar una previa: la de las camaras antiguas, con el JPEG
        // apuntado por JPEGInterchangeFormat, y la de los DNG modernos, donde la previa es
        // un directorio mas con sus strips y Compression = 7.
        val jpegOffset = byTag[TAG_JPEG_OFFSET]?.let { r.value(it) }
        val jpegLength = byTag[TAG_JPEG_LENGTH]?.let { r.value(it) }
        if (jpegOffset != null && jpegLength != null && jpegLength > 0) {
            // Una previa apuntada asi no suele declarar su tamano, y da igual: se mide al
            // decodificarla. Se anota con el tamano del directorio si lo hay.
            out += Preview(
                offset = jpegOffset,
                length = jpegLength.toInt(),
                width = byTag[TAG_IMAGE_WIDTH]?.let { r.value(it).toInt() } ?: 0,
                height = byTag[TAG_IMAGE_LENGTH]?.let { r.value(it).toInt() } ?: 0
            )
        }
        val compression = byTag[TAG_COMPRESSION]?.let { r.value(it).toInt() }
        val offsets = byTag[TAG_STRIP_OFFSETS]
        val counts = byTag[TAG_STRIP_BYTE_COUNTS]
        if (compression in JPEG_COMPRESSIONS && offsets != null && counts != null &&
            offsets.count == 1L && counts.count == 1L
        ) {
            // Una sola tira: la previa entera es un JPEG seguido. Si viniera partida en
            // tiras habria que pegarlas, y ninguna previa real viene asi.
            out += Preview(
                offset = r.value(offsets),
                length = r.value(counts).toInt(),
                width = byTag[TAG_IMAGE_WIDTH]?.let { r.value(it).toInt() } ?: 0,
                height = byTag[TAG_IMAGE_LENGTH]?.let { r.value(it).toInt() } ?: 0
            )
        }
        if (depth > 0) return
        val subs = byTag[TAG_SUB_IFDS] ?: return
        for (i in 0 until minOf(subs.count, MAX_SUB_IFDS.toLong()).toInt()) {
            val at = r.valueAt(subs, i)
            if (at <= 0L || at >= r.src.size) continue
            val sub = r.entries(at) ?: continue
            collect(r, sub, out, depth + 1)
        }
    }

    /** Un directorio ya leido, como mapa de etiqueta a entrada. */
    internal class Ifd(val tags: Map<Int, Entry>) {
        operator fun get(tag: Int): Entry? = tags[tag]
    }

    /** Abre la cabecera del fichero; null si no es un TIFF. Compartido por la ruta raw. */
    internal fun open(src: ByteSource): Reader? {
        val header = ByteArray(8)
        if (src.read(0, header, 8) < 8) return null
        val little = when {
            header[0] == 0x49.toByte() && header[1] == 0x49.toByte() -> true
            header[0] == 0x4D.toByte() && header[1] == 0x4D.toByte() -> false
            else -> return null
        }
        val r = Reader(src, little)
        return if (r.u16(header, 2) == 42) r else null
    }

    /**
     * IFD0, su cadena de directorios siguientes y los SubIFD de primer nivel de cada uno.
     * Lista vacia si el fichero no es un TIFF. Con los mismos topes que [previews].
     */
    internal fun ifds(src: ByteSource): List<Ifd> {
        val header = ByteArray(8)
        if (src.read(0, header, 8) < 8) return emptyList()
        val r = open(src) ?: return emptyList()
        val out = mutableListOf<Ifd>()
        val seen = mutableSetOf<Long>()
        var next = r.u32(header, 4)
        var chain = 0
        while (next > 0L && next < src.size && chain < MAX_IFDS && seen.add(next)) {
            chain++
            val entries = r.entries(next) ?: break
            out += Ifd(entries.associateBy { it.tag })
            val subs = entries.firstOrNull { it.tag == TAG_SUB_IFDS }
            if (subs != null) {
                for (i in 0 until minOf(subs.count, MAX_SUB_IFDS.toLong()).toInt()) {
                    val at = r.valueAt(subs, i)
                    if (at > 0L && at < src.size) {
                        val sub = r.entries(at) ?: continue
                        out += Ifd(sub.associateBy { it.tag })
                    }
                }
            }
            next = r.nextIfd(next, entries.size)
        }
        return out
    }

    /** Una entrada de directorio ya leida. */
    internal data class Entry(
        val tag: Int,
        val type: Int,
        val count: Long,
        val valueOffset: Long,
        val inlineBytes: ByteArray
    )

    internal class Reader(val src: ByteSource, val little: Boolean) {

        fun u16(b: ByteArray, at: Int): Int = if (little) {
            (b[at].toInt() and 0xFF) or ((b[at + 1].toInt() and 0xFF) shl 8)
        } else {
            ((b[at].toInt() and 0xFF) shl 8) or (b[at + 1].toInt() and 0xFF)
        }

        fun u32(b: ByteArray, at: Int): Long = if (little) {
            (b[at].toLong() and 0xFF) or ((b[at + 1].toLong() and 0xFF) shl 8) or
                ((b[at + 2].toLong() and 0xFF) shl 16) or ((b[at + 3].toLong() and 0xFF) shl 24)
        } else {
            ((b[at].toLong() and 0xFF) shl 24) or ((b[at + 1].toLong() and 0xFF) shl 16) or
                ((b[at + 2].toLong() and 0xFF) shl 8) or (b[at + 3].toLong() and 0xFF)
        }

        fun entries(at: Long): List<Entry>? {
            if (at <= 0 || at + 2 > src.size) return null
            val countBuf = ByteArray(2)
            if (src.read(at, countBuf, 2) < 2) return null
            val n = u16(countBuf, 0)
            if (n <= 0 || n > MAX_ENTRIES) return null
            val buf = ByteArray(n * ENTRY_SIZE)
            if (src.read(at + 2, buf, buf.size) < buf.size) return null
            return (0 until n).map { i ->
                val o = i * ENTRY_SIZE
                Entry(
                    tag = u16(buf, o),
                    type = u16(buf, o + 2),
                    count = u32(buf, o + 4),
                    valueOffset = u32(buf, o + 8),
                    inlineBytes = buf.copyOfRange(o + 8, o + 12)
                )
            }
        }

        fun nextIfd(at: Long, n: Int): Long {
            val buf = ByteArray(4)
            val pos = at + 2 + n.toLong() * ENTRY_SIZE
            if (pos + 4 > src.size || src.read(pos, buf, 4) < 4) return 0
            return u32(buf, 0)
        }

        /** El primer valor de la entrada, sea cual sea su tipo. */
        fun value(e: Entry): Long = valueAt(e, 0)

        /**
         * El valor numero [i] de la entrada.
         *
         * Hasta cuatro bytes el valor va DENTRO de la propia entrada, no apuntado por
         * ella: un SHORT suelto se lee ahi mismo, y leerlo como si fuera un desplazamiento
         * daba numeros disparatados.
         */
        fun valueAt(e: Entry, i: Int): Long {
            val unit = when (e.type) {
                TYPE_BYTE -> 1
                TYPE_SHORT -> 2
                TYPE_LONG -> 4
                else -> return 0
            }
            val total = e.count * unit
            if (total <= INLINE_BYTES) {
                val at = i * unit
                if (at + unit > INLINE_BYTES) return 0
                return when (unit) {
                    1 -> e.inlineBytes[at].toLong() and 0xFF
                    2 -> u16(e.inlineBytes, at).toLong()
                    else -> u32(e.inlineBytes, at)
                }
            }
            val pos = e.valueOffset + i.toLong() * unit
            if (pos + unit > src.size) return 0
            val buf = ByteArray(unit)
            if (src.read(pos, buf, unit) < unit) return 0
            return when (unit) {
                1 -> buf[0].toLong() and 0xFF
                2 -> u16(buf, 0).toLong()
                else -> u32(buf, 0)
            }
        }

        /** Valor [i] de la entrada como double, para cualquier tipo numerico del DNG. */
        fun doubleAt(e: Entry, i: Int): Double {
            val unit = unitOf(e.type)
            if (unit == 0) return 0.0
            val total = e.count * unit
            if (total <= INLINE_BYTES) {
                val at = i * unit
                if (at < 0 || at + unit > INLINE_BYTES) return 0.0
                return decode(e.type, e.inlineBytes, at)
            }
            val pos = e.valueOffset + i.toLong() * unit
            if (pos < 0 || pos + unit > src.size) return 0.0
            val buf = ByteArray(unit)
            if (src.read(pos, buf, unit) < unit) return 0.0
            return decode(e.type, buf, 0)
        }

        /** Todos los valores enteros de la entrada, leidos de un tiron. */
        fun longs(e: Entry): LongArray {
            val unit = when (e.type) {
                TYPE_BYTE -> 1
                TYPE_SHORT -> 2
                TYPE_LONG -> 4
                else -> return LongArray(0)
            }
            val buf = block(e, unit) ?: return LongArray(0)
            val n = buf.size / unit
            val out = LongArray(n)
            for (i in 0 until n) {
                out[i] = when (unit) {
                    1 -> (buf[i].toInt() and 0xFF).toLong()
                    2 -> u16(buf, i * 2).toLong()
                    else -> u32(buf, i * 4)
                }
            }
            return out
        }

        /** Todos los valores de la entrada como double, leidos de un tiron. */
        fun doubles(e: Entry): DoubleArray {
            val unit = unitOf(e.type)
            if (unit == 0) return DoubleArray(0)
            val buf = block(e, unit) ?: return DoubleArray(0)
            val n = buf.size / unit
            val out = DoubleArray(n)
            for (i in 0 until n) out[i] = decode(e.type, buf, i * unit)
            return out
        }

        /** Los bytes crudos de la entrada (sin interpretar orden de bytes). */
        fun bytes(e: Entry): ByteArray? {
            val total = e.count
            if (total <= 0 || total > MAX_BLOCK || total > src.size) return null
            if (total <= INLINE_BYTES) return e.inlineBytes.copyOf(total.toInt())
            val buf = ByteArray(total.toInt())
            if (src.read(e.valueOffset, buf, buf.size) < buf.size) return null
            return buf
        }

        /** El bloque de bytes con los valores de [e], inline o fuera de linea. */
        private fun block(e: Entry, unit: Int): ByteArray? {
            val total = e.count * unit
            if (total <= 0 || total > MAX_BLOCK || total > src.size) return null
            if (total <= INLINE_BYTES) return e.inlineBytes.copyOf(total.toInt())
            val buf = ByteArray(total.toInt())
            if (src.read(e.valueOffset, buf, buf.size) < buf.size) return null
            return buf
        }

        private fun unitOf(type: Int): Int = when (type) {
            TYPE_BYTE -> 1
            TYPE_SHORT, TYPE_SSHORT -> 2
            TYPE_LONG, TYPE_SLONG, TYPE_FLOAT -> 4
            TYPE_RATIONAL, TYPE_SRATIONAL, TYPE_DOUBLE -> 8
            else -> 0
        }

        private fun decode(type: Int, b: ByteArray, at: Int): Double = when (type) {
            TYPE_BYTE -> (b[at].toInt() and 0xFF).toDouble()
            TYPE_SHORT -> u16(b, at).toDouble()
            TYPE_LONG -> u32(b, at).toDouble()
            TYPE_SSHORT -> s16(b, at).toDouble()
            TYPE_SLONG -> s32(b, at).toDouble()
            TYPE_RATIONAL -> u32(b, at).toDouble() / u32(b, at + 4).toDouble()
            TYPE_SRATIONAL -> s32(b, at).toDouble() / s32(b, at + 4).toDouble()
            TYPE_FLOAT -> Float.fromBits(u32(b, at).toInt()).toDouble()
            TYPE_DOUBLE -> Double.fromBits(u64(b, at))
            else -> 0.0
        }

        private fun s16(b: ByteArray, at: Int): Int = if (little) {
            (b[at].toInt() and 0xFF) or ((b[at + 1].toInt() shl 8) and 0xFF00)
        } else {
            ((b[at].toInt() shl 8) and 0xFF00) or (b[at + 1].toInt() and 0xFF)
        }

        private fun s32(b: ByteArray, at: Int): Int = if (little) {
            (b[at].toInt() and 0xFF) or ((b[at + 1].toInt() and 0xFF) shl 8) or
                ((b[at + 2].toInt() and 0xFF) shl 16) or (b[at + 3].toInt() shl 24)
        } else {
            (b[at].toInt() shl 24) or ((b[at + 1].toInt() and 0xFF) shl 16) or
                ((b[at + 2].toInt() and 0xFF) shl 8) or (b[at + 3].toInt() and 0xFF)
        }

        private fun u64(b: ByteArray, at: Int): Long = if (little) {
            (b[at].toLong() and 0xFF) or ((b[at + 1].toLong() and 0xFF) shl 8) or
                ((b[at + 2].toLong() and 0xFF) shl 16) or ((b[at + 3].toLong() and 0xFF) shl 24) or
                ((b[at + 4].toLong() and 0xFF) shl 32) or ((b[at + 5].toLong() and 0xFF) shl 40) or
                ((b[at + 6].toLong() and 0xFF) shl 48) or ((b[at + 7].toLong() and 0xFF) shl 56)
        } else {
            ((b[at].toLong() and 0xFF) shl 56) or ((b[at + 1].toLong() and 0xFF) shl 48) or
                ((b[at + 2].toLong() and 0xFF) shl 40) or ((b[at + 3].toLong() and 0xFF) shl 32) or
                ((b[at + 4].toLong() and 0xFF) shl 24) or ((b[at + 5].toLong() and 0xFF) shl 16) or
                ((b[at + 6].toLong() and 0xFF) shl 8) or (b[at + 7].toLong() and 0xFF)
        }
    }

    private const val ENTRY_SIZE = 12
    private const val INLINE_BYTES = 4
    private const val MAX_ENTRIES = 512
    private const val MAX_BLOCK = 16 * 1024 * 1024
    private const val TYPE_BYTE = 1
    private const val TYPE_SHORT = 3
    private const val TYPE_LONG = 4
    private const val TYPE_RATIONAL = 5
    private const val TYPE_SSHORT = 8
    private const val TYPE_SLONG = 9
    private const val TYPE_SRATIONAL = 10
    private const val TYPE_FLOAT = 11
    private const val TYPE_DOUBLE = 12
}

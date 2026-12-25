package app.revela.core

import java.io.ByteArrayOutputStream

/**
 * Herramientas de test para los decodificadores DNG (#429): un escritor TIFF/DNG en
 * memoria, un codificador JPEG sin perdida y una fuente de bytes. Todo aqui es solo
 * para tests exactos. El codigo de produccion no lo usa.
 */
internal object DngFixture {

    // Tipos TIFF usados en los tests.
    const val TYPE_BYTE = 1
    const val TYPE_SHORT = 3
    const val TYPE_LONG = 4
    const val TYPE_RATIONAL = 5
    const val TYPE_UNDEFINED = 7
    const val TYPE_SRATIONAL = 10

    // Tags mas usados.
    const val TAG_IMAGE_WIDTH = 0x0100
    const val TAG_IMAGE_LENGTH = 0x0101
    const val TAG_BITS_PER_SAMPLE = 0x0102
    const val TAG_COMPRESSION = 0x0103
    const val TAG_PHOTOMETRIC = 0x0106
    const val TAG_STRIP_OFFSETS = 0x0111
    const val TAG_ORIENTATION = 0x0112
    const val TAG_SAMPLES_PER_PIXEL = 0x0115
    const val TAG_ROWS_PER_STRIP = 0x0116
    const val TAG_STRIP_BYTE_COUNTS = 0x0117
    const val TAG_PLANAR_CONFIG = 0x011C
    const val TAG_TILE_WIDTH = 0x0142
    const val TAG_TILE_LENGTH = 0x0143
    const val TAG_TILE_OFFSETS = 0x0144
    const val TAG_TILE_BYTE_COUNTS = 0x0145
    const val TAG_NEW_SUBFILE_TYPE = 0x00FE
    const val TAG_SUB_IFDS = 0x014A
    const val TAG_SAMPLE_FORMAT = 0x0153

    const val TAG_CFA_PLANE_COLOR = 0xC616
    const val TAG_CFA_LAYOUT = 0xC617
    const val TAG_LINEARIZATION_TABLE = 0xC618
    const val TAG_BLACK_LEVEL_REPEAT_DIM = 0xC619
    const val TAG_BLACK_LEVEL = 0xC61A
    const val TAG_BLACK_LEVEL_DELTA_H = 0xC61B
    const val TAG_BLACK_LEVEL_DELTA_V = 0xC61C
    const val TAG_WHITE_LEVEL = 0xC61D
    const val TAG_DEFAULT_CROP_ORIGIN = 0xC61F
    const val TAG_DEFAULT_CROP_SIZE = 0xC620
    const val TAG_COLOR_MATRIX1 = 0xC621
    const val TAG_COLOR_MATRIX2 = 0xC622
    const val TAG_CAMERA_CALIBRATION1 = 0xC623
    const val TAG_ANALOG_BALANCE = 0xC627
    const val TAG_AS_SHOT_NEUTRAL = 0xC628
    const val TAG_BASELINE_EXPOSURE = 0xC629
    const val TAG_CAL_ILLUMINANT1 = 0xC65A
    const val TAG_CAL_ILLUMINANT2 = 0xC65B
    const val TAG_DNG_VERSION = 0xC612
    const val TAG_ACTIVE_AREA = 0xC68D
    const val TAG_FORWARD_MATRIX1 = 0xC714
    const val TAG_OPCODE_LIST2 = 0xC741
    const val TAG_CFA_REPEAT_DIM = 0x828D
    const val TAG_CFA_PATTERN = 0x828E

    const val PHOTO_CFA = 32803
    const val PHOTO_LINEAR_RAW = 34892

    /** Fuente de bytes en memoria, como la del test de Tiff. */
    class Bytes(val data: ByteArray) : Tiff.ByteSource {
        override val size: Long get() = data.size.toLong()
        override fun read(offset: Long, into: ByteArray, len: Int): Int {
            if (offset < 0 || offset >= data.size) return 0
            val n = minOf(len.toLong(), data.size - offset).toInt()
            System.arraycopy(data, offset.toInt(), into, 0, n)
            return n
        }
    }

    // -------------------------------------------------------------- encodings

    fun encByte(vararg v: Int): ByteArray = ByteArray(v.size) { (v[it] and 0xFF).toByte() }

    fun encShort(little: Boolean, vararg v: Int): ByteArray {
        val out = ByteArray(v.size * 2)
        for (i in v.indices) {
            val at = i * 2
            val x = v[i] and 0xFFFF
            if (little) {
                out[at] = (x and 0xFF).toByte()
                out[at + 1] = ((x shr 8) and 0xFF).toByte()
            } else {
                out[at] = ((x shr 8) and 0xFF).toByte()
                out[at + 1] = (x and 0xFF).toByte()
            }
        }
        return out
    }

    fun encLong(little: Boolean, vararg v: Long): ByteArray {
        val out = ByteArray(v.size * 4)
        for (i in v.indices) {
            val at = i * 4
            val x = v[i]
            for (k in 0 until 4) {
                val shift = if (little) k * 8 else (3 - k) * 8
                out[at + k] = ((x shr shift) and 0xFF).toByte()
            }
        }
        return out
    }

    fun encRational(little: Boolean, vararg numDen: Long): ByteArray {
        require(numDen.size % 2 == 0)
        val out = ByteArray(numDen.size * 4)
        for (i in numDen.indices step 2) {
            val at = i * 4
            val num = encLong(little, numDen[i])
            val den = encLong(little, numDen[i + 1])
            System.arraycopy(num, 0, out, at, 4)
            System.arraycopy(den, 0, out, at + 4, 4)
        }
        return out
    }

    fun encSRational(little: Boolean, vararg numDen: Int): ByteArray {
        require(numDen.size % 2 == 0)
        val out = ByteArray(numDen.size * 4)
        for (i in numDen.indices step 2) {
            val at = i * 4
            val num = encSLong(little, numDen[i])
            val den = encSLong(little, numDen[i + 1])
            System.arraycopy(num, 0, out, at, 4)
            System.arraycopy(den, 0, out, at + 4, 4)
        }
        return out
    }

    private fun encSLong(little: Boolean, v: Int): ByteArray {
        val out = ByteArray(4)
        for (k in 0 until 4) {
            val shift = if (little) k * 8 else (3 - k) * 8
            out[k] = ((v shr shift) and 0xFF).toByte()
        }
        return out
    }

    // -------------------------------------------------------------- DNG builder

    /**
     * Escritor TIFF en memoria. Los tags se anaden con [ifd0] o [raw], y los datos raw
     * (tiras o tiles) se registran con [addData] y se referencian con [ref] en los tags
     * de offsets. [raw] puede ir en un SubIFD (por defecto) o en IFD0 con [rawInIfd0].
     */
    class DngBuilder(private val little: Boolean) {

        private class Entry(
            val id: Int,
            val type: Int,
            val bytes: ByteArray?,
            val longs: LongArray?
        )

        private val ifd0 = mutableListOf<Entry>()
        private val raw = mutableListOf<Entry>()
        private var rawInIfd0 = false
        private val data = mutableListOf<ByteArray>()

        fun ifd0Bytes(id: Int, type: Int, bytes: ByteArray): DngBuilder {
            ifd0 += Entry(id, type, bytes, null)
            return this
        }

        fun ifd0Longs(id: Int, type: Int, vararg values: Long): DngBuilder {
            ifd0 += Entry(id, type, null, values)
            return this
        }

        fun rawBytes(id: Int, type: Int, bytes: ByteArray): DngBuilder {
            raw += Entry(id, type, bytes, null)
            return this
        }

        fun rawLongs(id: Int, type: Int, vararg values: Long): DngBuilder {
            raw += Entry(id, type, null, values)
            return this
        }

        fun rawInIfd0(): DngBuilder {
            rawInIfd0 = true
            return this
        }

        fun addData(bytes: ByteArray): Int {
            data += bytes
            return data.size - 1
        }

        /** Placeholder que apunta al offset de un dato registrado con [addData]. */
        fun ref(index: Int): Long = -(index.toLong() + 1)

        /** Placeholder que apunta al offset del SubIFD del raw. */
        fun subRef(): Long = Long.MIN_VALUE

        fun build(): ByteArray {
            val n0 = ifd0.size
            val n1 = raw.size
            val rawSeparate = !rawInIfd0 && n1 > 0

            // Layout.
            val ifd0EntriesSize = 2L + 12L * n0 + 4
            val ifd0ValuesStart = 8L + ifd0EntriesSize
            var cursor = ifd0ValuesStart
            val ifd0ValueOffset = HashMap<Entry, Long>()
            for (e in ifd0) {
                val size = valueSize(e)
                if (size > 4) {
                    ifd0ValueOffset[e] = cursor
                    cursor += size
                } else {
                    ifd0ValueOffset[e] = -1
                }
            }
            val subIfdStart = cursor
            val subIfdEntriesSize = 2L + 12L * n1 + 4
            cursor += if (rawSeparate) subIfdEntriesSize else 0
            val subIfdValueOffset = HashMap<Entry, Long>()
            for (e in raw) {
                val size = valueSize(e)
                if (size > 4) {
                    subIfdValueOffset[e] = cursor
                    cursor += size
                } else {
                    subIfdValueOffset[e] = -1
                }
            }
            val blobOffsets = LongArray(data.size)
            for (i in data.indices) {
                blobOffsets[i] = cursor
                cursor += data[i].size
            }
            val subIfdOffset = if (rawSeparate) subIfdStart else -1L

            // Serializar.
            val out = ByteArrayOutputStream()
            // Cabecera.
            if (little) {
                out.write(0x49)
                out.write(0x49)
            } else {
                out.write(0x4D)
                out.write(0x4D)
            }
            u16(out, 42)
            u32(out, 8)

            writeIfd(out, ifd0, ifd0ValueOffset, blobOffsets, subIfdOffset, nextIfd = 0)
            if (rawSeparate) {
                writeIfd(out, raw, subIfdValueOffset, blobOffsets, subIfdOffset, nextIfd = 0)
            }
            for (d in data) out.write(d)
            return out.toByteArray()
        }

        private fun writeIfd(
            out: ByteArrayOutputStream,
            entries: List<Entry>,
            valueOffset: Map<Entry, Long>,
            blobOffsets: LongArray,
            subIfdOffset: Long,
            nextIfd: Long
        ) {
            // Los tags de este IFD van a ir justo en la posicion actual de escritura.
            u16(out, entries.size)
            for (e in entries) {
                val size = valueSize(e)
                val count = countOf(e)
                u16(out, e.id)
                u16(out, e.type)
                u32(out, count.toLong())
                val off = valueOffset[e] ?: -1L
                if (off >= 0) {
                    u32(out, off)
                } else {
                    val value = encodeEntry(e, blobOffsets, subIfdOffset)
                    val field = ByteArray(4)
                    System.arraycopy(value, 0, field, 0, value.size)
                    out.write(field)
                }
            }
            u32(out, nextIfd)
            // Valores fuera de linea, en el orden de las entradas.
            for (e in entries) {
                val off = valueOffset[e] ?: -1L
                if (off >= 0) {
                    out.write(encodeEntry(e, blobOffsets, subIfdOffset))
                }
            }
        }

        private fun encodeEntry(e: Entry, blobOffsets: LongArray, subIfdOffset: Long): ByteArray {
            e.bytes?.let { return it }
            val longs = e.longs!!
            return when (e.type) {
                TYPE_BYTE -> ByteArray(longs.size) { (longs[it] and 0xFF).toByte() }
                TYPE_SHORT -> encShort(little, *longs.map { it.toInt() }.toIntArray())
                TYPE_LONG -> encLong(little, *longs.map { resolveLong(it, blobOffsets, subIfdOffset) }
                    .toLongArray())
                TYPE_RATIONAL -> {
                    val flat = LongArray(longs.size * 2)
                    for (i in longs.indices) flat[i] = longs[i]
                    encRational(little, *flat)
                }
                else -> ByteArray(0)
            }
        }

        private fun resolveLong(v: Long, blobOffsets: LongArray, subIfdOffset: Long): Long = when {
            v == Long.MIN_VALUE -> subIfdOffset
            v < 0 -> blobOffsets[(-v - 1).toInt()]
            else -> v
        }

        private fun valueSize(e: Entry): Long {
            e.bytes?.let { return it.size.toLong() }
            val longs = e.longs!!
            return when (e.type) {
                TYPE_BYTE -> longs.size.toLong()
                TYPE_SHORT -> longs.size * 2L
                TYPE_LONG -> longs.size * 4L
                TYPE_RATIONAL -> longs.size / 2L * 8
                else -> longs.size.toLong()
            }
        }

        private fun countOf(e: Entry): Int {
            e.bytes?.let { return it.size / unitSize(e.type) }
            val longs = e.longs!!
            return when (e.type) {
                TYPE_RATIONAL -> longs.size / 2
                else -> longs.size
            }
        }

        private fun unitSize(type: Int): Int = when (type) {
            TYPE_BYTE, TYPE_UNDEFINED -> 1
            TYPE_SHORT -> 2
            TYPE_LONG -> 4
            TYPE_RATIONAL, TYPE_SRATIONAL -> 8
            else -> 1
        }

        private fun u16(out: ByteArrayOutputStream, v: Int) {
            if (little) {
                out.write(v and 0xFF)
                out.write((v shr 8) and 0xFF)
            } else {
                out.write((v shr 8) and 0xFF)
                out.write(v and 0xFF)
            }
        }

        private fun u32(out: ByteArrayOutputStream, v: Long) {
            for (k in 0 until 4) {
                val shift = if (little) k * 8 else (3 - k) * 8
                out.write(((v shr shift) and 0xFF).toInt())
            }
        }
    }

    // --------------------------------------------------------- lossless JPEG encoder

    /** Lista de opcodes con una sola GainMap de ganancia constante, en big-endian. */
    fun gainMapOpcode(
        top: Int,
        left: Int,
        bottom: Int,
        right: Int,
        rowPitch: Int = 1,
        colPitch: Int = 1,
        mapPointsV: Int = 1,
        mapPointsH: Int = 1,
        gains: FloatArray
    ): ByteArray {
        val out = ByteArrayOutputStream()
        fun u32(v: Int) {
            out.write((v ushr 24) and 0xFF)
            out.write((v ushr 16) and 0xFF)
            out.write((v ushr 8) and 0xFF)
            out.write(v and 0xFF)
        }
        fun f64(d: Double) {
            val bits = java.lang.Double.doubleToLongBits(d)
            for (k in 7 downTo 0) out.write(((bits shr (k * 8)) and 0xFF).toInt())
        }
        fun f32(f: Float) {
            val bits = java.lang.Float.floatToIntBits(f)
            for (k in 3 downTo 0) out.write(((bits shr (k * 8)) and 0xFF).toInt())
        }
        u32(top); u32(left); u32(bottom); u32(right)
        u32(0); u32(1)
        u32(rowPitch); u32(colPitch)
        u32(mapPointsV); u32(mapPointsH)
        f64(1.0 / maxOf(1, mapPointsV - 1))
        f64(1.0 / maxOf(1, mapPointsH - 1))
        f64(0.0); f64(0.0)
        u32(1)
        for (g in gains) f32(g)
        val params = out.toByteArray()
        val list = ByteArrayOutputStream()
        fun lu32(v: Int) {
            list.write((v ushr 24) and 0xFF)
            list.write((v ushr 16) and 0xFF)
            list.write((v ushr 8) and 0xFF)
            list.write(v and 0xFF)
        }
        lu32(1)
        lu32(9)
        lu32(0x01030000)
        lu32(0)
        lu32(params.size)
        list.write(params)
        return list.toByteArray()
    }

    /** Codificador JPEG sin perdida de prueba; inverso del decodificador. */
    fun encodeLosslessJpeg(
        samples: IntArray,
        precision: Int,
        x: Int,
        y: Int,
        nf: Int,
        predictor: Int
    ): ByteArray {
        require(samples.size == y * x * nf)
        val initial = 1 shl (precision - 1)
        val left = IntArray(nf)
        val prev = IntArray(x * nf)
        val diffs = IntArray(samples.size)
        var idx = 0
        for (line in 0 until y) {
            for (c in 0 until nf) left[c] = initial
            for (mcu in 0 until x) {
                for (c in 0 until nf) {
                    val v = samples[line * x * nf + mcu * nf + c]
                    val pred = when {
                        line == 0 -> left[c]
                        mcu == 0 -> prev[c]
                        else -> predict(predictor, left[c], prev[mcu * nf + c], prev[(mcu - 1) * nf + c])
                    }
                    diffs[idx++] = v - pred
                    left[c] = v
                }
            }
            System.arraycopy(samples, line * x * nf, prev, 0, x * nf)
        }

        val categories = IntArray(diffs.size)
        for (i in diffs.indices) {
            val d = diffs[i]
            categories[i] = when {
                d == 0 -> 0
                d == 32768 -> 16
                d > 0 -> 32 - Integer.numberOfLeadingZeros(d)
                else -> 32 - Integer.numberOfLeadingZeros(-d)
            }
        }
        val distinct = categories.distinct().sorted().toIntArray()
        val codeLen = maxOf(1, 32 - Integer.numberOfLeadingZeros(distinct.size - 1))

        val out = ByteArrayOutputStream()
        // SOI
        out.write(0xFF)
        out.write(0xD8)
        // DHT
        val counts = IntArray(16)
        counts[codeLen - 1] = distinct.size
        val dht = ByteArray(1 + 16 + distinct.size)
        dht[0] = 0x00 // TC/TH: DC tabla 0
        for (i in 0 until 16) dht[1 + i] = counts[i].toByte()
        for (i in distinct.indices) dht[17 + i] = distinct[i].toByte()
        writeSegment(out, 0xC4, dht)
        // SOF3
        val sof = ByteArray(6 + nf * 3)
        sof[0] = precision.toByte()
        sof[1] = ((y shr 8) and 0xFF).toByte()
        sof[2] = (y and 0xFF).toByte()
        sof[3] = ((x shr 8) and 0xFF).toByte()
        sof[4] = (x and 0xFF).toByte()
        sof[5] = nf.toByte()
        for (c in 0 until nf) {
            sof[6 + c * 3] = (c + 1).toByte() // id
            sof[7 + c * 3] = 0x11 // sampling 1x1
            sof[8 + c * 3] = 0x00 // tq
        }
        writeSegment(out, 0xC3, sof)
        // SOS
        val sos = ByteArray(1 + nf * 2 + 3)
        sos[0] = nf.toByte()
        for (c in 0 until nf) {
            sos[1 + c * 2] = (c + 1).toByte()
            sos[2 + c * 2] = 0x00 // td = 0
        }
        sos[1 + nf * 2] = predictor.toByte()
        sos[2 + nf * 2] = 0x00
        sos[3 + nf * 2] = 0x00
        writeSegment(out, 0xDA, sos)

        // Entropia con stuffing.
        var bitBuf = 0
        var bitCount = 0
        fun flush(b: Int) {
            out.write(b)
            if (b == 0xFF) out.write(0x00)
        }
        fun writeBits(value: Int, n: Int) {
            for (i in n - 1 downTo 0) {
                bitBuf = (bitBuf shl 1) or ((value shr i) and 1)
                bitCount++
                if (bitCount == 8) {
                    flush(bitBuf)
                    bitBuf = 0
                    bitCount = 0
                }
            }
        }
        for (i in diffs.indices) {
            val d = diffs[i]
            val cat = categories[i]
            val code = indexOf(distinct, cat)
            writeBits(code, codeLen)
            when {
                cat == 0 -> Unit
                cat == 16 -> Unit
                d > 0 -> writeBits(d, cat)
                else -> writeBits(d + (1 shl cat) - 1, cat)
            }
        }
        if (bitCount > 0) {
            // Relleno con unos hasta el final del byte.
            flush((bitBuf shl (8 - bitCount)) or ((1 shl (8 - bitCount)) - 1))
        }
        // EOI
        out.write(0xFF)
        out.write(0xD9)
        return out.toByteArray()
    }

    private fun writeSegment(out: ByteArrayOutputStream, marker: Int, payload: ByteArray) {
        out.write(0xFF)
        out.write(marker)
        val len = payload.size + 2
        out.write((len shr 8) and 0xFF)
        out.write(len and 0xFF)
        out.write(payload)
    }

    private fun indexOf(a: IntArray, v: Int): Int = a.indexOf(v)

    private fun predict(p: Int, ra: Int, rb: Int, rc: Int): Int = when (p) {
        1 -> ra
        2 -> rb
        3 -> rc
        4 -> ra + rb - rc
        5 -> ra + ((rb - rc) shr 1)
        6 -> rb + ((ra - rc) shr 1)
        else -> (ra + rb) shr 1
    }
}

package app.revela.core

/**
 * Decodificador JPEG sin perdida (SOF3, ITU T.81 Anexo H) como lo usa el DNG (#429).
 *
 * Solo el modo que aparece en los DNG reales: predictor 1 a 7, de 1 a 4 componentes,
 * muestras intercaladas, sin reinicios (DRI = 0). Cualquier otra cosa se rechaza para
 * que el fichero entero caiga en "no decodable" y siga por su previa incrustada.
 *
 * Va en streaming sobre un rango de un [Tiff.ByteSource]: un DNG puede llevar un JPEG
 * de 30 MB en una sola tira y no hay por que copiarlo entero a memoria. Entrega una
 * linea de muestras por llamada a [sink], con un buffer de dos lineas para la
 * prediccion.
 */
internal object LosslessJpeg {

    /** Datos corruptos o un modo no soportado. La captura DngRaw en su frontera. */
    class NotDecodable(message: String) : Exception(message)

    private const val BUF_SIZE = 64 * 1024

    // Marcadores que pueden aparecer en la cabecera.
    private const val M_SOF3 = 0xC3
    private const val M_DHT = 0xC4
    private const val M_SOS = 0xDA
    private const val M_DRI = 0xDD
    private const val M_COM = 0xFE

    /**
     * Decodifica el JPEG sin perdida del rango [[offset], [offset] + [length]) y llama a
     * [sink] una vez por linea con las muestras intercaladas (X*Nf por linea). La linea
     * que entrega se reutiliza: quien llama debe copiarla antes de la siguiente.
     */
    fun decode(
        src: Tiff.ByteSource,
        offset: Long,
        length: Long,
        sink: (lineIndex: Int, samples: IntArray) -> Unit
    ) {
        val r = Input(src, offset, length)

        // SOI.
        if (r.nextByte() != 0xFF || r.nextByte() != 0xD8) throw NotDecodable("sin SOI")

        var precision = 0
        var lines = 0
        var samplesPerLine = 0
        var components = 0
        var predictor = 0
        val tables = arrayOfNulls<HuffmanTable>(4)
        val componentTable = IntArray(4)

        // Cabecera: DHT, SOF3, SOS. APPn y COM se saltan.
        scan@ while (true) {
            val m = r.marker()
            when (m) {
                M_DHT -> {
                    val seg = r.segment()
                    var i = 0
                    while (i < seg.size) {
                        val tcTh = seg[i++].toInt() and 0xFF
                        val tc = tcTh shr 4
                        val th = tcTh and 0x0F
                        if (tc != 0) throw NotDecodable("DHT de AC")
                        if (th >= 4) throw NotDecodable("tabla $th")
                        val counts = IntArray(16)
                        var total = 0
                        for (k in 0 until 16) {
                            counts[k] = seg[i++].toInt() and 0xFF
                            total += counts[k]
                        }
                        val symbols = IntArray(total)
                        for (k in 0 until total) symbols[k] = seg[i++].toInt() and 0xFF
                        tables[th] = HuffmanTable(counts, symbols)
                    }
                }
                M_SOF3 -> {
                    val seg = r.segment()
                    precision = seg[0].toInt() and 0xFF
                    lines = ((seg[1].toInt() and 0xFF) shl 8) or (seg[2].toInt() and 0xFF)
                    samplesPerLine = ((seg[3].toInt() and 0xFF) shl 8) or (seg[4].toInt() and 0xFF)
                    components = seg[5].toInt() and 0xFF
                    if (components < 1 || components > 4) throw NotDecodable("Nf $components")
                    var at = 6
                    for (c in 0 until components) {
                        at++ // id de componente
                        val hv = seg[at++].toInt() and 0xFF
                        if ((hv shr 4) != 1 || (hv and 0x0F) != 1) {
                            throw NotDecodable("sampling no 1x1")
                        }
                        at++ // selector de tabla, se ignora en el SOF
                    }
                }
                M_SOS -> {
                    val seg = r.segment()
                    val ns = seg[0].toInt() and 0xFF
                    if (ns != components) throw NotDecodable("Ns != Nf")
                    var at = 1
                    for (c in 0 until ns) {
                        at++ // id de componente
                        val tdTa = seg[at++].toInt() and 0xFF
                        val td = tdTa shr 4
                        if (td >= 4) throw NotDecodable("tabla DC $td")
                        componentTable[c] = td
                    }
                    val ss = seg[at++].toInt() and 0xFF
                    val se = seg[at++].toInt() and 0xFF
                    val ahAl = seg[at].toInt() and 0xFF
                    predictor = ss
                    if (se != 0 || (ahAl shr 4) != 0 || (ahAl and 0x0F) != 0) {
                        throw NotDecodable("no es secuencial sin perdida")
                    }
                    if (predictor < 1 || predictor > 7) throw NotDecodable("predictor $predictor")
                    break@scan
                }
                M_DRI -> {
                    val seg = r.segment()
                    val interval = ((seg[0].toInt() and 0xFF) shl 8) or (seg[1].toInt() and 0xFF)
                    if (interval != 0) throw NotDecodable("DRI con intervalo")
                }
                in 0xE0..0xEF, M_COM -> r.skipSegment()
                0xC0, 0xC1, 0xC2, 0xC5, 0xC6, 0xC7, 0xC8, 0xC9, 0xCA, 0xCB,
                0xCC, 0xCD, 0xCE, 0xCF -> throw NotDecodable("SOF no soportado")
                else -> throw NotDecodable("marcador 0x${m.toString(16)}")
            }
        }

        if (precision < 2 || precision > 16) throw NotDecodable("precision $precision")
        if (samplesPerLine <= 0 || lines <= 0) throw NotDecodable("dimensiones nulas")

        val initial = 1 shl (precision - 1)
        val width = samplesPerLine * components
        val bits = Bits(r)
        val left = IntArray(components)
        val prev = IntArray(width)
        val row = IntArray(width)

        for (line in 0 until lines) {
            for (c in 0 until components) left[c] = initial
            for (mcu in 0 until samplesPerLine) {
                for (c in 0 until components) {
                    val table = tables[componentTable[c]]
                        ?: throw NotDecodable("tabla sin definir")
                    val diff = difference(table, bits)
                    val pred = when {
                        line == 0 -> left[c]
                        mcu == 0 -> prev[c]
                        else -> {
                            val ra = left[c]
                            val rb = prev[mcu * components + c]
                            val rc = prev[(mcu - 1) * components + c]
                            predict(predictor, ra, rb, rc)
                        }
                    }
                    val v = (pred + diff) and 0xFFFF
                    row[mcu * components + c] = v
                    left[c] = v
                }
            }
            sink(line, row)
            System.arraycopy(row, 0, prev, 0, width)
        }
    }

    private fun predict(p: Int, ra: Int, rb: Int, rc: Int): Int = when (p) {
        1 -> ra
        2 -> rb
        3 -> rc
        4 -> ra + rb - rc
        5 -> ra + ((rb - rc) shr 1)
        6 -> rb + ((ra - rc) shr 1)
        else -> (ra + rb) shr 1
    }

    private fun difference(table: HuffmanTable, bits: Bits): Int {
        val s = table.decode { bits.bit() }
        return when {
            s == 0 -> 0
            s == 16 -> 32768
            else -> {
                val v = bits.bits(s)
                if (v < (1 shl (s - 1))) v - ((1 shl s) - 1) else v
            }
        }
    }

    /** Una tabla Huffman canonica DC, con decodificacion por recorrido de bits. */
    private class HuffmanTable(counts: IntArray, symbols: IntArray) {
        private val minCode = IntArray(16)
        private val maxCode = IntArray(16)
        private val valPtr = IntArray(16)
        private val sym = symbols

        init {
            var code = 0
            var p = 0
            for (i in 0 until 16) {
                valPtr[i] = p
                if (counts[i] == 0) {
                    minCode[i] = -1
                    maxCode[i] = -1
                } else {
                    minCode[i] = code
                    maxCode[i] = code + counts[i] - 1
                    p += counts[i]
                }
                code += counts[i]
                code = code shl 1
            }
        }

        fun decode(bit: () -> Int): Int {
            var code = 0
            for (l in 1..16) {
                code = (code shl 1) or bit()
                val max = maxCode[l - 1]
                if (max >= 0 && code <= max) {
                    return sym[valPtr[l - 1] + code - minCode[l - 1]]
                }
            }
            throw NotDecodable("codigo Huffman invalido")
        }
    }

    /** Lector de bytes secuencial sobre el rango del segmento. */
    private class Input(private val src: Tiff.ByteSource, start: Long, length: Long) {
        private val end = start + length
        private var pos = start
        private val buf = ByteArray(BUF_SIZE)
        private var bufPos = 0
        private var bufLen = 0

        fun nextByte(): Int {
            if (bufPos >= bufLen) {
                if (pos >= end) throw NotDecodable("segmento corto")
                val want = minOf(buf.size.toLong(), end - pos).toInt()
                val got = src.read(pos, buf, want)
                if (got <= 0) throw NotDecodable("lectura fallida")
                bufLen = got
                bufPos = 0
                pos += got
            }
            return buf[bufPos++].toInt() and 0xFF
        }

        /** El siguiente marcador, saltando los bytes de relleno 0xFF. */
        fun marker(): Int {
            var b = nextByte()
            if (b != 0xFF) throw NotDecodable("marcador sin 0xFF")
            do {
                b = nextByte()
            } while (b == 0xFF)
            if (b == 0x00) throw NotDecodable("stuffing fuera del escaneo")
            return b
        }

        /** Los bytes de un segmento con longitud, sin los dos bytes de la longitud. */
        fun segment(): ByteArray {
            val len = (nextByte() shl 8) or nextByte()
            if (len < 2) throw NotDecodable("segmento sin longitud")
            val out = ByteArray(len - 2)
            for (i in out.indices) out[i] = nextByte().toByte()
            return out
        }

        /** Salta un segmento con longitud sin leer su contenido. */
        fun skipSegment() {
            val len = (nextByte() shl 8) or nextByte()
            if (len < 2) throw NotDecodable("segmento sin longitud")
            repeat(len - 2) { nextByte() }
        }
    }

    /** Lector de bits sobre el flujo de entropia, con stuffing FF 00 ya quitado. */
    private class Bits(private val input: Input) {
        private var bits = 0
        private var nbits = 0

        fun bit(): Int {
            if (nbits == 0) {
                var b = input.nextByte()
                if (b == 0xFF) {
                    val n = input.nextByte()
                    if (n == 0x00) b = 0xFF else throw NotDecodable("marcador en el escaneo")
                }
                bits = b
                nbits = 8
            }
            nbits--
            return (bits shr nbits) and 1
        }

        fun bits(n: Int): Int {
            var v = 0
            repeat(n) { v = (v shl 1) or bit() }
            return v
        }
    }
}

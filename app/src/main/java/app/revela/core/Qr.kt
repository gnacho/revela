package app.revela.core

/**
 * Codigos QR, hechos aqui (#68).
 *
 * Son unas pocas centenas de lineas y evitan una dependencia entera para una sola
 * pantalla; y las librerias de QR que se usan normalmente, o no son libres, o se traen
 * medio lector de codigos de barras detras.
 *
 * Esto CODIFICA. Leer un QR necesita la camara y es otra historia, que no se da por hecha
 * aqui.
 *
 * Solo modo byte y correccion M, que es la de siempre para algo que se mira en una
 * pantalla a un palmo. Versiones 1 a 20: lo que no quepa ahi se comparte como texto, que
 * es lo que se hace de todas formas entre dos moviles.
 *
 * Los datos y su correccion salen identicos a los de `qrencode`, que es lo que comprueban
 * los tests. La MASCARA no siempre: en uno de los tres codigos de referencia, qrencode
 * elige la 4 donde las cuatro reglas de la norma puntuan menos la 6 (1559 contra 1635,
 * contadas incluso a su manera). Da igual cual se elija mientras quede escrita en el
 * formato, y los tres codigos se leen con `zbarimg`; por eso los tests de referencia fijan
 * la mascara en vez de dar por buena la de qrencode.
 */
object Qr {

    /** Lo mas grande que se intenta. */
    const val MAX_VERSION = 20

    /** Que elija ella la mascara, que es lo que se quiere siempre fuera de los tests. */
    const val AUTO_MASK = -1

    /** La matriz del codigo: true es modulo oscuro. */
    class Code(val size: Int, private val cells: BooleanArray) {
        operator fun get(x: Int, y: Int): Boolean =
            if (x < 0 || y < 0 || x >= size || y >= size) false else cells[y * size + x]
    }

    /**
     * Codifica el texto, o null si no cabe en las versiones que se manejan.
     *
     * No se parte el contenido en varios codigos a proposito: un QR partido obliga a
     * escanear los dos en orden y eso no lo hace nadie bien.
     */
    fun encode(text: String, forceMask: Int = AUTO_MASK): Code? {
        val data = text.toByteArray(Charsets.ISO_8859_1)
        // La cabecera cuenta: cuatro bits de modo y ocho o dieciseis de longitud van DELANTE
        // de los datos. Comparando solo los bytes, un texto que llenaba la capacidad justa
        // elegia una version demasiado pequena y el codigo salia ilegible para cualquier
        // lector, sin que nada avisara (#173).
        val version = (1..MAX_VERSION).firstOrNull {
            capacity(it) * 8 >= 4 + lengthBits(it) + data.size * 8
        } ?: return null
        val bits = BitBuffer()
        bits.append(MODE_BYTE, 4)
        bits.append(data.size, lengthBits(version))
        for (b in data) bits.append(b.toInt() and 0xFF, 8)
        val totalData = capacity(version)
        // Terminador, hasta cuatro ceros, y solo si queda sitio.
        bits.append(0, minOf(4, totalData * 8 - bits.size))
        while (bits.size % 8 != 0) bits.append(0, 1)
        // Relleno: dos bytes que se alternan hasta llenar, como manda la norma.
        var pad = 0
        while (bits.size / 8 < totalData) {
            bits.append(if (pad % 2 == 0) 0xEC else 0x11, 8)
            pad++
        }
        val codewords = interleave(bits.toBytes(), version)
        val size = 17 + version * 4
        val modules = BooleanArray(size * size)
        val reserved = BooleanArray(size * size)
        drawFunctionPatterns(modules, reserved, size, version)
        drawData(modules, reserved, size, codewords)
        // Se prueban las ocho mascaras y se elige la que deja el codigo menos enganoso,
        // que es lo que hace que un lector lo pille a la primera.
        var best = 0
        var bestScore = Int.MAX_VALUE
        var bestCells: BooleanArray = modules
        val masks = if (forceMask in 0..7) forceMask..forceMask else 0..7
        for (mask in masks) {
            val candidate = modules.copyOf()
            applyMask(candidate, reserved, size, mask)
            drawFormat(candidate, size, mask)
            val score = penalty(candidate, size)
            if (score < bestScore) {
                bestScore = score
                best = mask
                bestCells = candidate
            }
        }
        if (version >= 7) drawVersion(bestCells, size, version)
        // La version se pinta despues de elegir la mascara: no se enmascara.
        drawFormat(bestCells, size, best)
        return Code(size, bestCells)
    }

    /** La penalizacion de un codigo ya hecho. Esta para poder comprobar la eleccion. */
    fun penaltyOf(code: Code): Int {
        val cells = BooleanArray(code.size * code.size)
        for (y in 0 until code.size) {
            for (x in 0 until code.size) cells[y * code.size + x] = code[x, y]
        }
        return penalty(cells, code.size)
    }

    // ---- tablas ----

    private const val MODE_BYTE = 4

    /** Bytes de datos (sin correccion) de cada version en nivel M. */
    private val DATA_CODEWORDS = intArrayOf(
        16, 28, 44, 64, 86, 108, 124, 154, 182, 216,
        254, 290, 334, 365, 415, 453, 507, 563, 627, 669
    )

    /** Bytes de correccion por bloque, nivel M. */
    private val EC_PER_BLOCK = intArrayOf(
        10, 16, 26, 18, 24, 16, 18, 22, 22, 26,
        30, 22, 22, 24, 24, 28, 28, 26, 26, 26
    )

    /** Bloques del primer grupo y del segundo, nivel M. */
    private val BLOCKS_1 = intArrayOf(1, 1, 1, 2, 2, 4, 4, 2, 3, 4, 1, 6, 8, 4, 5, 7, 10, 9, 3, 3)
    private val BLOCKS_2 = intArrayOf(0, 0, 0, 0, 0, 0, 0, 2, 2, 1, 4, 2, 1, 5, 5, 3, 1, 4, 11, 13)

    private fun capacity(version: Int) = DATA_CODEWORDS[version - 1]

    /** Cuantos bits ocupa la longitud; cambia con el tamano del codigo. */
    private fun lengthBits(version: Int) = if (version <= 9) 8 else 16

    /**
     * Donde van los patrones de alineacion de cada version.
     *
     * El paso se cuenta desde el ULTIMO, no repartiendo lo que hay entre el primero y el
     * ultimo: el primero esta fijo en 6 y el hueco que queda hasta el siguiente puede ser
     * distinto que el resto. Repartiendo a partes iguales, la version 16 daba 6, 30, 52 y
     * 74 donde la norma pone 6, 26, 50 y 74.
     */
    private fun alignPositions(version: Int): IntArray {
        if (version == 1) return IntArray(0)
        val count = version / 7 + 2
        val step = (version * 4 + count * 2 + 1) / (count * 2 - 2) * 2
        val out = IntArray(count)
        out[0] = 6
        var pos = version * 4 + 10
        for (i in count - 1 downTo 1) {
            out[i] = pos
            pos -= step
        }
        return out
    }

    // ---- bits ----

    private class BitBuffer {
        private val bits = ArrayList<Boolean>()
        val size: Int get() = bits.size

        fun append(value: Int, count: Int) {
            for (i in count - 1 downTo 0) bits.add((value shr i) and 1 == 1)
        }

        fun toBytes(): ByteArray {
            val out = ByteArray(bits.size / 8)
            for (i in out.indices) {
                var v = 0
                for (b in 0 until 8) v = (v shl 1) or (if (bits[i * 8 + b]) 1 else 0)
                out[i] = v.toByte()
            }
            return out
        }
    }

    // ---- correccion de errores ----

    /** Exponenciales y logaritmos del cuerpo de 256, que es donde vive Reed-Solomon. */
    private val EXP = IntArray(512)
    private val LOG = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            EXP[i] = x
            LOG[x] = i
            x = x shl 1
            // El polinomio de la norma: cuando se sale de ocho bits, se dobla por aqui.
            if (x and 0x100 != 0) x = x xor 0x11D
        }
        for (i in 255 until 512) EXP[i] = EXP[i - 255]
    }

    private fun mul(a: Int, b: Int): Int = if (a == 0 || b == 0) 0 else EXP[LOG[a] + LOG[b]]

    private fun generator(degree: Int): IntArray {
        var poly = intArrayOf(1)
        for (i in 0 until degree) {
            val next = IntArray(poly.size + 1)
            for (j in poly.indices) {
                next[j] = next[j] xor poly[j]
                next[j + 1] = next[j + 1] xor mul(poly[j], EXP[i])
            }
            poly = next
        }
        return poly
    }

    private fun ecBytes(data: ByteArray, count: Int): ByteArray {
        val gen = generator(count)
        val res = IntArray(count)
        for (b in data) {
            val factor = (b.toInt() and 0xFF) xor res[0]
            for (i in 0 until count - 1) res[i] = res[i + 1]
            res[count - 1] = 0
            for (i in 0 until count) res[i] = res[i] xor mul(gen[i + 1], factor)
        }
        return ByteArray(count) { res[it].toByte() }
    }

    /**
     * Reparte los datos en bloques y los entrelaza.
     *
     * Se entrelazan para que una mancha en el papel, o un dedo en la pantalla, estropee un
     * poco de cada bloque en vez de cargarse uno entero: cada bloque aguanta lo suyo, y
     * repartido el dano se arregla.
     */
    private fun interleave(data: ByteArray, version: Int): ByteArray {
        val ec = EC_PER_BLOCK[version - 1]
        val n1 = BLOCKS_1[version - 1]
        val n2 = BLOCKS_2[version - 1]
        val total = n1 + n2
        val short = data.size / total
        val blocks = ArrayList<ByteArray>(total)
        val ecBlocks = ArrayList<ByteArray>(total)
        var at = 0
        for (i in 0 until total) {
            val len = if (i < n1) short else short + 1
            val block = data.copyOfRange(at, at + len)
            at += len
            blocks.add(block)
            ecBlocks.add(ecBytes(block, ec))
        }
        val out = java.io.ByteArrayOutputStream()
        for (i in 0..short) {
            for (b in blocks) if (i < b.size) out.write(b[i].toInt())
        }
        for (i in 0 until ec) {
            for (b in ecBlocks) out.write(b[i].toInt())
        }
        return out.toByteArray()
    }

    // ---- dibujo ----

    private fun set(m: BooleanArray, size: Int, x: Int, y: Int, v: Boolean) {
        if (x in 0 until size && y in 0 until size) m[y * size + x] = v
    }

    private fun get(m: BooleanArray, size: Int, x: Int, y: Int): Boolean =
        if (x in 0 until size && y in 0 until size) m[y * size + x] else false

    private fun drawFunctionPatterns(
        m: BooleanArray,
        reserved: BooleanArray,
        size: Int,
        version: Int
    ) {
        // Los tres cuadrados de las esquinas, que son los que orientan el codigo.
        for ((cx, cy) in listOf(0 to 0, size - 7 to 0, 0 to size - 7)) {
            for (y in -1..7) {
                for (x in -1..7) {
                    val inner = x in 0..6 && y in 0..6
                    val dark = inner && (x == 0 || x == 6 || y == 0 || y == 6 ||
                        (x in 2..4 && y in 2..4))
                    set(m, size, cx + x, cy + y, dark)
                    set(reserved, size, cx + x, cy + y, true)
                }
            }
        }
        // Las dos lineas de puntos que dan la escala.
        for (i in 8 until size - 8) {
            set(m, size, i, 6, i % 2 == 0)
            set(m, size, 6, i, i % 2 == 0)
            set(reserved, size, i, 6, true)
            set(reserved, size, 6, i, true)
        }
        val pos = alignPositions(version)
        for (ay in pos) {
            for (ax in pos) {
                // Los de las esquinas pisarian los cuadrados de orientacion.
                if ((ax == 6 && ay == 6) || (ax == 6 && ay == pos.last()) ||
                    (ax == pos.last() && ay == 6)
                ) {
                    continue
                }
                for (y in -2..2) {
                    for (x in -2..2) {
                        val dark = kotlin.math.abs(x) == 2 || kotlin.math.abs(y) == 2 ||
                            (x == 0 && y == 0)
                        set(m, size, ax + x, ay + y, dark)
                        set(reserved, size, ax + x, ay + y, true)
                    }
                }
            }
        }
        // Sitio para el formato, que se pinta al final. La copia de las otras dos esquinas
        // son OCHO modulos, no nueve: reservar uno de mas deja dos modulos de datos sin
        // escribir y a partir de ahi el flujo entero va corrido, con lo que no hay lector
        // que lo saque.
        for (i in 0..8) {
            set(reserved, size, i, 8, true)
            set(reserved, size, 8, i, true)
        }
        for (i in 0..7) {
            set(reserved, size, size - 1 - i, 8, true)
            set(reserved, size, 8, size - 1 - i, true)
        }
        // El modulo que siempre esta oscuro, por norma.
        set(m, size, 8, size - 8, true)
        set(reserved, size, 8, size - 8, true)
        if (version >= 7) {
            for (i in 0 until 18) {
                val a = i / 3
                val b = i % 3
                set(reserved, size, a, size - 11 + b, true)
                set(reserved, size, size - 11 + b, a, true)
            }
        }
    }

    private fun drawData(m: BooleanArray, reserved: BooleanArray, size: Int, data: ByteArray) {
        var bit = 0
        var up = true
        var col = size - 1
        while (col > 0) {
            // La columna del temporizador no cuenta como columna de datos.
            if (col == 6) col--
            for (i in 0 until size) {
                val y = if (up) size - 1 - i else i
                for (dx in 0..1) {
                    val x = col - dx
                    if (get(reserved, size, x, y)) continue
                    val v = if (bit < data.size * 8) {
                        (data[bit / 8].toInt() shr (7 - bit % 8)) and 1 == 1
                    } else {
                        false
                    }
                    set(m, size, x, y, v)
                    bit++
                }
            }
            up = !up
            col -= 2
        }
    }

    private fun maskAt(mask: Int, x: Int, y: Int): Boolean = when (mask) {
        0 -> (x + y) % 2 == 0
        1 -> y % 2 == 0
        2 -> x % 3 == 0
        3 -> (x + y) % 3 == 0
        4 -> (y / 2 + x / 3) % 2 == 0
        5 -> (x * y) % 2 + (x * y) % 3 == 0
        6 -> ((x * y) % 2 + (x * y) % 3) % 2 == 0
        else -> ((x + y) % 2 + (x * y) % 3) % 2 == 0
    }

    private fun applyMask(m: BooleanArray, reserved: BooleanArray, size: Int, mask: Int) {
        for (y in 0 until size) {
            for (x in 0 until size) {
                if (get(reserved, size, x, y)) continue
                if (maskAt(mask, x, y)) m[y * size + x] = !m[y * size + x]
            }
        }
    }

    /** El formato lleva su propia correccion, porque sin el no se lee nada mas. */
    private fun formatBits(mask: Int): Int {
        // 00 es el nivel M en la tabla de la norma.
        val data = (0 shl 3) or mask
        var rem = data
        for (i in 0 until 10) {
            rem = (rem shl 1) xor ((rem shr 9) * 0x537)
        }
        return ((data shl 10) or rem) xor 0x5412
    }

    private fun drawFormat(m: BooleanArray, size: Int, mask: Int) {
        val bits = formatBits(mask)
        for (i in 0..14) {
            val v = (bits shr i) and 1 == 1
            // Dos copias, en sitios distintos, por si una se estropea.
            when {
                i < 6 -> set(m, size, 8, i, v)
                i == 6 -> set(m, size, 8, 7, v)
                i == 7 -> set(m, size, 8, 8, v)
                i == 8 -> set(m, size, 7, 8, v)
                else -> set(m, size, 14 - i, 8, v)
            }
            if (i < 8) {
                set(m, size, size - 1 - i, 8, v)
            } else {
                set(m, size, 8, size - 15 + i, v)
            }
        }
        set(m, size, 8, size - 8, true)
    }

    private fun drawVersion(m: BooleanArray, size: Int, version: Int) {
        var rem = version
        for (i in 0 until 12) {
            rem = (rem shl 1) xor ((rem shr 11) * 0x1F25)
        }
        val bits = (version shl 12) or rem
        for (i in 0 until 18) {
            val v = (bits shr i) and 1 == 1
            val a = i / 3
            val b = i % 3
            set(m, size, a, size - 11 + b, v)
            set(m, size, size - 11 + b, a, v)
        }
    }

    /** El nucleo del cuadrado de orientacion, con sus cuatro modulos claros a un lado. */
    private val FINDER_LIKE = booleanArrayOf(
        true, false, true, true, true, false, true, false, false, false, false
    )

    /**
     * Penalizacion por dibujos parecidos a una esquina en una fila o columna.
     *
     * Los bordes se cuentan como claros: un dibujo pegado al borde del codigo enganna
     * igual que uno de en medio, porque alrededor del codigo hay margen blanco.
     */
    private fun finderPenalty(line: BooleanArray): Int {
        val pad = 4
        val padded = BooleanArray(line.size + pad * 2)
        line.copyInto(padded, pad)
        var score = 0
        for (i in 0..padded.size - FINDER_LIKE.size) {
            if ((FINDER_LIKE.indices).all { padded[i + it] == FINDER_LIKE[it] }) score += 40
            if ((FINDER_LIKE.indices).all { padded[i + it] == FINDER_LIKE[10 - it] }) score += 40
        }
        return score
    }

    /**
     * Cuanto estorba una mascara.
     *
     * Las cuatro reglas de la norma: tiras largas del mismo color, cuadrados de dos por
     * dos, dibujos que se parecen al cuadrado de orientacion y desequilibrio entre claro y
     * oscuro. Cuanto menos puntua, antes lo pilla un lector.
     */
    private fun penalty(m: BooleanArray, size: Int): Int {
        var score = 0
        // Tiras.
        for (y in 0 until size) {
            var runColor = get(m, size, 0, y)
            var run = 1
            for (x in 1 until size) {
                val c = get(m, size, x, y)
                if (c == runColor) {
                    run++
                } else {
                    if (run >= 5) score += 3 + (run - 5)
                    runColor = c
                    run = 1
                }
            }
            if (run >= 5) score += 3 + (run - 5)
        }
        for (x in 0 until size) {
            var runColor = get(m, size, x, 0)
            var run = 1
            for (y in 1 until size) {
                val c = get(m, size, x, y)
                if (c == runColor) {
                    run++
                } else {
                    if (run >= 5) score += 3 + (run - 5)
                    runColor = c
                    run = 1
                }
            }
            if (run >= 5) score += 3 + (run - 5)
        }
        // Cuadrados.
        for (y in 0 until size - 1) {
            for (x in 0 until size - 1) {
                val c = get(m, size, x, y)
                if (c == get(m, size, x + 1, y) && c == get(m, size, x, y + 1) &&
                    c == get(m, size, x + 1, y + 1)
                ) {
                    score += 3
                }
            }
        }
        // Dibujos que se parecen al cuadrado de orientacion. Son ONCE modulos, no siete:
        // el nucleo claro-oscuro mas cuatro modulos claros a un lado, que es lo que hace
        // que un lector confunda el dibujo con una esquina. Mirando solo el nucleo salian
        // penalizaciones de mas y la mascara elegida no era la mejor.
        for (y in 0 until size) {
            score += finderPenalty(BooleanArray(size) { get(m, size, it, y) })
        }
        for (x in 0 until size) {
            score += finderPenalty(BooleanArray(size) { get(m, size, x, it) })
        }
        // Desequilibrio.
        val dark = m.count { it }
        val percent = dark * 100 / (size * size)
        score += kotlin.math.abs(percent - 50) / 5 * 10
        return score
    }
}

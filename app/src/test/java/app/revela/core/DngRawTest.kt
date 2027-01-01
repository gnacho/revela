package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** Lectura de tags, validacion y streaming de muestras raw (#429). */
class DngRawTest {

    private val identitySr = intArrayOf(
        1, 1, 0, 1, 0, 1,
        0, 1, 1, 1, 0, 1,
        0, 1, 0, 1, 1, 1
    )

    private fun collectRows(dng: ByteArray): List<ShortArray> {
        val src = DngFixture.Bytes(dng)
        val info = DngRaw.inspect(src)!!
        val rows = mutableListOf<ShortArray>()
        DngRaw.rows(src, info) { _, s -> rows += s.copyOf() }
        return rows
    }

    /** Un DNG CFA valido, con los datos raw en tiras o tiles y los tags de color minimos. */
    private fun cfaDng(
        little: Boolean = true,
        width: Int,
        height: Int,
        bits: Int,
        compression: Int,
        blobs: List<ByteArray>,
        tiled: Boolean = false,
        tileWidth: Int = width,
        tileLength: Int = height,
        cfaPattern: IntArray = intArrayOf(0, 1, 1, 2),
        blackLevel: IntArray = intArrayOf(0, 0, 0, 0),
        activeArea: IntArray? = null,
        cropOrigin: IntArray? = null,
        cropSize: IntArray? = null,
        inSubIfd: Boolean = true,
        includeDngVersion: Boolean = true
    ): ByteArray {
        val b = DngFixture.DngBuilder(little)
        val refs = blobs.map { b.addData(it) }

        if (includeDngVersion) {
            b.ifd0Longs(DngFixture.TAG_DNG_VERSION, DngFixture.TYPE_BYTE, 1, 4, 0, 0)
        }
        b.ifd0Longs(DngFixture.TAG_ORIENTATION, DngFixture.TYPE_SHORT, 1)
        b.ifd0Bytes(DngFixture.TAG_AS_SHOT_NEUTRAL, DngFixture.TYPE_RATIONAL,
            DngFixture.encRational(little, 1, 1, 1, 1, 1, 1))
        b.ifd0Bytes(DngFixture.TAG_COLOR_MATRIX1, DngFixture.TYPE_SRATIONAL,
            DngFixture.encSRational(little, *identitySr))
        b.ifd0Longs(DngFixture.TAG_CAL_ILLUMINANT1, DngFixture.TYPE_SHORT, 21)

        fun rawB(id: Int, type: Int, bytes: ByteArray) {
            if (inSubIfd) b.rawBytes(id, type, bytes) else b.ifd0Bytes(id, type, bytes)
        }
        fun rawL(id: Int, type: Int, vararg v: Long) {
            if (inSubIfd) b.rawLongs(id, type, *v) else b.ifd0Longs(id, type, *v)
        }

        rawL(DngFixture.TAG_IMAGE_WIDTH, DngFixture.TYPE_SHORT, width.toLong())
        rawL(DngFixture.TAG_IMAGE_LENGTH, DngFixture.TYPE_SHORT, height.toLong())
        rawL(DngFixture.TAG_BITS_PER_SAMPLE, DngFixture.TYPE_SHORT, bits.toLong())
        rawL(DngFixture.TAG_COMPRESSION, DngFixture.TYPE_SHORT, compression.toLong())
        rawL(DngFixture.TAG_PHOTOMETRIC, DngFixture.TYPE_SHORT, DngFixture.PHOTO_CFA.toLong())
        rawL(DngFixture.TAG_SAMPLES_PER_PIXEL, DngFixture.TYPE_SHORT, 1)
        rawL(DngFixture.TAG_PLANAR_CONFIG, DngFixture.TYPE_SHORT, 1)
        rawB(DngFixture.TAG_CFA_REPEAT_DIM, DngFixture.TYPE_SHORT, DngFixture.encShort(little, 2, 2))
        rawB(DngFixture.TAG_CFA_PATTERN, DngFixture.TYPE_BYTE, DngFixture.encByte(*cfaPattern))
        rawB(DngFixture.TAG_CFA_PLANE_COLOR, DngFixture.TYPE_BYTE, DngFixture.encByte(0, 1, 2))
        rawL(DngFixture.TAG_BLACK_LEVEL_REPEAT_DIM, DngFixture.TYPE_SHORT, 2, 2)
        rawB(DngFixture.TAG_BLACK_LEVEL, DngFixture.TYPE_SHORT, DngFixture.encShort(little, *blackLevel))
        rawL(DngFixture.TAG_WHITE_LEVEL, DngFixture.TYPE_SHORT, ((1L shl bits) - 1))
        if (activeArea != null) {
            rawB(DngFixture.TAG_ACTIVE_AREA, DngFixture.TYPE_LONG,
                DngFixture.encLong(little, *activeArea.map { it.toLong() }.toLongArray()))
        }
        if (cropOrigin != null) {
            rawB(DngFixture.TAG_DEFAULT_CROP_ORIGIN, DngFixture.TYPE_SHORT,
                DngFixture.encShort(little, *cropOrigin))
        }
        if (cropSize != null) {
            rawB(DngFixture.TAG_DEFAULT_CROP_SIZE, DngFixture.TYPE_SHORT,
                DngFixture.encShort(little, *cropSize))
        }

        if (tiled) {
            rawL(DngFixture.TAG_TILE_WIDTH, DngFixture.TYPE_LONG, tileWidth.toLong())
            rawL(DngFixture.TAG_TILE_LENGTH, DngFixture.TYPE_LONG, tileLength.toLong())
            rawL(DngFixture.TAG_TILE_OFFSETS, DngFixture.TYPE_LONG, *refs.map { b.ref(it) }.toLongArray())
            rawL(DngFixture.TAG_TILE_BYTE_COUNTS, DngFixture.TYPE_LONG, *blobs.map { it.size.toLong() }.toLongArray())
        } else {
            val rps = if (blobs.size > 1) (height + blobs.size - 1) / blobs.size else height
            rawL(DngFixture.TAG_ROWS_PER_STRIP, DngFixture.TYPE_LONG, rps.toLong())
            rawL(DngFixture.TAG_STRIP_OFFSETS, DngFixture.TYPE_LONG, *refs.map { b.ref(it) }.toLongArray())
            rawL(DngFixture.TAG_STRIP_BYTE_COUNTS, DngFixture.TYPE_LONG, *blobs.map { it.size.toLong() }.toLongArray())
        }

        if (inSubIfd) {
            b.ifd0Longs(DngFixture.TAG_SUB_IFDS, DngFixture.TYPE_LONG, b.subRef())
        }
        return b.build()
    }

    private fun pack(samples: IntArray, bits: Int, width: Int): ByteArray {
        val rowBytes = (width * bits + 7) / 8
        val rows = samples.size / width
        val out = ByteArray(rows * rowBytes)
        var pos = 0
        for (r in 0 until rows) {
            var acc = 0L
            var nbits = 0
            for (c in 0 until width) {
                acc = (acc shl bits) or (samples[r * width + c].toLong() and ((1L shl bits) - 1))
                nbits += bits
                while (nbits >= 8) {
                    nbits -= 8
                    out[pos++] = ((acc shr nbits) and 0xFF).toByte()
                }
            }
            if (nbits > 0) {
                out[pos++] = ((acc shl (8 - nbits)) and 0xFF).toByte()
            }
        }
        return out
    }

    @Test
    fun `tiras sin comprimir a 8 12 14 y 16 bits`() {
        for (bits in intArrayOf(8, 12, 14, 16)) {
            val width = 5
            val height = 3
            val max = (1 shl bits) - 1
            val samples = IntArray(width * height) { (it * 29 + 7) and max }
            val raw = when (bits) {
                8 -> ByteArray(samples.size) { samples[it].toByte() }
                16 -> DngFixture.encShort(true, *samples)
                else -> pack(samples, bits, width)
            }
            val dng = cfaDng(width = width, height = height, bits = bits, compression = 1, blobs = listOf(raw))
            val rows = collectRows(dng)
            assertEquals(height, rows.size, "bits $bits")
            for (r in 0 until height) {
                val expected = ShortArray(width) { c -> samples[r * width + c].toShort() }
                assertEquals(expected.toList(), rows[r].toList(), "bits $bits fila $r")
            }
        }
    }

    @Test
    fun `big endian se lee igual`() {
        val width = 4
        val height = 2
        val samples = IntArray(width * height) { it * 1000 + 5 }
        val dng = cfaDng(
            little = false, width = width, height = height, bits = 16, compression = 1,
            blobs = listOf(DngFixture.encShort(false, *samples))
        )
        val rows = collectRows(dng)
        for (r in 0 until height) {
            val expected = ShortArray(width) { c -> samples[r * width + c].toShort() }
            assertEquals(expected.toList(), rows[r].toList(), "fila $r")
        }
    }

    @Test
    fun `varias tiras con rows per strip`() {
        val width = 4
        val height = 6
        val samples = IntArray(width * height) { it + 1 }
        val raw = ByteArray(width * height) { samples[it].toByte() }
        // dos tiras de 3 filas
        val strip1 = raw.copyOfRange(0, width * 3)
        val strip2 = raw.copyOfRange(width * 3, width * 6)
        val dng = cfaDng(width = width, height = height, bits = 8, compression = 1, blobs = listOf(strip1, strip2))
        val rows = collectRows(dng)
        assertEquals(height, rows.size)
        for (r in 0 until height) {
            val expected = ShortArray(width) { c -> samples[r * width + c].toShort() }
            assertEquals(expected.toList(), rows[r].toList(), "fila $r")
        }
    }

    @Test
    fun `tiles sin comprimir con borde parcial`() {
        val width = 6
        val height = 6
        val tileW = 4
        val tileH = 4
        val samples = IntArray(width * height) { it * 10 + 3 }
        val tilesAcross = (width + tileW - 1) / tileW
        val tilesDown = (height + tileH - 1) / tileH
        val blobs = mutableListOf<ByteArray>()
        for (ty in 0 until tilesDown) {
            for (tx in 0 until tilesAcross) {
                val tile = IntArray(tileW * tileH)
                for (r in 0 until tileH) {
                    for (c in 0 until tileW) {
                        val ir = ty * tileH + r
                        val ic = tx * tileW + c
                        tile[r * tileW + c] = if (ir < height && ic < width) samples[ir * width + ic] else 0
                    }
                }
                blobs += DngFixture.encShort(true, *tile)
            }
        }
        val dng = cfaDng(
            width = width, height = height, bits = 16, compression = 1,
            blobs = blobs, tiled = true, tileWidth = tileW, tileLength = tileH
        )
        val rows = collectRows(dng)
        assertEquals(height, rows.size)
        for (r in 0 until height) {
            val expected = ShortArray(width) { c -> samples[r * width + c].toShort() }
            assertEquals(expected.toList(), rows[r].toList(), "fila $r")
        }
    }

    @Test
    fun `tiras JPEG sin perdida`() {
        val width = 8
        val height = 4
        val bits = 12
        val max = (1 shl bits) - 1
        val samples = IntArray(width * height) { (it * 17 + 3) and max }
        val jpeg = DngFixture.encodeLosslessJpeg(samples, bits, width / 2, height, 2, 1)
        val dng = cfaDng(width = width, height = height, bits = bits, compression = 7, blobs = listOf(jpeg))
        val rows = collectRows(dng)
        assertEquals(height, rows.size)
        for (r in 0 until height) {
            val expected = ShortArray(width) { c -> samples[r * width + c].toShort() }
            assertEquals(expected.toList(), rows[r].toList(), "fila $r")
        }
    }

    @Test
    fun `tiles JPEG sin perdida`() {
        val width = 8
        val height = 8
        val tileW = 4
        val tileH = 4
        val samples = IntArray(width * height) { it * 7 + 11 }
        val tilesAcross = width / tileW
        val tilesDown = height / tileH
        val blobs = mutableListOf<ByteArray>()
        for (ty in 0 until tilesDown) {
            for (tx in 0 until tilesAcross) {
                val tile = IntArray(tileW * tileH)
                for (r in 0 until tileH) {
                    for (c in 0 until tileW) {
                        tile[r * tileW + c] = samples[(ty * tileH + r) * width + tx * tileW + c]
                    }
                }
                blobs += DngFixture.encodeLosslessJpeg(tile, 8, tileW / 2, tileH, 2, 1)
            }
        }
        val dng = cfaDng(
            width = width, height = height, bits = 8, compression = 7,
            blobs = blobs, tiled = true, tileWidth = tileW, tileLength = tileH
        )
        val rows = collectRows(dng)
        for (r in 0 until height) {
            val expected = ShortArray(width) { c -> samples[r * width + c].toShort() }
            assertEquals(expected.toList(), rows[r].toList(), "fila $r")
        }
    }

    @Test
    fun `LinearRaw tres muestras`() {
        val width = 4
        val height = 2
        val samples = IntArray(width * height * 3)
        for (i in samples.indices) samples[i] = i * 13 + 1

        val b = DngFixture.DngBuilder(true)
        val ref = b.addData(DngFixture.encShort(true, *samples))
        b.ifd0Longs(DngFixture.TAG_DNG_VERSION, DngFixture.TYPE_BYTE, 1, 4, 0, 0)
        b.ifd0Bytes(DngFixture.TAG_AS_SHOT_NEUTRAL, DngFixture.TYPE_RATIONAL,
            DngFixture.encRational(true, 1, 1, 1, 1, 1, 1))
        b.ifd0Bytes(DngFixture.TAG_COLOR_MATRIX1, DngFixture.TYPE_SRATIONAL,
            DngFixture.encSRational(true, *identitySr))
        b.ifd0Longs(DngFixture.TAG_CAL_ILLUMINANT1, DngFixture.TYPE_SHORT, 21)
        b.ifd0Longs(DngFixture.TAG_SUB_IFDS, DngFixture.TYPE_LONG, b.subRef())

        b.rawLongs(DngFixture.TAG_IMAGE_WIDTH, DngFixture.TYPE_SHORT, width.toLong())
        b.rawLongs(DngFixture.TAG_IMAGE_LENGTH, DngFixture.TYPE_SHORT, height.toLong())
        b.rawLongs(DngFixture.TAG_BITS_PER_SAMPLE, DngFixture.TYPE_SHORT, 16)
        b.rawLongs(DngFixture.TAG_COMPRESSION, DngFixture.TYPE_SHORT, 1)
        b.rawLongs(DngFixture.TAG_PHOTOMETRIC, DngFixture.TYPE_SHORT, DngFixture.PHOTO_LINEAR_RAW.toLong())
        b.rawLongs(DngFixture.TAG_SAMPLES_PER_PIXEL, DngFixture.TYPE_SHORT, 3)
        b.rawLongs(DngFixture.TAG_PLANAR_CONFIG, DngFixture.TYPE_SHORT, 1)
        b.rawLongs(DngFixture.TAG_WHITE_LEVEL, DngFixture.TYPE_LONG, 65535)
        b.rawLongs(DngFixture.TAG_ROWS_PER_STRIP, DngFixture.TYPE_LONG, height.toLong())
        b.rawLongs(DngFixture.TAG_STRIP_OFFSETS, DngFixture.TYPE_LONG, b.ref(ref))
        b.rawLongs(DngFixture.TAG_STRIP_BYTE_COUNTS, DngFixture.TYPE_LONG, samples.size * 2L)

        val dng = b.build()
        val rows = collectRows(dng)
        assertEquals(height, rows.size)
        for (r in 0 until height) {
            val expected = ShortArray(width * 3) { c -> samples[r * width * 3 + c].toShort() }
            assertEquals(expected.toList(), rows[r].toList(), "fila $r")
        }
    }

    @Test
    fun `ActiveArea recorta las filas y columnas`() {
        val width = 6
        val height = 6
        val samples = IntArray(width * height) { it + 1 }
        val raw = ByteArray(width * height) { samples[it].toByte() }
        val dng = cfaDng(
            width = width, height = height, bits = 8, compression = 1,
            blobs = listOf(raw), activeArea = intArrayOf(1, 1, 5, 5)
        )
        val rows = collectRows(dng)
        assertEquals(4, rows.size) // filas 1..4
        for (r in 1 until 5) {
            val expected = ShortArray(4) { c -> samples[r * width + (c + 1)].toShort() }
            assertEquals(expected.toList(), rows[r - 1].toList(), "fila $r")
        }
    }

    @Test
    fun `raw en IFD0 tambien se lee`() {
        val width = 4
        val height = 2
        val samples = IntArray(width * height) { it + 9 }
        val raw = ByteArray(width * height) { samples[it].toByte() }
        val dng = cfaDng(width = width, height = height, bits = 8, compression = 1, blobs = listOf(raw), inSubIfd = false)
        assertNotNull(DngRaw.inspect(DngFixture.Bytes(dng)))
    }

    @Test
    fun `un TIFF CFA sin DNGVersion no es un DNG revelable`() {
        // Todo valido salvo el DNGVersion: la unica razon para rechazarlo es esa etiqueta.
        val width = 4
        val height = 4
        val raw = ByteArray(width * height) { 100 }
        val dng = cfaDng(
            width = width, height = height, bits = 8, compression = 1,
            blobs = listOf(raw), includeDngVersion = false
        )
        assertNull(DngRaw.inspect(DngFixture.Bytes(dng)))
    }

    @Test
    fun `inspect devuelve null para modos no soportados`() {
        fun inspectOf(dng: ByteArray) = DngRaw.inspect(DngFixture.Bytes(dng))

        // compresiones no soportadas
        for (comp in longArrayOf(34892, 52546, 8)) {
            assertNull(inspectOf(baseRaw(compression = comp)), "compresion $comp")
        }
        // fotometrico no CFA/LinearRaw
        assertNull(inspectOf(baseRaw(photometric = 2)), "fotometrico RGB")
        // planar 2
        assertNull(inspectOf(baseRaw(planar = 2)), "planar 2")
        // CFA con dos R
        assertNull(inspectOf(baseRaw(cfaPattern = intArrayOf(0, 0, 1, 2))), "dos R")
        // sin DNGVersion
        assertNull(inspectOf(baseRaw(includeDngVersion = false)), "sin DNGVersion")
        // sin AsShotNeutral
        assertNull(inspectOf(baseRaw(includeAsShotNeutral = false)), "sin AsShotNeutral")
        // offsets fuera del fichero
        assertNull(inspectOf(baseRaw(stripOffset = 1000000L)), "offset fuera")
    }

    /** Un raw minimo en IFD0 para probar los rechazos de inspect. */
    private fun baseRaw(
        compression: Long = 1,
        photometric: Long = DngFixture.PHOTO_CFA.toLong(),
        planar: Long = 1,
        cfaPattern: IntArray = intArrayOf(0, 1, 1, 2),
        includeDngVersion: Boolean = true,
        includeAsShotNeutral: Boolean = true,
        stripOffset: Long = 1000L
    ): ByteArray {
        val b = DngFixture.DngBuilder(true)
        if (includeDngVersion) b.ifd0Longs(DngFixture.TAG_DNG_VERSION, DngFixture.TYPE_BYTE, 1, 4, 0, 0)
        if (includeAsShotNeutral) {
            b.ifd0Bytes(DngFixture.TAG_AS_SHOT_NEUTRAL, DngFixture.TYPE_RATIONAL,
                DngFixture.encRational(true, 1, 1, 1, 1, 1, 1))
        }
        b.ifd0Bytes(DngFixture.TAG_COLOR_MATRIX1, DngFixture.TYPE_SRATIONAL,
            DngFixture.encSRational(true, *identitySr))
        b.rawInIfd0()
        b.rawLongs(DngFixture.TAG_IMAGE_WIDTH, DngFixture.TYPE_SHORT, 4)
        b.rawLongs(DngFixture.TAG_IMAGE_LENGTH, DngFixture.TYPE_SHORT, 4)
        b.rawLongs(DngFixture.TAG_BITS_PER_SAMPLE, DngFixture.TYPE_SHORT, 8)
        b.rawLongs(DngFixture.TAG_COMPRESSION, DngFixture.TYPE_SHORT, compression)
        b.rawLongs(DngFixture.TAG_PHOTOMETRIC, DngFixture.TYPE_SHORT, photometric)
        b.rawLongs(DngFixture.TAG_SAMPLES_PER_PIXEL, DngFixture.TYPE_SHORT, 1)
        b.rawLongs(DngFixture.TAG_PLANAR_CONFIG, DngFixture.TYPE_SHORT, planar)
        b.rawBytes(DngFixture.TAG_CFA_REPEAT_DIM, DngFixture.TYPE_SHORT, DngFixture.encShort(true, 2, 2))
        b.rawBytes(DngFixture.TAG_CFA_PATTERN, DngFixture.TYPE_BYTE, DngFixture.encByte(*cfaPattern))
        b.rawLongs(DngFixture.TAG_BLACK_LEVEL_REPEAT_DIM, DngFixture.TYPE_SHORT, 2, 2)
        b.rawLongs(DngFixture.TAG_WHITE_LEVEL, DngFixture.TYPE_SHORT, 255)
        b.rawLongs(DngFixture.TAG_ROWS_PER_STRIP, DngFixture.TYPE_LONG, 4)
        b.rawLongs(DngFixture.TAG_STRIP_OFFSETS, DngFixture.TYPE_LONG, stripOffset)
        b.rawLongs(DngFixture.TAG_STRIP_BYTE_COUNTS, DngFixture.TYPE_LONG, 16)
        return b.build()
    }

    @Test
    fun `un tile que no cabe en memoria no es un raw valido`() {
        fun inspect(tileWidth: Int, tileLength: Int) = DngRaw.inspect(
            DngFixture.Bytes(
                cfaDng(
                    width = 60000, height = 100, bits = 16, compression = 1, blobs = listOf(ByteArray(64)),
                    tiled = true, tileWidth = tileWidth, tileLength = tileLength
                )
            )
        )
        assertNull(inspect(60000, 50000))
        assertNull(inspect(Int.MAX_VALUE, 100))
        assertNotNull(inspect(60000, 100))
    }
}

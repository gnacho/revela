package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Revelado neutral: normalizacion, WB, GainMap, demosaicing, color y tono (#429). */
class DngDevelopTest {

    private val identitySr = intArrayOf(
        1, 1, 0, 1, 0, 1,
        0, 1, 1, 1, 0, 1,
        0, 1, 0, 1, 1, 1
    )

    // ForwardMatrix = sRGB -> XYZ D50, para que la matriz final sea la identidad.
    private val srgbToXyz = intArrayOf(
        4360747, 10000000, 3850649, 10000000, 1430804, 10000000,
        2225045, 10000000, 7168786, 10000000, 606169, 10000000,
        139322, 10000000, 971045, 10000000, 7141733, 10000000
    )

    private fun developDng(
        width: Int,
        height: Int,
        bits: Int,
        samples: IntArray,
        whiteLevel: Int,
        blackLevel: IntArray = intArrayOf(0, 0, 0, 0),
        asn: DoubleArray = doubleArrayOf(1.0, 1.0, 1.0),
        useForwardMatrix: Boolean = false,
        gainMap: ByteArray? = null,
        linearization: IntArray? = null,
        deltaH: IntArray? = null,
        deltaV: IntArray? = null,
        cfaPattern: IntArray = intArrayOf(0, 1, 1, 2),
        cm1: IntArray = identitySr,
        ill1: Int = 21,
        cm2: IntArray? = null,
        ill2: Int = 0
    ): ByteArray {
        val little = true
        val b = DngFixture.DngBuilder(little)
        val raw = if (bits == 8) ByteArray(samples.size) { samples[it].toByte() }
        else DngFixture.encShort(little, *samples)
        val ref = b.addData(raw)

        b.ifd0Longs(DngFixture.TAG_DNG_VERSION, DngFixture.TYPE_BYTE, 1, 4, 0, 0)
        val asnNumDen = LongArray(6)
        for (i in 0 until 3) {
            asnNumDen[i * 2] = Math.round(asn[i] * 1_000_000.0)
            asnNumDen[i * 2 + 1] = 1_000_000
        }
        b.ifd0Bytes(DngFixture.TAG_AS_SHOT_NEUTRAL, DngFixture.TYPE_RATIONAL,
            DngFixture.encRational(little, *asnNumDen))
        b.ifd0Bytes(DngFixture.TAG_COLOR_MATRIX1, DngFixture.TYPE_SRATIONAL,
            DngFixture.encSRational(little, *cm1))
        if (cm2 != null) {
            b.ifd0Bytes(DngFixture.TAG_COLOR_MATRIX2, DngFixture.TYPE_SRATIONAL,
                DngFixture.encSRational(little, *cm2))
            b.ifd0Longs(DngFixture.TAG_CAL_ILLUMINANT2, DngFixture.TYPE_SHORT, ill2.toLong())
        }
        if (useForwardMatrix) {
            b.ifd0Bytes(DngFixture.TAG_FORWARD_MATRIX1, DngFixture.TYPE_SRATIONAL,
                DngFixture.encSRational(little, *srgbToXyz))
        }
        b.ifd0Longs(DngFixture.TAG_CAL_ILLUMINANT1, DngFixture.TYPE_SHORT, ill1.toLong())
        b.ifd0Longs(DngFixture.TAG_SUB_IFDS, DngFixture.TYPE_LONG, b.subRef())

        b.rawLongs(DngFixture.TAG_IMAGE_WIDTH, DngFixture.TYPE_SHORT, width.toLong())
        b.rawLongs(DngFixture.TAG_IMAGE_LENGTH, DngFixture.TYPE_SHORT, height.toLong())
        b.rawLongs(DngFixture.TAG_BITS_PER_SAMPLE, DngFixture.TYPE_SHORT, bits.toLong())
        b.rawLongs(DngFixture.TAG_COMPRESSION, DngFixture.TYPE_SHORT, 1)
        b.rawLongs(DngFixture.TAG_PHOTOMETRIC, DngFixture.TYPE_SHORT, DngFixture.PHOTO_CFA.toLong())
        b.rawLongs(DngFixture.TAG_SAMPLES_PER_PIXEL, DngFixture.TYPE_SHORT, 1)
        b.rawLongs(DngFixture.TAG_PLANAR_CONFIG, DngFixture.TYPE_SHORT, 1)
        b.rawBytes(DngFixture.TAG_CFA_REPEAT_DIM, DngFixture.TYPE_SHORT, DngFixture.encShort(little, 2, 2))
        b.rawBytes(DngFixture.TAG_CFA_PATTERN, DngFixture.TYPE_BYTE, DngFixture.encByte(*cfaPattern))
        b.rawBytes(DngFixture.TAG_CFA_PLANE_COLOR, DngFixture.TYPE_BYTE, DngFixture.encByte(0, 1, 2))
        val repeat = if (blackLevel.size == 1) intArrayOf(1, 1) else intArrayOf(2, 2)
        b.rawBytes(DngFixture.TAG_BLACK_LEVEL_REPEAT_DIM, DngFixture.TYPE_SHORT, DngFixture.encShort(little, *repeat))
        b.rawBytes(DngFixture.TAG_BLACK_LEVEL, DngFixture.TYPE_SHORT, DngFixture.encShort(little, *blackLevel))
        if (deltaH != null) {
            b.rawBytes(DngFixture.TAG_BLACK_LEVEL_DELTA_H, DngFixture.TYPE_SRATIONAL,
                DngFixture.encSRational(little, *deltaH.flatMap { listOf(it, 1) }.toIntArray()))
        }
        if (deltaV != null) {
            b.rawBytes(DngFixture.TAG_BLACK_LEVEL_DELTA_V, DngFixture.TYPE_SRATIONAL,
                DngFixture.encSRational(little, *deltaV.flatMap { listOf(it, 1) }.toIntArray()))
        }
        if (linearization != null) {
            b.rawBytes(DngFixture.TAG_LINEARIZATION_TABLE, DngFixture.TYPE_SHORT,
                DngFixture.encShort(little, *linearization))
        }
        b.rawLongs(DngFixture.TAG_WHITE_LEVEL, DngFixture.TYPE_LONG, whiteLevel.toLong())
        if (gainMap != null) b.rawBytes(DngFixture.TAG_OPCODE_LIST2, DngFixture.TYPE_UNDEFINED, gainMap)
        b.rawLongs(DngFixture.TAG_ROWS_PER_STRIP, DngFixture.TYPE_LONG, height.toLong())
        b.rawLongs(DngFixture.TAG_STRIP_OFFSETS, DngFixture.TYPE_LONG, b.ref(ref))
        b.rawLongs(DngFixture.TAG_STRIP_BYTE_COUNTS, DngFixture.TYPE_LONG, raw.size.toLong())
        return b.build()
    }

    private fun developToArgb(dng: ByteArray, half: Boolean, reference: Boolean): List<IntArray> {
        val src = DngFixture.Bytes(dng)
        val info = DngRaw.inspect(src)!!
        val rows = mutableListOf<IntArray>()
        val ok = DngDevelop.developReference(src, info, half, reference, { _, argb -> rows += argb.copyOf() }, null)
        assertTrue(ok)
        return rows
    }

    private fun developWithHook(dng: ByteArray, half: Boolean, reference: Boolean): List<FloatArray> {
        val src = DngFixture.Bytes(dng)
        val info = DngRaw.inspect(src)!!
        val rows = mutableListOf<FloatArray>()
        val hook = object : DngDevelop.LinearHook {
            override fun apply(rgb: FloatArray, pixels: Int) {
                rows += rgb.copyOf()
            }
        }
        val ok = DngDevelop.developReference(src, info, half, reference, { _, _ -> }, hook)
        assertTrue(ok)
        return rows
    }

    @Test
    fun `McCamy da la temperatura de A y D65`() {
        assertEquals(2856.0, DngDevelop.cct(0.4476, 0.4074), 5.0)
        assertEquals(6504.0, DngDevelop.cct(0.3127, 0.3290), 5.0)
    }

    @Test
    fun `multiplicadores de balance de blancos`() {
        val m = DngDevelop.wbMultipliers(doubleArrayOf(0.5, 1.0, 2.0 / 3.0))
        assertEquals(2.0, m[0], 1e-6)
        assertEquals(1.0, m[1], 1e-6)
        assertEquals(1.5, m[2], 1e-6)
    }

    @Test
    fun `media asigna RGB para las cuatro fases CFA`() {
        val phases = listOf(
            intArrayOf(0, 1, 1, 2),
            intArrayOf(1, 0, 2, 1),
            intArrayOf(1, 2, 0, 1),
            intArrayOf(2, 1, 1, 0)
        )
        for (phase in phases) {
            val width = 4
            val height = 4
            val samples = IntArray(width * height)
            for (r in 0 until height) for (c in 0 until width) {
                val color = phase[(r % 2) * 2 + (c % 2)]
                samples[r * width + c] = intArrayOf(200, 100, 50)[color]
            }
            val dng = developDng(width, height, 8, samples, whiteLevel = 255, useForwardMatrix = true, cfaPattern = phase)
            val rows = developWithHook(dng, half = true, reference = true)
            assertEquals(2, rows.size, "fase ${phase.toList()}")
            for (row in rows) {
                for (p in 0 until 2) {
                    assertEquals(200.0 / 255.0, row[p * 3].toDouble(), 1e-3, "R fase ${phase.toList()}")
                    assertEquals(100.0 / 255.0, row[p * 3 + 1].toDouble(), 1e-3, "G fase ${phase.toList()}")
                    assertEquals(50.0 / 255.0, row[p * 3 + 2].toDouble(), 1e-3, "B fase ${phase.toList()}")
                }
            }
        }
    }

    @Test
    fun `modo referencia sin curva de tono y modo normal con ella`() {
        val width = 4
        val height = 4
        val flat = IntArray(width * height) { 46 }
        val dng = developDng(width, height, 8, flat, whiteLevel = 255, useForwardMatrix = true)
        val lin = 46.0 / 255.0
        val ref = developToArgb(dng, half = true, reference = true)[0][0]
        val normal = developToArgb(dng, half = true, reference = false)[0][0]
        assertEquals(DngDevelop.srgb(lin) * 255.0, ((ref shr 8) and 0xFF).toDouble(), 1.0)
        assertEquals(DngDevelop.srgb(ToneCurve.apply(lin)) * 255.0, ((normal shr 8) and 0xFF).toDouble(), 1.0)
    }

    @Test
    fun `MHC reproduce campo plano y rampa`() {
        val width = 16
        val height = 16
        val flat = IntArray(width * height) { 128 }
        val flatDng = developDng(width, height, 8, flat, whiteLevel = 255, useForwardMatrix = true)
        val flatRows = developWithHook(flatDng, half = false, reference = true)
        assertEquals(height, flatRows.size)
        for (row in flatRows) {
            for (p in 0 until width) {
                assertEquals(128.0 / 255.0, row[p * 3].toDouble(), 1e-4)
                assertEquals(128.0 / 255.0, row[p * 3 + 1].toDouble(), 1e-4)
                assertEquals(128.0 / 255.0, row[p * 3 + 2].toDouble(), 1e-4)
            }
        }
        val ramp = IntArray(width * height) { i -> (i % width) * 10 + 20 }
        val rampDng = developDng(width, height, 8, ramp, whiteLevel = 255, useForwardMatrix = true)
        val rampRows = developWithHook(rampDng, half = false, reference = true)
        // Interior: el borde de 2 pixeles usa espejado y no reproduce la rampa exacta.
        for (r in 2 until height - 2) {
            for (c in 2 until width - 2) {
                val expected = (c * 10 + 20) / 255.0
                assertEquals(expected, rampRows[r][c * 3].toDouble(), 1e-4, "R ($r,$c)")
                assertEquals(expected, rampRows[r][c * 3 + 1].toDouble(), 1e-4, "G ($r,$c)")
                assertEquals(expected, rampRows[r][c * 3 + 2].toDouble(), 1e-4, "B ($r,$c)")
            }
        }
    }

    @Test
    fun `campo neutro da RGB iguales en ambos caminos`() {
        for (useFM in listOf(false, true)) {
            val width = 8
            val height = 8
            val samples = IntArray(width * height) { 100 }
            val dng = developDng(width, height, 8, samples, whiteLevel = 255, useForwardMatrix = useFM)
            val rows = developToArgb(dng, half = false, reference = true)
            for (row in rows) {
                for (p in 0 until width) {
                    val r = (row[p] shr 16) and 0xFF
                    val g = (row[p] shr 8) and 0xFF
                    val b = row[p] and 0xFF
                    assertEquals(r, g, "R==G usoFM=$useFM")
                    assertEquals(g, b, "G==B usoFM=$useFM")
                }
            }
        }
    }

    @Test
    fun `hook nulo equivale a hook que no hace nada`() {
        val width = 8
        val height = 8
        val samples = IntArray(width * height) { (it * 31) % 200 }
        val dng = developDng(width, height, 8, samples, whiteLevel = 255, useForwardMatrix = true)
        val a = developToArgb(dng, half = false, reference = true)
        val src = DngFixture.Bytes(dng)
        val info = DngRaw.inspect(src)!!
        val b = mutableListOf<IntArray>()
        val hook = object : DngDevelop.LinearHook {
            override fun apply(rgb: FloatArray, pixels: Int) {}
        }
        DngDevelop.developReference(src, info, false, true, { _, argb -> b += argb.copyOf() }, hook)
        assertEquals(a.size, b.size)
        for (i in a.indices) assertEquals(a[i].toList(), b[i].toList(), "fila $i")
    }

    @Test
    fun `GainMap recorta el destello a blanco neutro`() {
        val width = 4
        val height = 4
        val samples = IntArray(width * height) { 900 }
        val gain = DngFixture.gainMapOpcode(0, 0, height, width, gains = floatArrayOf(2.0f))
        val dng = developDng(
            width, height, 16, samples, whiteLevel = 1000,
            asn = doubleArrayOf(0.5, 1.0, 1.0), useForwardMatrix = true, gainMap = gain
        )
        val rows = developToArgb(dng, half = false, reference = false)
        for (row in rows) {
            for (p in 0 until width) {
                val r = (row[p] shr 16) and 0xFF
                val g = (row[p] shr 8) and 0xFF
                val b = row[p] and 0xFF
                assertTrue(r >= 250 && g >= 250 && b >= 250, "blanco ($r,$g,$b)")
                assertEquals(r, g)
                assertEquals(g, b)
            }
        }
    }

    @Test
    fun `dimensiones full y half`() {
        val width = 8
        val height = 6
        val samples = IntArray(width * height) { it }
        val dng = developDng(width, height, 8, samples, whiteLevel = 255, useForwardMatrix = true)
        val full = developToArgb(dng, half = false, reference = true)
        assertEquals(height, full.size)
        assertEquals(width, full[0].size)
        val half = developToArgb(dng, half = true, reference = true)
        assertEquals(height / 2, half.size)
        assertEquals(width / 2, half[0].size)
    }

    @Test
    fun `normalizacion con black level por celda`() {
        val width = 4
        val height = 4
        val white = 1000
        val black = intArrayOf(100, 200, 300, 400)
        val samples = IntArray(width * height) { 800 }
        val dng = developDng(width, height, 16, samples, whiteLevel = white, blackLevel = black, useForwardMatrix = true)
        val rows = developWithHook(dng, half = true, reference = true)
        // media 2x2: R = celda (0,0), G = media de (0,1) y (1,0), B = celda (1,1)
        val r = (800.0 - 100.0) / (white - 100)
        val g0 = (800.0 - 200.0) / (white - 200)
        val g1 = (800.0 - 300.0) / (white - 300)
        val b = (800.0 - 400.0) / (white - 400)
        for (row in rows) {
            for (p in 0 until 2) {
                assertEquals(r, row[p * 3].toDouble(), 1e-4, "R")
                assertEquals((g0 + g1) / 2.0, row[p * 3 + 1].toDouble(), 1e-4, "G")
                assertEquals(b, row[p * 3 + 2].toDouble(), 1e-4, "B")
            }
        }
    }

    @Test
    fun `normalizacion con linearization table`() {
        val width = 4
        val height = 4
        val white = 1000
        val samples = IntArray(width * height) { 300 }
        // lin(300) = 500
        val table = IntArray(301) { if (it == 300) 500 else 0 }
        val dng = developDng(
            width, height, 16, samples, whiteLevel = white,
            blackLevel = intArrayOf(100), linearization = table, useForwardMatrix = true
        )
        val rows = developWithHook(dng, half = true, reference = true)
        val expected = (500.0 - 100.0) / (white - 100)
        for (row in rows) {
            for (p in 0 until 2) {
                assertEquals(expected, row[p * 3].toDouble(), 1e-4)
                assertEquals(expected, row[p * 3 + 1].toDouble(), 1e-4)
                assertEquals(expected, row[p * 3 + 2].toDouble(), 1e-4)
            }
        }
    }

    @Test
    fun `linearization table recorta al ultimo valor fuera de rango`() {
        val width = 4
        val height = 4
        val white = 1000
        // Tabla corta (indices 0..2): un indice mayor o igual al tamano usa el ultimo.
        val table = intArrayOf(100, 200, 777)
        val samples = IntArray(width * height) { 5 } // 5 >= table.size -> table[2] = 777
        val dng = developDng(
            width, height, 16, samples, whiteLevel = white,
            blackLevel = intArrayOf(0), linearization = table, useForwardMatrix = true
        )
        val rows = developWithHook(dng, half = true, reference = true)
        val expected = 777.0 / white
        for (row in rows) {
            for (p in 0 until 2) {
                assertEquals(expected, row[p * 3].toDouble(), 1e-4)
                assertEquals(expected, row[p * 3 + 1].toDouble(), 1e-4)
                assertEquals(expected, row[p * 3 + 2].toDouble(), 1e-4)
            }
        }
    }

    @Test
    fun `GainMap se aplica antes del recorte`() {
        val width = 4
        val height = 4
        val samples = IntArray(width * height) { 900 }
        val gain = DngFixture.gainMapOpcode(0, 0, height, width, gains = floatArrayOf(2.0f))
        val dng = developDng(
            width, height, 16, samples, whiteLevel = 1000,
            asn = doubleArrayOf(1.0, 1.0, 1.0), useForwardMatrix = true, gainMap = gain
        )
        val rows = developWithHook(dng, half = true, reference = false)
        // 0.9 * ganancia 2 = 1.8, recortado a 1.0 (ganancia antes del recorte).
        // Si la ganancia se aplicara despues del recorte, aqui daria 1.8 sin recortar.
        for (row in rows) {
            for (p in 0 until 2) {
                assertEquals(1.0, row[p * 3].toDouble(), 1e-6)
                assertEquals(1.0, row[p * 3 + 1].toDouble(), 1e-6)
                assertEquals(1.0, row[p * 3 + 2].toDouble(), 1e-6)
            }
        }
    }

    @Test
    fun `resaltados por encima del blanco se recortan a uno`() {
        val width = 4
        val height = 4
        val samples = IntArray(width * height) { 1200 }
        val dng = developDng(width, height, 16, samples, whiteLevel = 1000, useForwardMatrix = true)
        val rows = developWithHook(dng, half = true, reference = true)
        // (1200 - 0) / (1000 - 0) = 1.2, recortado a 1.0 en la normalizacion.
        for (row in rows) {
            for (p in 0 until 2) {
                assertEquals(1.0, row[p * 3].toDouble(), 1e-6)
                assertEquals(1.0, row[p * 3 + 1].toDouble(), 1e-6)
                assertEquals(1.0, row[p * 3 + 2].toDouble(), 1e-6)
            }
        }
    }

    @Test
    fun `normalizacion aplica BlackLevelDeltaV`() {
        val width = 4
        val height = 4
        val white = 1000
        val samples = IntArray(width * height) { 600 }
        // 100 extra de negro por fila en todas las filas.
        val deltaV = IntArray(height) { 100 }
        val dng = developDng(
            width, height, 16, samples, whiteLevel = white,
            blackLevel = intArrayOf(100), deltaV = deltaV, useForwardMatrix = true
        )
        val rows = developWithHook(dng, half = true, reference = true)
        // negro = 100 + 100 = 200 -> (600 - 200) / (1000 - 200) = 0.5.
        val expected = (600.0 - 200.0) / (white - 200.0)
        for (row in rows) {
            for (p in 0 until 2) {
                assertEquals(expected, row[p * 3].toDouble(), 1e-4)
                assertEquals(expected, row[p * 3 + 1].toDouble(), 1e-4)
                assertEquals(expected, row[p * 3 + 2].toDouble(), 1e-4)
            }
        }
    }

    @Test
    fun `peso de interpolacion entre iluminantes`() {
        val t1 = 2856.0 // tungsteno
        val t2 = 6504.0 // D65
        assertEquals(1.0, DngDevelop.weight(t1, t1, t2), 1e-9)
        assertEquals(0.0, DngDevelop.weight(t2, t1, t2), 1e-9)
        val tMid = 2.0 / (1.0 / t1 + 1.0 / t2)
        assertEquals(0.5, DngDevelop.weight(tMid, t1, t2), 1e-9)
        // Fuera del rango se recorta a [0,1].
        assertEquals(1.0, DngDevelop.weight(2000.0, t1, t2), 1e-9)
        assertEquals(0.0, DngDevelop.weight(10000.0, t1, t2), 1e-9)
    }

    @Test
    fun `una escena D65 usa la matriz calibrada en D65 aunque haya otra de tungsteno`() {
        // #431: el peso de la matriz 1 se aplicaba a la matriz 2. Con la matriz D65 como
        // identidad y el neutro de D65, el resultado debe ser el de la matriz D65 sola, sea
        // cual sea el orden de las dos matrices en el fichero.
        val tungsten = intArrayOf(
            15, 10, -3, 10, -2, 10,
            -2, 10, 12, 10, 0, 1,
            1, 10, -4, 10, 13, 10
        )
        val asn = doubleArrayOf(0.95047, 1.0, 1.08883)
        val flat = IntArray(16) { 100 }
        fun matrices(dng: ByteArray) =
            DngDevelop.colorMatrices(DngRaw.inspect(DngFixture.Bytes(dng))!!)!!.matrix
        val solo = matrices(developDng(4, 4, 8, flat, 255, asn = asn))
        val aPrimero = matrices(developDng(4, 4, 8, flat, 255, asn = asn,
            cm1 = tungsten, ill1 = 17, cm2 = identitySr, ill2 = 21))
        val d65Primero = matrices(developDng(4, 4, 8, flat, 255, asn = asn,
            cm1 = identitySr, ill1 = 21, cm2 = tungsten, ill2 = 17))
        for (i in 0 until 9) {
            assertEquals(solo[i], aPrimero[i], 1e-3, "A primero, elemento $i")
            assertEquals(solo[i], d65Primero[i], 1e-3, "D65 primero, elemento $i")
        }
    }

    @Test
    fun `multiplicadores de balance de blancos normalizados por el minimo`() {
        // Con todos los componentes < 1, el minimo de (1/asn) es 2, no 1.
        val m = DngDevelop.wbMultipliers(doubleArrayOf(0.5, 0.25, 0.5))
        assertEquals(1.0, m[0], 1e-6)
        assertEquals(2.0, m[1], 1e-6)
        assertEquals(1.0, m[2], 1e-6)
    }

    @Test
    fun `segmento lineal de la gamma sRGB`() {
        val dark = 0.001
        assertEquals(12.92 * dark, DngDevelop.srgb(dark), 1e-9)
        assertEquals(12.92 * 0.0031308, DngDevelop.srgb(0.0031308), 1e-6)
        // Tramo no lineal.
        val expected = 1.055 * Math.pow(0.5, 1.0 / 2.4) - 0.055
        assertEquals(expected, DngDevelop.srgb(0.5), 1e-6)
    }
}

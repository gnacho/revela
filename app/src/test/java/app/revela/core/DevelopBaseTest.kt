package app.revela.core

import app.revela.render.DevelopBase
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** El cache de Revelar repite la cola por pixel igual que el revelado directo (#429). */
class DevelopBaseTest {

    private val identitySr = intArrayOf(
        1, 1, 0, 1, 0, 1,
        0, 1, 1, 1, 0, 1,
        0, 1, 0, 1, 1, 1
    )

    private val srgbToXyz = intArrayOf(
        4360747, 10000000, 3850649, 10000000, 1430804, 10000000,
        2225045, 10000000, 7168786, 10000000, 606169, 10000000,
        139322, 10000000, 971045, 10000000, 7141733, 10000000
    )

    /** DNG CFA de 8 bits con color identidad: el revelado es el raw normalizado, sin tinte. */
    private fun dng(width: Int, height: Int): ByteArray {
        val little = true
        val samples = IntArray(width * height) { i -> (i * 7) % 220 + 20 }
        val raw = ByteArray(samples.size) { samples[it].toByte() }
        val b = DngFixture.DngBuilder(little)
        val ref = b.addData(raw)

        b.ifd0Longs(DngFixture.TAG_DNG_VERSION, DngFixture.TYPE_BYTE, 1, 4, 0, 0)
        val asnNumDen = LongArray(6) { i ->
            if (i % 2 == 0) 1_000_000 else 1_000_000
        }
        b.ifd0Bytes(DngFixture.TAG_AS_SHOT_NEUTRAL, DngFixture.TYPE_RATIONAL,
            DngFixture.encRational(little, *asnNumDen))
        b.ifd0Bytes(DngFixture.TAG_COLOR_MATRIX1, DngFixture.TYPE_SRATIONAL,
            DngFixture.encSRational(little, *identitySr))
        b.ifd0Bytes(DngFixture.TAG_FORWARD_MATRIX1, DngFixture.TYPE_SRATIONAL,
            DngFixture.encSRational(little, *srgbToXyz))
        b.ifd0Longs(DngFixture.TAG_CAL_ILLUMINANT1, DngFixture.TYPE_SHORT, 21)
        b.ifd0Longs(DngFixture.TAG_SUB_IFDS, DngFixture.TYPE_LONG, b.subRef())

        b.rawLongs(DngFixture.TAG_IMAGE_WIDTH, DngFixture.TYPE_SHORT, width.toLong())
        b.rawLongs(DngFixture.TAG_IMAGE_LENGTH, DngFixture.TYPE_SHORT, height.toLong())
        b.rawLongs(DngFixture.TAG_BITS_PER_SAMPLE, DngFixture.TYPE_SHORT, 8)
        b.rawLongs(DngFixture.TAG_COMPRESSION, DngFixture.TYPE_SHORT, 1)
        b.rawLongs(DngFixture.TAG_PHOTOMETRIC, DngFixture.TYPE_SHORT, DngFixture.PHOTO_CFA.toLong())
        b.rawLongs(DngFixture.TAG_SAMPLES_PER_PIXEL, DngFixture.TYPE_SHORT, 1)
        b.rawLongs(DngFixture.TAG_PLANAR_CONFIG, DngFixture.TYPE_SHORT, 1)
        b.rawBytes(DngFixture.TAG_CFA_REPEAT_DIM, DngFixture.TYPE_SHORT, DngFixture.encShort(little, 2, 2))
        b.rawBytes(DngFixture.TAG_CFA_PATTERN, DngFixture.TYPE_BYTE, DngFixture.encByte(0, 1, 1, 2))
        b.rawBytes(DngFixture.TAG_CFA_PLANE_COLOR, DngFixture.TYPE_BYTE, DngFixture.encByte(0, 1, 2))
        b.rawLongs(DngFixture.TAG_BLACK_LEVEL, DngFixture.TYPE_SHORT, 0, 0, 0, 0)
        b.rawLongs(DngFixture.TAG_WHITE_LEVEL, DngFixture.TYPE_LONG, 255)
        b.rawLongs(DngFixture.TAG_ROWS_PER_STRIP, DngFixture.TYPE_LONG, height.toLong())
        b.rawLongs(DngFixture.TAG_STRIP_OFFSETS, DngFixture.TYPE_LONG, b.ref(ref))
        b.rawLongs(DngFixture.TAG_STRIP_BYTE_COUNTS, DngFixture.TYPE_LONG, raw.size.toLong())
        return b.build()
    }

    private fun developHalf(bytes: ByteArray, hook: DngDevelop.LinearHook? = null): IntArray {
        val src = DngFixture.Bytes(bytes)
        val info = DngRaw.inspect(src)!!
        val w = info.cropWidth / 2
        val h = info.cropHeight / 2
        val out = IntArray(w * h)
        var y = 0
        val ok = DngDevelop.develop(src, info, half = true, { _, argb ->
            System.arraycopy(argb, 0, out, y * w, w)
            y++
        }, hook)
        assertTrue(ok)
        return out
    }

    @Test
    fun `la base neutra es el revelado de la fase 1 pixel a pixel`() {
        val bytes = dng(32, 32)
        val info = DngRaw.inspect(DngFixture.Bytes(bytes))!!
        val db = DevelopBase(info) { DngFixture.Bytes(bytes) }
        runBlocking { db.prepare() }
        assertTrue(db.ready)
        val base = db.base(Edit.Develop())!!
        assertContentEquals(developHalf(bytes), base.pixels)
    }

    @Test
    fun `repetir el enganche sobre el cache iguala el revelado directo`() {
        val bytes = dng(32, 32)
        val info = DngRaw.inspect(DngFixture.Bytes(bytes))!!
        val db = DevelopBase(info) { DngFixture.Bytes(bytes) }
        runBlocking { db.prepare() }
        val dev = Edit.Develop(exposure = 0.6f, shadows = 0.4f, contrast = 0.3f)
        val hook = DevelopControls.hookFor(dev, DngDevelop.headroom(info).toFloat())
        val base = db.base(dev)!!
        assertContentEquals(developHalf(bytes, hook), base.pixels)
    }

    @Test
    fun `el cache se reduce al lado maximo`() {
        val bytes = dng(32, 32)
        val info = DngRaw.inspect(DngFixture.Bytes(bytes))!!
        val db = DevelopBase(info, maxSide = 8) { DngFixture.Bytes(bytes) }
        runBlocking { db.prepare() }
        val base = db.base(Edit.Develop())!!
        assertEquals(8, base.width, "mitad 16x16 reducida a 8")
        assertEquals(8, base.height)
    }

    @Test
    fun `FramePipeline con Develop de estructura cero pinta lo mismo`() {
        val w = 16
        val h = 12
        val basePx = IntArray(w * h) { i ->
            val x = i % w
            val y = i / w
            (0xFF shl 24) or ((40 + x * 12) shl 16) or ((60 + y * 14) shl 8) or (200 - x * 6)
        }
        val con = basePx.copyOf()
        val stack = EditStack()
        stack.apply(Edit.Develop())
        FramePipeline.apply(con, w, h, stack)
        val sin = basePx.copyOf()
        FramePipeline.apply(sin, w, h, EditStack())
        assertContentEquals(sin, con)
    }
}

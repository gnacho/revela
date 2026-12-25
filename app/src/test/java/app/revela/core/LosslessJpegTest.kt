package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.random.Random

/** Decodificador JPEG sin perdida: viaje de ida y vuelta y rechazos (#429). */
class LosslessJpegTest {

    private fun decode(bytes: ByteArray, out: (line: Int, samples: IntArray) -> Unit) {
        LosslessJpeg.decode(DngFixture.Bytes(bytes), 0, bytes.size.toLong(), out)
    }

    @Test
    fun `viaje de ida y vuelta exacto para predictores y precisiones`() {
        val rnd = Random(42)
        for (predictor in 1..7) {
            for (nf in 1..2) {
                for (precision in intArrayOf(8, 12, 14, 16)) {
                    val x = 8
                    val y = 6
                    val max = (1 shl precision) - 1
                    val samples = IntArray(y * x * nf)
                    for (c in 0 until nf) {
                        var v = rnd.nextInt(max + 1)
                        for (line in 0 until y) {
                            for (mcu in 0 until x) {
                                samples[(line * x + mcu) * nf + c] = v
                                v = (v + rnd.nextInt(5) - 2).coerceIn(0, max)
                            }
                        }
                    }
                    val jpeg = DngFixture.encodeLosslessJpeg(samples, precision, x, y, nf, predictor)
                    val out = IntArray(samples.size)
                    var line = 0
                    decode(jpeg) { _, s ->
                        System.arraycopy(s, 0, out, line * x * nf, x * nf)
                        line++
                    }
                    assertEquals(
                        samples.toList(), out.toList(),
                        "predictor $predictor nf $nf precision $precision"
                    )
                }
            }
        }
    }

    @Test
    fun `una diferencia de magnitud 32768 se conserva`() {
        // Segunda muestra con diferencia de -32768 (equivale a +32768 modulo 2^16).
        val samples = intArrayOf(32768, 0)
        val jpeg = DngFixture.encodeLosslessJpeg(samples, 16, 2, 1, 1, 1)
        val out = IntArray(2)
        decode(jpeg) { _, s ->
            out[0] = s[0]
            out[1] = s[1]
        }
        assertEquals(listOf(32768, 0), out.toList())
    }

    @Test
    fun `datos truncados no decodable`() {
        val samples = IntArray(64) { it * 300 }
        val jpeg = DngFixture.encodeLosslessJpeg(samples, 16, 8, 8, 1, 1)
        val half = jpeg.copyOf(jpeg.size / 2)
        assertFailsWith<LosslessJpeg.NotDecodable> {
            decode(half) { _, _ -> }
        }
    }

    @Test
    fun `DRI con intervalo se rechaza`() {
        assertFailsWith<LosslessJpeg.NotDecodable> {
            decode(header(dri = 1)) { _, _ -> }
        }
    }

    @Test
    fun `Al distinto de cero se rechaza`() {
        assertFailsWith<LosslessJpeg.NotDecodable> {
            decode(header(al = 1)) { _, _ -> }
        }
    }

    @Test
    fun `SOF no soportado se rechaza`() {
        assertFailsWith<LosslessJpeg.NotDecodable> {
            decode(header(sofMarker = 0xC0)) { _, _ -> }
        }
    }

    /** Cabecera minima: SOI, SOF3 (P8, 1x2), DRI opcional, SOS. Sin entropia. */
    private fun header(sofMarker: Int = 0xC3, dri: Int? = null, al: Int = 0): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        fun seg(marker: Int, payload: ByteArray) {
            out.write(0xFF)
            out.write(marker)
            out.write((payload.size + 2) shr 8)
            out.write((payload.size + 2) and 0xFF)
            out.write(payload)
        }
        out.write(0xFF)
        out.write(0xD8)
        seg(sofMarker, byteArrayOf(8, 0, 1, 0, 2, 1, 1, 0x11, 0))
        if (dri != null) {
            seg(0xDD, byteArrayOf((dri shr 8).toByte(), (dri and 0xFF).toByte()))
        }
        seg(0xDA, byteArrayOf(1, 1, 0, 1, 0, al.toByte()))
        return out.toByteArray()
    }
}

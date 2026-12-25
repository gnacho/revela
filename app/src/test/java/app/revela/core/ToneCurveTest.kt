package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ToneCurveTest {

    @Test
    fun `extremos fijos y valores fuera de rango acotados`() {
        assertEquals(0.0, ToneCurve.apply(0.0), 1e-12)
        assertEquals(1.0, ToneCurve.apply(1.0), 1e-12)
        assertEquals(0.0, ToneCurve.apply(-0.5), 1e-12)
        assertEquals(1.0, ToneCurve.apply(3.0), 1e-12)
    }

    @Test
    fun `pasa exactamente por los nudos medidos`() {
        assertEquals(0.0504, ToneCurve.apply(0.04), 1e-9)
        assertEquals(0.1396, ToneCurve.apply(0.08), 1e-9)
        assertEquals(0.3066, ToneCurve.apply(0.15), 1e-9)
        assertEquals(0.5604, ToneCurve.apply(0.29), 1e-9)
    }

    @Test
    fun `monotona creciente en todo el rango`() {
        var prev = -1.0
        for (i in 0..20000) {
            val y = ToneCurve.apply(i / 20000.0)
            assertTrue(y >= prev, "baja en ${i / 20000.0}")
            prev = y
        }
    }

    @Test
    fun `hunde las sombras profundas y levanta los medios`() {
        assertTrue(ToneCurve.apply(0.004) < 0.004)
        val gris = ToneCurve.apply(0.18)
        assertTrue(gris > 0.34 && gris < 0.40, "gris medio $gris")
    }

    @Test
    fun `la LUT de salida aplica la curva salvo en modo referencia`() {
        val conCurva = DngDevelop.buildLut(1.0)
        val sinCurva = DngDevelop.buildLut(1.0, tone = false)
        val i = (0.18 * 16383).toInt()
        assertEquals(DngDevelop.srgb(0.18) * 255, sinCurva[i].toDouble(), 1.0)
        assertEquals(DngDevelop.srgb(ToneCurve.apply(0.18)) * 255, conCurva[i].toDouble(), 1.0)
    }
}

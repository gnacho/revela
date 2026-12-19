package app.revela.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SampleSizeTest {

    @Test
    fun imagenMasPequenaQueElLimiteNoSeSubmuestrea() {
        assertEquals(1, SampleSize.forMaxSide(1000, 4096))
        assertEquals(1, SampleSize.forMaxSide(4096, 4096))
    }

    @Test
    fun elLadoMayorNuncaSupera4096() {
        val maxSide = 4096
        for (src in listOf(4097, 6000, 8000, 8192, 12000, 20000)) {
            val sample = SampleSize.forMaxSide(src, maxSide)
            val side = SampleSize.resultingSide(src, sample)
            assertTrue("src=$src sample=$sample side=$side", side <= maxSide)
        }
    }

    /** La regresion concreta: 8000 px con tope 4096 debe bajar a 4000, no quedarse en 8000. */
    @Test
    fun ochoMilPixelesSeSubmuestreanALaMitad() {
        val sample = SampleSize.forMaxSide(8000, 4096)
        assertEquals(2, sample)
        assertEquals(4000, SampleSize.resultingSide(8000, sample))
    }

    @Test
    fun seUsaLaMenorPotenciaDeDosQueCumple() {
        // 8192 / 2 = 4096 cabe justo; no hace falta 4
        assertEquals(2, SampleSize.forMaxSide(8192, 4096))
        // 8194 / 2 = 4097 se pasa por uno, hace falta 4
        assertEquals(4, SampleSize.forMaxSide(8194, 4096))
    }

    @Test
    fun siempreEsPotenciaDeDos() {
        for (src in 1..20000 step 137) {
            val s = SampleSize.forMaxSide(src, 1440)
            assertEquals("src=$src sample=$s", 0, s and (s - 1))
        }
    }

    @Test
    fun limiteCeroSignificaSinLimite() {
        assertEquals(1, SampleSize.forMaxSide(20000, 0))
        assertEquals(1, SampleSize.forMaxSide(20000, -1))
    }

    @Test
    fun laEstimacionDeMemoriaCaeConElCuadradoDelMuestreo() {
        val full = SampleSize.estimatedBytes(8000, 6000, 1)
        assertEquals(192_000_000L, full)
        assertEquals(48_000_000L, SampleSize.estimatedBytes(8000, 6000, 2))
        assertEquals(12_000_000L, SampleSize.estimatedBytes(8000, 6000, 4))
    }
}

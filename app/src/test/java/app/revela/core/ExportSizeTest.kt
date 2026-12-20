package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** El tamano del fichero exportado (#160). */
class ExportSizeTest {

    @Test
    fun deFabricaNoSeRecorta() {
        assertEquals(
            ExportSize.ORIGINAL,
            ExportSize.DEFAULT,
            "exportar tiene que sacar la foto entera mientras nadie elija un tope"
        )
        val (w, h) = ExportSize.fit(6000, 4000, ExportSize.DEFAULT)
        assertEquals(6000, w, "sin tope, el ancho es el de la foto")
        assertEquals(4000, h, "sin tope, el alto es el de la foto")
    }

    @Test
    fun elTopeSeRespetaExacto() {
        // Era el bug: 6000 px con techo 4096 salia a 3000 porque inSampleSize solo da
        // potencias de dos. El lado mayor tiene que acabar EN el tope.
        val (w, h) = ExportSize.fit(6000, 4000, 4096)
        assertEquals(4096, w, "el lado mayor acaba en el tope, no en la potencia de dos de debajo")
        assertEquals(2731, h, "el lado menor sigue la misma escala")
        assertTrue(w > 3000, "4096 no puede acabar siendo 3000")
    }

    @Test
    fun unaFotoMasPequenaQueElTopeNoSeAgranda() {
        assertEquals(800 to 600, ExportSize.fit(800, 600, 4096), "topar no es escalar hacia arriba")
    }

    @Test
    fun elRetratoTopaPorSuLadoLargo() {
        val (w, h) = ExportSize.fit(3000, 6000, 2048)
        assertEquals(2048, h, "en vertical el tope lo marca el alto")
        assertEquals(1024, w, "y el ancho baja en la misma proporcion")
    }

    @Test
    fun unAjusteDesconocidoCaeAlDeFabrica() {
        assertEquals(ExportSize.DEFAULT, ExportSize.sanitise(1234), "un valor fuera de la lista no recorta")
        assertEquals(4096, ExportSize.sanitise(4096), "los de la lista se respetan")
        assertTrue(ExportSize.ORIGINAL in ExportSize.OPTIONS, "'Original' tiene que poder elegirse")
    }

    @Test
    fun decodificarPorEncimaDelTopeYNoPorDebajo() {
        // 6000 / 1 = 6000 >= 4096, asi que se decodifica entero y se escala.
        assertEquals(1, SampleSize.forAtLeast(6000, 4096), "6000 px dan de sobra para 4096")
        // 8192 / 2 = 4096, justo el tope: sigue valiendo.
        assertEquals(2, SampleSize.forAtLeast(8192, 4096), "la mitad de 8192 es exactamente el tope")
        // 9000 / 2 = 4500 >= 4096, pero / 4 = 2250 ya no.
        assertEquals(2, SampleSize.forAtLeast(9000, 4096), "no se baja de 4096 al escoger el muestreo")
        assertEquals(1, SampleSize.forAtLeast(6000, ExportSize.ORIGINAL), "sin tope no se muestrea")

        // La diferencia con el calculo viejo, que es de donde salia el bug.
        assertEquals(2, SampleSize.forMaxSide(6000, 4096), "el viejo bajaba a 3000")
        assertTrue(
            SampleSize.resultingSide(6000, SampleSize.forAtLeast(6000, 4096)) >= 4096,
            "el nuevo nunca deja el bitmap por debajo del tope que hay que alcanzar"
        )
    }
}

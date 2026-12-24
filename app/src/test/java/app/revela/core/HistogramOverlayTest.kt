package app.revela.core

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Histograma en la pantalla principal (#412). */
class HistogramOverlayTest {

    @Test
    fun `se ve en la pantalla principal si esta encendido`() {
        assertTrue(HistogramOverlay.visible(true, null))
        assertFalse(HistogramOverlay.visible(false, null))
    }

    @Test
    fun `con una herramienta abierta no se pinta encima`() {
        assertFalse(HistogramOverlay.visible(true, "tune"))
        assertFalse(HistogramOverlay.visible(true, Tool.BRUSH))
    }

    @Test
    fun `viene apagado, tambien en ajustes guardados antes`() {
        assertFalse(AppSettings().showHistogram)
        val viejo = Json { ignoreUnknownKeys = true }.decodeFromString(AppSettings.serializer(), """{"theme":"dark"}""")
        assertFalse(viejo.showHistogram)
    }
}

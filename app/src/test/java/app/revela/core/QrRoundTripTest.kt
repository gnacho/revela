package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Lo que sale del codificador se vuelve a leer (#173).
 *
 * `QrTest` compara la matriz con tres golden de `qrencode`, y eso prueba que el dibujo
 * coincide en esos tres casos; no prueba que un codigo cualquiera se pueda leer. Un texto
 * que llenaba la capacidad justa de su version elegia una version demasiado pequena, los
 * bits se salian sin que nada avisara y el codigo no lo leia nada, ni `zbarimg` ni zxing,
 * con ninguna de las ocho mascaras. Catorce bytes se leian, quince y dieciseis no, y
 * diecisiete volvia a leerse al saltar de version.
 *
 * Esta ida y vuelta solo se puede escribir desde #170, que es cuando el proyecto tuvo con
 * que leer un QR.
 */
class QrRoundTripTest {

    private val BLANCO = (0xFF shl 24) or 0xFFFFFF
    private val NEGRO = (0xFF shl 24)

    private fun rasterizar(code: Qr.Code, escala: Int = 6, silencio: Int = 4): Triple<IntArray, Int, Int> {
        val total = (code.size + silencio * 2) * escala
        val px = IntArray(total * total) { BLANCO }
        for (y in 0 until code.size) {
            for (x in 0 until code.size) {
                if (!code[x, y]) continue
                for (dy in 0 until escala) {
                    for (dx in 0 until escala) {
                        px[((y + silencio) * escala + dy) * total + (x + silencio) * escala + dx] = NEGRO
                    }
                }
            }
        }
        return Triple(px, total, total)
    }

    private fun ida_y_vuelta(texto: String): String? {
        val code = Qr.encode(texto) ?: return null
        val (px, w, h) = rasterizar(code)
        return QrScan.decode(px, w, h)
    }

    @Test
    fun `todas las longitudes hasta el limite se leen`() {
        // Una por byte, que es lo unico que distingue un caso del siguiente: el fallo estaba
        // justo en los bytes que llenaban la capacidad al milimetro.
        val fallan = (0..140).filter { n ->
            val texto = "x".repeat(n)
            ida_y_vuelta(texto) != texto
        }
        assertTrue(fallan.isEmpty(), "estas longitudes no se pueden leer: $fallan")
    }

    @Test
    fun `los bordes de version son los que fallaban`() {
        // Las capacidades de datos en nivel M de las versiones 1, 4 y 7, que son las que
        // daban un codigo ilegible: 16, 64 y 124 bytes.
        listOf(16, 64, 124).forEach { n ->
            val texto = "x".repeat(n)
            assertEquals(texto, ida_y_vuelta(texto), "$n bytes, justo la capacidad de su version")
        }
        // Y el de al lado por abajo, que era el ultimo que funcionaba.
        listOf(14, 15, 63, 123).forEach { n ->
            val texto = "x".repeat(n)
            assertEquals(texto, ida_y_vuelta(texto), "$n bytes")
        }
    }

    @Test
    fun `la version elegida deja sitio para la cabecera`() {
        // La otra cara del fallo: no basta con que se lea, el codigo no debe crecer de mas.
        // Quince bytes caben en la version 2, no hacen falta tres.
        assertEquals(25, assertNotNull(Qr.encode("x".repeat(15))).size, "15 bytes son version 2")
        assertEquals(21, assertNotNull(Qr.encode("x".repeat(14))).size, "14 bytes siguen siendo version 1")
    }

    @Test
    fun `un codigo largo de verdad va y vuelve`() {
        // Un estilo con varias capas, que es el caso para el que existe todo esto.
        val estilo = CustomStyle(
            id = "f00d",
            name = "Tarde de agosto",
            editsJson = EditStack().also {
                it.apply(Edit.Look("calido"))
                it.apply(Edit.Vignette(strength = 0.4f))
                it.apply(Edit.Details(structure = 0.3f, sharpening = 0.2f))
            }.toJson()
        )
        val texto = LookCodec.encode(estilo)
        assertEquals(texto, ida_y_vuelta(texto), "${texto.length} bytes de estilo")
    }

    @Test
    fun `lo que no cabe sigue diciendolo`() {
        assertNull(Qr.encode("x".repeat(100_000)), "un texto imposible devuelve null, no un codigo roto")
    }
}

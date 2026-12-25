package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Las segundas fotos por capa de doble exposicion (#416).
 *
 * La logica pura de aqui decide que fotos necesita una pila ([Edit.DoubleExpo.neededUris]) y
 * cuales se pueden soltar de una cache cuando su capa ya no existe
 * ([Edit.DoubleExpo.staleUris]). El pase mezcla cada capa con la suya, asi que el criterio ya
 * no es "la primera capa manda", sino "cada capa con su uri".
 */
class DoubleExpoOverlaysTest {

    private val A = "content://a"
    private val B = "content://b"

    private fun doble(uri: String?) = Edit.DoubleExpo(opacity = 1f, uri = uri)

    @Test
    fun `neededUris lista cada foto una vez y en orden de pila`() {
        assertEquals(
            listOf(A, B),
            Edit.DoubleExpo.neededUris(listOf(doble(A), Edit.Exposure(0.2f), doble(B), doble(A)))
        )
    }

    @Test
    fun `neededUris ignora las capas sin foto`() {
        assertEquals(listOf(A), Edit.DoubleExpo.neededUris(listOf(doble(null), doble(A), doble(null))))
        assertTrue(
            Edit.DoubleExpo.neededUris(listOf(Edit.Exposure(0.1f))).isEmpty(),
            "una pila sin doble exposicion no necesita nada"
        )
    }

    @Test
    fun `staleUris devuelve las fotos de capas que ya no existen`() {
        val loaded = mapOf(A to 1, B to 2, "content://c" to 3)
        assertEquals(
            setOf("content://c"),
            Edit.DoubleExpo.staleUris(loaded, listOf(doble(A), doble(B)))
        )
    }

    @Test
    fun `staleUris no toca las fotos que siguen vivas`() {
        val loaded = mapOf(A to 1, B to 2)
        assertTrue(Edit.DoubleExpo.staleUris(loaded, listOf(doble(A), doble(B))).isEmpty())
        assertTrue(Edit.DoubleExpo.staleUris(emptyMap<String, Int>(), emptyList<Edit>()).isEmpty())
    }

    @Test
    fun `staleUris suelta todo cuando ya no queda ninguna capa`() {
        val loaded = mapOf(A to 1, B to 2)
        assertEquals(setOf(A, B), Edit.DoubleExpo.staleUris(loaded, listOf(Edit.Exposure(0.1f))))
    }
}

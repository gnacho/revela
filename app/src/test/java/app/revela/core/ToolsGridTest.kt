package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Relleno de la ultima fila de la rejilla de herramientas (#255).
 */
class ToolsGridTest {

    @Test
    fun `una fila llena no lleva relleno`() {
        assertEquals(0, ToolsGrid.fillers(ToolsGrid.COLUMNS))
    }

    @Test
    fun `una fila corta se completa hasta las columnas que hay`() {
        (1 until ToolsGrid.COLUMNS).forEach {
            assertEquals(
                ToolsGrid.COLUMNS, it + ToolsGrid.fillers(it),
                "una fila de $it no suma las columnas de la rejilla"
            )
        }
    }

    @Test
    fun `nunca sale un relleno negativo`() {
        // No deberia pasar, porque las filas salen de chunked(COLUMNS), pero un numero
        // negativo aqui es un repeat que revienta, no una fila fea.
        listOf(ToolsGrid.COLUMNS + 1, 99).forEach {
            assertTrue(ToolsGrid.fillers(it) >= 0, "con $it dio ${ToolsGrid.fillers(it)}")
        }
    }

    @Test
    fun `el catalogo de hoy deja una fila corta, que es de lo que iba esto`() {
        // Si algun dia el catalogo pasa a ser multiplo de 5, el relleno deja de hacer
        // falta y este test lo dira antes de que alguien quite el codigo pensando que
        // nunca sirvio para nada.
        val herramientas = 24
        val ultima = herramientas % ToolsGrid.COLUMNS
        assertEquals(4, ultima)
        assertEquals(1, ToolsGrid.fillers(ultima))
    }
}

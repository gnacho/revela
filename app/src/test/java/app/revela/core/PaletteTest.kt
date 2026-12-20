package app.revela.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * La paleta de Texto y Marcos (#150).
 *
 * Lo que de verdad importa aqui no es que haya muchos colores, sino que los cuatro de la
 * version anterior sigan existiendo con su valor exacto: una edicion guardada con
 * `colorInt = 0xFFFFFF00` tiene que seguir encontrando su muestra y pintarse igual.
 */
class PaletteTest {

    @Test
    fun `los cuatro colores de antes siguen en la paleta con el mismo valor`() {
        Palette.LEGACY.forEach { antiguo ->
            assertTrue(
                "falta ${Palette.hex(antiguo)}, una edicion guardada con el se quedaria sin muestra",
                Palette.SWATCHES.contains(antiguo)
            )
        }
        assertEquals(listOf(0xFFFFFFFFL, 0xFF000000L, 0xFFFF0000L, 0xFFFFFF00L), Palette.LEGACY)
    }

    @Test
    fun `la rejilla esta completa, sin repetidos y toda opaca`() {
        assertEquals(
            "la ultima fila quedaria coja",
            0, Palette.SWATCHES.size % Palette.COLUMNS
        )
        assertEquals(
            "hay muestras repetidas: ${Palette.SWATCHES.size - Palette.SWATCHES.toSet().size}",
            Palette.SWATCHES.size, Palette.SWATCHES.toSet().size
        )
        Palette.SWATCHES.forEach { argb ->
            assertEquals(
                "${Palette.hex(argb)} no es opaco y el texto saldria translucido",
                0xFFL, (argb shr 24) and 0xFFL
            )
            assertTrue("${Palette.hex(argb)} se sale de ARGB", argb in 0L..0xFFFFFFFFL)
        }
    }

    @Test
    fun `el texto para lectores de pantalla es el hexadecimal de seis cifras`() {
        assertEquals("#FFFFFF", Palette.hex(0xFFFFFFFFL))
        assertEquals("#000000", Palette.hex(0xFF000000L))
        assertEquals("#FF6D00", Palette.hex(0xFFFF6D00L))
    }
}

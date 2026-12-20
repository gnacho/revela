package app.revela.core

import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * EXIF en cristiano (#167).
 *
 * Los numeros de referencia son los de una foto etiquetada a mano con exiftool: Canon
 * EOS 5D Mark IV, ISO 400, f/2.8, 1/250 s, 85 mm. El dialogo los ensenaba como
 * `Exposure: 0.004` y `Focal length: 85/1`.
 */
class ExifFormatTest {

    private var previo: Locale = Locale.getDefault()

    @BeforeTest
    fun fijarLocale() {
        // El separador decimal depende del idioma del aparato, asi que los asserts con
        // decimales se hacen contra uno fijo.
        previo = Locale.getDefault()
        Locale.setDefault(Locale.US)
    }

    @AfterTest
    fun restaurarLocale() {
        Locale.setDefault(previo)
    }

    @Test
    fun laExposicionSeEnsenaComoFraccion() {
        assertEquals("1/250 s", ExifFormat.exposure("0.004"), "1/250 es lo que dice la camara")
        assertEquals("1/250 s", ExifFormat.exposure("1/250"), "el racional crudo sale igual")
        assertEquals("1/60 s", ExifFormat.exposure("0.0166666"), "el redondeo no deja 1/60 en 1/60.0")
    }

    @Test
    fun lasExposicionesLargasVanEnSegundos() {
        assertEquals("2 s", ExifFormat.exposure("2"), "dos segundos no es 1/0")
        assertEquals("2.5 s", ExifFormat.exposure("5/2"), "medio segundo de mas se conserva")
        assertEquals("30 s", ExifFormat.exposure("30/1"), "una larga de treinta segundos")
    }

    @Test
    fun laFocalYLaAperturaLlevanSuUnidad() {
        assertEquals("85 mm", ExifFormat.focal("85/1"), "el racional de la focal es milimetros")
        assertEquals("24.5 mm", ExifFormat.focal("245/10"), "las focales con decimal se conservan")
        assertEquals("f/2.8", ExifFormat.aperture("2.8"), "la apertura sin la f no dice que es")
        assertEquals("f/8", ExifFormat.aperture("8/1"), "f/8 no es f/8.0")
    }

    @Test
    fun elExifRotoNoSeEnsena() {
        // Mejor omitir la linea que ensenar "Infinity" o "85/0".
        assertNull(ExifFormat.rational("85/0"), "un denominador cero no es un numero")
        assertNull(ExifFormat.exposure("0"), "una exposicion de cero no existe")
        assertNull(ExifFormat.exposure(null), "sin dato no hay linea")
        assertNull(ExifFormat.focal("no es un numero"), "texto que no es un racional")
        assertNull(ExifFormat.aperture(""), "la cadena vacia tampoco")
    }

    @Test
    fun laFechaPierdeLosDosPuntosDeLaNorma() {
        assertEquals(
            "2026-07-14 19:32",
            ExifFormat.date("2026:07:14 19:32:10"),
            "los dos puntos no separan fechas en ningun idioma"
        )
        // Una camara que no sigue la norma al pie de la letra sigue mereciendo su fecha.
        assertEquals("rarisimo", ExifFormat.date("rarisimo"), "lo que no encaja se devuelve igual")
        assertNull(ExifFormat.date(null), "sin fecha no hay linea")
    }

    @Test
    fun elTamanoYLasCoordenadas() {
        assertEquals("2.4 MB", ExifFormat.fileSize(2_516_582), "los megas con un decimal")
        assertEquals("640 kB", ExifFormat.fileSize(655_360), "los kilos sin decimal")
        assertNull(ExifFormat.fileSize(0), "un tamano de cero no se ensena")
        assertEquals(
            "38.2699\u00b0 N, 0.6954\u00b0 W",
            ExifFormat.latLong(38.2699, -0.6954),
            "el hemisferio va en la letra, no en el signo"
        )
    }
}

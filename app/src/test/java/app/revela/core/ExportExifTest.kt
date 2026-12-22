package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Que metadatos sobreviven a la exportacion (#247).
 *
 * Lo medido con exiftool sobre lo que exportaba la app: el origen traia
 * `Artist=Nacho Fotografo`, `Copyright=(c) 2026 Nacho` e `ImageDescription=foto de
 * prueba`, y la copia no traia ninguno de los tres.
 */
class ExportExifTest {

    @Test
    fun `la autoria viaja a la copia`() {
        for (tag in listOf("Artist", "Copyright", "ImageDescription")) {
            assertTrue(tag in ExportExif.COPIED_TAGS, "$tag se perdia y tiene que copiarse")
        }
    }

    @Test
    fun `la camara y el disparo siguen viajando`() {
        // Esto ya funcionaba: la prueba esta para que no se caiga al reordenar la lista.
        for (tag in listOf(
            "Make", "Model", "DateTimeOriginal", "DateTime",
            "FNumber", "ExposureTime", "PhotographicSensitivity", "FocalLength"
        )) {
            assertTrue(tag in ExportExif.COPIED_TAGS, "$tag ya se copiaba antes del cambio")
        }
    }

    @Test
    fun `la optica tambien, que se perdia igual`() {
        assertTrue("LensModel" in ExportExif.COPIED_TAGS)
    }

    @Test
    fun `el Software del origen NO se copia`() {
        // El fichero ya no lo escribio el programa de la camara. Es la unica etiqueta del
        // informe que habria estado mal copiar.
        assertFalse(
            ExportExif.SOFTWARE_TAG in ExportExif.COPIED_TAGS,
            "copiar el Software de la camara haria que la copia mintiera sobre quien la escribio"
        )
    }

    @Test
    fun `el Software que se escribe es el de la app`() {
        assertEquals("revela 0.1.11", ExportExif.software("0.1.11"))
        assertEquals("revela 1.0", ExportExif.software(" 1.0 "), "sin espacios de sobra")
    }

    @Test
    fun `sin version la etiqueta no se queda con un espacio colgando`() {
        assertEquals("revela", ExportExif.software(""))
        assertEquals("revela", ExportExif.software("   "))
    }

    @Test
    fun `la orientacion no esta en la lista`() {
        // El giro ya esta horneado en los pixeles: copiar la etiqueta giraria dos veces.
        assertFalse("Orientation" in ExportExif.COPIED_TAGS)
    }

    @Test
    fun `el GPS no esta en la lista, porque va todo o nada aparte`() {
        val gps = ExportExif.COPIED_TAGS.filter { it.startsWith("GPS") }
        assertTrue(gps.isEmpty(), "el GPS lo lleva copyLocation (#246), aqui sobraria: $gps")
    }

    @Test
    fun `no hay etiquetas repetidas`() {
        assertEquals(
            ExportExif.COPIED_TAGS.size,
            ExportExif.COPIED_TAGS.distinct().size,
            "una etiqueta repetida se escribiria dos veces sin que nadie se entere"
        )
    }

    @Test
    fun `camara y autoria son grupos distintos y la suma es la lista entera`() {
        assertTrue(ExportExif.CAMERA_TAGS.none { it in ExportExif.AUTHORSHIP_TAGS })
        assertEquals(
            ExportExif.CAMERA_TAGS.size + ExportExif.AUTHORSHIP_TAGS.size,
            ExportExif.COPIED_TAGS.size
        )
    }
}

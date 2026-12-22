package app.revela.core

import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * La etiqueta de la tarjeta se decide al pintar (#221).
 *
 * Medido en el emulador antes del arreglo: con la app en ingles, la biblioteca ensenaba
 * "12/21/26 9:25 PM" junto a "21/12/26 19:40", porque cada tarjeta guardaba la fecha ya
 * escrita con el idioma que hubiera el dia que se abrio esa foto y cambiar de idioma no
 * reescribia ninguna.
 */
class SessionLabelTest {

    private val ES = Locale.forLanguageTag("es-ES")
    private val EN = Locale.forLanguageTag("en-US")

    // 21 de diciembre de 2026. Dia y mes no se parecen, asi que el orden de los dos
    // primeros numeros distingue un formato del otro en cualquier huso.
    private val diciembre = 1_797_000_000_000L

    private fun entrada(
        name: String = "",
        fecha: Long = diciembre,
        uri: String = "content://media/picker/0/com.android.providers.media.photopicker/media/143"
    ) = SessionEntry(
        id = "id", uri = uri, displayName = name, thumbPath = "",
        lastOpenedAt = 1_797_100_000_000L, labelDateAt = fecha
    )

    @Test
    fun `el nombre de la foto manda sobre la fecha`() {
        assertEquals("playa.jpg", SessionLabel.of(entrada(name = "playa.jpg"), ES))
    }

    @Test
    fun `sin nombre se ensena la fecha en el idioma de la pantalla`() {
        val es = SessionLabel.of(entrada(), ES)
        val en = SessionLabel.of(entrada(), EN)
        assertTrue(Regex("""^\d{1,2}/12/26""").containsMatchIn(es), "en es-ES va el dia primero, salio: $es")
        assertTrue(Regex("""^12/\d{1,2}/26""").containsMatchIn(en), "en en-US va el mes primero, salio: $en")
    }

    @Test
    fun `dos fotos guardadas en momentos distintos se leen con el MISMO formato`() {
        // Esto es el bug: antes el formato lo ponia el dia de guardar, no el de leer.
        val vieja = entrada(fecha = 1_600_000_000_000L)
        val nueva = entrada(fecha = diciembre)
        for (idioma in listOf(ES, EN)) {
            val a = SessionLabel.of(vieja, idioma)
            val b = SessionLabel.of(nueva, idioma)
            // Se comparan los separadores y no los digitos: el formato corto de es-ES
            // no rellena con ceros, asi que "13/9/20" y "11/12/26" son el MISMO formato.
            assertEquals(
                a.replace(Regex("""\d+"""), "#"), b.replace(Regex("""\d+"""), "#"),
                "mismo idioma, mismo formato: salieron '$a' y '$b'"
            )
        }
    }

    @Test
    fun `una entrada vieja con la fecha ya congelada se ensena tal cual`() {
        // labelDateAt 0 es todo lo escrito antes de este cambio, y aqui se ensena tal cual:
        // esto pinta lo que hay en la entrada y no adivina nada. De devolver esas fechas a
        // ser un instante se encarga el codec al leer el indice (#243), que es el unico
        // sitio donde el arreglo no se deshace en el siguiente guardado.
        val vieja = entrada(name = "21/12/26 19:40", fecha = 0)
        assertEquals("21/12/26 19:40", SessionLabel.of(vieja, EN))
    }

    @Test
    fun `sin nombre y sin fecha queda el ultimo tramo del URI`() {
        assertEquals(
            "143",
            SessionLabel.of(entrada(fecha = 0), ES),
            "una tarjeta en blanco es peor que un numero"
        )
    }

    @Test
    fun `la fecha cabe en la tarjeta y el nombre se devuelve tal cual`() {
        // Quien recorta es el codec al escribir el indice, no esto: aqui el nombre se
        // ensena como esta guardado. Lo que si tiene que caber siempre es la fecha.
        for (idioma in listOf(ES, EN)) {
            val fecha = SessionLabel.of(entrada(), idioma)
            assertTrue(fecha.length <= 42, "$idioma dio una fecha de ${fecha.length}: $fecha")
        }
        val nombre = "x".repeat(60)
        assertEquals(nombre, SessionLabel.of(entrada(name = nombre), ES))
    }
}

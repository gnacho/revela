package app.revela.core

import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Las fechas que quedaron escritas como texto antes de #221 vuelven a ser un instante (#243).
 *
 * Medido en el emulador, API 37, con la app en castellano: la biblioteca ensenaba
 * "12/21/26 9:24 PM" entre seis tarjetas que decian "21/12/26 23:14". El indice en disco
 * explicaba por que:
 *
 *   {"id":"274bf2f2cb3ffda0","displayName":"12/21/26 9:24 PM","lastOpenedAt":1797892076625}
 *   {"id":"6ea45e946a84b132","displayName":"","lastOpenedAt":1797894353008}
 */
class FrozenDateThawTest {

    private val ES = Locale.forLanguageTag("es-ES")
    private val EN = Locale.forLanguageTag("en-US")

    /** URI del selector de fotos: no da nombre, asi que la tarjeta se etiqueta con la fecha. */
    private val opaca = "content://media/picker_get_content/0/" +
        "com.android.providers.media.photopicker/media/1093"

    private val diciembre = 1_797_000_000_000L

    /**
     * El texto sin puntuacion: el mismo formato corto pone coma en el JDK y no la pone en
     * el ICU del movil, y aqui lo que se comprueba es la fecha, no la coma.
     */
    private fun soloDatos(s: String) = s.filter { it.isLetterOrDigit() }

    /** Lo que se puede recuperar de un formato corto: hasta el minuto, que no lleva segundos. */
    private fun alMinuto(millis: Long) = millis / 60_000L * 60_000L

    private fun entrada(
        name: String,
        uri: String = opaca,
        fecha: Long = 0L
    ) = SessionEntry(
        id = "274bf2f2cb3ffda0", uri = uri, displayName = name, thumbPath = "",
        lastOpenedAt = 1_797_892_076_625L, labelDateAt = fecha
    )

    @Test
    fun `una fecha congelada en cualquiera de los dos idiomas vuelve a su instante`() {
        for (idioma in listOf(ES, EN)) {
            val texto = SessionLabel.format(diciembre, idioma)
            assertEquals(
                alMinuto(diciembre), SessionLabel.parseFrozen(texto),
                "no se pudo releer '$texto' escrito en $idioma"
            )
        }
    }

    @Test
    fun `un nombre de foto no se confunde con una fecha`() {
        // El parseo a secas se traga casi cualquier cosa que empiece por numeros, por eso
        // se exige que al formatear vuelva a salir el mismo texto.
        for (nombre in listOf(
            "dinner-under-lights.png", "143", "IMG_20261221_192500.jpg", "2026-12-21.png",
            "12/21/26 cumpleanos", "21/12/2026", "1093", "", "   ",
            // Estos dos si los parsea: lo que sobra por detras se lo come sin rechistar.
            // Los caza la vuelta, al formatear y ver que no sale el mismo texto.
            "12/21/26 9:24 PM-retoque.jpg", "21/12/26 23:14 copia 2.png"
        )) {
            assertNull(SessionLabel.parseFrozen(nombre), "colo como fecha: '$nombre'")
        }
    }

    @Test
    fun `la entrada medida en el emulador se descongela`() {
        val descongelada = SessionIndexCodec.thaw(listOf(entrada("12/21/26 9:24 PM"))).single()

        assertEquals("", descongelada.displayName, "el texto en ingles tenia que irse")
        assertTrue(descongelada.labelDateAt > 0, "y dejar el instante en su sitio")
        assertEquals(
            soloDatos("12/21/26 9:24 PM"), soloDatos(SessionLabel.of(descongelada, EN)),
            "en ingles la tarjeta dice lo mismo que decia"
        )
        assertNotEquals(
            SessionLabel.of(descongelada, EN), SessionLabel.of(descongelada, ES),
            "y en castellano, por fin, otra cosa"
        )
    }

    @Test
    fun `descongelar no se inventa una tarjeta en blanco`() {
        // Vaciar el nombre sin recuperar el instante dejaria la tarjeta ensenando el ultimo
        // tramo del URI, que es "1093". Por eso las dos cosas van juntas.
        val descongelada = SessionIndexCodec.thaw(listOf(entrada("12/21/26 9:24 PM"))).single()
        assertNotEquals("1093", SessionLabel.of(descongelada, ES))
    }

    @Test
    fun `un nombre de fichero de verdad no se toca aunque parezca una fecha`() {
        val conNombre = entrada(
            name = "12/21/26 9:24 PM",
            uri = "content://media/external/images/media/dinner-under-lights.png"
        )
        assertEquals(listOf(conNombre), SessionIndexCodec.thaw(listOf(conNombre)))
    }

    @Test
    fun `lo que ya tiene instante se queda como esta`() {
        val nueva = entrada(name = "", fecha = diciembre)
        val conNombre = entrada(name = "retrato.png", fecha = diciembre)
        // Y lo que ya se descongelo una vez tampoco se vuelve a tocar, aunque su nombre
        // sea bordemente parecido a una fecha: el instante que vale ya esta puesto.
        val yaArreglada = entrada(name = "12/21/26 9:24 PM", fecha = diciembre)
        assertEquals(
            listOf(nueva, conNombre, yaArreglada),
            SessionIndexCodec.thaw(listOf(nueva, conNombre, yaArreglada))
        )
    }

    @Test
    fun `el indice se descongela al leerlo, no solo al pintarlo`() {
        // Aqui esta el segundo medio del fallo: quien guarda relee el indice y reusa el
        // displayName anterior como si lo hubiera dicho el proveedor. Si al leer ya viene
        // vacio, la fecha vieja no puede reescribirse.
        val json = """
            [{"id":"274bf2f2cb3ffda0","uri":"$opaca","displayName":"12/21/26 9:24 PM",
              "thumbPath":"thumbs/274bf2f2cb3ffda0.png","lastOpenedAt":1797892076625}]
        """.trimIndent()

        val leida = SessionIndexCodec.fromJson(json).single()

        assertEquals("", leida.displayName)
        assertEquals(
            leida.displayName,
            SessionIndexCodec.readableName(resolved = leida.displayName, uri = leida.uri).orEmpty(),
            "y lo que el guardado vuelve a escribir sigue vacio"
        )
    }

    @Test
    fun `una fecha que no se entiende se deja tal cual antes que perderla`() {
        // Una fecha larga no es ninguno de los formatos cortos que se prueban: la tarjeta
        // seguira como estaba, que es lo que hacia antes, pero no se queda sin texto.
        val rara = entrada(name = "21 de diciembre de 2026, 19:40:22")
        assertEquals(listOf(rara), SessionIndexCodec.thaw(listOf(rara)))
        assertEquals("21 de diciembre de 2026, 19:40:22", SessionLabel.of(rara, ES))
    }
}

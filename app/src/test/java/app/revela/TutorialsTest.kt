package app.revela

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TutorialsTest {

    @Test
    fun everyCatalogToolHasATip() {
        val missing = toolCatalog().map { it.first.id }.filter { Tutorials.tipFor(it, "es") == null }
        assertEquals(emptyList(), missing, "herramientas sin tutorial")
    }

    @Test
    fun spanishAndEnglishDiffer() {
        val es = Tutorials.tipFor(Tool_TOOL_TUNE, "es")
        val en = Tutorials.tipFor(Tool_TOOL_TUNE, "en")
        assertNotNull(es)
        assertNotNull(en)
        assertTrue(es != en)
    }

    @Test
    fun systemLanguageFallsBackToEnglish() {
        val system = Tutorials.tipFor(Tool_TOOL_CROP, "system")
        val en = Tutorials.tipFor(Tool_TOOL_CROP, "en")
        assertEquals(en, system)
    }

    @Test
    fun languageTagsWithRegionAreSpanish() {
        assertEquals(Tutorials.tipFor(Tool_TOOL_CROP, "es"), Tutorials.tipFor(Tool_TOOL_CROP, "es-ES"))
    }

    @Test
    fun brushParamResolvesToTheBrushTip() {
        assertEquals(Tutorials.tipFor("brush", "es"), Tutorials.tipFor("brush:temperature", "es"))
    }

    @Test
    fun unknownToolHasNoTip() {
        assertNull(Tutorials.tipFor("no-existe", "es"))
    }

    @Test
    fun spanishTipsCarryTheirAccents() {
        // Los consejos viven en codigo, no en `strings.xml`, asi que ni el `Typos` de lint ni
        // el corrector que se paso sobre las cadenas en #346 los miran. Trece de los treinta y
        // uno estaban sin acentuar y tres sin la enye ("pequena", "tamano", "vineta").
        //
        // La lista son formas que en castellano SIEMPRE llevan tilde o enye, no un corrector:
        // esto solo cierra la puerta por la que ya se colo el fallo. "esta" y "solo" quedan
        // fuera a proposito, porque sueltas son correctas ("esta foto", "ajusta solo esa
        // zona"), y por eso los treinta y uno se revisaron ademas a mano.
        val prohibidas = listOf(
            "mas", "linea", "circulo", "parametro", "pelicula", "pequena", "tamano",
            "posicion", "dramatico", "vineta", "calida", "ambar", "apilalos", "camara",
            "boton", "opcion", "version", "segun", "aqui", "asi", "numero", "codigo",
            "tambien", "despues", "pagina", "ultimo", "mascara", "sesion"
        )
        val patron = Regex("\\b(${prohibidas.joinToString("|")})\\b")
        val malos = Tutorials.ids.mapNotNull { id ->
            val tip = Tutorials.tipFor(id, "es") ?: return@mapNotNull null
            patron.find(tip.lowercase())?.let { "$id: ${it.value}" }
        }
        assertEquals(emptyList(), malos, "consejos en castellano sin acentuar")
    }

    @Test
    fun everyTipIsReachable() {
        // El mapa tiene 31 y el catalogo 29: si alguno deja de resolverse, el test de arriba
        // dejaria de mirarlo sin avisar.
        assertEquals(31, Tutorials.ids.size)
        assertTrue(Tutorials.ids.all { Tutorials.tipFor(it, "es") != null })
    }

    /** Ids del catalogo que se usan en el test (evitan depender de constantes de otro paquete). */
    private companion object {
        const val Tool_TOOL_TUNE = "tune"
        const val Tool_TOOL_CROP = "crop"
    }
}

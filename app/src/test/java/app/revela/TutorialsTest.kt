package app.revela

import app.revela.i18n.ResStrings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TutorialsTest {

    private val en = ResStrings.load("values").strings
    private val es = ResStrings.load("values-es").strings

    /** El consejo como sale en pantalla en el idioma de [strings] (#499: ahora son recursos). */
    private fun tip(toolId: String, strings: Map<String, String>): String? {
        Tutorials.tipRes(toolId) ?: return null
        val text = strings.getValue("tip_" + toolId.substringBefore(':'))
        return if (Tutorials.addsStep(toolId)) "$text ${strings.getValue("tip_new_step")}" else text
    }

    @Test
    fun everyCatalogToolHasATip() {
        val missing = toolCatalog().map { it.first.id }.filter { Tutorials.tipRes(it) == null }
        assertEquals(emptyList(), missing, "herramientas sin tutorial")
    }

    @Test
    fun everyTipPointsAtItsOwnResource() {
        // El mapa une id y recurso a mano: un copia y pega que apunte "drama" a tip_noir
        // ensenaria el consejo equivocado sin que falle nada mas.
        val mal = Tutorials.ids.filter { id ->
            Tutorials.tipRes(id) != R.string::class.java.getField("tip_$id").getInt(null)
        }
        assertEquals(emptyList(), mal)
    }

    @Test
    fun spanishAndEnglishDiffer() {
        val es = tip(Tool_TOOL_TUNE, es)
        val en = tip(Tool_TOOL_TUNE, en)
        assertNotNull(es)
        assertNotNull(en)
        assertTrue(es != en)
    }

    @Test
    fun cropDoesNotAddTheNewStepNotice() {
        assertEquals(en.getValue("tip_crop"), tip(Tool_TOOL_CROP, en))
        assertTrue(tip(Tool_TOOL_TUNE, en)!!.endsWith(en.getValue("tip_new_step")))
    }

    @Test
    fun brushParamResolvesToTheBrushTip() {
        assertEquals(Tutorials.tipRes("brush"), Tutorials.tipRes("brush:temperature"))
    }

    @Test
    fun unknownToolHasNoTip() {
        assertNull(Tutorials.tipRes("no-existe"))
    }

    @Test
    fun spanishTipsCarryTheirAccents() {
        // Los consejos vivian en codigo, no en `strings.xml`, asi que ni el `Typos` de lint ni
        // el corrector que se paso sobre las cadenas en #346 los miraban. Trece de los treinta
        // y uno estaban sin acentuar y tres sin la enye ("pequena", "tamano", "vineta").
        // Ahora son recursos (#499), pero la red se queda.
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
            val tip = tip(id, es) ?: return@mapNotNull null
            patron.find(tip.lowercase())?.let { "$id: ${it.value}" }
        }
        assertEquals(emptyList(), malos, "consejos en castellano sin acentuar")
    }

    @Test
    fun everyTipIsReachable() {
        // El mapa tiene 32 y el catalogo 30: si alguno deja de resolverse, el test de arriba
        // dejaria de mirarlo sin avisar.
        assertEquals(32, Tutorials.ids.size)
        assertTrue(Tutorials.ids.all { tip(it, es) != null })
    }

    /** Ids del catalogo que se usan en el test (evitan depender de constantes de otro paquete). */
    private companion object {
        const val Tool_TOOL_TUNE = "tune"
        const val Tool_TOOL_CROP = "crop"
    }
}

package app.revela.i18n

import app.revela.core.AppLanguages
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Cada traduccion tiene lo mismo que el ingles (#499): las mismas claves, los mismos
 * argumentos de formato y plurales con su `other`. Un argumento perdido no es un texto
 * feo, es un crash: `getString(res, n)` con un `%1$d` que la traduccion convirtio en `%d`
 * mezclado con otro `%s` revienta en ese idioma y en ninguno mas.
 */
class TranslationsTest {

    private val source = ResStrings.load("values")
    private val translations = AppLanguages.tags.filter { it != "en" }.associateWith {
        ResStrings.load(ResStrings.folderOf(it))
    }

    @Test
    fun `las carpetas, locales_config y el selector hablan de los mismos idiomas`() {
        val folders = AppLanguages.tags.map { ResStrings.folderOf(it) }.sorted()
        assertEquals(folders, ResStrings.folders(), "carpetas values-* con strings.xml")
        val config = Regex("android:name=\"([^\"]+)\"")
            .findAll(File(ResStrings.resDir, "xml/locales_config.xml").readText()).map { it.groupValues[1] }.toList()
        assertEquals(AppLanguages.tags, config, "locales_config.xml")
    }

    @Test
    fun `cada traduccion tiene todas las claves y ninguna de sobra`() {
        val problemas = translations.flatMap { (tag, t) ->
            (source.strings.keys - t.strings.keys).map { "$tag: falta $it" } +
                (t.strings.keys - source.strings.keys).map { "$tag: sobra $it" } +
                (source.plurals.keys - t.plurals.keys).map { "$tag: falta el plural $it" } +
                (t.untranslatable - source.untranslatable).map { "$tag: $it no se traduce y no deberia estar" }
        }
        assertEquals(emptyList(), problemas)
    }

    @Test
    fun `los argumentos de formato son los mismos que en ingles`() {
        val problemas = translations.flatMap { (tag, t) ->
            source.strings.mapNotNull { (k, en) ->
                val tr = t.strings[k] ?: return@mapNotNull null
                val want = ResStrings.formatArgs(en)
                val got = ResStrings.formatArgs(tr)
                if (want != got) "$tag $k: $want != $got" else null
            } + source.plurals.flatMap { (k, en) ->
                val want = ResStrings.formatArgs(en.getValue("other"))
                t.plurals[k].orEmpty().mapNotNull { (q, tr) ->
                    val got = ResStrings.formatArgs(tr)
                    if (want != got) "$tag $k[$q]: $want != $got" else null
                }
            }
        }
        assertEquals(emptyList(), problemas)
    }

    @Test
    fun `cada plural tiene su other y ninguna traduccion esta vacia`() {
        val problemas = translations.flatMap { (tag, t) ->
            t.plurals.filterValues { "other" !in it }.keys.map { "$tag $it: sin other" } +
                t.strings.filterValues { it.isBlank() }.keys.map { "$tag $it: vacia" }
        }
        assertEquals(emptyList(), problemas)
    }

    @Test
    fun `las comillas y los apostrofos van escapados`() {
        // aapt se come las comillas dobles sin escapar: "%1$s" salia en pantalla como %1$s,
        // sin comillas, en ingles y en castellano (#499, medido en la APK de la 0.2.5). Un
        // apostrofo sin escapar ni siquiera compila, pero el frances y el italiano van
        // llenos y mejor que lo diga el test con la clave que aapt con una linea.
        val comilla = Regex("(?<!\\\\)\"")
        val apostrofo = Regex("(?<!\\\\)'")
        val problemas = (listOf("en") + translations.keys).flatMap { tag ->
            val raw = ResStrings.loadRaw(ResStrings.folderOf(tag))
            raw.mapNotNull { (k, v) ->
                val entera = v.length > 1 && v.startsWith("\"") && v.endsWith("\"")
                when {
                    entera -> null
                    comilla.containsMatchIn(v) -> "$tag $k: comilla sin escapar"
                    apostrofo.containsMatchIn(v) -> "$tag $k: apostrofo sin escapar"
                    else -> null
                }
            }
        }
        assertEquals(emptyList(), problemas)
    }

    @Test
    fun `el ingles de referencia se carga entero`() {
        assertTrue(source.strings.size > 500, "solo ${source.strings.size} cadenas: el test no lee bien el fichero")
        assertTrue(ResStrings.formatArgs("%1\$d de %2\$s, %d").size == 3)
    }
}

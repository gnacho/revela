package app.revela.i18n

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

/**
 * Lectura de los `strings.xml` de la app desde la JVM (#499), sin Android ni Robolectric.
 * Gradle lanza los tests de unidad con el modulo `app/` como directorio de trabajo.
 */
internal object ResStrings {

    val resDir = File("src/main/res")

    /** Un fichero leido: cadenas traducibles, no traducibles y plurales (cantidad -> texto). */
    class Table(
        val strings: Map<String, String>,
        val untranslatable: Set<String>,
        val plurals: Map<String, Map<String, String>>,
    )

    /** Carpeta de recursos de una etiqueta de AppLanguages. */
    fun folderOf(tag: String): String = when (tag) {
        "en" -> "values"
        // Android sigue buscando el indonesio con su codigo viejo, "in".
        "id" -> "values-in"
        else -> "values-" + tag.replace("-", "-r")
    }

    /** Carpetas `values-*` que traen un `strings.xml`. */
    fun folders(): List<String> =
        resDir.listFiles().orEmpty().filter { File(it, "strings.xml").isFile }.map { it.name }.sorted()

    fun load(folder: String): Table {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File(resDir, "$folder/strings.xml"))
        val strings = linkedMapOf<String, String>()
        val untranslatable = mutableSetOf<String>()
        val plurals = linkedMapOf<String, Map<String, String>>()
        val nodes = doc.documentElement.childNodes
        for (i in 0 until nodes.length) {
            val e = nodes.item(i) as? Element ?: continue
            val name = e.getAttribute("name")
            when (e.tagName) {
                "string" -> if (e.getAttribute("translatable") == "false") untranslatable += name
                    else strings[name] = unescape(e.textContent)
                "plurals" -> {
                    val items = e.getElementsByTagName("item")
                    plurals[name] = (0 until items.length).associate {
                        val item = items.item(it) as Element
                        item.getAttribute("quantity") to unescape(item.textContent)
                    }
                }
            }
        }
        return Table(strings, untranslatable, plurals)
    }

    /** Cadenas y elementos de plural tal como estan escritos, sin quitar los escapes. */
    fun loadRaw(folder: String): Map<String, String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File(resDir, "$folder/strings.xml"))
        val out = linkedMapOf<String, String>()
        val nodes = doc.documentElement.childNodes
        for (i in 0 until nodes.length) {
            val e = nodes.item(i) as? Element ?: continue
            val name = e.getAttribute("name")
            when (e.tagName) {
                "string" -> out[name] = e.textContent
                "plurals" -> {
                    val items = e.getElementsByTagName("item")
                    for (j in 0 until items.length) {
                        val item = items.item(j) as Element
                        out[name + "[" + item.getAttribute("quantity") + "]"] = item.textContent
                    }
                }
            }
        }
        return out
    }

    /** Lo que aapt hace con el texto: comillas y apostrofos escapados y saltos `\n`. */
    fun unescape(raw: String): String =
        raw.replace("\\'", "'").replace("\\\"", "\"").replace("\\n", "\n").replace("\\@", "@")

    // Sin el espacio entre las banderas: "100% se ve" no es un `% s`.
    private val formatArg = Regex("%(\\d+\\$)?[-#+0]*\\d*(\\.\\d+)?[sdfxXc]")

    /** Argumentos de formato de [text], ordenados: `%1$d` y `%2$s` dan ["%1$d", "%2$s"]. */
    fun formatArgs(text: String): List<String> = formatArg.findAll(text).map { it.value }.sorted().toList()
}

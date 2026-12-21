package app.revela

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * La actividad va en vertical fijo (#223).
 *
 * El editor es una pila vertical y en apaisado la franja inferior se come el alto: la foto
 * medida en el emulador pasaba del 25,5% de la pantalla al 5,7%, con el 72% del ancho en
 * blanco. Mientras no exista un reparto propio para pantallas anchas, la peticion de
 * orientacion es lo que evita ofrecer un modo que la app no sabe dibujar, y es una linea
 * de manifiesto que se borra sin querer con cualquier retoque de al lado.
 */
class ManifestOrientationTest {

    private fun manifest(): File {
        val f = generateSequence(File("").absoluteFile) { it.parentFile }
            .map { File(it, "src/main/AndroidManifest.xml") }
            .firstOrNull { it.isFile }
        assertNotNull(f, "no se encuentra AndroidManifest.xml desde ${File("").absolutePath}")
        return f
    }

    private fun mainActivityAttrs(): Map<String, String> {
        val doc = DocumentBuilderFactory.newInstance()
            .apply { isNamespaceAware = true }
            .newDocumentBuilder()
            .parse(manifest())
        val ns = "http://schemas.android.com/apk/res/android"
        val activities = doc.getElementsByTagName("activity")
        for (i in 0 until activities.length) {
            val el = activities.item(i)
            val name = el.attributes.getNamedItemNS(ns, "name")?.nodeValue
            if (name == ".MainActivity" || name == "app.revela.MainActivity") {
                return (0 until el.attributes.length).associate {
                    val a = el.attributes.item(it)
                    (a.localName ?: a.nodeName) to a.nodeValue
                }
            }
        }
        error("MainActivity no esta declarada en el manifiesto")
    }

    @Test
    fun `la actividad pide orientacion vertical`() {
        assertEquals("portrait", mainActivityAttrs()["screenOrientation"])
    }

    @Test
    fun `la actividad sigue gestionando ella los cambios de configuracion`() {
        // El vertical fijo no exime de esto: el idioma, el tema, la densidad y el tamano
        // de fuente cambian igual, y recrear la actividad con una foto abierta perderia
        // la edicion en curso.
        val configChanges = mainActivityAttrs()["configChanges"].orEmpty().split("|").toSet()
        listOf("locale", "uiMode", "density", "fontScale", "screenSize").forEach {
            assertTrue(it in configChanges, "falta $it en configChanges")
        }
    }
}

package app.revela

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * La actividad NO pide orientacion (#245).
 *
 * La pidio en vertical fijo desde #223, cuando el editor era una pila vertical y en
 * apaisado la franja inferior se comia el alto: la foto pasaba del 25,5% de la pantalla
 * al 5,7%, con el 72% del ancho en blanco. Ese reparto existe desde #225, que en ventana
 * ancha manda las herramientas a una columna lateral, y entonces el candado dejo de
 * proteger y empezo a estorbar: medido a 914x411 dp, la foto se dibuja a 1082x721 px
 * frente a 996x664 en vertical, un 18% mas de area.
 *
 * El test se queda, con el signo cambiado: volver a poner `screenOrientation` tiene que
 * ser una decision, no el resultado de copiar un bloque de manifiesto de otro sitio.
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
    fun `la actividad no pide ninguna orientacion`() {
        assertEquals(
            null, mainActivityAttrs()["screenOrientation"],
            "la app se dibuja en las dos orientaciones desde #245: si vuelve a aparecer " +
                "screenOrientation, que sea porque alguien lo ha decidido"
        )
    }

    @Test
    fun `la actividad sigue gestionando ella los cambios de configuracion`() {
        // Ahora pesa mas que antes: sin orientacion fija, girar el movil es un cambio de
        // configuracion de verdad, y recrear la actividad con una foto abierta perderia
        // la edicion en curso. El idioma, el tema, la densidad y el tamano de fuente
        // siguen contando igual.
        val configChanges = mainActivityAttrs()["configChanges"].orEmpty().split("|").toSet()
        listOf(
            "orientation", "screenSize", "screenLayout", "smallestScreenSize",
            "locale", "uiMode", "density", "fontScale"
        ).forEach {
            assertTrue(it in configChanges, "falta $it en configChanges")
        }
    }
}

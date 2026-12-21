package app.revela

import androidx.compose.ui.graphics.Color
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * La pantalla de bienvenida: contraste de su paleta propia (#219) y el texto de la pagina
 * de privacidad segun el sabor (#220).
 *
 * Es la primera pantalla de la app y la unica que no sigue el tema. Eso esta decidido, pero
 * obliga a que TODOS sus colores sean suyos: el titulo se habia quedado con el token del
 * tema y en claro se leia a 1,95:1 sobre el fondo negro, medido a pixeles en el emulador.
 */
class WelcomeWizardTest {

    private fun luminance(c: Color): Double {
        fun lin(v: Float): Double {
            val d = v.toDouble()
            return if (d <= 0.03928) d / 12.92 else ((d + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * lin(c.red) + 0.7152 * lin(c.green) + 0.0722 * lin(c.blue)
    }

    private fun contrast(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    @Test
    fun `el titulo se lee sobre el fondo de la bienvenida`() {
        // 24sp en negrita: el minimo de WCAG 2.1 para texto grande es 3:1.
        val ratio = contrast(WelcomeColors.title, WelcomeColors.bg)
        assertTrue(ratio >= 3.0, "titulo: %.2f:1".format(ratio))
    }

    @Test
    fun `el cuerpo y el boton de saltar se leen sobre el fondo`() {
        // Texto normal: 4,5:1. El de saltar es el unico camino fuera del asistente.
        listOf("cuerpo" to WelcomeColors.body, "saltar" to WelcomeColors.skip).forEach { (q, c) ->
            val ratio = contrast(c, WelcomeColors.bg)
            assertTrue(ratio >= 4.5, "$q: %.2f:1".format(ratio))
        }
    }

    @Test
    fun `el punto de la pagina en curso destaca sobre los apagados`() {
        assertTrue(
            contrast(WelcomeColors.accent, WelcomeColors.dotOff) >= 3.0,
            "los tres puntos se verian iguales"
        )
    }

    @Test
    fun `la bienvenida no pinta con los colores del tema`() {
        // Comparar valores no sirve (el titulo coincide con el gris claro del tema oscuro),
        // y el bug no era un valor: era una REFERENCIA a `Ui` en una pantalla que no sigue
        // el tema. Asi que se mira donde ocurrio, en el fuente.
        val fuente = generateSequence(java.io.File("").absoluteFile) { it.parentFile }
            .map { java.io.File(it, "src/main/java/app/revela/WelcomeWizard.kt") }
            .firstOrNull { it.isFile }
        assertTrue(fuente != null, "no se encuentra WelcomeWizard.kt desde ${java.io.File("").absolutePath}")
        val codigo = fuente!!.readLines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        assertTrue(
            !codigo.contains("Ui."),
            "la bienvenida tiene fondo propio: un color del tema ahi se pierde en el tema contrario"
        )
        val sueltos = Regex("Color\\(0x|Color\\.(White|Black|Gray)")
            .findAll(codigo.substringAfter("fun WelcomeWizard")).count()
        assertEquals(0, sueltos, "hay colores sueltos fuera de WelcomeColors")
    }

    @Test
    fun `la pagina de privacidad no promete red cuando no la hay`() {
        assertEquals(R.string.welcome_body2, welcomePrivacyBody(updatesEnabled = true))
        assertEquals(R.string.welcome_body2_offline, welcomePrivacyBody(updatesEnabled = false))
        assertNotEquals(R.string.welcome_body2, R.string.welcome_body2_offline)
    }
}

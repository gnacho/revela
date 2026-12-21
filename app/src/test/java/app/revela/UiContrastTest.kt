package app.revela

import androidx.compose.ui.graphics.Color
import kotlin.math.pow
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Contraste de los graficos del editor contra el panel sobre el que se dibujan (#217).
 *
 * El histograma y la curva RGB se pintaban con un blanco fijo. Sobre el panel oscuro se
 * leian; sobre el claro daban 1,05:1 y 1,10:1 MEDIDOS a pixeles en el emulador, que no es
 * poco contraste: es ninguno. La diagonal de identidad tenia el mismo fallo al reves.
 *
 * Esto no es una prueba de que se vea bonito, es la medicion de entonces puesta por
 * escrito: si alguien devuelve un literal o baja el alfa, aqui se cae. El umbral es el
 * 3:1 que WCAG 2.1 pide a los graficos (1.4.11), no el 4,5:1 del texto.
 */
class UiContrastTest {

    @AfterTest
    fun restaurar() = Ui.setDark(false)

    private fun luminance(c: Color): Double {
        fun lin(v: Float): Double {
            val d = v.toDouble()
            return if (d <= 0.03928) d / 12.92 else ((d + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * lin(c.red) + 0.7152 * lin(c.green) + 0.0722 * lin(c.blue)
    }

    /** Contraste WCAG entre dos colores OPACOS. */
    private fun contrast(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    /** Lo que ve el ojo cuando [fg] se dibuja con [alpha] encima de [bg]. */
    private fun over(fg: Color, alpha: Float, bg: Color) = Color(
        red = bg.red + alpha * (fg.red - bg.red),
        green = bg.green + alpha * (fg.green - bg.green),
        blue = bg.blue + alpha * (fg.blue - bg.blue)
    )

    private fun porTema(bloque: (tema: String) -> Unit) {
        Ui.setDark(false)
        bloque("claro")
        Ui.setDark(true)
        bloque("oscuro")
    }

    @Test
    fun `las barras del histograma se ven en los dos temas`() = porTema { tema ->
        val visto = over(Ui.text, Ui.GRAPH_ALPHA, Ui.panel)
        val ratio = contrast(visto, Ui.panel)
        assertTrue(ratio >= 3.0, "histograma en tema $tema: %.2f:1".format(ratio))
    }

    @Test
    fun `los cinco canales de curvas se ven en los dos temas`() = porTema { tema ->
        CurveChannel.entries.forEach { c ->
            val ratio = contrast(Color(c.tint(Ui.dark)), Ui.panel)
            assertTrue(ratio >= 3.0, "canal ${c.name} en tema $tema: %.2f:1".format(ratio))
        }
    }

    @Test
    fun `la diagonal de identidad se ve y pisa a la rejilla`() = porTema { tema ->
        val diagonal = contrast(Ui.textDim, Ui.panel)
        val rejilla = contrast(Ui.line, Ui.panel)
        assertTrue(diagonal >= 3.0, "diagonal en tema $tema: %.2f:1".format(diagonal))
        assertTrue(
            diagonal > rejilla,
            "en tema $tema la rejilla ($rejilla) no puede leerse mejor que la diagonal ($diagonal)"
        )
    }

    @Test
    fun `cada canal cambia de tinte con el tema`() {
        CurveChannel.entries.forEach { c ->
            assertTrue(
                c.tintDark != c.tintLight,
                "el canal ${c.name} usa el mismo color en los dos paneles"
            )
            assertTrue(
                luminance(Color(c.tintDark)) > luminance(Color(c.tintLight)),
                "el tinte de ${c.name} para el panel oscuro tiene que ser el mas claro"
            )
        }
    }
}

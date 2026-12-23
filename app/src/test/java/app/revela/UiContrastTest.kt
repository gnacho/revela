package app.revela

import androidx.compose.ui.graphics.Color
import kotlin.math.pow
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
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

    /** Los cuatro fondos sobre los que se escribe. Un token de texto tiene que valer en todos. */
    private fun fondos() = mapOf("bg" to Ui.bg, "panel" to Ui.panel, "sheet" to Ui.sheet, "card" to Ui.card)

    /**
     * [Ui.textDim] colorea 41 `Text` de 10 a 16 sp. Nada de eso llega a los 18 pt que WCAG
     * llama texto grande, asi que el umbral es 4,5:1 y no el 3:1 de los graficos de arriba.
     *
     * Con el 8A8A8A de antes esto daba 2,69:1 sobre [Ui.bg] y 3,45:1 sobre [Ui.card], MEDIDOS
     * a pixeles en el emulador sobre las etiquetas de la rejilla y las fechas de la
     * biblioteca (#355). El tema oscuro ya pasaba; el claro no pasaba en ningun fondo.
     */
    @Test
    fun `el texto atenuado se lee sobre los cuatro fondos`() = porTema { tema ->
        fondos().forEach { (nombre, fondo) ->
            val ratio = contrast(Ui.textDim, fondo)
            assertTrue(ratio >= 4.5, "textDim sobre %s en tema %s: %.2f:1".format(nombre, tema, ratio))
        }
    }

    /** Y el texto normal, que si pasaba, para que nadie lo aclare sin darse cuenta. */
    @Test
    fun `el texto normal se lee sobre los cuatro fondos`() = porTema { tema ->
        fondos().forEach { (nombre, fondo) ->
            val ratio = contrast(Ui.text, fondo)
            assertTrue(ratio >= 4.5, "text sobre %s en tema %s: %.2f:1".format(nombre, tema, ratio))
        }
    }

    /**
     * La nota de la sesion va en azul, y el azul de los seleccionados no sirve para escribir:
     * 3,68:1 en claro y 3,59:1 en oscuro (#355). Por eso hay un token aparte.
     */
    @Test
    fun `la nota en azul se lee sobre los cuatro fondos`() = porTema { tema ->
        fondos().forEach { (nombre, fondo) ->
            val ratio = contrast(Ui.accentText, fondo)
            assertTrue(ratio >= 4.5, "accentText sobre %s en tema %s: %.2f:1".format(nombre, tema, ratio))
        }
    }

    /**
     * [Ui.icon] tinta la estrella de favorito apagada, la casilla sin marcar y el hueco sin
     * miniatura: cosas que hay que ver para poder tocarlas, con el 3:1 de WCAG 1.4.11.
     *
     * Antes iban con [Ui.line] y daban 1,80:1 en la estrella y 1,53:1 en la casilla, MEDIDOS
     * a pixeles (#354). Una marca que solo aparece cuando ya la has pulsado no es una marca.
     */
    @Test
    fun `los iconos que marcan algo se ven sobre los cuatro fondos`() = porTema { tema ->
        fondos().forEach { (nombre, fondo) ->
            val ratio = contrast(Ui.icon, fondo)
            assertTrue(ratio >= 3.0, "icon sobre %s en tema %s: %.2f:1".format(nombre, tema, ratio))
        }
    }

    /**
     * Y la frontera entre los dos grises: lo que marca algo tiene que leerse mejor que una
     * raya decorativa. Si [Ui.line] alcanza a [Ui.icon], volver a usarlo para una marca deja
     * de cantar y el fallo de #354 puede repetirse sin que nada se queje.
     */
    @Test
    fun `una raya decorativa se lee peor que un icono`() = porTema { tema ->
        val raya = contrast(Ui.line, Ui.panel)
        val marca = contrast(Ui.icon, Ui.panel)
        assertTrue(
            marca > raya,
            "en tema %s la raya (%.2f:1) no puede leerse mejor que el icono (%.2f:1)"
                .format(tema, raya, marca)
        )
    }

    /**
     * Y el acento se queda donde estaba. Si alguien "simplifica" juntando los dos tokens, o
     * el azul de escribir se vuelve el de rellenar, este test se cae: [Ui.accent] pinta la
     * estrella encendida y el borde del estilo elegido, que son graficos con umbral 3:1, y
     * oscurecerlos hasta 4,5:1 apaga la UI entera sin ninguna razon.
     */
    @Test
    fun `el acento de los seleccionados no es el de escribir`() = porTema { tema ->
        assertTrue(Ui.accent != Ui.accentText, "en tema $tema el acento y el texto en azul son el mismo color")
        val ratio = contrast(Ui.accent, Ui.sheet)
        assertTrue(ratio >= 3.0, "acento sobre sheet en tema $tema: %.2f:1".format(ratio))
    }

    /**
     * Subir el contraste de [Ui.textDim] no puede comerse la jerarquia: lo atenuado se tiene
     * que seguir leyendo como atenuado, o un panel se convierte en un muro de texto igual.
     */
    @Test
    fun `lo atenuado sigue siendo mas flojo que lo normal`() = porTema { tema ->
        val normal = contrast(Ui.text, Ui.panel)
        val atenuado = contrast(Ui.textDim, Ui.panel)
        assertTrue(
            normal > atenuado,
            "en tema %s lo atenuado (%.2f:1) no puede leerse mejor que lo normal (%.2f:1)"
                .format(tema, atenuado, normal)
        )
    }

    /**
     * Los menus y los dialogos no los pinta la aplicacion, los pinta Material desde
     * `surfaceContainer` y `surfaceContainerHigh`. Mientras el esquema no se los daba, usaba
     * los suyos: #F3EDF7 en los menus y #ECE6F0 en los dialogos, MEDIDOS en pantalla, dos
     * lilas en una paleta cuyos cuatro fondos son grises exactos (#357).
     *
     * Esto no se puede ver desde un test de Compose aqui, pero si se puede comprobar que el
     * esquema lleva los tokens: borrar una linea es la unica forma de perderlos.
     */
    @Test
    fun `los menus y los dialogos salen de la paleta`() = porTema { tema ->
        val esquema = Ui.colorScheme()
        assertEquals(Ui.sheet, esquema.surfaceContainer, "el fondo de los menus en tema $tema")
        assertEquals(Ui.sheet, esquema.surfaceContainerHigh, "el fondo de los dialogos en tema $tema")
    }

    /** Y el resto del esquema, que ya estaba bien y no tenia quien lo mirara. */
    @Test
    fun `el esquema entero sale de la paleta`() = porTema { tema ->
        val e = Ui.colorScheme()
        assertEquals(Ui.accent, e.primary, "primary en tema $tema")
        assertEquals(Ui.card, e.surface, "surface en tema $tema")
        assertEquals(Ui.text, e.onSurface, "onSurface en tema $tema")
        assertEquals(Ui.panel, e.surfaceVariant, "surfaceVariant en tema $tema")
        assertEquals(Ui.textDim, e.onSurfaceVariant, "onSurfaceVariant en tema $tema")
        assertEquals(Ui.bg, e.background, "background en tema $tema")
        assertEquals(Ui.text, e.onBackground, "onBackground en tema $tema")
    }

    /**
     * Y que la BASE del esquema sea la del tema, que es lo unico que decide el `if (dark)`
     * de [Ui.colorScheme]: los once roles que le pasamos salen de los tokens, y los tokens ya
     * cambian solos con [Ui.setDark].
     *
     * Por eso hay que mirar un rol que NO le pasamos. `error` vale: Material lo trae en
     * #B3261E claro y #F2B8B5 oscuro, asi que si alguien congelara la rama, un tema oscuro
     * se quedaria con los rojos, los grises y los bordes del claro para todo lo que no
     * enumeramos. Comprobado: con `if (false)` en su sitio, este test falla y los dos de
     * arriba pasan tan contentos.
     */
    @Test
    fun `la base del esquema es la del tema`() {
        Ui.setDark(false)
        val claro = Ui.colorScheme()
        Ui.setDark(true)
        val oscuro = Ui.colorScheme()
        assertTrue(claro.error != oscuro.error, "el esquema esta congelado en un solo tema")
        assertTrue(claro.surface != oscuro.surface, "la superficie no cambia con el tema")
        assertTrue(claro.surfaceContainerHigh != oscuro.surfaceContainerHigh, "el fondo de los dialogos no cambia")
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

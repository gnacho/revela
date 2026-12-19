package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Tipografias, preajustes de texto y estilos de marco (#41). */
class OverlayStylesTest {

    // --- Valores de fabrica -------------------------------------------------

    @Test
    fun `un texto recien creado se dibuja como antes del cambio`() {
        val e = Edit.TextOverlay(content = "hola")
        assertEquals(TextFont.SANS, e.font, "la fuente del sistema")
        assertEquals(1f, e.opacity, 1e-6f, "opaco")
        assertEquals(0f, e.rotationDeg, 1e-6f, "sin girar")
        assertEquals(0f, e.outlinePct, 1e-6f, "sin contorno")
        assertFalse(e.inverted, "pintado, no recortado")
    }

    @Test
    fun `un marco recien creado es el borde recto de siempre`() {
        assertEquals(FrameStyle.SOLID, Edit.Frame().style)
    }

    @Test
    fun `un texto guardado antes del cambio se lee con los valores de entonces`() {
        val e = EditStack.fromJson(
            """{"edits":[{"type":"textOverlay","content":"ayer","sizePct":0.1,"gravity":"bottom"}]}"""
        ).edits.first() as Edit.TextOverlay
        assertEquals("ayer", e.content)
        assertEquals(TextFont.SANS, e.font)
        assertEquals(1f, e.opacity, 1e-6f)
        assertEquals(0f, e.rotationDeg, 1e-6f)
        assertFalse(e.inverted)
    }

    @Test
    fun `un marco guardado antes del cambio se lee con el estilo de entonces`() {
        val e = EditStack.fromJson(
            """{"edits":[{"type":"frame","colorInt":4294967295,"widthPct":0.05}]}"""
        ).edits.first() as Edit.Frame
        assertEquals(FrameStyle.SOLID, e.style)
        assertEquals(0.05f, e.widthPct, 1e-6f)
    }

    // --- Ida y vuelta -------------------------------------------------------

    @Test
    fun `los campos nuevos del texto sobreviven a guardar y volver a leer`() {
        val e = Edit.TextOverlay(
            content = "firma", font = TextFont.CURSIVE, opacity = 0.4f,
            rotationDeg = -15f, outlinePct = 0.03f, inverted = true
        )
        val back = EditStack.fromJson(EditStack().apply { apply(e) }.toJson())
            .edits.first() as Edit.TextOverlay
        assertEquals(e, back)
    }

    @Test
    fun `el estilo del marco sobrevive a guardar y volver a leer`() {
        val e = Edit.Frame(widthPct = 0.08f, style = FrameStyle.FILM)
        val back = EditStack.fromJson(EditStack().apply { apply(e) }.toJson())
            .edits.first() as Edit.Frame
        assertEquals(FrameStyle.FILM, back.style)
        assertEquals(0.08f, back.widthPct, 1e-6f)
    }

    // --- Preajustes ---------------------------------------------------------

    @Test
    fun `un preajuste no toca lo que se ha escrito`() {
        val e = Edit.TextOverlay(content = "no me cambies")
        for (id in TextPreset.ids) {
            assertEquals("no me cambies", TextPreset.applyTo(e, id).content, "preajuste $id")
        }
    }

    @Test
    fun `cada preajuste deja un texto distinto`() {
        val base = Edit.TextOverlay(content = "x")
        val vistos = TextPreset.ids.map { TextPreset.applyTo(base, it) }.toSet()
        assertEquals(TextPreset.ids.size, vistos.size, "dos preajustes iguales sobran")
    }

    @Test
    fun `el preajuste llano devuelve los valores de fabrica`() {
        val tuneado = Edit.TextOverlay(
            content = "x", font = TextFont.MONO, opacity = 0.2f,
            rotationDeg = 44f, outlinePct = 0.1f, inverted = true
        )
        val llano = TextPreset.applyTo(tuneado, TextPreset.PLAIN)
        val fabrica = Edit.TextOverlay(content = "x")
        assertEquals(fabrica.font, llano.font)
        assertEquals(fabrica.opacity, llano.opacity, 1e-6f)
        assertEquals(fabrica.rotationDeg, llano.rotationDeg, 1e-6f)
        assertEquals(fabrica.outlinePct, llano.outlinePct, 1e-6f)
        assertFalse(llano.inverted)
    }

    @Test
    fun `el sello recorta y el contorno casi no rellena`() {
        val base = Edit.TextOverlay(content = "x")
        assertTrue(TextPreset.applyTo(base, TextPreset.STAMP).inverted, "el sello se recorta")
        val contorno = TextPreset.applyTo(base, TextPreset.OUTLINE)
        assertTrue(contorno.outlinePct > 0f, "el contorno necesita trazo")
        assertTrue(contorno.opacity < 0.3f, "y casi nada de relleno, salio ${contorno.opacity}")
    }

    @Test
    fun `los preajustes dan valores que la interfaz puede ensenar`() {
        val base = Edit.TextOverlay(content = "x")
        for (id in TextPreset.ids) {
            val e = TextPreset.applyTo(base, id)
            assertTrue(e.sizePct in 0.02f..0.5f, "$id: tamano fuera del deslizador, ${e.sizePct}")
            assertTrue(e.opacity in 0f..1f, "$id: opacidad fuera de rango, ${e.opacity}")
            assertTrue(e.outlinePct in 0f..0.15f, "$id: contorno fuera del deslizador")
            assertTrue(e.font in TextFont.ids, "$id: fuente desconocida, ${e.font}")
            assertTrue(e.gravity in listOf("top", "center", "bottom"), "$id: posicion rara")
        }
    }

    @Test
    fun `un preajuste desconocido no revienta`() {
        val e = TextPreset.applyTo(Edit.TextOverlay(content = "x"), "no-existe")
        assertEquals(TextFont.DEFAULT, e.font, "cae en el llano")
    }

    @Test
    fun `un preajuste no arrastra lo que hubiera antes`() {
        // Pulsar el mismo boton tiene que dar siempre el mismo texto, venga de donde
        // venga: si heredase la posicion o el giro del ajuste anterior, "Cita" saldria
        // arriba solo por haber pasado antes por "Titular".
        val sucio = Edit.TextOverlay(
            content = "x", gravity = "top", rotationDeg = 90f, font = TextFont.MONO,
            opacity = 0.1f, outlinePct = 0.12f, inverted = true
        )
        val limpio = Edit.TextOverlay(content = "x")
        for (id in TextPreset.ids) {
            assertEquals(
                TextPreset.applyTo(limpio, id), TextPreset.applyTo(sucio, id),
                "el preajuste $id depende del estado anterior"
            )
        }
    }

    // --- Catalogos ----------------------------------------------------------

    @Test
    fun `los catalogos no tienen repetidos y empiezan por el de siempre`() {
        assertEquals(TextFont.ids.size, TextFont.ids.toSet().size)
        assertEquals(FrameStyle.ids.size, FrameStyle.ids.toSet().size)
        assertEquals(ExpandFill.ids.size, ExpandFill.ids.toSet().size)
        assertEquals(TextFont.DEFAULT, TextFont.ids.first())
        assertEquals(FrameStyle.DEFAULT, FrameStyle.ids.first())
        assertEquals(ExpandFill.EDGE, ExpandFill.ids.first(), "el relleno de antes, el primero")
    }
}

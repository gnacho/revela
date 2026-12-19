package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Posicion libre del texto (#75). */
class TextPlacementTest {

    @Test
    fun `de fabrica el texto no esta colocado y manda la gravedad`() {
        // MUTACION: si alguien pone posX o posY a 0 por defecto, este test cae y con el
        // caeria el render de cualquier pila guardada antes de #75, porque el texto
        // pasaria a dibujarse en la esquina en vez de donde dice la gravedad.
        val t = Edit.TextOverlay()
        assertEquals(-1f, t.posX)
        assertEquals(-1f, t.posY)
        assertFalse(t.placed)
    }

    @Test
    fun `hace falta que las dos coordenadas esten puestas`() {
        // Media posicion no es una posicion: con una sola coordenada no se sabe donde
        // iria la otra, y dibujarla a medias daria un salto raro.
        assertFalse(Edit.TextOverlay(posX = 0.3f).placed)
        assertFalse(Edit.TextOverlay(posY = 0.3f).placed)
        assertTrue(Edit.TextOverlay(posX = 0.3f, posY = 0.7f).placed)
    }

    @Test
    fun `el cero cuenta como colocado`() {
        // El borde de arriba a la izquierda es un sitio legitimo; el centinela es el
        // negativo, no el cero.
        assertTrue(Edit.TextOverlay(posX = 0f, posY = 0f).placed)
    }

    @Test
    fun `la posicion viaja en la pila`() {
        val stack = EditStack()
        stack.apply(Edit.TextOverlay(content = "hola", posX = 0.23f, posY = 0.81f))
        val leido = EditStack.fromJson(stack.toJson()).edits
            .filterIsInstance<Edit.TextOverlay>()
            .single()
        assertEquals(0.23f, leido.posX, 0.001f)
        assertEquals(0.81f, leido.posY, 0.001f)
        assertTrue(leido.placed)
    }

    @Test
    fun `una pila vieja sin posicion se lee sin colocar`() {
        // Compatibilidad hacia atras: el JSON de antes de #75 no trae los campos.
        val json = """{"edits":[{"type":"textOverlay","content":"hola","gravity":"bottom"}]}"""
        val leido = EditStack.fromJson(json).edits
            .filterIsInstance<Edit.TextOverlay>()
            .single()
        assertFalse(leido.placed)
        assertEquals("bottom", leido.gravity)
    }

    @Test
    fun `los preajustes devuelven el texto a su gravedad`() {
        // Pulsar un preajuste tiene que dar siempre lo mismo. Si heredase la posicion
        // arrastrada, el preajuste "subtitulo" no quedaria abajo.
        val arrastrado = Edit.TextOverlay(content = "hola", posX = 0.1f, posY = 0.1f)
        for (id in TextPreset.ids) {
            val r = TextPreset.applyTo(arrastrado, id)
            assertFalse(r.placed, "preajuste $id deja el texto colocado")
        }
    }

    @Test
    fun `los preajustes no tocan el contenido`() {
        for (id in TextPreset.ids) {
            assertEquals(
                "hola",
                TextPreset.applyTo(Edit.TextOverlay(content = "hola"), id).content,
                id
            )
        }
    }
}

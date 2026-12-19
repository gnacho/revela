package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Estilo compartido desde otra app (#68). */
class IncomingLookTest {

    private val send = IncomingImage.ACTION_SEND

    @Test
    fun `un texto con la marca entra`() {
        val texto = "mira esto REVELA1:AAAA"
        assertEquals(texto, IncomingLook.textOf(send, "text/plain", texto))
    }

    @Test
    fun `un enlace cualquiera no abre el dialogo`() {
        // Compartir una url con esta app no tiene por que preguntar por estilos.
        assertNull(IncomingLook.textOf(send, "text/plain", "https://ejemplo.org/foto.jpg"))
    }

    @Test
    fun `una imagen compartida no es un estilo`() {
        assertNull(IncomingLook.textOf(send, "image/jpeg", null))
    }

    @Test
    fun `otra accion no trae estilos`() {
        assertNull(IncomingLook.textOf(IncomingImage.ACTION_EDIT, "text/plain", "REVELA1:AAAA"))
    }

    @Test
    fun `un texto vacio no cuenta`() {
        assertNull(IncomingLook.textOf(send, "text/plain", "   "))
        assertNull(IncomingLook.textOf(send, "text/plain", null))
    }

    @Test
    fun `una version futura tambien entra, para poder explicarla`() {
        // Si se filtrase aqui, el usuario no veria el aviso de version y no sabria por que
        // no pasa nada al compartir.
        assertEquals("REVELA9:AAAA", IncomingLook.textOf(send, "text/plain", "REVELA9:AAAA"))
    }

    @Test
    fun `un estilo exportado de verdad entra`() {
        val stack = EditStack().apply { apply(Edit.Exposure(0.2f)) }
        val texto = LookCodec.encode(CustomStyle("x", "Prueba", stack.toJson()))
        assertEquals(texto, IncomingLook.textOf(send, "text/plain", texto))
    }
}

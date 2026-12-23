package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Menu de un punto de Selectivo: copiar, pegar, restablecer (#388). */
class SelectivePointMenuTest {

    private val ojo = ControlPoint(
        x = 0.3f, y = 0.4f, brightness = 0.2f, contrast = -0.1f,
        saturation = 0.3f, structure = 0.4f, radius = 0.12f
    )

    @Test
    fun `pegar se lleva todos los ajustes y el radio al sitio nuevo`() {
        val otro = SelectivePointMenu.pasted(ojo, 0.7f, 0.45f)
        assertEquals(ojo.copy(x = 0.7f, y = 0.45f), otro)
    }

    @Test
    fun `pegar fuera del marco se queda en el borde`() {
        val p = SelectivePointMenu.pasted(ojo, 1.4f, -0.2f)
        assertEquals(1f, p.x)
        assertEquals(0f, p.y)
    }

    @Test
    fun `restablecer pone los ajustes a cero y deja sitio y radio`() {
        assertEquals(
            ControlPoint(x = 0.3f, y = 0.4f, radius = 0.12f),
            SelectivePointMenu.reset(ojo)
        )
    }

    @Test
    fun `solo se pega con algo copiado y con sitio`() {
        assertFalse(SelectivePointMenu.canPaste(null, 0))
        assertTrue(SelectivePointMenu.canPaste(ojo, 0))
        assertTrue(SelectivePointMenu.canPaste(ojo, SelectivePointMenu.MAX_POINTS - 1))
        assertFalse(SelectivePointMenu.canPaste(ojo, SelectivePointMenu.MAX_POINTS))
    }
}

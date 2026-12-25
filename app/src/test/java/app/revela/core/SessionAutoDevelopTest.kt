package app.revela.core

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SessionAutoDevelopTest {

    @Test
    fun `sin sesion o con sesion vacia abre Revelar`() {
        assertTrue(SessionAutoDevelop.opens(null, null))
        assertTrue(SessionAutoDevelop.opens(emptyList(), GeometryModel()))
    }

    @Test
    fun `con capas o con encuadre guardado no abre nada`() {
        assertFalse(SessionAutoDevelop.opens(listOf(Edit.Develop()), GeometryModel()))
        assertFalse(SessionAutoDevelop.opens(listOf(Edit.Details(structure = 0.3f)), null))
        assertFalse(SessionAutoDevelop.opens(emptyList(), GeometryModel(quarterTurns = 1)))
    }
}

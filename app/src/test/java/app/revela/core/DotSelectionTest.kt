package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * La regla del punto seleccionado/deseleccionado (#447).
 *
 * Protege el reparto de los toques entre las tres herramientas con punto: Selectivo anade
 * y deselecciona con el mismo gesto, y Vineta/Desenfoque mueven el centro solo cuando el
 * punto estaba ya deseleccionado. Si la regla cambia, estos tests caen antes de que el
 * dedo haga algo distinto en la pantalla.
 */
class DotSelectionTest {

    // --- Selectivo ---

    @Test
    fun `tocar un punto lo selecciona`() {
        val r = DotSelection.selective(selected = false, hit = true, canAdd = true)
        assertTrue(r.selected)
        assertEquals(DotSelection.Action.Select, r.action)
    }

    @Test
    fun `tocar un punto ya seleccionado lo deja seleccionado`() {
        val r = DotSelection.selective(selected = true, hit = true, canAdd = true)
        assertTrue(r.selected)
        assertEquals(DotSelection.Action.Select, r.action)
    }

    @Test
    fun `tocar un hueco con un punto seleccionado deselecciona`() {
        val r = DotSelection.selective(selected = true, hit = false, canAdd = true)
        assertFalse(r.selected)
        assertEquals(DotSelection.Action.Deselect, r.action)
    }

    @Test
    fun `tocar un hueco sin nada seleccionado anade un punto`() {
        val r = DotSelection.selective(selected = false, hit = false, canAdd = true)
        assertTrue(r.selected)
        assertEquals(DotSelection.Action.Add, r.action)
    }

    @Test
    fun `sin sitio para otro punto no se anade`() {
        // Ocho puntos puestos y nada seleccionado: el toque en el hueco no hace nada en vez
        // de pasarse del tope.
        val r = DotSelection.selective(selected = false, hit = false, canAdd = false)
        assertFalse(r.selected)
        assertEquals(DotSelection.Action.Nothing, r.action)
    }

    // --- Vineta y Desenfoque de lente ---

    @Test
    fun `tocar el centro lo selecciona`() {
        val r = DotSelection.center(selected = false, hit = true)
        assertTrue(r.selected)
        assertEquals(DotSelection.Action.Select, r.action)
    }

    @Test
    fun `tocar el centro ya seleccionado lo deja seleccionado`() {
        val r = DotSelection.center(selected = true, hit = true)
        assertTrue(r.selected)
        assertEquals(DotSelection.Action.Select, r.action)
    }

    @Test
    fun `tocar fuera con el centro seleccionado deselecciona`() {
        val r = DotSelection.center(selected = true, hit = false)
        assertFalse(r.selected)
        assertEquals(DotSelection.Action.Deselect, r.action)
    }

    @Test
    fun `tocar fuera sin seleccionar deja el toque al zoom`() {
        val r = DotSelection.center(selected = false, hit = false)
        assertFalse(r.selected)
        assertEquals(DotSelection.Action.Nothing, r.action)
    }
}

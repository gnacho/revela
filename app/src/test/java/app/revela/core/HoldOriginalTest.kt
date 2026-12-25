package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Manten pulsado para ver la original (#423): la maquina de estados del dedo. */
class HoldOriginalTest {

    private val timeout = 500L

    @Test
    fun `al bajar el dedo se espera sin mostrar`() {
        val s = HoldOriginal.down(1_000L)
        assertEquals(HoldOriginal.Phase.WAITING, s.phase)
        assertFalse(s.showing)
    }

    @Test
    fun `cumplido el timeout se muestra`() {
        val s = HoldOriginal.tick(HoldOriginal.down(1_000L), 1_500L, timeout)
        assertEquals(HoldOriginal.Phase.SHOWING, s.phase)
        assertTrue(s.showing)
    }

    @Test
    fun `el timeout se cumple justo en el borde`() {
        val s = HoldOriginal.tick(HoldOriginal.down(1_000L), 1_000L + timeout, timeout)
        assertTrue(s.showing)
    }

    @Test
    fun `antes del timeout no se muestra`() {
        val s = HoldOriginal.tick(HoldOriginal.down(1_000L), 1_000L + timeout - 1, timeout)
        assertEquals(HoldOriginal.Phase.WAITING, s.phase)
        assertFalse(s.showing)
    }

    @Test
    fun `moverse mas que el slop aborta la espera`() {
        val s = HoldOriginal.abort(HoldOriginal.down(1_000L))
        assertEquals(HoldOriginal.Phase.ABORTED, s.phase)
        assertFalse(s.showing)
    }

    @Test
    fun `moverse mientras se muestra deja de mostrar`() {
        val mostrando = HoldOriginal.tick(HoldOriginal.down(1_000L), 1_500L, timeout)
        val s = HoldOriginal.abort(mostrando)
        assertEquals(HoldOriginal.Phase.ABORTED, s.phase)
        assertFalse(s.showing)
    }

    @Test
    fun `abortar sin dedo no fabrica una espera`() {
        // Un movimiento perdido en reposo no puede arrancar el reconocedor.
        assertEquals(HoldOriginal.Phase.IDLE, HoldOriginal.abort(HoldOriginal.State()).phase)
    }

    @Test
    fun `tras abortar el timeout ya no puede salir`() {
        val abortado = HoldOriginal.abort(HoldOriginal.down(1_000L))
        val s = HoldOriginal.tick(abortado, 1_500L, timeout)
        assertEquals(HoldOriginal.Phase.ABORTED, s.phase)
        assertFalse(s.showing)
    }

    @Test
    fun `levantar el dedo vuelve al reposo`() {
        val s = HoldOriginal.up()
        assertEquals(HoldOriginal.Phase.IDLE, s.phase)
        assertFalse(s.showing)
    }

    @Test
    fun `el estado inicial no muestra nada`() {
        assertFalse(HoldOriginal.State().showing)
    }
}

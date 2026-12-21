package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Lo que tiene que cumplir un suceso de un solo uso (#207).
 *
 * El caso real es el codigo leido de una imagen: la segunda lectura del mismo codigo tiene
 * que llegar al campo igual que la primera, y una lectura ya recogida no puede volver a
 * rellenarlo sola mas tarde.
 */
class OneShotTest {

    @Test
    fun loQueTraeSaleLaPrimeraVez() {
        val suceso = OneShot("REVELA1:abc")
        assertEquals("REVELA1:abc", suceso.take(), "la primera recogida trae lo que se guardo")
    }

    @Test
    fun laSegundaRecogidaYaNoTraeNada() {
        val suceso = OneShot("REVELA1:abc")
        suceso.take()
        assertNull(suceso.take(), "lo que ya se recogio no se entrega otra vez")
        assertNull(suceso.take(), "ni a la tercera")
    }

    @Test
    fun pendienteHastaQueSeRecoge() {
        val suceso = OneShot("REVELA1:abc")
        assertTrue(suceso.pending, "recien creado esta pendiente")
        suceso.take()
        assertFalse(suceso.pending, "despues de recogerlo ya no queda nada")
    }

    @Test
    fun dosLecturasDelMismoCodigoSonDosSucesos() {
        // Esta es la razon de ser de la clase: lo que mira LaunchedEffect es si el valor
        // cambio, y dos lecturas iguales guardadas como texto a secas no cambian nada.
        val primera = OneShot("REVELA1:abc")
        val segunda = OneShot("REVELA1:abc")
        assertNotEquals(primera, segunda, "cada lectura es un suceso distinto")
        assertEquals("REVELA1:abc", primera.take(), "la primera lectura llega")
        assertEquals("REVELA1:abc", segunda.take(), "y la segunda tambien, aunque sea igual")
    }

    @Test
    fun recogerUnoNoVaciaElOtro() {
        val primera = OneShot("REVELA1:abc")
        val segunda = OneShot("REVELA1:abc")
        primera.take()
        assertTrue(segunda.pending, "cada suceso lleva su propia cuenta")
        assertEquals("REVELA1:abc", segunda.take(), "y entrega lo suyo")
    }

    @Test
    fun sirveParaCualquierCosaQueSeEntregueUnaVez() {
        val suceso = OneShot(42)
        assertEquals(42, suceso.take(), "no es solo para texto")
        assertNull(suceso.take(), "y se agota igual")
    }
}

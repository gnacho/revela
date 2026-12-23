package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * El gesto de parametros (#318): vertical elige, horizontal mueve.
 *
 * Las cuentas venian de dentro del bloque de Ajustar imagen, donde solo se podian probar a
 * mano en un dispositivo. Aqui se fijan los numeros que ya tenia, porque la gracia de
 * sacarlas no era cambiarlas: era que las demas herramientas pudieran usar EXACTAMENTE
 * estas.
 */
class ParamSwipeTest {

    @Test
    fun `un dedo quieto todavia no ha decidido nada`() {
        assertEquals(ParamSwipe.Mode.UNDECIDED, ParamSwipe.decide(0f, 0f))
    }

    @Test
    fun `el temblor de la mano no decide`() {
        // Justo en el umbral: 28 px en cualquier direccion sigue siendo apoyar el dedo.
        assertEquals(ParamSwipe.Mode.UNDECIDED, ParamSwipe.decide(28f, 28f))
        assertEquals(ParamSwipe.Mode.UNDECIDED, ParamSwipe.decide(-28f, -28f))
    }

    @Test
    fun `pasado el umbral, lo vertical elige parametro`() {
        assertEquals(ParamSwipe.Mode.PARAM, ParamSwipe.decide(10f, 40f))
        assertEquals(ParamSwipe.Mode.PARAM, ParamSwipe.decide(-10f, -40f))
    }

    @Test
    fun `pasado el umbral, lo horizontal mueve el valor`() {
        assertEquals(ParamSwipe.Mode.VALUE, ParamSwipe.decide(40f, 10f))
        assertEquals(ParamSwipe.Mode.VALUE, ParamSwipe.decide(-40f, 10f))
    }

    @Test
    fun `una diagonal perfecta mueve el valor, no cambia de parametro`() {
        // Empate a proposito hacia el valor: equivocarse moviendo un valor se arregla
        // siguiendo el dedo; equivocarse saltando de parametro deja el anterior tocado.
        assertEquals(ParamSwipe.Mode.VALUE, ParamSwipe.decide(50f, 50f))
    }

    @Test
    fun `bajar un paso entero avanza un parametro`() {
        assertEquals(1, ParamSwipe.paramIndex(startIndex = 0, totalYpx = 110f, count = 4))
    }

    @Test
    fun `bajar menos de un paso no cambia de parametro`() {
        assertEquals(0, ParamSwipe.paramIndex(startIndex = 0, totalYpx = 109f, count = 4))
    }

    @Test
    fun `subir desde el primero se queda en el primero`() {
        assertEquals(0, ParamSwipe.paramIndex(startIndex = 0, totalYpx = -500f, count = 4))
    }

    @Test
    fun `bajar mas alla del ultimo se queda en el ultimo`() {
        assertEquals(3, ParamSwipe.paramIndex(startIndex = 1, totalYpx = 5000f, count = 4))
    }

    @Test
    fun `subir y volver a bajar deja donde estaba`() {
        // Cuenta desde el principio del gesto, no por incrementos, asi que el viaje de ida y
        // vuelta no acumula error.
        val ida = ParamSwipe.paramIndex(startIndex = 2, totalYpx = -220f, count = 5)
        assertEquals(0, ida)
        assertEquals(2, ParamSwipe.paramIndex(startIndex = 2, totalYpx = 0f, count = 5))
    }

    @Test
    fun `una herramienta sin parametros no se cae`() {
        assertEquals(0, ParamSwipe.paramIndex(startIndex = 0, totalYpx = 300f, count = 0))
    }

    @Test
    fun `mover el dedo un ancho y ocho decimas barre el rango entero`() {
        // 1000 px de foto * 1,8 = 1800 px para ir de -1 a 1.
        val v = ParamSwipe.nextValue(-1f, dxPx = 1800f, viewportWpx = 1000f, min = -1f, max = 1f)
        assertEquals(1f, v, 1e-4f)
    }

    @Test
    fun `media pantalla mueve lo proporcional al rango, no un fijo`() {
        val estrecho = ParamSwipe.nextValue(0f, 180f, 1000f, min = 0f, max = 1f)
        val ancho = ParamSwipe.nextValue(0f, 180f, 1000f, min = -1f, max = 1f)
        assertEquals(0.1f, estrecho, 1e-4f)
        assertEquals(0.2f, ancho, 1e-4f, "el mismo dedo recorre el doble en un rango doble")
    }

    @Test
    fun `el valor no se sale del rango por mucho que siga el dedo`() {
        assertEquals(1f, ParamSwipe.nextValue(0.9f, 99999f, 1000f, 0f, 1f))
        assertEquals(0f, ParamSwipe.nextValue(0.1f, -99999f, 1000f, 0f, 1f))
    }

    @Test
    fun `un valor que ya venia fuera de rango se mete dentro`() {
        // Una sesion guardada a mano puede traer cualquier cosa; tocarla no debe dejarla peor.
        assertEquals(1f, ParamSwipe.nextValue(5f, 0f, 1000f, 0f, 1f))
    }

    @Test
    fun `sin ancho de foto el valor no se mueve`() {
        // El primer fotograma puede llegar con la vista sin medir: dividir ahi daba infinito.
        assertEquals(0.4f, ParamSwipe.nextValue(0.4f, 500f, 0f, 0f, 1f))
        assertTrue(ParamSwipe.nextValue(0.4f, 500f, -10f, 0f, 1f).isFinite())
    }

    @Test
    fun `sin ancho de foto un valor fuera de rango tambien se mete dentro`() {
        // Salir por la puerta de atras no es excusa para devolver un valor imposible.
        assertEquals(1f, ParamSwipe.nextValue(5f, 500f, 0f, 0f, 1f))
    }

    @Test
    fun `en una tableta el mismo gesto recorre menos`() {
        // El recorrido se mide en anchos de foto, no en pixeles, para que una pantalla grande
        // no vuelva el gesto nervioso.
        val movil = ParamSwipe.nextValue(0f, 200f, 1000f, 0f, 1f)
        val tableta = ParamSwipe.nextValue(0f, 200f, 2000f, 0f, 1f)
        assertTrue(tableta < movil, "mismo dedo, foto mas ancha, menos valor")
        assertEquals(movil / 2f, tableta, 1e-4f)
    }
}

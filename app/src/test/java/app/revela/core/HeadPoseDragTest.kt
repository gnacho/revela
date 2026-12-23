package app.revela.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** El arrastre que gira la cabeza (#330). */
class HeadPoseDragTest {

    private val ancho = 1000f

    @Test
    fun `la cara sigue al dedo en los dos ejes`() {
        // Un giro positivo desplaza la cara hacia el ojo derecho y hacia la barbilla
        // (HeadPoseMath), asi que el dedo a la derecha gira a la derecha y el dedo hacia
        // abajo inclina hacia abajo. Sin esto el gesto empujaria la cara al lado contrario
        // del dedo, que es el defecto mas facil de colar aqui.
        assertTrue(HeadPoseDrag.nextYaw(0f, 200f, ancho) > 0f)
        assertTrue(HeadPoseDrag.nextYaw(0f, -200f, ancho) < 0f)
        assertTrue(HeadPoseDrag.nextPitch(0f, 200f, ancho) > 0f)
        assertTrue(HeadPoseDrag.nextPitch(0f, -200f, ancho) < 0f)
    }

    @Test
    fun `el gesto para donde para el deslizador`() {
        // Un arrastre de diez pantallas no puede dejar la cabeza mas girada de lo que el
        // panel sabe decir: si el gesto pasara del tope, el deslizador se veria al final con
        // la cabeza todavia girando.
        assertEquals(HeadPoseDrag.MAX_DEG, HeadPoseDrag.nextYaw(0f, 10_000f, ancho), 1e-4f)
        assertEquals(-HeadPoseDrag.MAX_DEG, HeadPoseDrag.nextYaw(0f, -10_000f, ancho), 1e-4f)
        assertEquals(HeadPoseDrag.MAX_DEG, HeadPoseDrag.nextPitch(0f, 10_000f, ancho), 1e-4f)
        assertEquals(-HeadPoseDrag.MAX_DEG, HeadPoseDrag.nextPitch(0f, -10_000f, ancho), 1e-4f)
    }

    @Test
    fun `los dos ejes giran lo mismo con el mismo recorrido`() {
        // Girar y volver no es lo mismo que inclinar: si el eje vertical se midiera con el
        // alto de la foto, un arrastre en diagonal inclinaria mas que volveria solo porque la
        // foto fuese mas alta que ancha.
        assertEquals(
            HeadPoseDrag.nextYaw(0f, 180f, ancho),
            HeadPoseDrag.nextPitch(0f, 180f, ancho),
            1e-5f
        )
    }

    @Test
    fun `el recorrido es el mismo del resto de la aplicacion`() {
        // La cuenta no se reescribe aqui: es la de ParamSwipe, que es la que ya tiene el
        // dedo aprendido en las otras herramientas.
        assertEquals(
            ParamSwipe.nextValue(5f, 120f, ancho, -HeadPoseDrag.MAX_DEG, HeadPoseDrag.MAX_DEG),
            HeadPoseDrag.nextYaw(5f, 120f, ancho),
            1e-6f
        )
    }

    @Test
    fun `partir del valor que ya tenia la capa`() {
        // El arrastre continua desde donde dejo el deslizador, no desde cero: si no, tocar la
        // foto despues de mover el panel daria un salto.
        val desde = 12f
        val tras = HeadPoseDrag.nextYaw(desde, 90f, ancho)
        assertTrue(tras > desde)
        assertEquals(desde, HeadPoseDrag.nextYaw(desde, 0f, ancho), 1e-6f)
    }

    @Test
    fun `sin ancho de foto el giro se queda quieto`() {
        // Antes de la primera medida del visor el ancho es cero. Dividir por el daria un
        // infinito y la cabeza saltaria al tope en el primer pixel de arrastre.
        assertEquals(7f, HeadPoseDrag.nextYaw(7f, 300f, 0f), 1e-6f)
        assertEquals(7f, HeadPoseDrag.nextPitch(7f, 300f, 0f), 1e-6f)
    }

    @Test
    fun `el tope es el del panel`() {
        // El rango de los dos deslizadores sale de aqui; este test es lo que ata los dos
        // numeros, porque el panel es Compose y no se puede probar en esta maquina.
        assertEquals(30f, HeadPoseDrag.MAX_DEG, 1e-6f)
    }
}

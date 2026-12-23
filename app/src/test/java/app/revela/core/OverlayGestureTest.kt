package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Los dedos sobre una capa superpuesta (#316, #317).
 *
 * Lo que de verdad protegen estos tests es el pacto con el panel: el dedo NO puede dejar un
 * valor que el deslizador no sepa ensenar, porque entonces el panel diria un numero y la
 * foto ensenaria otro, que es el defecto de #156 otra vez.
 */
class OverlayGestureTest {

    private val g = OverlayGesture

    @Test
    fun `arrastrar media caja mueve media unidad`() {
        assertEquals(0.25f, g.moved(0f, 250f, 1000f, 0.5f), 1e-5f)
        assertEquals(-0.25f, g.moved(0f, -250f, 1000f, 0.5f), 1e-5f)
    }

    @Test
    fun `el arrastre se acumula sobre lo que ya habia`() {
        var v = 0f
        repeat(4) { v = g.moved(v, 50f, 1000f, 0.5f) }
        assertEquals(0.2f, v, 1e-5f)
    }

    @Test
    fun `la capa no se puede sacar del todo`() {
        // Si se pudiera, no habria forma de volver a agarrarla con el dedo.
        assertEquals(0.5f, g.moved(0.45f, 5000f, 1000f, 0.5f), 1e-5f)
        assertEquals(-0.5f, g.moved(-0.45f, -5000f, 1000f, 0.5f), 1e-5f)
    }

    @Test
    fun `una caja sin medir no mueve nada`() {
        // El primer fotograma puede llegar con la caja a cero; dividir ahi daria infinito y
        // la capa saltaria al tope.
        assertEquals(0.3f, g.moved(0.3f, 400f, 0f, 0.5f), 1e-5f)
        assertEquals(0.3f, g.movedInFrame(0.3f, 400f, 0f, 0.02f), 1e-5f)
    }

    @Test
    fun `el texto se queda dentro del marco con su margen`() {
        assertEquals(0.98f, g.movedInFrame(0.9f, 9999f, 1000f, 0.02f), 1e-5f)
        assertEquals(0.02f, g.movedInFrame(0.1f, -9999f, 1000f, 0.02f), 1e-5f)
        assertEquals(0.6f, g.movedInFrame(0.5f, 100f, 1000f, 0.02f), 1e-5f)
    }

    @Test
    fun `el pellizco multiplica y respeta los topes del deslizador`() {
        assertEquals(0.16f, g.scaled(0.08f, 2f, 0.02f, 0.6f), 1e-5f)
        assertEquals(0.6f, g.scaled(0.4f, 10f, 0.02f, 0.6f), 1e-5f)
        assertEquals(0.02f, g.scaled(0.08f, 0.01f, 0.02f, 0.6f), 1e-5f)
    }

    @Test
    fun `sin dos dedos el tamano se queda como estaba`() {
        // El detector manda 1 cuando no hay pellizco, y puede mandar 0 cuando todavia no
        // sabe: ni uno ni otro pueden encoger la capa.
        assertEquals(0.08f, g.scaled(0.08f, 1f, 0.02f, 0.6f), 1e-5f)
        assertEquals(0.08f, g.scaled(0.08f, 0f, 0.02f, 0.6f), 1e-5f)
        assertEquals(0.08f, g.scaled(0.08f, -2f, 0.02f, 0.6f), 1e-5f)
    }

    @Test
    fun `girar suma grados`() {
        assertEquals(30f, g.turnedWrapping(0f, 30f), 1e-4f)
        assertEquals(-10f, g.turnedWrapping(20f, -30f), 1e-4f)
        assertEquals(20f, g.turnedClamped(0f, 20f, -45f, 45f), 1e-4f)
    }

    @Test
    fun `el texto da la vuelta entera sin topar`() {
        // El deslizador del texto cubre el circulo completo, asi que pasado el medio giro se
        // sale por el otro lado en vez de quedarse clavado en 180.
        assertEquals(-170f, g.turnedWrapping(170f, 20f), 1e-4f)
        assertEquals(170f, g.turnedWrapping(-170f, -20f), 1e-4f)
        var a = 0f
        repeat(36) { a = g.turnedWrapping(a, 10f) }
        assertEquals(0f, a, 1e-3f, "una vuelta entera tiene que volver al principio")
    }

    @Test
    fun `girar nunca sale del rango que el panel sabe ensenar`() {
        var a = 0f
        listOf(90f, 90f, 90f, 90f, 90f, -400f, 1000f, -37.5f, 0.1f).forEach {
            a = g.turnedWrapping(a, it)
            assertTrue(a >= -180f && a <= 180f, "el deslizador del texto no llega a $a")
        }
        var b = 0f
        listOf(30f, 30f, 30f, -200f, 500f).forEach {
            b = g.turnedClamped(b, it, -45f, 45f)
            assertTrue(b >= -45f && b <= 45f, "el deslizador de la doble exposicion no llega a $b")
        }
    }

    @Test
    fun `medio giro se queda en el extremo positivo`() {
        // -180 y 180 son el mismo angulo. Escoger siempre el mismo evita que el deslizador
        // salte de un extremo al otro por un giro de nada.
        assertEquals(180f, g.turnedWrapping(170f, 10f), 1e-4f)
        assertEquals(180f, g.turnedWrapping(-170f, -10f), 1e-4f)
    }

    @Test
    fun `un dedo solo mueve, ni agranda ni gira`() {
        // La regresion que importa: arrastrar con un dedo tiene que dejar el tamano y la
        // inclinacion intactos, porque el detector manda zoom 1 y giro 0.
        val size0 = 0.08f
        val rot0 = 12f
        assertEquals(size0, g.scaled(size0, 1f, 0.02f, 0.6f), 1e-6f)
        assertEquals(rot0, g.turnedWrapping(rot0, 0f), 1e-6f)
        assertEquals(rot0, g.turnedClamped(rot0, 0f, -45f, 45f), 1e-6f)
    }

    @Test
    fun `los topes son los del panel`() {
        // Si alguien toca un deslizador y no esta constante, el dedo y el panel dejarian de
        // coincidir. Estan aqui a proposito para que el cambio rompa este test.
        assertEquals(0.02f, OverlayGesture.Text.SIZE_MIN)
        assertEquals(0.6f, OverlayGesture.Text.SIZE_MAX)
        assertEquals(0.02f, OverlayGesture.Text.MARGIN)
        assertEquals(0.5f, OverlayGesture.DoubleExpo.OFFSET_LIMIT)
        assertEquals(0.5f, OverlayGesture.DoubleExpo.SCALE_MIN)
        assertEquals(2f, OverlayGesture.DoubleExpo.SCALE_MAX)
        assertEquals(-45f, OverlayGesture.DoubleExpo.ROTATION_MIN)
        assertEquals(45f, OverlayGesture.DoubleExpo.ROTATION_MAX)
    }

    @Test
    fun `el valor de partida se normaliza aunque venga de fuera`() {
        // Un .json escrito a mano o de una version anterior puede traer 400 grados; el
        // primer giro tiene que devolverlo al circulo en vez de arrastrar el disparate.
        assertTrue(g.turnedWrapping(400f, 0f) in -180f..180f)
        assertEquals(40f, g.turnedWrapping(400f, 0f), 1e-3f)
        assertEquals(-40f, g.turnedWrapping(-400f, 0f), 1e-3f)
    }
}

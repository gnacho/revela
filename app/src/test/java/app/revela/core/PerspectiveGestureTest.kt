package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Los dedos sobre Perspectiva (#448).
 *
 * Protegen tres cosas: que el dedo no deje un angulo que el deslizador no sepa ensenar
 * (#156), que el signo sea el de una bola de control y no uno al azar, y que el pellizco
 * escale el plano sin deformarlo aunque toque el margen.
 */
class PerspectiveGestureTest {

    private val g = PerspectiveGesture

    private fun alturaIzquierda(c: PerspectiveCorners) = c.blY - c.tlY
    private fun alturaDerecha(c: PerspectiveCorners) = c.brY - c.trY
    private fun anchoArriba(c: PerspectiveCorners) = c.trX - c.tlX
    private fun anchoAbajo(c: PerspectiveCorners) = c.brX - c.blX

    @Test
    fun `cada modo usa los dedos que le tocan`() {
        assertTrue(g.dragTurns("rotate"))
        assertFalse(g.dragTurns("tilt"))
        assertTrue(g.dragTilts("tilt"))
        assertFalse(g.dragTilts("free"))
        assertFalse(g.dragTilts("scale"))
        assertTrue(g.twistRolls("rotate"))
        assertFalse(g.twistRolls("scale"))
        assertTrue(g.pinchScales("scale"))
        assertTrue(g.pinchScales("free"))
        assertTrue(g.pinchScales("tilt"))
        assertFalse(g.pinchScales("rotate"))
    }

    @Test
    fun `recorrer la caja entera barre el deslizador de tope a tope`() {
        assertEquals(60f, g.dragDegrees(1000f, 1000f, 30f), 1e-4f)
        assertEquals(-15f, g.dragDegrees(-250f, 1000f, 30f), 1e-4f)
        // Un cuarto de caja desde cero son 15 grados, con el signo de la bola de control.
        assertEquals(-15f, g.yawAfterDrag(0f, 250f, 1000f), 1e-4f)
        assertEquals(15f, g.pitchAfterDrag(0f, 250f, 1000f), 1e-4f)
    }

    @Test
    fun `una caja sin medir no gira nada`() {
        assertEquals(0f, g.dragDegrees(300f, 0f, 30f))
        assertEquals(5f, g.yawAfterDrag(5f, 300f, 0f))
        assertEquals(-5f, g.pitchAfterDrag(-5f, 300f, 0f))
    }

    @Test
    fun `los angulos no pasan de los topes de los deslizadores`() {
        assertEquals(-30f, g.yawAfterDrag(0f, 99999f, 1000f))
        assertEquals(30f, g.yawAfterDrag(0f, -99999f, 1000f))
        assertEquals(30f, g.pitchAfterDrag(0f, 99999f, 1000f))
        assertEquals(-30f, g.pitchAfterDrag(0f, -99999f, 1000f))
        assertEquals(20f, g.rollAfterTwist(15f, 90f))
        assertEquals(-20f, g.rollAfterTwist(-15f, -90f))
        assertEquals(3f, g.rollAfterTwist(3f, Float.NaN))
    }

    @Test
    fun `arrastrar a la derecha aleja el borde derecho`() {
        val c = PerspectiveMath.rotatedPlane(g.yawAfterDrag(0f, 300f, 1000f), 0f, 0f)
        assertTrue(alturaDerecha(c) < alturaIzquierda(c))
        val d = PerspectiveMath.rotatedPlane(g.yawAfterDrag(0f, -300f, 1000f), 0f, 0f)
        assertTrue(alturaDerecha(d) > alturaIzquierda(d))
    }

    @Test
    fun `arrastrar hacia abajo aleja el borde de abajo`() {
        val c = PerspectiveMath.rotatedPlane(0f, g.pitchAfterDrag(0f, 300f, 1000f), 0f)
        assertTrue(anchoAbajo(c) < anchoArriba(c))
        val d = PerspectiveMath.rotatedPlane(0f, g.pitchAfterDrag(0f, -300f, 1000f), 0f)
        assertTrue(anchoAbajo(d) > anchoArriba(d))
    }

    @Test
    fun `girar los dedos en el sentido del reloj gira la foto en ese sentido`() {
        // En pantalla la y crece hacia abajo: el giro horario baja la esquina de arriba a
        // la derecha.
        val c = PerspectiveMath.rotatedPlane(0f, 0f, g.rollAfterTwist(0f, 10f))
        assertTrue(c.trY > 0f)
        assertTrue(c.tlY < 0f)
    }

    @Test
    fun `el pellizco escala alrededor del centro sin deformar`() {
        val base = PerspectiveCorners(0.2f, 0.2f, 0.8f, 0.2f, 0.8f, 0.8f, 0.2f, 0.8f)
        val c = g.scaled(base, 0.5f)
        assertEquals(0.35f, c.tlX, 1e-5f)
        assertEquals(0.35f, c.tlY, 1e-5f)
        assertEquals(0.65f, c.brX, 1e-5f)
        assertEquals(0.65f, c.brY, 1e-5f)
        val d = g.scaled(base, 1.5f)
        assertEquals(0.05f, d.tlX, 1e-5f)
        assertEquals(0.95f, d.brY, 1e-5f)
    }

    @Test
    fun `el pellizco se para cuando la primera esquina toca el margen`() {
        // El rectangulo entero solo puede crecer hasta que las esquinas lleguen a -0,2 y
        // 1,2: factor 1,4, igual para todas, asi que sigue siendo un rectangulo.
        val c = g.scaled(PerspectiveCorners.IDENTITY, 5f)
        assertEquals(-0.2f, c.tlX, 1e-5f)
        assertEquals(1.2f, c.brX, 1e-5f)
        assertEquals(-0.2f, c.trY, 1e-5f)
        assertEquals(c.trX - c.tlX, c.brY - c.trY, 1e-5f)
    }

    @Test
    fun `el pellizco no encoge el plano por debajo del lado minimo`() {
        val c = g.scaled(PerspectiveCorners.IDENTITY, 0.001f)
        assertEquals(g.MIN_EXTENT, c.trX - c.tlX, 1e-5f)
        assertEquals(g.MIN_EXTENT, c.blY - c.tlY, 1e-5f)
    }

    @Test
    fun `un pellizco sin factor valido no mueve nada`() {
        val base = PerspectiveCorners(0.1f, 0.1f, 0.9f, 0f, 1f, 1f, 0f, 0.9f)
        assertEquals(base, g.scaled(base, 0f))
        assertEquals(base, g.scaled(base, -2f))
        assertEquals(base, g.scaled(base, Float.NaN))
        assertEquals(base, g.scaled(base, 1f))
    }

    @Test
    fun `inclinar conserva la correccion que ya habia y respeta el margen`() {
        val base = PerspectiveCorners(0.1f, 0f, 0.9f, 0f, 1f, 1f, 0f, 1f)
        assertEquals(base, g.tilted(base, 0f, 0f))
        val c = g.tilted(base, -15f, 0f)
        // Derecha alejada: el borde derecho se encoge respecto a como estaba.
        assertTrue(alturaDerecha(c) < alturaDerecha(base))
        val lejos = g.tilted(PerspectiveCorners(-0.2f, -0.2f, 1.2f, -0.2f, 1.2f, 1.2f, -0.2f, 1.2f), 30f, 30f)
        for (v in listOf(lejos.tlX, lejos.tlY, lejos.trX, lejos.trY, lejos.brX, lejos.brY, lejos.blX, lejos.blY)) {
            assertTrue(v in g.CORNER_MIN..g.CORNER_MAX)
        }
    }

    @Test
    fun `el arrastre se calcula desde el principio y no desde el evento anterior`() {
        val base = PerspectiveCorners.IDENTITY
        // Ida y vuelta pasando por el tope: al volver al punto de partida el plano tiene que
        // estar como al empezar. Acumular sobre el resultado recortado no volveria.
        val d = PerspectiveGesture.Drag(base, -1).moved(5000f, 0f).moved(-5000f, 0f)
        assertEquals(base, d.tilted(1000f, 1000f))
        val e = PerspectiveGesture.Drag(base, -1).moved(250f, 0f)
        assertEquals(g.tilted(base, -15f, 0f), e.tilted(1000f, 1000f))
    }

    @Test
    fun `el tirador se mueve lo que recorre el dedo`() {
        val d = PerspectiveGesture.Drag(PerspectiveCorners.IDENTITY, 1, 1f, 0.5f).moved(-100f, 20f).moved(-100f, 0f)
        val (u, v) = d.handleTarget(1000f, 400f)
        assertEquals(0.8f, u, 1e-5f)
        assertEquals(0.55f, v, 1e-5f)
        val (u0, v0) = d.handleTarget(0f, 0f)
        assertEquals(1f, u0)
        assertEquals(0.5f, v0)
    }
}

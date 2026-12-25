package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Los dedos sobre el desenfoque de lente (#422).
 *
 * Lo que de verdad protegen estos tests es el pacto con el panel: el dedo NO puede dejar un
 * valor que el deslizador no sepa ensenar, porque entonces el panel diria un numero y la
 * foto ensenaria otro, que es el defecto de #156 otra vez.
 */
class LensBlurGestureTest {

    private val g = LensBlurGesture

    @Test
    fun `arrastrar mueve el centro con la conversion del recorte`() {
        // Sin recorte, media caja son media unidad.
        assertEquals(0.75f, g.movedCenter(0.5f, 250f, 1000f, 1f), 1e-5f)
        // Con un recorte que ensena media foto, recorrer media caja mueve un cuarto.
        assertEquals(0.75f, g.movedCenter(0.5f, 500f, 1000f, 0.5f), 1e-5f)
    }

    @Test
    fun `el centro no se sale de la foto`() {
        assertEquals(1f, g.movedCenter(0.9f, 9999f, 1000f, 1f), 1e-5f)
        assertEquals(0f, g.movedCenter(0.1f, -9999f, 1000f, 1f), 1e-5f)
    }

    @Test
    fun `una caja sin medir no mueve el centro`() {
        // El primer fotograma puede llegar con la caja a cero; dividir ahi daria infinito y
        // el centro saltaria al tope o dejaria de dibujarse.
        assertEquals(0.3f, g.movedCenter(0.3f, 400f, 0f, 1f), 1e-5f)
    }

    @Test
    fun `el pellizco agranda la zona nitida dentro del tope del deslizador`() {
        assertEquals(0.4f, g.scaledRadius(0.2f, 2f), 1e-5f)
        assertEquals(1f, g.scaledRadius(0.6f, 10f), 1e-5f)
        // Encoger tambien es proporcional y nunca se sale por abajo.
        assertEquals(0.00005f, g.scaledRadius(0.05f, 0.001f), 1e-6f)
    }

    @Test
    fun `sin dos dedos la zona nitida se queda como estaba`() {
        // El detector manda 1 cuando no hay pellizco, y puede mandar 0 cuando todavia no
        // sabe: ni uno ni otro pueden encoger la zona nitida.
        assertEquals(0.2f, g.scaledRadius(0.2f, 1f), 1e-5f)
        assertEquals(0.2f, g.scaledRadius(0.2f, 0f), 1e-5f)
        assertEquals(0.2f, g.scaledRadius(0.2f, -2f), 1e-5f)
    }

    @Test
    fun `girar suma grados y se queda en el rango del panel`() {
        assertEquals(30f, g.turnedAngle(0f, 30f), 1e-4f)
        assertEquals(120f, g.turnedAngle(90f, 30f), 1e-4f)
        assertEquals(180f, g.turnedAngle(170f, 30f), 1e-4f)
        assertEquals(0f, g.turnedAngle(10f, -30f), 1e-4f)
    }

    @Test
    fun `un dedo mueve el centro y deja intactos radio y angulo`() {
        // El detector manda zoom 1 y giro 0 con un solo dedo: arrastrar tiene que mover el
        // centro sin tocar el tamano ni la inclinacion.
        val e = Edit.LensBlur(
            shape = BlurShape.LINEAR, centerX = 0.5f, centerY = 0.5f,
            radius = 0.3f, angleDeg = 45f
        )
        val r = g.apply(
            e, panX = 100f, panY = 0f, zoom = 1f, rotationDeg = 0f,
            boxW = 1000f, boxH = 1000f, cropWidthNorm = 1f, cropHeightNorm = 1f
        )
        assertEquals(0.6f, r.centerX, 1e-5f)
        assertEquals(0.5f, r.centerY, 1e-5f)
        assertEquals(0.3f, r.radius, 1e-6f)
        assertEquals(45f, r.angleDeg, 1e-4f)
    }

    @Test
    fun `en un circulo girar no toca el angulo`() {
        // Un circulo girado es el mismo circulo: el panel esconde el deslizador y el gesto
        // no puede dejar un angulo escondido que reaparezca al cambiar de forma.
        val e = Edit.LensBlur(shape = BlurShape.CIRCULAR, angleDeg = 10f)
        val r = g.apply(e, 0f, 0f, 1f, 45f, 1000f, 1000f, 1f, 1f)
        assertEquals(10f, r.angleDeg, 1e-4f)
    }

    @Test
    fun `en una forma con orientacion girar si toca el angulo`() {
        for (forma in listOf(BlurShape.ELLIPTICAL, BlurShape.LINEAR)) {
            val e = Edit.LensBlur(shape = forma, angleDeg = 45f)
            val r = g.apply(e, 0f, 0f, 1f, 15f, 1000f, 1000f, 1f, 1f)
            assertEquals(60f, r.angleDeg, 1e-4f, forma)
        }
    }

    @Test
    fun `el dedo nunca sale del rango que el panel sabe ensenar`() {
        val e = Edit.LensBlur(shape = BlurShape.LINEAR, centerX = 0.5f, centerY = 0.5f)
        var cur = e
        val panes = listOf(200f, -9999f, 0f, 9999f, -50f)
        val zooms = listOf(0f, 0.01f, 1f, 5f, 100f)
        val giros = listOf(400f, -400f, 0f, 30f, -30f)
        for (i in panes.indices) {
            cur = g.apply(
                cur, panes[i], panes[i], zooms[i], giros[i],
                1000f, 1000f, 1f, 1f
            )
            assertTrue(cur.centerX in 0f..1f, "centerX fuera: ${cur.centerX}")
            assertTrue(cur.centerY in 0f..1f, "centerY fuera: ${cur.centerY}")
            assertTrue(cur.radius in 0f..1f, "radius fuera: ${cur.radius}")
            assertTrue(cur.angleDeg in 0f..ToolParams.ANGLE_SPAN_DEG, "angulo fuera: ${cur.angleDeg}")
        }
    }

    @Test
    fun `los topes son los del panel`() {
        // Si alguien toca un deslizador y no esta constante, el dedo y el panel dejarian de
        // coincidir. Estan aqui a proposito para que el cambio rompa este test.
        val radio = ToolParams.of(Edit.LensBlur()).first { it.id == ToolParams.RADIUS }
        assertEquals(LensBlurGesture.RADIUS_MIN, radio.min)
        assertEquals(LensBlurGesture.RADIUS_MAX, radio.max)

        val angulo = ToolParams.of(Edit.LensBlur(shape = BlurShape.LINEAR))
            .first { it.id == ToolParams.ANGLE }
        assertEquals(0f, angulo.min * ToolParams.ANGLE_SPAN_DEG)
        assertEquals(ToolParams.ANGLE_SPAN_DEG, angulo.max * ToolParams.ANGLE_SPAN_DEG)
    }

    // --- el tirador: un dedo agarra el centro, el resto desliza parametros (#422) ---

    @Test
    fun `un toque sobre el centro agarra el tirador`() {
        // Centro en mitad de una caja 1000x1000 sin recorte: (500, 500).
        assertTrue(g.grabsCenter(500f, 500f, 0.5f, 0.5f, 1000f, 1000f, 0f, 0f, 1f, 1f, 48f))
        // Justo en el borde del radio.
        assertTrue(g.grabsCenter(548f, 500f, 0.5f, 0.5f, 1000f, 1000f, 0f, 0f, 1f, 1f, 48f))
        // Un pixel fuera ya no.
        assertTrue(!g.grabsCenter(549f, 500f, 0.5f, 0.5f, 1000f, 1000f, 0f, 0f, 1f, 1f, 48f))
    }

    @Test
    fun `un toque lejos del centro no agarra`() {
        assertTrue(!g.grabsCenter(0f, 0f, 0.5f, 0.5f, 1000f, 1000f, 0f, 0f, 1f, 1f, 48f))
        assertTrue(!g.grabsCenter(500f, 800f, 0.5f, 0.5f, 1000f, 1000f, 0f, 0f, 1f, 1f, 48f))
    }

    @Test
    fun `el recorte mueve el tirador en la caja`() {
        // Con un recorte que empieza a la mitad (cropLeft=0.5, width=0.5), el centro 0.75 de
        // la foto cae en la mitad de la caja, no en el 75% de su ancho.
        assertTrue(g.grabsCenter(500f, 500f, 0.75f, 0.75f, 1000f, 1000f, 0.5f, 0.5f, 0.5f, 0.5f, 48f))
        assertTrue(!g.grabsCenter(750f, 750f, 0.75f, 0.75f, 1000f, 1000f, 0.5f, 0.5f, 0.5f, 0.5f, 48f))
    }
}

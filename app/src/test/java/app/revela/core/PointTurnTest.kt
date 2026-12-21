package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Los puntos colocados giran con la foto (#182).
 *
 * Lo que se fija no es la formula, es la correspondencia, igual que en [FaceTurnTest]: el
 * punto tiene que acabar donde acaba el pixel que tenia debajo, y de eso responde
 * [FrameMath.rotateQuarter]. Cada tipo de punto tiene su caso, porque el fallo no estaba en
 * la cuenta sino en los sitios donde no se llamaba a ninguna.
 */
class PointTurnTest {

    private val MARCA = 0xFFFF0000.toInt()

    /** Donde acaba el pixel (ix, iy) de un lienzo w x h tras girarlo, en fracciones. */
    private fun pixelGirado(ix: Int, iy: Int, w: Int, h: Int, turns: Int): Pair<Float, Float> {
        val px = IntArray(w * h)
        px[iy * w + ix] = MARCA
        val (r, rw, rh) = FrameMath.rotateQuarter(px, w, h, turns)
        val i = r.indexOfFirst { it == MARCA }
        assertTrue(i >= 0, "la marca se perdio al girar $turns cuartos")
        return (i % rw + 0.5f) / rw to (i / rw + 0.5f) / rh
    }

    /** De cada edit con puntos, donde esta el punto que hay que mirar. */
    private val lectores: Map<String, Pair<(Float, Float) -> Edit, (Edit) -> Pair<Float, Float>>> = mapOf(
        "vineta" to Pair(
            { x: Float, y: Float -> Edit.Vignette(strength = 0.5f, centerX = x, centerY = y) },
            { e: Edit -> (e as Edit.Vignette).centerX to e.centerY }
        ),
        "selective" to Pair(
            { x: Float, y: Float -> Edit.Selective(points = listOf(ControlPoint(x, y))) },
            { e: Edit -> (e as Edit.Selective).points[0].let { it.x to it.y } }
        ),
        "texto arrastrado" to Pair(
            { x: Float, y: Float -> Edit.TextOverlay(content = "hola", posX = x, posY = y) },
            { e: Edit -> (e as Edit.TextOverlay).posX to e.posY }
        ),
        "pose de cabeza" to Pair(
            { x: Float, y: Float -> Edit.HeadPose(leftEye = ControlPoint(x, y)) },
            { e: Edit -> (e as Edit.HeadPose).leftEye!!.let { it.x to it.y } }
        ),
        "vintage" to Pair(
            { x: Float, y: Float -> Edit.Vintage(strength = 0.5f, centerX = x, centerY = y) },
            { e: Edit -> (e as Edit.Vintage).centerX to e.centerY }
        ),
        "enfoque" to Pair(
            { x: Float, y: Float -> Edit.LensBlur(centerX = x, centerY = y) },
            { e: Edit -> (e as Edit.LensBlur).centerX to e.centerY }
        ),
        "sanado" to Pair(
            { x: Float, y: Float ->
                Edit.Heal(strokes = listOf(HealStroke(radiusNorm = 0.1f, xs = listOf(x), ys = listOf(y))))
            },
            { e: Edit -> (e as Edit.Heal).strokes[0].let { it.xs[0] to it.ys[0] } }
        ),
        "pincel" to Pair(
            { x: Float, y: Float ->
                Edit.Brush(strokes = listOf(HealStroke(radiusNorm = 0.1f, xs = listOf(x), ys = listOf(y))))
            },
            { e: Edit -> (e as Edit.Brush).strokes[0].let { it.xs[0] to it.ys[0] } }
        )
    )

    @Test
    fun `cada punto colocado acaba donde acaba el pixel que tenia debajo`() {
        val w = 40
        val h = 24
        for ((nombre, par) in lectores) {
            val (construye, lee) = par
            for (turns in 0..3) {
                for ((ix, iy) in listOf(9 to 7, 32 to 2, 0 to 23)) {
                    val (destX, destY) = pixelGirado(ix, iy, w, h, turns)
                    val girado = lee(PointTurn.edit(construye((ix + 0.5f) / w, (iy + 0.5f) / h), turns))
                    assertEquals(destX, girado.first, 0.001f, "$nombre, giro $turns, pixel ($ix, $iy): la x no cuadra")
                    assertEquals(destY, girado.second, 0.001f, "$nombre, giro $turns, pixel ($ix, $iy): la y no cuadra")
                }
            }
        }
    }

    @Test
    fun `la mascara de una capa gira con ella`() {
        // Una mascara es la forma de una capa y esta en las mismas fracciones: si la capa
        // sigue a la foto y su mascara no, la capa se aplica en el sitio correcto con el
        // recorte de otro sitio, que es peor que no girar nada.
        val w = 40
        val h = 24
        val m = LayerMask(strokes = listOf(HealStroke(radiusNorm = 0.2f, xs = listOf(0.2375f), ys = listOf(0.3125f))))
        for (turns in 1..3) {
            val (destX, destY) = pixelGirado(9, 7, w, h, turns)
            val g = PointTurn.mask(m, turns).strokes[0]
            assertEquals(destX, g.xs[0], 0.001f, "giro $turns: la x de la mascara no cuadra")
            assertEquals(destY, g.ys[0], 0.001f, "giro $turns: la y de la mascara no cuadra")
            assertEquals(m.strokes[0].radiusNorm, g.radiusNorm, "giro $turns: el radio del trazo ha cambiado")
            assertEquals(m.inverted, PointTurn.mask(m, turns).inverted, "giro $turns: se ha perdido la inversion")
        }
    }

    @Test
    fun `girar y volver no mueve los puntos ni un pixel`() {
        // El usuario que gira sin querer y lo deshace girando al otro lado no puede acabar
        // con los puntos corridos.
        //
        // Lo que NO se puede exigir es igualdad bit a bit: el giro refleja con 1-x, y
        // 1f - (1f - 0.137f) vale 0.13699996, a un ulp del numero de partida. Lo que se
        // exige es lo que de verdad importa, que el punto siga cayendo en el MISMO pixel,
        // y con margen: en un lienzo de 100.000 px de ancho, que ninguna foto tiene.
        val lienzo = 100_000
        for (x in listOf(0f, 0.137f, 0.5f, 0.98f)) {
            for (y in listOf(0f, 0.241f, 0.5f, 1f)) {
                for (turns in 1..3) {
                    val ida = PointTurn.fraction(x, y, turns)
                    val vuelta = PointTurn.fraction(ida.first, ida.second, 4 - turns)
                    assertEquals(
                        (x * lienzo).toInt(), (vuelta.first * lienzo).toInt(),
                        "x $x cambia de pixel tras ir y volver $turns cuartos: ${vuelta.first}"
                    )
                    assertEquals(
                        (y * lienzo).toInt(), (vuelta.second * lienzo).toInt(),
                        "y $y cambia de pixel tras ir y volver $turns cuartos: ${vuelta.second}"
                    )
                }
            }
        }
    }

    @Test
    fun `cuatro giros seguidos devuelven el punto al mismo pixel`() {
        // La otra mitad de lo mismo: girar cuatro veces al mismo lado es la vuelta entera.
        // Aqui el error se acumula cuatro veces, asi que es donde se veria si el redondeo
        // fuera a alguna parte en vez de quedarse en el ulp.
        val lienzo = 100_000
        for (x in listOf(0f, 0.137f, 0.333f, 0.98f)) {
            for (y in listOf(0f, 0.241f, 0.666f, 1f)) {
                var p = x to y
                repeat(4) { p = PointTurn.fraction(p.first, p.second, 1) }
                assertEquals((x * lienzo).toInt(), (p.first * lienzo).toInt(), "x $x tras cuatro giros: ${p.first}")
                assertEquals((y * lienzo).toInt(), (p.second * lienzo).toInt(), "y $y tras cuatro giros: ${p.second}")
            }
        }
    }

    @Test
    fun `la cara del detector usa la misma cuenta que los puntos del dedo`() {
        // Si fueran dos cuentas podrian discrepar, y el sitio donde se notaria es justo el
        // que acaba de costar tres tandas: la cara y los puntos de Pose sobre la misma foto.
        val cara = PortraitMath.Face(x = 0.23f, y = 0.71f, radius = 0.2f, found = true)
        for (turns in 1..3) {
            val porCara = cara.turned(turns, 100, 100)
            val porPunto = PointTurn.fraction(cara.x, cara.y, turns)
            assertEquals(porPunto.first, porCara.x, "giro $turns: la x de la cara no cuadra con la del punto")
            assertEquals(porPunto.second, porCara.y, "giro $turns: la y de la cara no cuadra con la del punto")
        }
    }

    @Test
    fun `lo que no senala un sitio de la foto no se toca`() {
        // El retrato ya gira su cara donde se usa desde #176, asi que tocarla aqui la giraria
        // dos veces. Los otros tres no son puntos, son marcos con ejes propios y cada uno
        // quiere su propia conversacion, asi que de momento se quedan igual a proposito.
        val intactos = listOf<Edit>(
            Edit.Portrait(strength = 0.5f, faceX = 0.2f, faceY = 0.3f, faceFound = true),
            Edit.Perspective(corners = PerspectiveCorners(trX = 0.8f), mode = "free"),
            Edit.Expand(edges = ExpandEdges(top = 0.1f, bottom = 0.2f)),
            Edit.DoubleExpo(opacity = 0.5f, offsetX = 0.2f, offsetY = 0.1f),
            Edit.Exposure(stops = 1f)
        )
        for (e in intactos) {
            for (turns in 1..3) {
                assertSame(e, PointTurn.edit(e, turns), "${e.toolId} no deberia tocarse al girar $turns")
            }
        }
    }

    @Test
    fun `el texto que nadie ha arrastrado se queda con su gravedad`() {
        // Sin arrastrar, posX y posY valen -1 y el texto se coloca por su gravedad, que
        // sigue valiendo despues de girar. Girar el -1 lo convertiria en un 2 y mandaria el
        // texto fuera del lienzo.
        val suelto = Edit.TextOverlay(content = "hola")
        assertTrue(!suelto.placed, "el texto de fabrica no deberia contar como colocado")
        for (turns in 1..3) {
            assertSame(suelto, PointTurn.edit(suelto, turns), "giro $turns: el texto suelto se ha movido")
        }
    }

    @Test
    fun `sin giro no se toca nada`() {
        val e = Edit.Vignette(strength = 0.5f, centerX = 0.2f, centerY = 0.3f)
        assertSame(e, PointTurn.edit(e, 0), "un giro de cero deberia devolver el mismo edit")
        assertSame(e, PointTurn.edit(e, 4), "cuatro cuartos son una vuelta entera")
        val m = LayerMask(strokes = listOf(HealStroke(0.1f, listOf(0.2f), listOf(0.3f))))
        assertSame(m, PointTurn.mask(m, 0), "un giro de cero deberia devolver la misma mascara")
    }

    @Test
    fun `el giro es un paso de deshacer, y vuelve con los puntos`() {
        // Hasta #205 el giro no se podia deshacer: giraba los puntos de TODO el historial
        // para dejarlos en el marco nuevo y no apilaba paso ninguno, asi que el primer
        // deshacer tras girar se saltaba el giro y revertia la edicion anterior. Ahora cada
        // instantanea lleva su propio encuadre, asi que una guardada antes del giro es
        // coherente consigo misma y deshacer la devuelve entera: puntos y marco a la vez.
        val stack = EditStack()
        stack.apply(Edit.Vignette(strength = 0.5f, centerX = 0.2f, centerY = 0.3f))
        stack.apply(Edit.Vignette(strength = 0.5f, centerX = 0.8f, centerY = 0.9f))
        stack.turnPoints(1)

        val ahora = stack.edits.filterIsInstance<Edit.Vignette>().first()
        val esperadoAhora = PointTurn.fraction(0.8f, 0.9f, 1)
        assertEquals(esperadoAhora.first, ahora.centerX, "la vineta de ahora no se ha girado")
        assertEquals(1, stack.geometry.quarterTurns, "el marco tiene que haberse girado un cuarto")

        assertTrue(stack.undo(), "el giro tiene que ser algo que deshacer")
        val antes = stack.edits.filterIsInstance<Edit.Vignette>().first()
        assertEquals(0, stack.geometry.quarterTurns, "deshacer el giro devuelve el marco de antes")
        assertEquals(0.8f, antes.centerX, 1e-6f, "y con el, los puntos sin girar")
        assertEquals(0.9f, antes.centerY, 1e-6f, "y con el, los puntos sin girar")

        assertTrue(stack.redo(), "deberia haber algo que rehacer")
        val otraVez = stack.edits.filterIsInstance<Edit.Vignette>().first()
        assertEquals(1, stack.geometry.quarterTurns, "rehacer vuelve a girar el marco")
        assertEquals(esperadoAhora.first, otraVez.centerX, 1e-6f, "y los puntos con el")

        // Y el deshacer de antes del giro sigue llegando a la primera vineta, en SU marco.
        assertTrue(stack.undo(), "deshacer el giro")
        assertTrue(stack.undo(), "deshacer la segunda vineta")
        val primera = stack.edits.filterIsInstance<Edit.Vignette>().first()
        assertEquals(0, stack.geometry.quarterTurns, "sin girar")
        assertEquals(0.2f, primera.centerX, 1e-6f, "la primera vineta, en el marco en que se puso")
    }

    @Test
    fun `girar descarta el rehacer pendiente, como cualquier otra accion`() {
        // Antes el giro no tocaba el monton de rehacer, solo giraba sus puntos. Ahora es una
        // accion con su paso, asi que abre rama nueva y tira la vieja: rehacer despues de
        // deshacer y girar traeria una edicion escrita en un marco que ya no existe.
        val stack = EditStack()
        stack.apply(Edit.Vignette(strength = 0.5f, centerX = 0.2f, centerY = 0.3f))
        stack.apply(Edit.Vignette(strength = 0.5f, centerX = 0.8f, centerY = 0.9f))
        assertTrue(stack.undo(), "deberia haber algo que deshacer")
        assertTrue(stack.canRedo, "y algo que rehacer antes de girar")

        stack.turnPoints(1)

        assertFalse(stack.canRedo, "girar abre rama nueva: el rehacer de antes se descarta")
        assertTrue(stack.undo(), "el giro si se deshace")
        assertEquals(0, stack.geometry.quarterTurns, "y devuelve el marco")
    }

    @Test
    fun `las mascaras vuelven en el marco en que se pintaron`() {
        val stack = EditStack()
        stack.setMask(Tool.EXPOSURE, LayerMask(strokes = listOf(HealStroke(0.1f, listOf(0.2f), listOf(0.3f)))))
        stack.setMask(Tool.EXPOSURE, LayerMask(strokes = listOf(HealStroke(0.1f, listOf(0.7f), listOf(0.6f)))))
        stack.turnPoints(1)

        val girada = stack.maskFor(Tool.EXPOSURE)!!.strokes[0]
        val esperadaGirada = PointTurn.fraction(0.7f, 0.6f, 1)
        assertEquals(esperadaGirada.first, girada.xs[0], 1e-6f, "la mascara de ahora no se ha girado")

        assertTrue(stack.undo(), "deberia haber algo que deshacer")
        val m = stack.maskFor(Tool.EXPOSURE)!!.strokes[0]
        assertEquals(0, stack.geometry.quarterTurns, "deshacer el giro devuelve el marco")
        assertEquals(0.7f, m.xs[0], 1e-6f, "y la mascara vuelve sin girar, con el")
        assertEquals(0.6f, m.ys[0], 1e-6f, "y la mascara vuelve sin girar, con el")
    }
}

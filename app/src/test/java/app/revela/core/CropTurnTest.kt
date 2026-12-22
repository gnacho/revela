package app.revela.core

import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * El recorte gira con la foto (#188).
 *
 * Hermana de [PointTurnTest]. Los cuatro bordes son fracciones del lienzo girado, asi que
 * cambiando solo los cuartos los mismos cuatro numeros pasan a describir otro trozo de la
 * foto: con un recorte al cuadrante de arriba a la izquierda, un punto que se veia
 * desaparecia del encuadre al girar.
 *
 * Como en los tests hermanos, lo que se fija no es la formula sino la correspondencia: se
 * marca un pixel, se gira el lienzo con [FrameMath.rotateQuarter] y se mira si el pixel
 * sigue dentro del encuadre, que es lo que el usuario nota.
 */
class CropTurnTest {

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

    @Test
    fun `lo que estaba dentro del encuadre sigue dentro`() {
        // La propiedad que importa, dicha como la ve el usuario. Es ademas la que falla en la
        // medida de la issue: el punto estaba en el encuadre antes de girar y no despues.
        val w = 40
        val h = 24
        val recortes = listOf(
            GeometryModel(cropRight = 0.5f, cropBottom = 0.5f),
            GeometryModel(cropLeft = 0.5f, cropBottom = 0.5f),
            GeometryModel(cropLeft = 0.25f, cropTop = 0.1f, cropRight = 0.6f, cropBottom = 0.9f),
            GeometryModel(cropTop = 0.7f)
        )
        for (g in recortes) {
            for (turns in 1..3) {
                val girado = g.turned(turns)
                for (iy in 0 until h) {
                    for (ix in 0 until w) {
                        val fx = (ix + 0.5f) / w
                        val fy = (iy + 0.5f) / h
                        val dentroAntes = fx in g.cropLeft..g.cropRight && fy in g.cropTop..g.cropBottom
                        val (dx, dy) = pixelGirado(ix, iy, w, h, turns)
                        val dentroDespues = dx in girado.cropLeft..girado.cropRight &&
                            dy in girado.cropTop..girado.cropBottom
                        assertEquals(
                            dentroAntes, dentroDespues,
                            "giro $turns, pixel ($ix, $iy): estaba dentro=$dentroAntes y acaba dentro=$dentroDespues"
                        )
                    }
                }
            }
        }
    }

    @Test
    fun `el recorte gira igual que los puntos colocados`() {
        // Si el recorte girase de otra manera que los puntos, un punto puesto dentro del
        // encuadre podria acabar fuera, que es justo la incoherencia que #182 dejo abierta.
        val g = GeometryModel(cropLeft = 0.2f, cropTop = 0.15f, cropRight = 0.7f, cropBottom = 0.85f)
        for (turns in 1..3) {
            val t = g.turned(turns)
            val a = PointTurn.fraction(g.cropLeft, g.cropTop, turns)
            val b = PointTurn.fraction(g.cropRight, g.cropBottom, turns)
            assertEquals(minOf(a.first, b.first), t.cropLeft, "giro $turns: el borde izquierdo no cuadra")
            assertEquals(minOf(a.second, b.second), t.cropTop, "giro $turns: el borde de arriba no cuadra")
            assertEquals(maxOf(a.first, b.first), t.cropRight, "giro $turns: el borde derecho no cuadra")
            assertEquals(maxOf(a.second, b.second), t.cropBottom, "giro $turns: el borde de abajo no cuadra")
        }
    }

    @Test
    fun `el rectangulo sigue siendo un rectangulo valido`() {
        // Girar intercambia cual de las dos esquinas es la de arriba a la izquierda, asi que
        // sin el min/max los bordes salen del reves y `cropWidthNorm` se queda pegado a su
        // minimo de 0,01, que es un encuadre de un pixel.
        val g = GeometryModel(cropLeft = 0.1f, cropTop = 0.2f, cropRight = 0.8f, cropBottom = 0.6f)
        for (turns in 1..3) {
            val t = g.turned(turns)
            assertTrue(t.cropRight > t.cropLeft, "giro $turns: los bordes de los lados salen del reves")
            assertTrue(t.cropBottom > t.cropTop, "giro $turns: los bordes de arriba y abajo salen del reves")
            assertTrue(
                t.cropLeft >= 0f && t.cropTop >= 0f && t.cropRight <= 1f && t.cropBottom <= 1f,
                "giro $turns: el recorte se sale del lienzo: ${t.cropLeft}, ${t.cropTop}, ${t.cropRight}, ${t.cropBottom}"
            )
        }
    }

    @Test
    fun `el encuadre conserva su tamano, con los lados cambiados`() {
        // Un cuarto de vuelta pone de pie el encuadre: lo que medía a lo ancho mide a lo alto.
        // Si en vez de eso encogiera, el usuario perderia foto en cada giro.
        val g = GeometryModel(cropLeft = 0.1f, cropTop = 0.2f, cropRight = 0.8f, cropBottom = 0.6f)
        for (turns in 1..3) {
            val t = g.turned(turns)
            val esperadoW = if (turns % 2 == 0) g.cropWidthNorm else g.cropHeightNorm
            val esperadoH = if (turns % 2 == 0) g.cropHeightNorm else g.cropWidthNorm
            assertEquals(esperadoW, t.cropWidthNorm, 1e-6f, "giro $turns: el ancho del encuadre ha cambiado")
            assertEquals(esperadoH, t.cropHeightNorm, 1e-6f, "giro $turns: el alto del encuadre ha cambiado")
        }
    }

    @Test
    fun `el encuadre acaba sobre los mismos pixeles de la foto`() {
        // Lo mismo contado en pixeles, que es lo unico que el usuario mira: el encuadre tiene
        // que seguir teniendo el mismo numero de pixeles de la foto dentro, aunque de pie.
        val w = 1600
        val h = 1200
        val g = GeometryModel(cropLeft = 0.1f, cropTop = 0.2f, cropRight = 0.8f, cropBottom = 0.6f)
        val antes = (g.cropWidthNorm * w).roundToInt().toLong() * (g.cropHeightNorm * h).roundToInt()
        for (turns in 1..3) {
            val t = g.turned(turns)
            val cw = if (turns % 2 == 0) w else h
            val ch = if (turns % 2 == 0) h else w
            val despues = (t.cropWidthNorm * cw).roundToInt().toLong() * (t.cropHeightNorm * ch).roundToInt()
            assertEquals(
                antes.toDouble(), despues.toDouble(), antes * 0.005,
                "giro $turns: el encuadre pasa de $antes a $despues pixeles"
            )
        }
    }

    @Test
    fun `girar y volver deja el encuadre en los mismos pixeles`() {
        // El usuario que gira sin querer y lo deshace girando al otro lado no puede perder
        // encuadre. Como en PointTurnTest no se exige igualdad bit a bit, porque reflejar es
        // 1 - x: se exige el mismo pixel en un lienzo de 100.000 px.
        val lienzo = 100_000
        val recortes = listOf(
            GeometryModel(cropLeft = 0.137f, cropTop = 0.241f, cropRight = 0.863f, cropBottom = 0.759f),
            GeometryModel(cropRight = 0.5f, cropBottom = 0.5f),
            GeometryModel()
        )
        for (g in recortes) {
            for (turns in 1..3) {
                val vuelta = g.turned(turns).turned(4 - turns)
                assertEquals(
                    (g.cropLeft * lienzo).toInt(), (vuelta.cropLeft * lienzo).toInt(),
                    "tras ir y volver $turns cuartos el borde izquierdo cambia de pixel: ${vuelta.cropLeft}"
                )
                assertEquals(
                    (g.cropBottom * lienzo).toInt(), (vuelta.cropBottom * lienzo).toInt(),
                    "tras ir y volver $turns cuartos el borde de abajo cambia de pixel: ${vuelta.cropBottom}"
                )
                assertEquals(
                    g.quarterTurns + 4, vuelta.quarterTurns,
                    "ir y volver tendria que sumar cuatro cuartos"
                )
            }
        }
    }

    @Test
    fun `sin recorte el giro no se inventa uno`() {
        // El caso comun con diferencia. Una foto sin recortar tiene que seguir sin recortar,
        // bit a bit, o cualquier giro empezaria a comerse un borde.
        val g = GeometryModel(quarterTurns = 1, straightenDeg = 7f)
        for (turns in -3..3) {
            val t = g.turned(turns)
            assertEquals(0f, t.cropLeft, "giro $turns: ha aparecido un borde izquierdo")
            assertEquals(0f, t.cropTop, "giro $turns: ha aparecido un borde de arriba")
            assertEquals(1f, t.cropRight, "giro $turns: ha aparecido un borde derecho")
            assertEquals(1f, t.cropBottom, "giro $turns: ha aparecido un borde de abajo")
            assertEquals(1 + turns, t.quarterTurns, "giro $turns: los cuartos no se han sumado")
            assertEquals(7f, t.straightenDeg, "giro $turns: el enderezado no se toca")
        }
    }

    @Test
    fun `cuatro giros seguidos devuelven el encuadre a los mismos pixeles`() {
        val lienzo = 100_000
        var g = GeometryModel(cropLeft = 0.137f, cropTop = 0.3f, cropRight = 0.9f, cropBottom = 0.666f)
        val original = g
        repeat(4) { g = g.turned(1) }
        assertEquals((original.cropLeft * lienzo).toInt(), (g.cropLeft * lienzo).toInt(), "x tras cuatro giros")
        assertEquals((original.cropTop * lienzo).toInt(), (g.cropTop * lienzo).toInt(), "y tras cuatro giros")
        assertEquals(4, g.quarterTurns, "cuatro giros tendrian que sumar cuatro cuartos")
    }

    @Test
    fun `girar desde el panel de Recortar no se lleva nada por delante`() {
        // La secuencia exacta que ejecuta el editor al pulsar el boton del panel desde
        // #296: la pila gira - puntos, mascaras y encuadre confirmado - y el recuadro a
        // medio arrastrar gira con ella. Antes el panel escribia la geometria a mano:
        // `straightenDeg = 0f` y el recorte a 0..1, sin tocar puntos ni mascaras.
        val stack = EditStack()
        stack.apply(Edit.Vignette(strength = 0.5f, centerX = 0.2f, centerY = 0.2f))
        stack.setMask(Tool.EXPOSURE, LayerMask(strokes = listOf(HealStroke(0.1f, listOf(0.2f), listOf(0.2f)))))
        stack.adoptGeometry(
            GeometryModel(
                cropLeft = 0f, cropTop = 0f, cropRight = 0.5f, cropBottom = 0.5f,
                straightenDeg = 7f
            )
        )
        // El recuadro que el usuario esta arrastrando, que es una copia aparte.
        val working = stack.geometry.copy(cropRight = 0.4f, cropBottom = 0.6f)

        stack.turnPoints(1)
        val workingTurned = working.turned(1)

        // El cuadrante de arriba a la izquierda pasa a ser el de arriba a la derecha.
        assertEquals(0.5f, stack.geometry.cropLeft, 1e-6f, "el encuadre confirmado no ha girado")
        assertEquals(1f, stack.geometry.cropRight, 1e-6f)
        assertEquals(0f, stack.geometry.cropTop, 1e-6f)
        assertEquals(0.5f, stack.geometry.cropBottom, 1e-6f)
        assertEquals(7f, stack.geometry.straightenDeg, "el enderezado se ha perdido")
        assertEquals(1, stack.geometry.quarterTurns)

        // El recuadro a medio arrastrar tambien, y conserva su tamano con los lados
        // cambiados: 0,4 x 0,6 pasa a 0,6 x 0,4.
        assertEquals(0.6f, workingTurned.cropRight - workingTurned.cropLeft, 1e-6f)
        assertEquals(0.4f, workingTurned.cropBottom - workingTurned.cropTop, 1e-6f)
        assertEquals(7f, workingTurned.straightenDeg)

        // Y los puntos y las mascaras, que el panel ni miraba.
        val v = stack.edits.filterIsInstance<Edit.Vignette>().first()
        val esperado = PointTurn.fraction(0.2f, 0.2f, 1)
        assertEquals(esperado.first, v.centerX, 1e-6f, "la vineta no ha girado")
        assertEquals(esperado.second, v.centerY, 1e-6f)
        val m = stack.maskFor(Tool.EXPOSURE)!!.strokes[0]
        assertEquals(esperado.first, m.xs[0], 1e-6f, "la mascara no ha girado")

        // Un unico paso de deshacer lo devuelve todo.
        assertTrue(stack.undo(), "el giro tiene que ser algo que deshacer")
        assertEquals(0f, stack.geometry.cropLeft, 1e-6f)
        assertEquals(0.5f, stack.geometry.cropRight, 1e-6f)
        assertEquals(0.2f, stack.edits.filterIsInstance<Edit.Vignette>().first().centerX, 1e-6f)
    }
}

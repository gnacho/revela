package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Las herramientas de composicion ensenan el lienzo entero, y por eso sus tiradores estan
 * en pantalla con cualquier recorte (#294).
 *
 * La referencia no es la cuenta: es DONDE CAE EL TIRADOR en pixeles de la caja de la foto,
 * que es lo que se midio en el emulador (de los cuatro de Perspectiva solo quedaba uno).
 */
class ViewportWholeCanvasTest {

    private val boxW = 1000f
    private val boxH = 600f

    /** Las cuatro esquinas del lienzo, en pixeles de la caja, como las dibuja el overlay. */
    private fun esquinas(g: GeometryModel, wholeCanvas: Boolean): List<Pair<Float, Float>> =
        listOf(0f to 0f, 1f to 0f, 1f to 1f, 0f to 1f).map { (nx, ny) ->
            ViewportMath.canvasPoint(
                nx, ny, boxW, boxH,
                g.cropLeft, g.cropTop, g.cropWidthNorm, g.cropHeightNorm, wholeCanvas
            )
        }

    private fun fuera(p: Pair<Float, Float>): Boolean =
        p.first < -0.5f || p.first > boxW + 0.5f || p.second < -0.5f || p.second > boxH + 0.5f

    @Test
    fun `las tres herramientas de composicion ensenan el lienzo`() {
        for (t in listOf(Tool.CROP, Tool.PERSPECTIVE, Tool.EXPAND)) {
            assertTrue(ViewportMath.showsWholeCanvas(t), "$t deberia ensenar el lienzo entero")
        }
        // Las demas se ven recortadas: lo que pintan vive dentro del encuadre.
        for (t in listOf(
            Tool.BRUSH, Tool.HEAL, Tool.SELECTIVE, Tool.VIGNETTE, Tool.LENS_BLUR,
            Tool.HEAD_POSE, Tool.CURVES, "tune", "rotate", null
        )) {
            assertFalse(ViewportMath.showsWholeCanvas(t), "$t no deberia suspender el recorte")
        }
    }

    @Test
    fun `con el recorte puesto, tres de los cuatro tiradores se iban de la pantalla`() {
        // La medida de la issue, en aritmetica: recortado al cuadrante superior izquierdo,
        // las esquinas del lienzo caen en (0,0), (2,0), (2,2) y (0,2) del encuadre.
        val g = GeometryModel(cropLeft = 0f, cropTop = 0f, cropRight = 0.5f, cropBottom = 0.5f)
        val antes = esquinas(g, wholeCanvas = false)
        assertEquals(3, antes.count { fuera(it) }, "antes: $antes")
        // Y la que quedaba lo hacia por casualidad, porque los dos sistemas empiezan en 0.
        assertEquals(0f, antes[0].first, 0.5f)
        assertEquals(0f, antes[0].second, 0.5f)
    }

    @Test
    fun `ensenando el lienzo entero no se va ninguno, con cualquier recorte`() {
        val recortes = listOf(
            GeometryModel(),
            GeometryModel(cropLeft = 0f, cropTop = 0f, cropRight = 0.5f, cropBottom = 0.5f),
            GeometryModel(cropLeft = 0.5f, cropTop = 0.5f, cropRight = 1f, cropBottom = 1f),
            GeometryModel(cropLeft = 0.42f, cropTop = 0.11f, cropRight = 0.58f, cropBottom = 0.27f)
        )
        for (g in recortes) {
            val ptos = esquinas(g, wholeCanvas = true)
            assertEquals(0, ptos.count { fuera(it) }, "con $g: $ptos")
            assertEquals(4, ptos.toSet().size, "las cuatro tienen que ser distintas: $ptos")
            // Y pegadas al borde de la caja, que es donde esta el borde del lienzo.
            assertEquals(0f, ptos[0].first, 0.5f)
            assertEquals(boxW, ptos[1].first, 0.5f)
            assertEquals(boxH, ptos[2].second, 0.5f)
        }
    }

    @Test
    fun `el tirador que se ve es el que se agarra`() {
        // El dedo se lee crudo, como fraccion de la caja, asi que el overlay tiene que
        // dibujar en ese mismo sistema: si no, se ve en un sitio y se agarra en otro.
        val g = GeometryModel(cropLeft = 0.25f, cropTop = 0.25f, cropRight = 0.75f, cropBottom = 0.75f)
        for (nx in listOf(0f, 0.3f, 1f)) {
            val p = ViewportMath.canvasPoint(
                nx, nx, boxW, boxH,
                g.cropLeft, g.cropTop, g.cropWidthNorm, g.cropHeightNorm, wholeCanvas = true
            )
            assertEquals(nx, p.first / boxW, 1e-5f)
            assertEquals(nx, p.second / boxH, 1e-5f)
        }
        // Y sin suspender el recorte no coinciden: esa es la incoherencia de la issue.
        val mal = ViewportMath.canvasPoint(
            0.3f, 0.3f, boxW, boxH,
            g.cropLeft, g.cropTop, g.cropWidthNorm, g.cropHeightNorm, wholeCanvas = false
        )
        assertTrue(kotlin.math.abs(mal.first / boxW - 0.3f) > 0.05f, "$mal")
    }

    @Test
    fun `los cuatro lados de expandir estan en pantalla y dentro de la caja`() {
        // Expand crece el lienzo: la foto queda en ox..ox+cw de un lienzo mas grande, y sus
        // cuatro lados son los tiradores. Tienen que verse por DENTRO del borde de la caja,
        // porque alrededor esta el relleno nuevo, que es lo que la herramienta ensena.
        val e = ExpandEdges(left = 0.2f, top = 0.1f, right = 0.2f, bottom = 0.1f).clamped()
        val cw = 1f / (1f + e.left + e.right)
        val ch = 1f / (1f + e.top + e.bottom)
        val ox = e.left * cw
        val oy = e.top * ch
        val g = GeometryModel(cropLeft = 0.1f, cropTop = 0.1f, cropRight = 0.6f, cropBottom = 0.6f)
        val (l, t) = ViewportMath.canvasPoint(
            ox, oy, boxW, boxH,
            g.cropLeft, g.cropTop, g.cropWidthNorm, g.cropHeightNorm, wholeCanvas = true
        )
        val (r, b) = ViewportMath.canvasPoint(
            ox + cw, oy + ch, boxW, boxH,
            g.cropLeft, g.cropTop, g.cropWidthNorm, g.cropHeightNorm, wholeCanvas = true
        )
        assertTrue(l > 0f && r < boxW && l < r, "lados en x: $l..$r de $boxW")
        assertTrue(t > 0f && b < boxH && t < b, "lados en y: $t..$b de $boxH")
        // El relleno de cada lado es proporcional a lo que se ha pedido crecer.
        assertEquals(0.2f, l / (r - l), 0.01f)
        assertEquals(0.1f, t / (b - t), 0.01f)
    }

    @Test
    fun `volver a entrar en recortar ensena lo que el recorte habia cortado`() {
        // El recuadro del recorte se dibuja en fracciones crudas del lienzo (CropOverlay),
        // asi que ensenando el lienzo entero cae donde toca y queda sitio alrededor: el
        // recorte se puede volver a ensanchar. Con el visor recortado el recuadro ocupaba
        // solo el trozo de un trozo y lo cortado era invisible.
        val g = GeometryModel(cropLeft = 0.25f, cropTop = 0.25f, cropRight = 0.75f, cropBottom = 0.75f)
        assertEquals(boxW, ViewportMath.frameSide(boxW, g.cropWidthNorm, wholeCanvas = true), 0.5f)
        // Lo que tapaba la imagen antes: la caja del lienzo medía el doble que el visor y
        // `clipToBounds` tiraba el resto.
        assertEquals(2f * boxW, ViewportMath.frameSide(boxW, g.cropWidthNorm, wholeCanvas = false), 0.5f)

        // Y nada que desplazar. El recorte de prueba va DESCENTRADO a proposito: uno
        // centrado da desplazamiento cero por su cuenta y el caso pasaria sin arreglo.
        val lado = GeometryModel(cropLeft = 0f, cropTop = 0f, cropRight = 0.5f, cropBottom = 1f)
        val frameW = ViewportMath.frameSide(boxW, lado.cropWidthNorm, wholeCanvas = false)
        assertEquals(0.25f * frameW, ViewportMath.cropOffset(frameW, lado.cropLeft, lado.cropWidthNorm), 0.5f)
        assertEquals(
            0f,
            ViewportMath.cropOffset(boxW, lado.cropLeft, lado.cropWidthNorm, wholeCanvas = true)
        )
    }

    @Test
    fun `el visor tiene la forma del lienzo mientras se compone`() {
        val g = GeometryModel(cropLeft = 0f, cropTop = 0f, cropRight = 0.5f, cropBottom = 1f)
        val frameAspect = 1.5f
        assertEquals(
            frameAspect,
            ViewportMath.viewportAspect(frameAspect, g.cropWidthNorm, g.cropHeightNorm, true),
            1e-5f
        )
        // Fuera de esas tres herramientas sigue siendo la forma del RECORTE, que es lo que
        // se ve: un recorte a media anchura es la mitad de ancho.
        assertEquals(
            frameAspect / 2f,
            ViewportMath.viewportAspect(frameAspect, g.cropWidthNorm, g.cropHeightNorm, false),
            1e-5f
        )
    }

    @Test
    fun `sin suspender el recorte todo mide como antes de 294`() {
        // Las herramientas que se ven recortadas no se han enterado de nada: mismas cuentas
        // que antes, incluido el default de `cropOffset`.
        val g = GeometryModel(cropLeft = 0.3f, cropTop = 0.2f, cropRight = 0.8f, cropBottom = 0.9f)
        assertEquals(boxW / g.cropWidthNorm, ViewportMath.frameSide(boxW, g.cropWidthNorm, false), 1e-3f)
        val frameW = ViewportMath.frameSide(boxW, g.cropWidthNorm, false)
        assertEquals(
            frameW * ((1f - g.cropWidthNorm) / 2f - g.cropLeft),
            ViewportMath.cropOffset(frameW, g.cropLeft, g.cropWidthNorm),
            1e-3f
        )
        assertEquals(
            ViewportMath.cropOffset(frameW, g.cropLeft, g.cropWidthNorm),
            ViewportMath.cropOffset(frameW, g.cropLeft, g.cropWidthNorm, wholeCanvas = false),
            1e-3f
        )
        val p = ViewportMath.canvasPoint(
            0.55f, 0.4f, boxW, boxH,
            g.cropLeft, g.cropTop, g.cropWidthNorm, g.cropHeightNorm, false
        )
        assertEquals((0.55f - g.cropLeft) / g.cropWidthNorm * boxW, p.first, 1e-3f)
        assertEquals((0.4f - g.cropTop) / g.cropHeightNorm * boxH, p.second, 1e-3f)
    }

    @Test
    fun `un recorte degenerado no saca infinitos`() {
        val g = GeometryModel(cropLeft = 0.5f, cropTop = 0.5f, cropRight = 0.5f, cropBottom = 0.5f)
        for (whole in listOf(true, false)) {
            val a = ViewportMath.viewportAspect(1.5f, g.cropWidthNorm, g.cropHeightNorm, whole)
            val s = ViewportMath.frameSide(boxW, g.cropWidthNorm, whole)
            assertTrue(a.isFinite() && a > 0f, "aspecto $a")
            assertTrue(s.isFinite() && s > 0f, "lado $s")
        }
    }
}

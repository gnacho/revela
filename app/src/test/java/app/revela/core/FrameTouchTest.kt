package app.revela.core

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Lo que se pinta con el dedo cae donde estaba el dedo, con un recorte en medio (#292).
 *
 * La referencia no es la cuenta de la conversion: es la MASCARA que saca el pase. Se le da
 * al rasterizador el punto tal y como lo guardaria la pantalla y se mira donde ha quedado
 * el disco, en pixeles del lienzo, contra donde estaba el dedo.
 */
class FrameTouchTest {

    private val w = 1200
    private val h = 800

    /** Centro del disco que ha salido en la mascara, en pixeles del lienzo. */
    private fun centro(mask: BooleanArray, w: Int): Triple<Double, Double, Long> {
        var sx = 0L
        var sy = 0L
        var n = 0L
        for (i in mask.indices) if (mask[i]) {
            sx += i % w
            sy += i / w
            n++
        }
        return Triple(sx.toDouble() / n, sy.toDouble() / n, n)
    }

    /** Lo que guarda la pantalla hoy para un dedo en ([fx], [fy]) de la caja del encuadre. */
    private fun trazo(fx: Float, fy: Float, g: GeometryModel, r: Float = 0.05f): HealStroke {
        val c = FrameTouch.toCanvas(fx, fy, g)
        return HealStroke(r, listOf(c.first), listOf(c.second))
    }

    @Test
    fun `sin recorte el dedo no se mueve`() {
        val g = GeometryModel()
        for ((x, y) in listOf(0f to 0f, 0.37f to 0.82f, 1f to 1f)) {
            val c = FrameTouch.toCanvas(x, y, g)
            assertEquals(x, c.first, 1e-6f)
            assertEquals(y, c.second, 1e-6f)
        }
    }

    @Test
    fun `ir y volver deja el punto donde estaba`() {
        val g = GeometryModel(cropLeft = 0.2f, cropTop = 0.55f, cropRight = 0.7f, cropBottom = 0.95f)
        for ((x, y) in listOf(0f to 0f, 0.33f to 0.66f, 1f to 1f)) {
            val c = FrameTouch.toCanvas(x, y, g)
            val f = FrameTouch.toFrame(c.first, c.second, g)
            assertEquals(x, f.first, 1e-5f)
            assertEquals(y, f.second, 1e-5f)
        }
    }

    @Test
    fun `el parche cae bajo el dedo, no en el centro del lienzo`() {
        // La medida de la issue: recortado a la mitad derecha, un toque en el centro de lo
        // que se ve salia 300 px a la izquierda, en el borde del encuadre.
        val g = GeometryModel(cropLeft = 0.5f, cropRight = 1f)
        val (cx, cy, n) = centro(HealMath.buildMask(listOf(trazo(0.5f, 0.5f, g)), w, h, FrameWindow.of(g, w, h)), w)
        assertTrue(n > 0, "la mascara ha salido vacia")
        assertEquals(900.0, cx, 2.0, "el parche no esta bajo el dedo")
        assertEquals(400.0, cy, 2.0)
    }

    @Test
    fun `tambien con el recorte en vertical`() {
        val g = GeometryModel(cropTop = 0.5f, cropBottom = 1f)
        val (cx, cy, _) = centro(HealMath.buildMask(listOf(trazo(0.25f, 0.5f, g)), w, h, FrameWindow.of(g, w, h)), w)
        assertEquals(300.0, cx, 2.0)
        assertEquals(600.0, cy, 2.0)
    }

    @Test
    fun `todo el encuadre es alcanzable y nada se sale de el`() {
        // Las cuatro esquinas de lo que se ve tienen que caer en las cuatro esquinas de la
        // ventana, y ni un pixel fuera: pintar en el borde del encuadre no puede ensuciar
        // lo que el recorte ya ha tirado.
        val g = GeometryModel(cropLeft = 0.25f, cropTop = 0.25f, cropRight = 0.75f, cropBottom = 0.75f)
        val win = FrameWindow.of(g, w, h)
        val esquinas = listOf(0f to 0f, 1f to 0f, 0f to 1f, 1f to 1f)
        for ((fx, fy) in esquinas) {
            val c = FrameTouch.toCanvas(fx, fy, g)
            val px = c.first * w
            val py = c.second * h
            assertTrue(
                px >= win.left - 0.5f && px <= win.left + win.width + 0.5f,
                "la esquina ($fx,$fy) cae en x=$px, fuera de [${win.left}, ${win.left + win.width}]"
            )
            assertTrue(
                py >= win.top - 0.5f && py <= win.top + win.height + 0.5f,
                "la esquina ($fx,$fy) cae en y=$py, fuera de [${win.top}, ${win.top + win.height}]"
            )
        }
        // Y que las cuatro son distintas, para que el test no pase con una conversion que
        // mande todo al mismo sitio.
        val ptos = esquinas.map { FrameTouch.toCanvas(it.first, it.second, g) }.toSet()
        assertEquals(4, ptos.size)
    }

    @Test
    fun `el pincel mide lo que ensena, con recorte o sin el`() {
        // El deslizador habla de lo que se ve: un pincel del 10% tiene que pintar el 10% del
        // ENCUADRE, se haya recortado o no. Antes el pase lo medía contra el lienzo, asi que
        // con un recorte al cuarto un pincel del 10% pintaba el 2,5%.
        fun anchoRelativo(g: GeometryModel): Double {
            val win = FrameWindow.of(g, w, h)
            val mask = HealMath.buildMask(listOf(trazo(0.5f, 0.5f, g, r = 0.10f)), w, h, win)
            var min = w
            var max = 0
            val fila = (win.top + win.height / 2) * w
            for (x in 0 until w) if (mask[fila + x]) {
                min = minOf(min, x); max = maxOf(max, x)
            }
            return (max - min + 1).toDouble() / minOf(win.width, win.height)
        }
        val entera = anchoRelativo(GeometryModel())
        val cuarto = anchoRelativo(
            GeometryModel(cropLeft = 0.25f, cropTop = 0.25f, cropRight = 0.75f, cropBottom = 0.75f)
        )
        assertEquals(0.20, entera, 0.02, "sin recorte, un pincel del 10% abarca un 20% de diametro")
        assertEquals(entera, cuarto, 0.02, "con el recorte el pincel ha cambiado de tamano: $entera vs $cuarto")
    }

    @Test
    fun `sin ventana el rasterizador mide como antes de 292`() {
        val g = GeometryModel(cropLeft = 0.25f, cropRight = 0.75f)
        val strokes = listOf(trazo(0.5f, 0.5f, g, r = 0.10f))
        val viejo = HealMath.buildMask(strokes, w, h)
        val nuevo = HealMath.buildMask(strokes, w, h, null)
        assertTrue(viejo.contentEquals(nuevo))
        // Y que el radio de verdad cambia cuando se le da la ventana, para que el default no
        // pase por arreglo.
        val conVentana = HealMath.buildMask(strokes, w, h, FrameWindow.of(g, w, h))
        assertTrue(
            viejo.count { it } != conVentana.count { it },
            "la ventana no ha cambiado el tamano del pincel"
        )
    }

    @Test
    fun `el pincel de parametro y la mascara de capa van por el mismo sitio`() {
        val g = GeometryModel(cropLeft = 0.5f, cropRight = 1f)
        val win = FrameWindow.of(g, w, h)
        val strokes = listOf(trazo(0.5f, 0.5f, g))
        val d = BrushMath.buildDensity(strokes, w, h, win)
        var sx = 0.0
        var peso = 0.0
        for (i in d.indices) if (d[i] > 0.5f) {
            sx += (i % w) * d[i]; peso += d[i]
        }
        assertEquals(900.0, sx / peso, 3.0, "la pincelada no esta bajo el dedo")
        val m = MaskMath.density(LayerMask(strokes, inverted = false), w, h, win)!!
        assertTrue(m.contentEquals(d), "la mascara de capa no rasteriza como el pincel")
    }

    @Test
    fun `agarrar un punto cuesta lo mismo con la foto recortada`() {
        // La tolerancia es el tamano de un dedo en PANTALLA. Un punto del lienzo que en el
        // encuadre queda a un 5% se agarra, aunque con un recorte al cuarto eso sea un 1,25%
        // del lienzo.
        val g = GeometryModel(cropLeft = 0.25f, cropTop = 0.25f, cropRight = 0.5f, cropBottom = 0.5f)
        val p = FrameTouch.toCanvas(0.5f, 0.5f, g)
        val pts = listOf(ControlPoint(p.first, p.second))
        assertEquals(0, FrameTouch.firstWithin(0.55f, 0.52f, pts, g), "no se agarra el punto de al lado")
        assertEquals(-1, FrameTouch.firstWithin(0.9f, 0.9f, pts, g), "se agarra un punto que esta lejos")
        // En fracciones del lienzo esa misma distancia es una cuarta parte: si la cuenta se
        // hiciera ahi, el primer caso fallaria por quedarse corto el umbral al reves.
        assertTrue(abs(p.first - 0.375f) < 1e-5f)
    }

    @Test
    fun `un recorte al minimo no divide por cero`() {
        val g = GeometryModel(cropLeft = 0.5f, cropTop = 0.5f, cropRight = 0.5f, cropBottom = 0.5f)
        val c = FrameTouch.toCanvas(0.5f, 0.5f, g)
        assertTrue(c.first.isFinite() && c.second.isFinite(), "$c")
        val f = FrameTouch.toFrame(c.first, c.second, g)
        assertTrue(f.first.isFinite() && f.second.isFinite(), "$f")
    }

    @Test
    fun `la pila entera lo respeta, no solo el rasterizador`() {
        // El camino completo: el pase recibe la ventana que mide el render, asi que una
        // pincelada dada en el centro del encuadre tiene que ACLARAR el centro del encuadre.
        val g = GeometryModel(cropLeft = 0.5f, cropRight = 1f)
        val gris = IntArray(w * h) { (0xFF shl 24) or 0x808080 }
        val stroke = trazo(0.5f, 0.5f, g, r = 0.08f)
        val stack = EditStack()
        stack.apply(Edit.Brush(param = "exposure", strokes = listOf(stroke), amounts = listOf(1f)))
        val (out, ow, _) = FramePipeline.apply(
            gris.copyOf(), w, h, stack,
            window = FrameWindow.of(g, w, h), geometry = g
        )
        var sx = 0L
        var sy = 0L
        var n = 0L
        for (i in out.indices) if (out[i] != gris[i]) {
            sx += i % ow; sy += i / ow; n++
        }
        assertTrue(n > 100, "la pincelada no ha cambiado nada ($n pixeles)")
        assertEquals(900.0, sx.toDouble() / n, 4.0, "la pincelada ha aclarado otro sitio")
        assertEquals(400.0, sy.toDouble() / n, 4.0)
    }

    /**
     * Cuanta superficie toca una pincelada que atraviesa la pila, y cuanto se encoge al
     * recortar. El radio se mide contra el encuadre, asi que con la ventana a tres cuartos
     * del lado la superficie tiene que quedar en 0,75 al cuadrado.
     */
    private fun tocados(g: GeometryModel, edit: Edit, fondo: IntArray): Long {
        val stack = EditStack()
        stack.apply(edit)
        val (out, _, _) = FramePipeline.apply(
            fondo.copyOf(), w, h, stack,
            window = FrameWindow.of(g, w, h), geometry = g
        )
        var n = 0L
        for (i in out.indices) if (out[i] != fondo[i]) n++
        return n
    }

    @Test
    fun `al recortar, la pincelada se encoge con el encuadre`() {
        // El mutante que esto caza es el pase midiendo el pincel contra el lienzo: el sitio
        // no se mueve, solo el tamano, asi que hay que contar superficie.
        val gris = IntArray(w * h) { (0xFF shl 24) or 0x808080 }
        fun brocha(g: GeometryModel) = Edit.Brush(
            param = "exposure",
            strokes = listOf(trazo(0.5f, 0.5f, g, r = 0.08f)),
            amounts = listOf(1f)
        )
        val entera = tocados(GeometryModel(), brocha(GeometryModel()), gris)
        val media = GeometryModel(cropLeft = 0.5f, cropRight = 1f)
        val recortada = tocados(media, brocha(media), gris)
        assertTrue(entera > 1000 && recortada > 1000, "$entera / $recortada")
        // La ventana mide 600x800 y el lienzo 1200x800: el lado menor pasa de 800 a 600.
        assertEquals(
            0.5625, recortada.toDouble() / entera, 0.04,
            "la pincelada no se ha encogido con el encuadre: $recortada de $entera"
        )
    }

    @Test
    fun `al recortar, el parche de curar tambien se encoge`() {
        // Igual que la pincelada, pero por el camino de Heal, que es otro rasterizador y
        // otra llamada del pase. Sobre un gris plano curar no cambia nada, asi que el fondo
        // es una rampa.
        val rampa = IntArray(w * h) { i ->
            val v = (i % w) * 255 / (w - 1)
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        val entera = tocados(GeometryModel(), Edit.Heal(listOf(trazo(0.5f, 0.5f, GeometryModel(), r = 0.08f))), rampa)
        val media = GeometryModel(cropLeft = 0.5f, cropRight = 1f)
        val recortada = tocados(media, Edit.Heal(listOf(trazo(0.5f, 0.5f, media, r = 0.08f))), rampa)
        assertTrue(entera > 1000 && recortada > 1000, "$entera / $recortada")
        assertEquals(
            0.5625, recortada.toDouble() / entera, 0.06,
            "el parche no se ha encogido con el encuadre: $recortada de $entera"
        )
    }
}

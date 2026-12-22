package app.revela.core

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Lo que arrastra consigo meter Expand en su sitio de la pila (#275).
 *
 * Expand no es un warp cualquiera: cambia el tamano del lienzo, asi que todo lo que hable
 * en fracciones del lienzo deja de apuntar a donde apuntaba. Son dos cosas: la cara, que
 * la midio el detector sobre la foto sin expandir, y el recorte, que es de donde sale la
 * ventana contra la que se miden la vineta y el marco.
 */
class ExpandInStackTest {

    private val w = 240
    private val h = 160

    private fun base(): IntArray = IntArray(w * h) { i ->
        val v = 60 + ((i % w) / 8 + (i / w) / 8) % 3 * 40
        (0xFF shl 24) or (v shl 16) or (v shl 8) or v
    }

    /** Centro de masas de lo que cambia entre dos marcos, en fracciones del lienzo. */
    private fun centro(a: IntArray, b: IntArray, ancho: Int): Pair<Float, Float>? {
        var sx = 0L
        var sy = 0L
        var n = 0
        for (i in a.indices) {
            if (abs((a[i] and 0xFF) - (b[i] and 0xFF)) > 4) {
                sx += i % ancho
                sy += i / ancho
                n++
            }
        }
        val alto = a.size / ancho
        return if (n == 0) null else Pair(sx.toFloat() / n / ancho, sy.toFloat() / n / alto)
    }

    /**
     * La columna que mas se ha iluminado, en fracciones del ancho.
     *
     * El foco del retrato SUBE el brillo dentro de la cara y lo baja fuera, asi que la
     * columna que menos cambia es un anillo intermedio, no la cara. La que mas se ilumina si
     * es la del centro de la cara, porque es la que mas filas tiene dentro del radio. Lo que
     * los otros pases suban por igual en toda la foto no mueve este maximo: todas las
     * columnas tienen las mismas filas.
     */
    private fun columnaMasIluminada(a: IntArray, b: IntArray, ancho: Int): Float {
        val alto = a.size / ancho
        var mejor = 0
        var maximo = Long.MIN_VALUE
        for (x in 0 until ancho) {
            var suma = 0L
            for (y in 0 until alto) {
                val i = y * ancho + x
                suma += ((b[i] and 0xFF) - (a[i] and 0xFF)).toLong()
            }
            if (suma > maximo) {
                maximo = suma
                mejor = x
            }
        }
        return mejor.toFloat() / ancho
    }

    /** Gris liso, para que lo unico que varie de un sitio a otro sea el efecto que se mide. */
    private fun liso(): IntArray = IntArray(w * h) { (0xFF shl 24) or 0x808080 }

    /** La fila que mas se ha iluminado, en fracciones del alto. El gemelo de [columnaMasIluminada]. */
    private fun filaMasIluminada(a: IntArray, b: IntArray, ancho: Int): Float {
        val alto = a.size / ancho
        var mejor = 0
        var maximo = Long.MIN_VALUE
        for (y in 0 until alto) {
            var suma = 0L
            for (x in 0 until ancho) {
                val i = y * ancho + x
                suma += ((b[i] and 0xFF) - (a[i] and 0xFF)).toLong()
            }
            if (suma > maximo) {
                maximo = suma
                mejor = y
            }
        }
        return mejor.toFloat() / alto
    }

    private fun render(
        edits: List<Edit>,
        geometry: GeometryModel? = null,
        face: PortraitMath.Face? = null,
        fondo: IntArray = base()
    ): Triple<IntArray, Int, Int> = FramePipeline.apply(
        fondo, w, h, EditStack(edits), edits, face = face,
        window = geometry?.let { FrameWindow.of(it, w, h) },
        geometry = geometry
    )

    // --- la cara --------------------------------------------------------------------

    @Test
    fun `la cara se corre con el margen que anade expand`() {
        val cara = PortraitMath.Face(x = 0.5f, y = 0.5f, radius = 0.25f, found = true)
        // 240 -> 336 de ancho, los 96 px nuevos a la izquierda: la cara que estaba en el
        // centro de la foto ahora esta en (96 + 120) / 336 del lienzo.
        val cara2 = cara.copy(eyeDistance = 0.2f)
        val movida = cara2.expanded(left = 96, top = 0, srcW = 240, srcH = 160, canvasW = 336, canvasH = 160)
        assertEquals(216f / 336f, movida.x, 1e-5f)
        assertEquals(0.5f, movida.y, 1e-5f)
        // Los ojos van en fracciones del ANCHO: 0.2 * 240 = 48 px, y el ancho pasa a 336, asi
        // que la fraccion tiene que bajar para seguir midiendo los mismos 48 px.
        assertEquals(48f, movida.eyeDistance * 336f, 0.5f)
    }

    @Test
    fun `la cara no cambia de tamano real al expandir`() {
        val cara = PortraitMath.Face(
            x = 0.5f, y = 0.5f, radius = 0.25f, eyeDistance = 0.2f, found = true
        )
        val movida = cara.expanded(0, 40, 240, 160, 240, 240)
        // El radio son fracciones del lado CORTO: 0.25 * 160 = 40 px, y el lado corto pasa a
        // ser 240, asi que la fraccion tiene que bajar para seguir midiendo 40 px.
        assertEquals(40f, movida.radius * 240f, 0.5f)
        // La separacion de los ojos son fracciones del ANCHO, que aqui no ha cambiado.
        assertEquals(0.2f, movida.eyeDistance, 1e-5f)
    }

    @Test
    fun `sin margen la cara se queda igual`() {
        val cara = PortraitMath.Face(x = 0.3f, y = 0.7f, radius = 0.2f, found = true)
        assertEquals(cara, cara.expanded(0, 0, w, h, w, h))
    }

    @Test
    fun `el apano de cuando no hay cara no se mueve`() {
        // Dice "el centro del encuadre", y el centro del encuadre nuevo es el nuevo. Igual
        // que en `turned` y `straightened`.
        val cara = PortraitMath.Face(found = false)
        assertEquals(cara, cara.expanded(96, 0, 240, 160, 336, 160))
    }

    @Test
    fun `retrato despues de expand cae sobre la cara`() {
        val cara = PortraitMath.Face(x = 0.5f, y = 0.5f, radius = 0.25f, found = true)
        val expand = Edit.Expand(edges = ExpandEdges(left = 0.4f), fill = ExpandFill.MIRROR)
        val retrato = Edit.Portrait(
            strength = 1f, spotlight = 1f,
            faceX = 0.5f, faceY = 0.5f, faceRadius = 0.25f, faceFound = true
        )
        val solo = render(listOf(expand), face = cara, fondo = liso())
        val con = render(listOf(expand, retrato), face = cara, fondo = liso())
        // El foco oscurece todo lo que NO es la cara, asi que el centro de masas del cambio
        // sale en el centro del lienzo diga lo que diga la cara. Lo que delata donde esta la
        // cara es la columna que MENOS se oscurece.
        val x = columnaMasIluminada(solo.first, con.first, solo.second)
        // La cara esta en 216/336 = 0.643 del lienzo expandido, no en el centro.
        assertTrue(
            abs(x - 216f / 336f) < 0.06f,
            "el foco del retrato se centro en x=$x y la cara esta en ${216f / 336f}"
        )
    }

    @Test
    fun `retrato despues de un expand vertical tambien cae sobre la cara`() {
        // Hay que comprobar los dos ejes por separado: con un solo margen remapeado la cara
        // se queda a medio camino y en horizontal parece que funciona.
        val cara = PortraitMath.Face(x = 0.5f, y = 0.5f, radius = 0.25f, found = true)
        val expand = Edit.Expand(edges = ExpandEdges(top = 0.4f), fill = ExpandFill.MIRROR)
        val retrato = Edit.Portrait(
            strength = 1f, spotlight = 1f,
            faceX = 0.5f, faceY = 0.5f, faceRadius = 0.25f, faceFound = true
        )
        val solo = render(listOf(expand), face = cara, fondo = liso())
        val con = render(listOf(expand, retrato), face = cara, fondo = liso())
        val alto = solo.third
        assertEquals(224, alto, "160 + 64 de margen arriba")
        // La cara estaba en el centro de la foto, 80 px por debajo de su borde de arriba, que
        // ahora esta 64 px mas abajo: 144 de 224.
        val y = filaMasIluminada(solo.first, con.first, solo.second)
        assertTrue(
            abs(y - 144f / 224f) < 0.06f,
            "el foco del retrato se centro en y=$y y la cara esta en ${144f / 224f}"
        )
    }

    @Test
    fun `retrato ANTES de expand se mide sobre el lienzo sin expandir`() {
        // El otro lado: si el retrato va delante en la pila, cuando corre todavia no hay
        // margen, asi que la cara es la que midio el detector y no se toca.
        val cara = PortraitMath.Face(x = 0.5f, y = 0.5f, radius = 0.25f, found = true)
        val expand = Edit.Expand(edges = ExpandEdges(left = 0.4f), fill = ExpandFill.MIRROR)
        val retrato = Edit.Portrait(
            strength = 1f, spotlight = 1f,
            faceX = 0.5f, faceY = 0.5f, faceRadius = 0.25f, faceFound = true
        )
        val sinExpandir = FramePipeline.apply(
            base(), w, h, EditStack(listOf(retrato)), listOf(retrato), face = cara
        ).first
        val conExpand = render(listOf(retrato, expand), face = cara).first
        val expandido = ExpandMath.expand(sinExpandir, w, h, expand.edges, expand.fillMode)
        assertTrue(
            conExpand.contentEquals(expandido.first),
            "con el retrato delante hay que retratar primero y expandir despues"
        )
    }

    // --- la ventana -----------------------------------------------------------------

    @Test
    fun `la vineta se centra en el lienzo expandido`() {
        val geometry = GeometryModel()
        val expand = Edit.Expand(edges = ExpandEdges(left = 0.4f), fill = ExpandFill.MIRROR)
        val vineta = Edit.Vignette(strength = 1f)
        val solo = render(listOf(expand), geometry)
        val con = render(listOf(expand, vineta), geometry)
        val ancho = solo.second
        assertEquals(336, ancho)
        // La vineta oscurece los bordes, asi que el centro de masas del cambio no sirve:
        // lo que delata el descentrado es que el borde izquierdo y el derecho se oscurezcan
        // distinto. Medidos en la fila central.
        val fila = (solo.third / 2) * ancho
        fun caida(x: Int) = (solo.first[fila + x] and 0xFF) - (con.first[fila + x] and 0xFF)
        val izq = caida(2)
        val der = caida(ancho - 3)
        assertTrue(izq > 10 && der > 10, "la vineta no oscurecio los bordes: $izq / $der")
        assertTrue(
            abs(izq - der) <= 4,
            "la vineta esta descentrada: oscurece $izq a la izquierda y $der a la derecha"
        )
    }

    @Test
    fun `con un recorte la ventana sigue siendo fracciones del lienzo`() {
        // El recorte se guarda en fracciones, asi que al cambiar el lienzo la ventana cambia
        // de sitio y de tamano en pixeles. Lo que tiene que seguir cuadrando es la fraccion.
        val geometry = GeometryModel(cropLeft = 0.25f, cropRight = 0.75f)
        val expand = Edit.Expand(edges = ExpandEdges(left = 0.4f), fill = ExpandFill.MIRROR)
        val vineta = Edit.Vignette(strength = 1f)
        val solo = render(listOf(expand), geometry)
        val con = render(listOf(expand, vineta), geometry)
        val ancho = solo.second
        val ventana = FrameWindow.of(geometry, ancho, solo.third)
        val fila = (solo.third / 2) * ancho
        fun caida(x: Int) = (solo.first[fila + x] and 0xFF) - (con.first[fila + x] and 0xFF)
        val izq = caida(ventana.left + 2)
        val der = caida(ventana.left + ventana.width - 3)
        assertTrue(izq > 10 && der > 10, "la vineta no llego a los bordes del recorte: $izq / $der")
        assertTrue(
            abs(izq - der) <= 4,
            "la vineta esta descentrada respecto al recorte: $izq / $der"
        )
    }

    @Test
    fun `sin geometria la ventana se queda como llego`() {
        // Quien no pase el recorte (los tests que arman la ventana a mano) tiene que seguir
        // viendo exactamente lo de antes, no una ventana inventada.
        val expand = Edit.Expand(edges = ExpandEdges(left = 0.4f), fill = ExpandFill.MIRROR)
        val vineta = Edit.Vignette(strength = 1f)
        val ventana = FrameWindow(
            left = 0, top = 0, width = 60, height = h,
            canvasLeft = 0, canvasTop = 0, canvasWidth = w, canvasHeight = h
        )
        val px = base()
        val solo = FramePipeline.apply(
            px.copyOf(), w, h, EditStack(listOf(expand)), listOf(expand), window = ventana
        )
        val con = FramePipeline.apply(
            px.copyOf(), w, h, EditStack(listOf(expand, vineta)), listOf(expand, vineta),
            window = ventana
        )
        val fila = (solo.third / 2) * solo.second
        val dentro = (solo.first[fila + 30] and 0xFF) - (con.first[fila + 30] and 0xFF)
        val fuera = (solo.first[fila + 300] and 0xFF) - (con.first[fila + 300] and 0xFF)
        assertTrue(fuera > dentro + 10, "la ventana que se paso a mano no se ha respetado")
    }

    // --- el lienzo que sale ------------------------------------------------------------

    @Test
    fun `el pase devuelve el lienzo que de verdad ha salido`() {
        val expand = Edit.Expand(edges = ExpandEdges(left = 0.25f, top = 0.5f), fill = ExpandFill.MIRROR)
        val (f, fw, fh) = render(listOf(expand))
        val esperado = ExpandMath.expand(base(), w, h, expand.edges, expand.fillMode)
        assertEquals(esperado.second, fw)
        assertEquals(esperado.third, fh)
        assertEquals(fw * fh, f.size)
    }

    @Test
    fun `sin expand el lienzo que sale es el que entro`() {
        val (f, fw, fh) = render(listOf(Edit.Vignette(strength = 0.5f)))
        assertEquals(w, fw)
        assertEquals(h, fh)
        assertEquals(w * h, f.size)
    }

    @Test
    fun `una pila vacia devuelve la foto tal cual`() {
        val (f, fw, fh) = render(emptyList())
        assertEquals(w, fw)
        assertEquals(h, fh)
        assertTrue(f.contentEquals(base()))
    }

    @Test
    fun `con identity el pase no toca nada y devuelve el lienzo de entrada`() {
        val expand = Edit.Expand(edges = ExpandEdges(left = 0.4f), fill = ExpandFill.MIRROR)
        val px = base()
        val (f, fw, fh) = FramePipeline.apply(
            px, w, h, EditStack(listOf(expand)), listOf(expand), identity = true
        )
        assertEquals(w, fw)
        assertEquals(h, fh)
        assertTrue(f.contentEquals(base()), "con identity no se puede tocar un pixel")
    }
}

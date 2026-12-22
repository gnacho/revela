package app.revela.core

import app.revela.render.BaseImage
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Los dos AUTO de un toque miden lo que se VE, no la foto entera (#290).
 *
 * La referencia de cada medida es la misma cuenta hecha sobre el trozo suelto: si acotar la
 * foto entera a su encuadre no da lo mismo que recortarla de verdad y medirla, es que el
 * recorrido no esta mirando el encuadre.
 */
class AutoWindowTest {

    private val w = 800
    private val h = 800
    private val cielo = (0xFF shl 24) or (210 shl 16) or (212 shl 8) or 215
    private val motivo = (0xFF shl 24) or (70 shl 16) or (45 shl 8) or 30

    /** Tres cuartos de cielo claro y neutro; el motivo, oscuro y calido, abajo a la izquierda. */
    private fun foto(): BaseImage = BaseImage(
        IntArray(w * h) { i -> if (i / w >= h / 2 && i % w < w / 2) motivo else cielo },
        w, h
    )

    /** El mismo trozo, recortado de verdad: [l], [t], [r], [b] en fracciones. */
    private fun trozo(l: Float, t: Float, r: Float, b: Float): BaseImage {
        val src = foto()
        val x0 = (l * w).toInt()
        val y0 = (t * h).toInt()
        val cw = ((r - l) * w).toInt()
        val ch = ((b - t) * h).toInt()
        return BaseImage(IntArray(cw * ch) { i -> src.pixels[(y0 + i / cw) * w + x0 + i % cw] }, cw, ch)
    }

    private fun ve(g: GeometryModel, edits: List<Edit> = emptyList(), im: BaseImage = foto()):
        Pair<FrameWindow, SourcePoint.Mapper> {
        val m = SourcePoint.mapper(g.quarterTurns, g.straightenDeg, edits, im.width, im.height)!!
        return Pair(FrameWindow.of(g, m.canvasW, m.canvasH), m)
    }

    @Test
    fun `sin ventana mide la foto entera, como antes de 290`() {
        val im = foto()
        val suelto = AutoLevels.compute(im)
        val acotado = ve(GeometryModel()).let { AutoLevels.compute(im, it.first, it.second) }
        assertEquals(suelto.exposureStops, acotado.exposureStops, 1e-6f)
        assertEquals(suelto.contrast, acotado.contrast, 1e-6f)
        assertEquals(suelto.saturation, acotado.saturation, 1e-6f)
        val nSuelto = WhiteBalanceMath.auto(im)
        val nAcotado = ve(GeometryModel()).let { WhiteBalanceMath.auto(im, it.first, it.second) }
        assertEquals(nSuelto.temperature, nAcotado.temperature, 1e-6f)
        assertEquals(nSuelto.tint, nAcotado.tint, 1e-6f)
    }

    @Test
    fun `con el recorte, los niveles son los del recorte`() {
        // La medida de la issue: recortado al motivo, la foto entera decia +0.00 EV porque
        // el cielo que ya no esta sale bien expuesto.
        val g = GeometryModel(cropLeft = 0f, cropTop = 0.5f, cropRight = 0.5f, cropBottom = 1f)
        val conVentana = ve(g).let { AutoLevels.compute(foto(), it.first, it.second) }
        val delTrozo = AutoLevels.compute(trozo(0f, 0.5f, 0.5f, 1f))
        assertEquals(delTrozo.exposureStops, conVentana.exposureStops, 0.02f)
        assertEquals(delTrozo.saturation, conVentana.saturation, 0.02f)
        // Y que de verdad no es lo mismo que medir la foto entera, para que el test no pase
        // con un recorte que no cambie nada.
        val entera = AutoLevels.compute(foto())
        assertTrue(
            abs(entera.exposureStops - conVentana.exposureStops) > 0.3f,
            "el recorte no ha cambiado la exposicion: ${entera.exposureStops} vs ${conVentana.exposureStops}"
        )
    }

    @Test
    fun `con el recorte, los blancos son los del recorte`() {
        val g = GeometryModel(cropLeft = 0f, cropTop = 0.5f, cropRight = 0.5f, cropBottom = 1f)
        val conVentana = ve(g).let { WhiteBalanceMath.auto(foto(), it.first, it.second) }
        val delTrozo = WhiteBalanceMath.auto(trozo(0f, 0.5f, 0.5f, 1f))
        assertEquals(delTrozo.temperature, conVentana.temperature, 0.02f)
        assertEquals(delTrozo.tint, conVentana.tint, 0.02f)
        val entera = WhiteBalanceMath.auto(foto())
        assertTrue(
            abs(entera.temperature - conVentana.temperature) > 0.3f,
            "el recorte no ha cambiado la dominante: ${entera.temperature} vs ${conVentana.temperature}"
        )
    }

    @Test
    fun `un cuarto de vuelta mueve el encuadre con la foto`() {
        // El recorte son fracciones del lienzo GIRADO. Con un cuarto a la derecha, la mitad
        // de arriba del lienzo es la mitad izquierda de la foto, que es donde esta el
        // motivo: medir la mitad de arriba tiene que encontrarlo.
        val g = GeometryModel(quarterTurns = 1, cropTop = 0f, cropBottom = 0.5f)
        val r = ve(g).let { AutoLevels.compute(foto(), it.first, it.second) }
        val izquierda = AutoLevels.compute(trozo(0f, 0f, 0.5f, 1f))
        assertEquals(izquierda.exposureStops, r.exposureStops, 0.05f)
    }

    @Test
    fun `el relleno de Expand no entra en la media`() {
        // Un margen blanco del 60% por la izquierda. El relleno no es foto: si contara, la
        // medida se iria hacia el blanco.
        val im = foto()
        val edits = listOf<Edit>(Edit.Expand(edges = ExpandEdges(left = 0.6f), fill = ExpandFill.WHITE))
        val conRelleno = ve(GeometryModel(), edits, im).let { AutoLevels.compute(im, it.first, it.second) }
        val sinNada = AutoLevels.compute(im)
        assertEquals(sinNada.exposureStops, conRelleno.exposureStops, 0.05f)
        assertEquals(sinNada.contrast, conRelleno.contrast, 0.05f)

        // Y contando, que es lo que lo delata: el motivo es un cuarto de la foto y tiene que
        // seguir siendo un cuarto de las muestras. Si las del relleno colaran, cada una
        // traeria el pixel del borde de la foto que le toca y la proporcion se iria - con
        // este margen, a un tercio largo.
        val (win, m) = ve(GeometryModel(), edits, im)
        var n = 0
        var osc = 0
        FrameSampler.each(im, win, m) { r, _, _ -> n++; if (r < 128) osc++ }
        assertEquals(0.25f, osc.toFloat() / n, 0.01f, "el relleno ha entrado en la cuenta")
    }

    @Test
    fun `las muestras caen dentro del encuadre y en ningun sitio mas`() {
        // Una rampa que lleva escrita su posicion: el rojo dice la columna. Con el encuadre
        // en el cuarto derecho, ninguna muestra puede venir de la mitad izquierda.
        val rampa = BaseImage(
            IntArray(w * h) { i -> (0xFF shl 24) or ((i % w * 255 / (w - 1)) shl 16) },
            w, h
        )
        val g = GeometryModel(cropLeft = 0.75f, cropRight = 1f)
        val (win, m) = ve(g, emptyList(), rampa)
        var min = 255
        var max = 0
        var n = 0
        FrameSampler.each(rampa, win, m) { r, _, _ ->
            min = minOf(min, r); max = maxOf(max, r); n++
        }
        assertTrue(n > 1000, "apenas $n muestras")
        assertTrue(min >= 190, "una muestra venia de la columna ${min * (w - 1) / 255}, fuera del encuadre")
        assertTrue(max >= 250, "el encuadre llega al borde derecho y la muestra mas alta era $max")
    }

    @Test
    fun `un recorte pequeno sigue dando muestras de sobra`() {
        // El paso se calcula contra la ventana, no contra la foto: un recorte del 4% tiene
        // que seguir dando del orden de las 65000 muestras de siempre, no 1000.
        val g = GeometryModel(cropLeft = 0.4f, cropTop = 0.4f, cropRight = 0.6f, cropBottom = 0.6f)
        val (win, m) = ve(g)
        var n = 0
        FrameSampler.each(foto(), win, m) { _, _, _ -> n++ }
        assertTrue(n > 10000, "solo $n muestras con un recorte del 4%")
    }

    @Test
    fun `la perspectiva tambien cuenta`() {
        // Un warp mueve el motivo dentro del encuadre, asi que cambia cuanta parte de lo que
        // se ve es motivo. Se mide contando, no por los niveles: con dos colores planos los
        // percentiles no se enteran de que la proporcion ha cambiado.
        val im = foto()
        fun oscuro(edits: List<Edit>): Float {
            val (win, m) = ve(GeometryModel(), edits, im)
            var n = 0
            var osc = 0
            FrameSampler.each(im, win, m) { r, _, _ -> n++; if (r < 128) osc++ }
            return osc.toFloat() / n
        }
        val sin = oscuro(emptyList())
        val con = oscuro(listOf(Edit.Perspective(corners = PerspectiveCorners(blX = 0.5f))))
        assertEquals(0.25f, sin, 0.01f, "sin warp el motivo es un cuarto de la foto")
        assertTrue(abs(con - sin) > 0.02f, "el warp no ha cambiado la proporcion: $sin vs $con")
    }

    @Test
    fun `una foto de un pixel no rompe el recorrido`() {
        val uno = BaseImage(intArrayOf((0xFF shl 24) or 0x808080), 1, 1)
        val m = SourcePoint.mapper(0, 0f, emptyList(), 1, 1)
        assertNotNull(m)
        val win = FrameWindow.of(GeometryModel(), m.canvasW, m.canvasH)
        var n = 0
        FrameSampler.each(uno, win, m) { _, _, _ -> n++ }
        assertEquals(1, n, "una foto de un pixel tiene que dar exactamente una muestra")
        AutoLevels.compute(uno, win, m)
        WhiteBalanceMath.auto(uno, win, m)
    }
}

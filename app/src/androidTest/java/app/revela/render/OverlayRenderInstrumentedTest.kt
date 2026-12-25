package app.revela.render

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.revela.core.Edit
import app.revela.core.EditStack
import app.revela.core.FrameStyle
import app.revela.core.TextFont
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Texto y marco dibujados de verdad sobre el bitmap del render.
 *
 * Son las dos unicas herramientas que pintan con un Canvas en vez de recorrer el
 * IntArray, y eran tambien las dos unicas que tiraban la aplicacion: el bitmap del
 * render venia inmutable y el constructor del Canvas lo rechaza (#51). No habia
 * ningun test que las renderizase, asi que el fallo llego a produccion.
 */
@RunWith(AndroidJUnit4::class)
class OverlayRenderInstrumentedTest {

    /** Lienzo negro liso: cualquier pixel que no sea negro lo ha pintado el overlay. */
    private fun base(w: Int = 200, h: Int = 200): BaseImage =
        BaseImage(IntArray(w * h) { Color.BLACK }, w, h)

    private fun render(vararg edits: Edit): Bitmap = runBlocking {
        val stack = EditStack().apply { edits.forEach { apply(it) } }
        PreviewRender.render(
            base(), stack, quarterTurns = 0, identity = false,
            geometry = app.revela.core.GeometryModel()
        )
    }

    private fun pintados(bmp: Bitmap): Int {
        var n = 0
        for (y in 0 until bmp.height) {
            for (x in 0 until bmp.width) if (bmp.getPixel(x, y) != Color.BLACK) n++
        }
        return n
    }

    @Test
    fun un_texto_se_dibuja_sin_tirar_la_aplicacion() {
        // La regresion de #51: antes del arreglo esto no fallaba una asercion, moria
        // con IllegalStateException antes de llegar a ninguna.
        val bmp = render(Edit.TextOverlay(content = "AB", sizePct = 0.3f))
        assertTrue(pintados(bmp) > 50, "el texto no ha pintado nada: ${pintados(bmp)} px")
    }

    @Test
    fun un_marco_se_dibuja_sin_tirar_la_aplicacion() {
        val bmp = render(Edit.Frame(widthPct = 0.1f))
        assertEquals(Color.WHITE, bmp.getPixel(2, 2), "la esquina tiene que llevar marco")
        assertEquals(Color.BLACK, bmp.getPixel(100, 100), "el centro se queda como estaba")
    }

    @Test
    fun el_marco_de_apertura_pinta_algo() {
        // El gemelo de `ninguna herramienta abre sin hacer nada` (OpeningLookTest) para las
        // que pinta el Canvas y no FramePipeline, que en la JVM saldrian siempre a cero.
        // #314: Marcos abria diciendo "Grosor: 2 %" encima de una foto sin marco.
        app.revela.core.OpeningLook.canvasOnly().forEach { inicial ->
            val bmp = render(inicial)
            assertTrue(
                pintados(bmp) > 0,
                "${inicial.toolId} abre sin pintar nada, asi que el panel miente"
            )
            assertEquals(
                Color.WHITE, bmp.getPixel(0, 0),
                "${inicial.toolId}: la esquina tiene que llevar el marco de apertura"
            )
            assertEquals(
                Color.BLACK, bmp.getPixel(100, 100),
                "${inicial.toolId}: el centro de la foto se queda como estaba"
            )
        }
    }

    @Test
    fun el_texto_y_el_marco_conviven() {
        val bmp = render(
            Edit.TextOverlay(content = "AB", sizePct = 0.3f),
            Edit.Frame(widthPct = 0.1f)
        )
        assertEquals(Color.WHITE, bmp.getPixel(2, 2), "marco")
        assertTrue(pintados(bmp) > 50, "texto")
    }

    @Test
    fun en_su_sitio_y_el_ultimo_sale_igual_que_encima_de_todo() {
        // #420: el pintor del pase de marco dibuja con el mismo codigo que el compositor
        // final, asi que una capa en su sitio que quede la ultima no cambia ni un pixel.
        val encima = render(
            Edit.TextOverlay(content = "AB", sizePct = 0.3f),
            Edit.Frame(widthPct = 0.1f)
        )
        val enSuSitio = render(
            Edit.TextOverlay(content = "AB", sizePct = 0.3f, positional = true),
            Edit.Frame(widthPct = 0.1f, positional = true)
        )
        assertTrue(encima.sameAs(enSuSitio), "la capa en su sitio no pinta lo mismo")
    }

    @Test
    fun en_su_sitio_lo_de_detras_le_afecta_al_marco() {
        val rojo = 0xFFFF0000L
        val encima = render(Edit.Frame(colorInt = rojo, widthPct = 0.1f), Edit.Saturation(-1f))
        assertEquals(Color.RED, encima.getPixel(2, 2), "encima de todo el marco no se toca")
        val enSuSitio = render(
            Edit.Frame(colorInt = rojo, widthPct = 0.1f, positional = true), Edit.Saturation(-1f)
        )
        val p = enSuSitio.getPixel(2, 2)
        assertEquals(Color.red(p), Color.green(p), "el marco en su sitio no se ha desaturado")
    }

    @Test
    fun el_bitmap_del_render_es_mutable() {
        val bmp = render(Edit.Exposure(0.2f))
        assertTrue(bmp.isMutable, "si vuelve inmutable, el texto y el marco vuelven a morir")
    }

    @Test
    fun el_render_sigue_dando_los_mismos_pixeles() {
        // El arreglo cambia COMO se reserva el bitmap, no lo que lleva dentro.
        val px = IntArray(4 * 4) { Color.rgb(it * 15, 40, 200) }
        val bmp = runBlocking {
            PreviewRender.render(
                BaseImage(px, 4, 4), EditStack(), quarterTurns = 0, identity = false,
                geometry = app.revela.core.GeometryModel()
            )
        }
        for (y in 0 until 4) {
            for (x in 0 until 4) {
                assertEquals(px[y * 4 + x], bmp.getPixel(x, y), "pixel ($x,$y)")
            }
        }
    }

    @Test
    fun cada_tipografia_dibuja_algo_distinto() {
        // Si una familia no existiera en el sistema, Android caeria en la de siempre y
        // las dos saldrian identicas.
        val huellas = TextFont.ids.map { id ->
            pintados(render(Edit.TextOverlay(content = "Rg", sizePct = 0.4f, font = id)))
        }
        assertTrue(huellas.all { it > 50 }, "alguna tipografia no pinto: $huellas")
        assertTrue(huellas.toSet().size >= 5, "demasiadas tipografias identicas: $huellas")
    }

    @Test
    fun el_texto_recortado_ensena_la_foto_por_dentro_de_las_letras() {
        // Sobre un lienzo negro, un velo blanco recortado deja negro donde van las
        // letras y blanco en el resto.
        val bmp = render(
            Edit.TextOverlay(content = "W", sizePct = 0.5f, inverted = true, colorInt = 0xFFFFFFFFL)
        )
        var negros = 0
        var blancos = 0
        for (y in 0 until bmp.height) {
            for (x in 0 until bmp.width) {
                when (bmp.getPixel(x, y)) {
                    Color.BLACK -> negros++
                    Color.WHITE -> blancos++
                }
            }
        }
        assertTrue(negros > 100, "las letras deberian dejar ver el fondo: $negros px")
        assertTrue(blancos > negros, "el velo deberia cubrir mas que las letras: $blancos")
    }

    @Test
    fun la_opacidad_del_texto_se_nota() {
        val opaco = render(Edit.TextOverlay(content = "AB", sizePct = 0.3f, opacity = 1f))
        val medio = render(Edit.TextOverlay(content = "AB", sizePct = 0.3f, opacity = 0.4f))
        val vacio = render(Edit.TextOverlay(content = "AB", sizePct = 0.3f, opacity = 0f))
        fun brillo(b: Bitmap): Long {
            var s = 0L
            for (y in 0 until b.height) for (x in 0 until b.width) s += Color.red(b.getPixel(x, y))
            return s
        }
        assertTrue(brillo(medio) < brillo(opaco), "a menos opacidad, menos blanco")
        assertEquals(0, pintados(vacio), "con opacidad 0 no se dibuja nada")
    }

    @Test
    fun el_giro_cambia_el_dibujo() {
        val recto = render(Edit.TextOverlay(content = "III", sizePct = 0.3f))
        val torcido = render(Edit.TextOverlay(content = "III", sizePct = 0.3f, rotationDeg = 45f))
        var distintos = 0
        for (y in 0 until recto.height) {
            for (x in 0 until recto.width) {
                if (recto.getPixel(x, y) != torcido.getPixel(x, y)) distintos++
            }
        }
        assertTrue(distintos > 50, "girar 45 grados tendria que notarse: $distintos px")
    }

    @Test
    fun el_contorno_engorda_el_texto() {
        val liso = pintados(render(Edit.TextOverlay(content = "o", sizePct = 0.3f)))
        val conBorde = pintados(
            Edit.TextOverlay(content = "o", sizePct = 0.3f, outlinePct = 0.08f).let { render(it) }
        )
        assertTrue(conBorde > liso, "el contorno tiene que anadir pixeles: $conBorde vs $liso")
    }

    @Test
    fun cada_estilo_de_marco_gasta_el_grosor_a_su_manera() {
        val huellas = FrameStyle.ids.associateWith {
            pintados(render(Edit.Frame(widthPct = 0.08f, style = it)))
        }
        assertTrue(huellas.values.all { it > 0 }, "algun estilo no pinto nada: $huellas")
        assertTrue(
            huellas.values.toSet().size >= 6,
            "demasiados estilos identicos: $huellas"
        )
        assertTrue(
            huellas.getValue(FrameStyle.CORNERS) < huellas.getValue(FrameStyle.SOLID),
            "solo las esquinas tiene que gastar menos que el borde entero"
        )
        assertTrue(
            huellas.getValue(FrameStyle.POLAROID) > huellas.getValue(FrameStyle.SOLID),
            "la instantanea lleva banda ancha abajo"
        )
    }

    @Test
    fun la_pelicula_deja_ver_la_foto_por_las_perforaciones() {
        val bmp = render(Edit.Frame(widthPct = 0.06f, style = FrameStyle.FILM))
        // En la banda de arriba tiene que haber blanco (la banda) y negro (los
        // agujeros, que dejan pasar el fondo).
        var banda = 0
        var agujero = 0
        val alto = (bmp.height * 0.06f * 2.5f).toInt()
        for (y in 0 until alto) {
            for (x in 0 until bmp.width) {
                when (bmp.getPixel(x, y)) {
                    Color.WHITE -> banda++
                    Color.BLACK -> agujero++
                }
            }
        }
        assertTrue(banda > 0, "la banda no se pinto")
        assertTrue(agujero > 0, "las perforaciones tienen que dejar pasar el fondo")
    }

    @Test
    fun el_texto_vacio_no_toca_la_foto() {
        assertEquals(0, pintados(render(Edit.TextOverlay(content = ""))))
    }
}

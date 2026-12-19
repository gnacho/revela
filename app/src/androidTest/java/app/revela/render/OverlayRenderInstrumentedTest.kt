package app.revela.render

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.revela.core.Edit
import app.revela.core.EditStack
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
        PreviewRender.render(base(), stack, quarterTurns = 0, identity = false)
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
    fun el_texto_y_el_marco_conviven() {
        val bmp = render(
            Edit.TextOverlay(content = "AB", sizePct = 0.3f),
            Edit.Frame(widthPct = 0.1f)
        )
        assertEquals(Color.WHITE, bmp.getPixel(2, 2), "marco")
        assertTrue(pintados(bmp) > 50, "texto")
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
            PreviewRender.render(BaseImage(px, 4, 4), EditStack(), quarterTurns = 0, identity = false)
        }
        for (y in 0 until 4) {
            for (x in 0 until 4) {
                assertEquals(px[y * 4 + x], bmp.getPixel(x, y), "pixel ($x,$y)")
            }
        }
    }

    @Test
    fun el_texto_vacio_no_toca_la_foto() {
        assertEquals(0, pintados(render(Edit.TextOverlay(content = ""))))
    }
}

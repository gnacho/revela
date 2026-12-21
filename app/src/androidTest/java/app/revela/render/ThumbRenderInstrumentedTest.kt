package app.revela.render

import android.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.revela.core.Edit
import app.revela.core.EditStack
import app.revela.core.Tool
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * La tarjeta de la biblioteca tiene que ensenar lo mismo que el editor.
 *
 * Renderizaba la pila entera, ocultas incluidas, asi que con una capa oculta la misma
 * foto salia en pantalla dos veces y en dos estados distintos (#116).
 */
@RunWith(AndroidJUnit4::class)
class ThumbRenderInstrumentedTest {

    /** Lienzo de un gris con color: si algo lo convierte a gris neutro se nota. */
    private fun base(w: Int = 60, h: Int = 40): BaseImage =
        BaseImage(IntArray(w * h) { Color.rgb(200, 90, 40) }, w, h)

    private fun saturacionMedia(img: ImageBitmap): Float {
        val bmp = img.asAndroidBitmap()
        var total = 0.0
        var n = 0
        for (y in 0 until bmp.height) {
            for (x in 0 until bmp.width) {
                val c = bmp.getPixel(x, y)
                val r = ((c shr 16) and 0xFF)
                val g = ((c shr 8) and 0xFF)
                val b = (c and 0xFF)
                total += (maxOf(r, g, b) - minOf(r, g, b)) / 255.0
                n++
            }
        }
        return (total / n).toFloat()
    }

    @Test
    fun una_capa_oculta_no_sale_en_la_miniatura_de_la_biblioteca() {
        val stack = EditStack(listOf(Edit.Bnw(filter = "neutral")))

        val conLaCapaOculta = ThumbRender.forEdits(
            base(), stack, stack.edits, hidden = setOf(Tool.BNW), overlay = null, quarterTurns = 0
        )
        val talCual = ThumbRender.forEdits(
            base(), stack, stack.edits, hidden = emptySet(), overlay = null, quarterTurns = 0
        )

        assertTrue(
            saturacionMedia(talCual) < 0.02f,
            "el blanco y negro visible deja la miniatura sin color"
        )
        assertTrue(
            saturacionMedia(conLaCapaOculta) > 0.2f,
            "con esa capa oculta la miniatura tiene que salir en color, como el editor"
        )
    }

    @Test
    fun sin_nada_oculto_la_miniatura_no_cambia() {
        val stack = EditStack(listOf(Edit.Exposure(0.3f)))

        val a = ThumbRender.forEdits(
            base(), stack, stack.edits, hidden = emptySet(), overlay = null, quarterTurns = 0
        )
        val b = ThumbRender.forEdits(
            base(), stack, stack.edits, hidden = setOf(Tool.VIGNETTE), overlay = null, quarterTurns = 0
        )

        // Ocultar una herramienta que no esta en la pila no puede cambiar el render.
        assertEquals(
            a.asAndroidBitmap().getPixel(5, 5), b.asAndroidBitmap().getPixel(5, 5),
            "ocultar lo que no hay no toca ni un pixel"
        )
    }

    @Test
    fun la_tarjeta_ensena_la_segunda_foto_de_la_doble_exposicion() {
        // La capa guardaba sus ajustes pero no la foto, asi que la tarjeta no podia
        // ensenarla ni queriendo (#126).
        val stack = EditStack(listOf(Edit.DoubleExpo(opacity = 1f, uri = "content://irrelevante")))
        val azul = BaseImage(IntArray(60 * 40) { Color.rgb(20, 40, 220) }, 60, 40)

        val conLaMezcla = ThumbRender.forEdits(
            base(), stack, stack.edits, hidden = emptySet(), overlay = azul, quarterTurns = 0
        )
        val sinEspecificar = ThumbRender.forEdits(
            base(), stack, stack.edits, hidden = emptySet(), overlay = null, quarterTurns = 0
        )

        val mezclado = conLaMezcla.asAndroidBitmap().getPixel(30, 20)
        val solo = sinEspecificar.asAndroidBitmap().getPixel(30, 20)
        assertTrue(
            (mezclado and 0xFF) > (solo and 0xFF) + 40,
            "a opacidad 1 la mezcla con una foto azul tiene que azulear la tarjeta"
        )
    }

    @Test
    fun una_capa_de_doble_exposicion_oculta_tampoco_sale_en_la_tarjeta() {
        val stack = EditStack(listOf(Edit.DoubleExpo(opacity = 1f, uri = "content://irrelevante")))
        val azul = BaseImage(IntArray(60 * 40) { Color.rgb(20, 40, 220) }, 60, 40)

        val oculta = ThumbRender.forEdits(
            base(), stack, stack.edits, hidden = setOf(Tool.DOUBLE_EXPO), overlay = azul,
            quarterTurns = 0
        )
        val limpia = ThumbRender.forEdits(
            base(), EditStack(), emptyList(), hidden = emptySet(), overlay = azul, quarterTurns = 0
        )

        assertEquals(
            limpia.asAndroidBitmap().getPixel(30, 20), oculta.asAndroidBitmap().getPixel(30, 20),
            "tener cargada la 2a foto no puede saltarse que la capa este oculta"
        )
    }

    @Test
    fun la_tira_de_looks_ensena_la_doble_exposicion_que_ya_hay_en_la_pila() {
        // La tira es la foto de AHORA con cada look encima, y "None" quiere decir
        // literalmente "lo que ya tienes". Con la mezcla sin pasar, las veinte miniaturas
        // de fabrica pintaban otra foto: medido en el emulador, el lienzo marcaba 129,1 de
        // brillo medio y la miniatura "None" 157,7 (#200).
        val stack = EditStack(listOf(Edit.DoubleExpo(opacity = 1f, uri = "content://irrelevante")))
        val azul = BaseImage(IntArray(60 * 40) { Color.rgb(20, 40, 220) }, 60, 40)

        val conLaMezcla = ThumbRender.looks(base(), stack, stack.edits, azul, quarterTurns = 0)
        val sinLaMezcla = ThumbRender.looks(base(), stack, stack.edits, null, quarterTurns = 0)

        val mezclado = conLaMezcla.getValue("none").asAndroidBitmap().getPixel(30, 20)
        val solo = sinLaMezcla.getValue("none").asAndroidBitmap().getPixel(30, 20)
        assertTrue(
            (mezclado and 0xFF) > (solo and 0xFF) + 40,
            "a opacidad 1 la mezcla con una foto azul tiene que azulear tambien la tira"
        )
    }

    @Test
    fun la_mezcla_llega_a_todas_las_miniaturas_de_la_tira_no_solo_a_none() {
        // Al tocar cualquiera de ellas el look se apila SOBRE la doble exposicion, asi que
        // todas tienen que contarlo, no solo la primera.
        val stack = EditStack(listOf(Edit.DoubleExpo(opacity = 1f, uri = "content://irrelevante")))
        val azul = BaseImage(IntArray(60 * 40) { Color.rgb(20, 40, 220) }, 60, 40)

        val conLaMezcla = ThumbRender.looks(base(), stack, stack.edits, azul, quarterTurns = 0)
        val sinLaMezcla = ThumbRender.looks(base(), stack, stack.edits, null, quarterTurns = 0)

        // Las de blanco y negro no sirven de testigo: el azul les llega convertido a gris.
        val enColor = listOf("none", "calido", "frio", "vibrante")
        for (id in enColor) {
            val a = conLaMezcla.getValue(id).asAndroidBitmap().getPixel(30, 20)
            val b = sinLaMezcla.getValue(id).asAndroidBitmap().getPixel(30, 20)
            assertTrue(
                (a and 0xFF) > (b and 0xFF) + 20,
                "la miniatura '$id' tiene que llevar la mezcla: azul ${a and 0xFF} contra ${b and 0xFF}"
            )
        }
    }

    @Test
    fun sin_doble_exposicion_en_la_pila_la_tira_no_cambia() {
        // El parametro nuevo no puede tocar nada en el caso normal, que es el de siempre.
        val stack = EditStack(listOf(Edit.Exposure(0.3f)))
        val azul = BaseImage(IntArray(60 * 40) { Color.rgb(20, 40, 220) }, 60, 40)

        val con = ThumbRender.looks(base(), stack, stack.edits, azul, quarterTurns = 0)
        val sin = ThumbRender.looks(base(), stack, stack.edits, null, quarterTurns = 0)

        for (id in listOf("none", "calido", "vibrante")) {
            assertEquals(
                sin.getValue(id).asAndroidBitmap().getPixel(30, 20),
                con.getValue(id).asAndroidBitmap().getPixel(30, 20),
                "sin capa que la use, la 2a foto cargada no pinta nada en '$id'"
            )
        }
    }
}

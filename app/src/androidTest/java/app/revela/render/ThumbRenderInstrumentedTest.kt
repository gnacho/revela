package app.revela.render

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.revela.core.Edit
import app.revela.core.EditStack
import app.revela.core.GeometryModel
import app.revela.core.Tool
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs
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
            base(), stack, hidden = setOf(Tool.BNW), overlays = emptyMap(), geometry = GeometryModel()
        )
        val talCual = ThumbRender.forEdits(
            base(), stack, hidden = emptySet(), overlays = emptyMap(), geometry = GeometryModel()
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
            base(), stack, hidden = emptySet(), overlays = emptyMap(), geometry = GeometryModel()
        )
        val b = ThumbRender.forEdits(
            base(), stack, hidden = setOf(Tool.VIGNETTE), overlays = emptyMap(), geometry = GeometryModel()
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
            base(), stack, hidden = emptySet(), overlays = mapOf("content://irrelevante" to azul), geometry = GeometryModel()
        )
        val sinEspecificar = ThumbRender.forEdits(
            base(), stack, hidden = emptySet(), overlays = emptyMap(), geometry = GeometryModel()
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
            base(), stack, hidden = setOf(Tool.DOUBLE_EXPO), overlays = mapOf("content://irrelevante" to azul),
            geometry = GeometryModel()
        )
        val limpia = ThumbRender.forEdits(
            base(), EditStack(), hidden = emptySet(), overlays = mapOf("content://irrelevante" to azul), geometry = GeometryModel()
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

        val conLaMezcla = ThumbRender.looks(base(), stack, mapOf("content://irrelevante" to azul), geometry = GeometryModel())
        val sinLaMezcla = ThumbRender.looks(base(), stack, emptyMap(), geometry = GeometryModel())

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

        val conLaMezcla = ThumbRender.looks(base(), stack, mapOf("content://irrelevante" to azul), geometry = GeometryModel())
        val sinLaMezcla = ThumbRender.looks(base(), stack, emptyMap(), geometry = GeometryModel())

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

        val con = ThumbRender.looks(base(), stack, mapOf("content://irrelevante" to azul), geometry = GeometryModel())
        val sin = ThumbRender.looks(base(), stack, emptyMap(), geometry = GeometryModel())

        for (id in listOf("none", "calido", "vibrante")) {
            assertEquals(
                sin.getValue(id).asAndroidBitmap().getPixel(30, 20),
                con.getValue(id).asAndroidBitmap().getPixel(30, 20),
                "sin capa que la use, la 2a foto cargada no pinta nada en '$id'"
            )
        }
    }

    /** Mitad izquierda roja, mitad derecha verde: a simple vista se ve que trozo ha quedado. */
    private fun dosMitades(w: Int = 60, h: Int = 40): BaseImage =
        BaseImage(
            IntArray(w * h) { if (it % w < w / 2) Color.rgb(220, 20, 20) else Color.rgb(20, 220, 20) },
            w, h
        )

    @Test
    fun la_miniatura_se_queda_solo_con_el_trozo_recortado() {
        // Medido por UI antes del arreglo, con un recorte 0,1-0,9 y un enderezado de 45
        // grados: el punto negro de la foto caia en 0,37 0,04 del lienzo y en 0,27 0,38 de
        // cada miniatura, o sea en otro sitio (#202).
        val g = GeometryModel(cropLeft = 0.5f, cropTop = 0f, cropRight = 1f, cropBottom = 1f)

        val t = ThumbRender.forEdits(
            dosMitades(), EditStack(), hidden = emptySet(), overlays = emptyMap(), geometry = g
        ).asAndroidBitmap()

        // La base mide 60 de ancho y no se amplia nunca, asi que la mitad son 30.
        assertEquals(
            30, t.width,
            "recortada a la mitad derecha, la miniatura tiene que medir la mitad de ancho"
        )
        for (x in listOf(2, t.width / 2, t.width - 3)) {
            val c = t.getPixel(x, t.height / 2)
            assertTrue(
                ((c shr 8) and 0xFF) > ((c shr 16) and 0xFF) + 100,
                "en x=$x la miniatura tiene que ser verde, que es la mitad que sobrevive"
            )
        }
    }

    @Test
    fun el_enderezado_se_hornea_tambien_en_la_miniatura() {
        // Enderezar recorta al rectangulo inscrito, asi que a 30 grados la miniatura TIENE
        // que salir mas pequena. Sin hornearlo salia recta y del tamano de siempre.
        val recta = ThumbRender.forEdits(
            base(), EditStack(), hidden = emptySet(), overlays = emptyMap(),
            geometry = GeometryModel()
        ).asAndroidBitmap()
        val torcida = ThumbRender.forEdits(
            base(), EditStack(), hidden = emptySet(), overlays = emptyMap(),
            geometry = GeometryModel(straightenDeg = 30f)
        ).asAndroidBitmap()

        assertTrue(
            torcida.width < recta.width - 20,
            "a 30 grados el rectangulo inscrito es mas estrecho: ${torcida.width} contra ${recta.width}"
        )
    }

    @Test
    fun el_texto_sale_en_la_miniatura() {
        // Medido por UI antes del arreglo: el lienzo tenia un 11,99% de pixeles por encima
        // de 230 de luminancia, que eran las letras, y la miniatura un 0,00% (#203).
        val stack = EditStack(listOf(Edit.TextOverlay(content = "HOLA", sizePct = 0.5f)))

        val t = ThumbRender.forEdits(
            base(), stack, hidden = emptySet(), overlays = emptyMap(),
            geometry = GeometryModel()
        ).asAndroidBitmap()

        var blancos = 0
        for (y in 0 until t.height) for (x in 0 until t.width) {
            val c = t.getPixel(x, y)
            if ((c and 0xFF) > 230 && ((c shr 8) and 0xFF) > 230 && ((c shr 16) and 0xFF) > 230) blancos++
        }
        assertTrue(blancos > 50, "el texto blanco tiene que dejar pixeles blancos, y hay $blancos")
    }

    @Test
    fun el_marco_sale_en_la_miniatura() {
        // El pase del texto pinta tambien el marco, asi que se perdian los dos a la vez.
        val stack = EditStack(listOf(Edit.Frame(colorInt = 0xFF000000L, widthPct = 0.1f)))

        val t = ThumbRender.forEdits(
            base(), stack, hidden = emptySet(), overlays = emptyMap(),
            geometry = GeometryModel()
        ).asAndroidBitmap()

        val esquina = t.getPixel(1, 1)
        assertTrue(
            (esquina and 0xFF) < 40 && ((esquina shr 16) and 0xFF) < 40,
            "con un marco negro del 10% la esquina tiene que ser negra, y es $esquina"
        )
    }

    @Test
    fun expand_agranda_tambien_la_miniatura() {
        // El pase geometrico es el que cambia el tamano del lienzo, y era el otro que
        // faltaba (#203).
        val stack = EditStack(
            listOf(
                Edit.Expand(
                    edges = app.revela.core.ExpandEdges(left = 0.3f, right = 0.3f),
                    fill = "black"
                )
            )
        )

        val sin = ThumbRender.forEdits(
            base(), EditStack(), hidden = emptySet(), overlays = emptyMap(),
            geometry = GeometryModel()
        ).asAndroidBitmap()
        val con = ThumbRender.forEdits(
            base(), stack, hidden = emptySet(), overlays = emptyMap(),
            geometry = GeometryModel()
        ).asAndroidBitmap()

        assertTrue(
            con.width > sin.width + 20,
            "ampliando un 30% por cada lado la miniatura tiene que ser mas ancha: ${con.width} contra ${sin.width}"
        )
    }

    @Test
    fun la_miniatura_es_la_previa_recortada_y_en_pequeno() {
        // El contrato de verdad, y lo unico que cubre a la vez la ventana del recorte, el
        // enderezado horneado y los dos pases que faltaban. La vineta es el testigo porque
        // su caida se mide contra la ventana: sin pasarla, la miniatura se oscurece de otra
        // manera aunque el recorte final sea el mismo.
        runBlocking {
            val w = 240
            val h = 180
            val base = BaseImage(IntArray(w * h) { Color.rgb(170, 170, 170) }, w, h)
            val stack = EditStack(
                listOf(
                    Edit.Vignette(strength = 1f),
                    // El foco del Retrato es lo unico que se entera del enderezado: la cara
                    // llega en fracciones de la foto SIN enderezar, asi que el pase tiene
                    // que saber cuanto se ha girado para recolocarla (#179).
                    Edit.Portrait(
                        strength = 1f, spotlight = 1f, faceX = 0.25f, faceY = 0.25f, faceRadius = 0.18f,
                        faceFound = true
                    ),
                    Edit.Frame(colorInt = 0xFF000000L, widthPct = 0.06f)
                )
            )
            for (g in listOf(
                GeometryModel(cropLeft = 0.5f, cropRight = 1f),
                GeometryModel(straightenDeg = 20f),
                GeometryModel(cropTop = 0.2f, cropBottom = 0.8f, straightenDeg = 10f),
                GeometryModel(quarterTurns = 1, cropLeft = 0.2f, cropRight = 0.9f, straightenDeg = 10f)
            )) {
                val previa = PreviewRender.render(
                    base, stack, quarterTurns = g.quarterTurns, identity = false, geometry = g
                )
                val win = app.revela.core.FrameWindow.of(g, previa.width, previa.height)
                val esperado = Bitmap.createBitmap(previa, win.left, win.top, win.width, win.height)

                val mini = ThumbRender.forEdits(
                    base, stack, hidden = emptySet(), overlays = emptyMap(), geometry = g
                ).asAndroidBitmap()
                val ref = Bitmap.createScaledBitmap(esperado, mini.width, mini.height, true)

                var peor = 0
                for (fy in 1..8) for (fx in 1..8) {
                    val x = mini.width * fx / 10
                    val y = mini.height * fy / 10
                    val d = abs((mini.getPixel(x, y) and 0xFF) - (ref.getPixel(x, y) and 0xFF))
                    if (d > peor) peor = d
                }
                assertTrue(
                    peor <= 12,
                    "con $g la miniatura (${mini.width}x${mini.height}) se aleja $peor de 255 " +
                        "de la previa recortada (${esperado.width}x${esperado.height})"
                )
            }
        }
    }

    @Test
    fun el_texto_se_coloca_dentro_del_trozo_recortado() {
        // Mismo motivo que la vineta: centrado sobre el lienzo entero, el texto de una foto
        // recortada a la mitad derecha se pintaria pegado a su borde izquierdo.
        val stack = EditStack(listOf(Edit.TextOverlay(content = "I", sizePct = 0.6f)))
        val g = GeometryModel(cropLeft = 0.5f, cropRight = 1f)

        val t = ThumbRender.forEdits(
            base(), stack, hidden = emptySet(), overlays = emptyMap(), geometry = g
        ).asAndroidBitmap()

        var suma = 0L
        var n = 0
        for (yy in 0 until t.height) for (xx in 0 until t.width) {
            val c = t.getPixel(xx, yy)
            if ((c and 0xFF) > 230 && ((c shr 8) and 0xFF) > 230 && ((c shr 16) and 0xFF) > 230) {
                suma += xx; n++
            }
        }
        assertTrue(n > 20, "tiene que verse texto en el trozo recortado, y hay $n pixeles blancos")
        val centro = suma.toDouble() / n / t.width
        assertTrue(
            centro > 0.3 && centro < 0.7,
            "el texto va centrado en el trozo que queda, y su centro cae en $centro"
        )
    }
}

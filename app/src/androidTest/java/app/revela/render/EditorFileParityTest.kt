package app.revela.render

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.revela.core.Edit
import app.revela.core.EditStack
import app.revela.core.ExpandEdges
import app.revela.core.ExpandFill
import app.revela.core.FrameWindow
import app.revela.core.GeometryModel
import app.revela.core.PerspectiveCorners
import app.revela.core.ViewportMath
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs
import kotlin.test.assertTrue

/**
 * El editor ensena lo mismo que acaba en el fichero, herramienta por herramienta (#144).
 *
 * Siete bugs seguidos (#130, #135, #137, #139, #140, #141, #143) eran el mismo fallo siete
 * veces: el editor dibujaba una cosa y el fichero guardaba otra. Los siete los encontre a
 * mano, con una PNG de cuadrantes de colores y una regla de pixeles, porque no habia ni un
 * solo test que comparase las dos salidas. Este es ese test.
 *
 * Se comprueban dos cosas por caso, y hacen falta las dos:
 *
 *  - la FORMA de la caja que el editor pide al layout, que es lo que fallaba en #143: la
 *    previa salia bien y aun asi la foto se veia estirada, porque la caja se deducia de la
 *    foto base en vez de medirla sobre el bitmap.
 *  - el CONTENIDO, en una rejilla de muestras: donde cae cada color en el fichero y donde
 *    cae en la pantalla. Eso es lo que cazaba los giros y espejos cambiados (#141).
 */
@RunWith(AndroidJUnit4::class)
class EditorFileParityTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private val rojo = Color.rgb(220, 40, 40)
    private val verde = Color.rgb(40, 180, 60)
    private val azul = Color.rgb(40, 70, 200)
    private val amarillo = Color.rgb(230, 200, 40)

    /** Los cuatro cuadrantes planos: rojo NO, verde NE, azul SO, amarillo SE. */
    private fun cuadrantes(w: Int, h: Int): IntArray = IntArray(w * h) { i ->
        val x = i % w
        val y = i / w
        when {
            x < w / 2 && y < h / 2 -> rojo
            x >= w / 2 && y < h / 2 -> verde
            x < w / 2 -> azul
            else -> amarillo
        }
    }

    private fun cuadrantesPng(w: Int, h: Int, name: String): Uri {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bmp.setPixels(cuadrantes(w, h), 0, w, 0, 0, w, h)
        val f = File(context.cacheDir, name)
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        return Uri.fromFile(f)
    }

    private suspend fun exporta(src: Uri, stack: EditStack, g: GeometryModel): Bitmap {
        val uri = ExportProcessor.export(
            context, src, stack, g, ExportOptions(png = true), hidden = emptySet()
        ).getOrThrow()
        val bmp = context.contentResolver.openInputStream(uri)!!.use {
            BitmapFactory.decodeStream(it)
        }!!
        context.contentResolver.delete(uri, null, null)
        return bmp
    }

    /** El bitmap que el editor tiene en la mano, sin recortar: lo que mide la caja. */
    private suspend fun lienzo(w: Int, h: Int, stack: EditStack, g: GeometryModel): Bitmap =
        PreviewRender.render(
            BaseImage(cuadrantes(w, h), w, h),
            stack, quarterTurns = g.quarterTurns, identity = false, geometry = g
        )

    /** Lo que se ve dentro de esa caja: el lienzo recortado a la ventana del encuadre. */
    private fun dentroDeLaCaja(bmp: Bitmap, g: GeometryModel): Bitmap {
        val win = FrameWindow.of(g, bmp.width, bmp.height)
        return Bitmap.createBitmap(bmp, win.left, win.top, win.width, win.height)
    }

    private fun nombreColor(c: Int): Char {
        val r = c shr 16 and 0xFF
        val v = c shr 8 and 0xFF
        val a = c and 0xFF
        return when {
            r > 170 && v < 110 && a < 110 -> 'R'
            v > 130 && r < 130 && a < 130 -> 'V'
            a > 140 && r < 130 && v < 130 -> 'A'
            r > 170 && v > 150 && a < 130 -> 'Y'
            r < 60 && v < 60 && a < 60 -> 'N'
            else -> '?'
        }
    }

    /**
     * Rejilla de muestras en fracciones de la imagen, saltandose las costuras.
     *
     * Las fracciones evitan 0,5 a proposito: justo en la frontera entre dos cuadrantes cada
     * salida interpola a su manera y el color no es ni uno ni otro. Eso no es una diferencia
     * de verdad, y mirarlo ahi solo da falsos positivos.
     */
    private fun rejilla(bmp: Bitmap): String {
        val fs = listOf(0.08f, 0.25f, 0.42f, 0.58f, 0.75f, 0.92f)
        return fs.joinToString("/") { fy ->
            fs.map { fx ->
                nombreColor(
                    bmp.getPixel(
                        (bmp.width * fx).toInt().coerceIn(0, bmp.width - 1),
                        (bmp.height * fy).toInt().coerceIn(0, bmp.height - 1)
                    )
                )
            }.joinToString("")
        }
    }

    private data class Caso(val nombre: String, val stack: EditStack, val g: GeometryModel)

    private val expandArriba = EditStack(
        initialEdits = listOf(
            Edit.Expand(edges = ExpandEdges(top = 0.21f), fill = ExpandFill.BLACK)
        )
    )

    private val casos = listOf(
        Caso("la foto tal cual", EditStack(), GeometryModel()),
        Caso("un cuarto de vuelta", EditStack(), GeometryModel(quarterTurns = 1)),
        Caso("media vuelta", EditStack(), GeometryModel(quarterTurns = 2)),
        Caso("tres cuartos de vuelta", EditStack(), GeometryModel(quarterTurns = 3)),
        Caso("enderezada 8,6 grados", EditStack(), GeometryModel(straightenDeg = 8.6f)),
        Caso(
            "recortada a 1:1",
            EditStack(),
            GeometryModel(cropLeft = 0.125f, cropRight = 0.875f)
        ),
        Caso("el lienzo ampliado por arriba", expandArriba, GeometryModel()),
        Caso(
            "el lienzo ampliado y un cuarto de vuelta",
            expandArriba,
            GeometryModel(quarterTurns = 1)
        ),
        Caso(
            "el lienzo ampliado y enderezada",
            expandArriba,
            GeometryModel(straightenDeg = 8.6f)
        ),
        Caso(
            "el lienzo ampliado y recortada",
            expandArriba,
            GeometryModel(cropTop = 0.2f, cropBottom = 0.9f)
        ),
        Caso(
            "la perspectiva movida",
            EditStack(
                initialEdits = listOf(
                    Edit.Perspective(
                        corners = PerspectiveCorners(tlX = 0.08f, trX = 0.92f),
                        fill = ExpandFill.BLACK
                    )
                )
            ),
            GeometryModel()
        ),
        Caso(
            "un marco",
            EditStack(initialEdits = listOf(Edit.Frame(widthPct = 0.06f))),
            GeometryModel()
        )
    )

    @Test
    fun la_caja_del_editor_tiene_la_forma_del_fichero_con_cada_herramienta() = runBlocking {
        val w = 1200
        val h = 900
        val src = cuadrantesPng(w, h, "paridad-forma.png")
        val malos = mutableListOf<String>()

        for (caso in casos) {
            val fichero = exporta(src, caso.stack, caso.g)
            val lienzo = lienzo(w, h, caso.stack, caso.g)

            // Lo mismo que calcula el visor: la forma sale del bitmap, el encuadre se aplica
            // encima. Fuera de Crop no queda ningun cuarto de vuelta por renderizar.
            val frameAspect = ViewportMath.canvasAspect(lienzo.width, lienzo.height, 0)
            val caja = frameAspect * caso.g.cropWidthNorm / caso.g.cropHeightNorm
            val delFichero = fichero.width.toFloat() / fichero.height

            if (abs(caja - delFichero) > 0.02f * delFichero) {
                malos += "${caso.nombre}: la caja pide %.4f y el fichero mide %.4f (%dx%d)"
                    .format(caja, delFichero, fichero.width, fichero.height)
            }
            fichero.recycle()
            lienzo.recycle()
        }

        assertTrue(malos.isEmpty(), "la caja no cuadra con el fichero:\n" + malos.joinToString("\n"))
    }

    @Test
    fun lo_que_se_ve_cae_donde_el_fichero_lo_guarda_con_cada_herramienta() = runBlocking {
        val w = 1200
        val h = 900
        val src = cuadrantesPng(w, h, "paridad-contenido.png")
        val malos = mutableListOf<String>()

        for (caso in casos) {
            val fichero = exporta(src, caso.stack, caso.g)
            val lienzo = lienzo(w, h, caso.stack, caso.g)
            val pantalla = dentroDeLaCaja(lienzo, caso.g)

            val enElFichero = rejilla(fichero)
            val enPantalla = rejilla(pantalla)
            if (enElFichero != enPantalla) {
                malos += "${caso.nombre}:\n  fichero  $enElFichero\n  pantalla $enPantalla"
            }
            fichero.recycle()
            pantalla.recycle()
            lienzo.recycle()
        }

        assertTrue(
            malos.isEmpty(),
            "el editor ensena algo distinto de lo que guarda:\n" + malos.joinToString("\n")
        )
    }
}

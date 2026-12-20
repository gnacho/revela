package app.revela.render

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.revela.core.Edit
import app.revela.core.EditStack
import app.revela.core.FrameWindow
import app.revela.core.GeometryModel
import app.revela.core.HealStroke
import app.revela.core.LayerMask
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * El enderezado horneado en la previa (#139, #140).
 *
 * Lo que se mide siempre es lo mismo: el fichero exportado contra lo que el editor ensena,
 * que es `PreviewRender.render` recortado a la ventana del encuadre. Por captura de pantalla
 * no vale: en este emulador `screencap` devuelve el framebuffer congelado.
 */
@RunWith(AndroidJUnit4::class)
class StraightenBakeInstrumentedTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val gris = Color.rgb(160, 160, 160)

    private fun planoPng(w: Int, h: Int, name: String): Uri {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(gris)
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

    /** El render de la previa, tal cual, recortado a la ventana del encuadre. */
    private suspend fun previa(w: Int, h: Int, stack: EditStack, g: GeometryModel): Bitmap {
        val base = BaseImage(IntArray(w * h) { gris }, w, h)
        val bmp = PreviewRender.render(
            base, stack, quarterTurns = g.quarterTurns, identity = false, geometry = g
        )
        val win = FrameWindow.of(g, bmp.width, bmp.height)
        return Bitmap.createBitmap(bmp, win.left, win.top, win.width, win.height)
    }

    /**
     * Lo que el editor ENSENA, hornee el render el enderezado o no.
     *
     * Si el render devuelve el lienzo sin enderezar, el Composable lo gira con `rotationZ` y lo
     * escala con `coverScale` para tapar el encuadre, asi que para saber que se ve hay que
     * hacer aqui lo mismo. Con el enderezado ya horneado (#140) esa rama no se usa, pero
     * dejarla es lo que hace que estos tests midan la pantalla y no el render: sin ella, quitar
     * el horneado no rompia la medida de la mascara.
     */
    private suspend fun pantalla(w: Int, h: Int, stack: EditStack, g: GeometryModel): Bitmap {
        val base = BaseImage(IntArray(w * h) { gris }, w, h)
        var bmp = PreviewRender.render(
            base, stack, quarterTurns = g.quarterTurns, identity = false, geometry = g
        )
        val (upW, upH) = g.rotatedSize(w, h)
        if (g.straightenDeg != 0f && bmp.width == upW && bmp.height == upH) {
            val girada = Bitmap.createBitmap(
                bmp, 0, 0, bmp.width, bmp.height,
                android.graphics.Matrix().apply { postRotate(g.straightenDeg) }, true
            )
            val rad = Math.toRadians(g.straightenDeg.toDouble()).toFloat()
            val (iw, ih) = app.revela.core.GeometryMath.largestInscribed(
                upW.toFloat(), upH.toFloat(), rad, upW.toFloat() / upH
            )
            bmp = Bitmap.createBitmap(
                girada,
                ((girada.width - iw) / 2f).toInt().coerceAtLeast(0),
                ((girada.height - ih) / 2f).toInt().coerceAtLeast(0),
                iw.toInt().coerceAtMost(girada.width), ih.toInt().coerceAtMost(girada.height)
            )
        }
        val win = FrameWindow.of(g, bmp.width, bmp.height)
        return Bitmap.createBitmap(bmp, win.left, win.top, win.width, win.height)
    }

    /** Centro de masa de lo que se ha aclarado, en fracciones del encuadre. */
    private fun centroClaro(bmp: Bitmap): Pair<Double, Double> {
        val base = gris shr 16 and 0xFF
        var sx = 0.0
        var sy = 0.0
        var tot = 0.0
        var y = 0
        while (y < bmp.height) {
            var x = 0
            while (x < bmp.width) {
                val d = ((bmp.getPixel(x, y) shr 16 and 0xFF) - base).coerceAtLeast(0).toDouble()
                sx += x * d
                sy += y * d
                tot += d
                x += 2
            }
            y += 2
        }
        assertTrue(tot > 1.0, "la mascara no ha aclarado nada")
        return Pair(sx / tot / bmp.width, sy / tot / bmp.height)
    }

    private fun esRojo(c: Int) = (c shr 16 and 0xFF) > 200 && (c shr 8 and 0xFF) < 80

    /** Grosor del borde rojo, medido en nueve puntos a lo largo del lado. */
    private fun perfilBorde(bmp: Bitmap, lado: String): List<Int> {
        val largo = if (lado == "arriba" || lado == "abajo") bmp.width else bmp.height
        return (1 until 10).map { k ->
            val pos = largo * k / 10
            var n = 0
            when (lado) {
                "arriba" -> while (n < bmp.height && esRojo(bmp.getPixel(pos, n))) n++
                "abajo" -> while (n < bmp.height && esRojo(bmp.getPixel(pos, bmp.height - 1 - n))) n++
                "izquierda" -> while (n < bmp.width && esRojo(bmp.getPixel(n, pos))) n++
                else -> while (n < bmp.width && esRojo(bmp.getPixel(bmp.width - 1 - n, pos))) n++
            }
            n
        }
    }

    @Test
    fun una_mascara_cae_donde_el_dedo_la_dejo_aunque_la_foto_este_enderezada() = runBlocking {
        // Medido con el fallo vivo: a 15 grados la mascara se rasterizaba en 0,250 del fichero
        // y aparecia en 0,173 de la pantalla, unos 70 px de 915 (#139). El bueno es el
        // fichero: lo que guarda el editor son fracciones de la caja del encuadre, que es el
        // rectangulo inscrito del enderezado.
        val w = 1200
        val h = 900
        val src = planoPng(w, h, "bake-mascara.png")
        val stack = EditStack(
            initialEdits = listOf(Edit.Exposure(stops = 2f)),
            initialMasks = mapOf(
                Edit.Exposure().toolId to LayerMask(
                    strokes = listOf(HealStroke(radiusNorm = 0.12f, xs = listOf(0.25f), ys = listOf(0.25f)))
                )
            )
        )

        for (grados in floatArrayOf(0f, 15f)) {
            val g = GeometryModel(straightenDeg = grados)
            val (fx, fy) = centroClaro(exporta(src, stack, g))
            val (px, py) = centroClaro(pantalla(w, h, stack, g))
            assertTrue(
                abs(fx - px) < 0.02 && abs(fy - py) < 0.02,
                "a $grados grados la mascara cae en (${"%.3f".format(fx)}, ${"%.3f".format(fy)}) " +
                    "en el fichero y en (${"%.3f".format(px)}, ${"%.3f".format(py)}) en pantalla"
            )
            assertTrue(
                abs(px - 0.25) < 0.03 && abs(py - 0.25) < 0.03,
                "a $grados grados la mascara no esta donde se marco: " +
                    "(${"%.3f".format(px)}, ${"%.3f".format(py)}) en vez de (0,250, 0,250)"
            )
        }
    }

    @Test
    fun el_marco_sale_recto_y_del_mismo_grosor_con_la_foto_enderezada() = runBlocking {
        // Medido con el fallo vivo: el fichero tenia 55 px de borde uniforme y la pantalla
        // 153, 0, 0, 20, 45, 0, 0, 0, 0, porque el Composable giraba el marco junto con la
        // foto y se iba del visor a trozos (#140).
        val w = 1200
        val h = 900
        val src = planoPng(w, h, "bake-marco.png")
        val stack = EditStack(listOf(Edit.Frame(colorInt = 0xFFFF0000L, widthPct = 0.08f)))
        val g = GeometryModel(straightenDeg = 15f)

        val fichero = exporta(src, stack, g)
        val vista = pantalla(w, h, stack, g)
        assertEquals(fichero.width, vista.width, "el encuadre no mide lo mismo")

        for (lado in listOf("arriba", "abajo", "izquierda", "derecha")) {
            val f = perfilBorde(fichero, lado)
            val p = perfilBorde(vista, lado)
            assertTrue(
                p.max() - p.min() <= 2,
                "el borde $lado de la pantalla no es uniforme: $p"
            )
            assertTrue(
                abs(f.min() - p.min()) <= 2,
                "el borde $lado mide $f en el fichero y $p en pantalla"
            )
        }
    }

    @Test
    fun la_previa_enderezada_mide_lo_mismo_que_el_fichero_y_no_trae_esquinas_vacias() = runBlocking {
        val w = 1200
        val h = 900
        val src = planoPng(w, h, "bake-tam.png")
        val stack = EditStack(listOf(Edit.Exposure(stops = 0.2f)))

        for (grados in floatArrayOf(10f, 15f, 30f)) {
            val g = GeometryModel(straightenDeg = grados)
            val fichero = exporta(src, stack, g)
            val vista = previa(w, h, stack, g)
            assertTrue(
                abs(fichero.width - vista.width) <= 1 && abs(fichero.height - vista.height) <= 1,
                "a $grados grados el fichero mide ${fichero.width}x${fichero.height} y la " +
                    "pantalla ${vista.width}x${vista.height}"
            )
            // Las cuatro esquinas, con el grano del remuestreo: ninguna puede ser el vacio del
            // giro, que entra como negro transparente.
            for ((x, y) in listOf(2 to 2, vista.width - 3 to 2, 2 to vista.height - 3, vista.width - 3 to vista.height - 3)) {
                val v = vista.getPixel(x, y) shr 16 and 0xFF
                assertTrue(v > 100, "a $grados grados la esquina ($x, $y) de la previa vale $v")
            }
        }
    }
}

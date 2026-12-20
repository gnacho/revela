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
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * El marco, el texto y la vineta se miden contra el ENCUADRE, no contra el lienzo
 * entero (#130, #137). Instrumentado porque el marco y el texto se pintan con
 * android.graphics y la comprobacion es sobre los pixeles que acaban en el fichero.
 */
@RunWith(AndroidJUnit4::class)
class FrameWindowInstrumentedTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val exported = mutableListOf<Uri>()

    @After
    fun limpiar() {
        exported.forEach { runCatching { context.contentResolver.delete(it, null, null) } }
        exported.clear()
    }

    private fun planoPng(w: Int, h: Int, name: String): Uri {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(GRIS)
        val f = File(context.cacheDir, name)
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        return Uri.fromFile(f)
    }

    private suspend fun exporta(src: Uri, stack: EditStack, g: GeometryModel): Bitmap {
        val uri = ExportProcessor.export(
            context, src, stack, g, ExportOptions(png = true), hidden = emptySet()
        ).getOrThrow()
        exported += uri
        return context.contentResolver.openInputStream(uri)!!.use {
            BitmapFactory.decodeStream(it)
        }!!
    }

    /** Cuantas filas/columnas seguidas del borde son del color del marco. */
    private fun grosorBorde(bmp: Bitmap, lado: String): Int {
        val rojo = { c: Int -> (c shr 16 and 0xFF) > 200 && (c shr 8 and 0xFF) < 80 }
        var n = 0
        when (lado) {
            "arriba" -> while (n < bmp.height && rojo(bmp.getPixel(bmp.width / 2, n))) n++
            "abajo" -> while (n < bmp.height && rojo(bmp.getPixel(bmp.width / 2, bmp.height - 1 - n))) n++
            "izquierda" -> while (n < bmp.width && rojo(bmp.getPixel(n, bmp.height / 2))) n++
            "derecha" -> while (n < bmp.width && rojo(bmp.getPixel(bmp.width - 1 - n, bmp.height / 2))) n++
        }
        return n
    }

    @Test
    fun el_marco_rodea_la_foto_recortada_por_los_cuatro_lados() = runBlocking {
        // Medido con el fallo vivo: un marco del 10% con un recorte 1:1 salia con 228 px de
        // borde arriba, 229 abajo y NADA a los lados, porque el marco se pintaba sobre el
        // lienzo entero y el recorte se llevaba despues las dos bandas laterales.
        val src = planoPng(1200, 900, "win-marco.png")
        val stack = EditStack(listOf(Edit.Frame(colorInt = 0xFFFF0000L, widthPct = 0.1f)))
        val g = GeometryModel(cropLeft = 0.125f, cropRight = 0.875f)   // 1:1 centrado

        val bmp = exporta(src, stack, g)

        val lados = listOf("arriba", "abajo", "izquierda", "derecha").associateWith {
            grosorBorde(bmp, it)
        }
        assertTrue(
            lados.values.all { it > 0 },
            "el marco no llega a los cuatro lados: $lados en ${bmp.width}x${bmp.height}"
        )
        val esperado = (minOf(bmp.width, bmp.height) * 0.1f).toInt()
        lados.forEach { (lado, px) ->
            assertTrue(
                abs(px - esperado) <= 2,
                "borde $lado de $px px, esperado $esperado (todos: $lados)"
            )
        }
    }

    @Test
    fun la_vineta_se_queda_donde_el_usuario_la_puso_aunque_se_recorte() = runBlocking {
        // El editor guarda el centro como fraccion del lienzo y lo dibuja en pantalla con esa
        // misma cuenta, asi que el render tiene que leerlo igual: 0,25 del lienzo es el centro
        // de la mitad izquierda, y ahi es donde debe quedarse al recortar esa mitad.
        val src = planoPng(1200, 900, "win-vineta.png")
        val stack = EditStack(listOf(Edit.Vignette(strength = 1f, centerX = 0.25f)))
        val g = GeometryModel(cropLeft = 0f, cropRight = 0.5f)

        val bmp = exporta(src, stack, g)
        assertEquals(600, bmp.width, "el recorte sigue siendo la mitad")

        val fila = (0 until bmp.width).map { x -> bmp.getPixel(x, bmp.height / 2) shr 16 and 0xFF }

        // Centro de masa de lo que oscurece: cerca del centro la caida es tan plana que el
        // pixel "mas claro" es el primero de una meseta de 380 px y no dice nada.
        val oscuro = fila.map { (GRIS shr 16 and 0xFF) - it }
        val centro = fila.indices.sumOf { it.toDouble() * oscuro[it] } / oscuro.sum()
        assertTrue(
            abs(centro - bmp.width / 2.0) < bmp.width / 20.0,
            "la vineta se centro en x=${"%.0f".format(centro)} y el punto marcado cae en " +
                "${bmp.width / 2} de la foto recortada"
        )
        assertTrue(
            abs(fila.first() - fila.last()) < 12,
            "oscurece un lado mas que el otro: izquierda ${fila.first()}, derecha ${fila.last()}"
        )
    }

    @Test
    fun la_caida_de_la_vineta_cubre_la_foto_recortada_entera() = runBlocking {
        // La otra mitad: aunque el centro sea del lienzo, el borde que hay que oscurecer es el
        // del encuadre. Normalizando contra el lienzo, la caida se quedaba a medio camino y la
        // esquina de la foto recortada salia casi sin vineta.
        val src = planoPng(1200, 900, "win-caida.png")
        val stack = EditStack(listOf(Edit.Vignette(strength = 1f, centerX = 0.25f)))
        val g = GeometryModel(cropLeft = 0f, cropRight = 0.5f)

        val bmp = exporta(src, stack, g)
        val esquina = bmp.getPixel(2, 2) shr 16 and 0xFF
        val centro = bmp.getPixel(bmp.width / 2, bmp.height / 2) shr 16 and 0xFF
        assertTrue(
            centro - esquina > 80,
            "la vineta apenas llega a la esquina: centro $centro, esquina $esquina"
        )
    }

    @Test
    fun la_vineta_sale_igual_en_pantalla_y_en_el_fichero_con_el_enderezado() = runBlocking {
        // Medido con el fallo vivo: a 15 grados la esquina era 36 en el fichero y 99 en
        // pantalla, y a 30 grados 36 contra 128, de 255. La previa corria la vineta sobre
        // el lienzo entero y la exportacion sobre el ya enderezado.
        val w = 1200
        val h = 900
        val src = planoPng(w, h, "win-paridad.png")
        val stack = EditStack(listOf(Edit.Vignette(strength = 1f)))

        for (grados in floatArrayOf(10f, 15f, 30f)) {
            val g = GeometryModel(straightenDeg = grados)
            val fichero = exporta(src, stack, g)

            val base = BaseImage(IntArray(w * h) { GRIS }, w, h)
            val previa = PreviewRender.render(
                base, stack, quarterTurns = 0, identity = false, geometry = g
            )
            val win = FrameWindow.of(g, previa.width, previa.height, straightenTrimmed = false)
            val recorte = Bitmap.createBitmap(previa, win.left, win.top, win.width, win.height)

            val dif = rejilla(fichero).zip(rejilla(recorte)).map { abs(it.first - it.second) }
            assertTrue(
                dif.max() <= 6,
                "a $grados grados pantalla y fichero no coinciden: diferencia maxima " +
                    "${dif.max()} sobre 255 (media ${"%.1f".format(dif.average())}), " +
                    "fichero ${fichero.width}x${fichero.height} previa ${recorte.width}x${recorte.height}"
            )
        }
    }

    @Test
    fun el_marco_sale_igual_en_pantalla_y_en_el_fichero_con_recorte() = runBlocking {
        // La otra mitad de #130: no basta con que el fichero salga bien, tiene que salir
        // IGUAL que lo que el editor ensena mientras se coloca el marco.
        val w = 1200
        val h = 900
        val src = planoPng(w, h, "win-marco-paridad.png")
        val stack = EditStack(listOf(Edit.Frame(colorInt = 0xFFFF0000L, widthPct = 0.08f)))
        val g = GeometryModel(cropLeft = 0.125f, cropRight = 0.875f)

        val fichero = exporta(src, stack, g)

        val base = BaseImage(IntArray(w * h) { GRIS }, w, h)
        val previa = PreviewRender.render(
            base, stack, quarterTurns = 0, identity = false, geometry = g
        )
        val win = FrameWindow.of(g, previa.width, previa.height, straightenTrimmed = false)
        val recorte = Bitmap.createBitmap(previa, win.left, win.top, win.width, win.height)

        assertEquals(fichero.width, recorte.width, "el encuadre no mide lo mismo")
        for (lado in listOf("arriba", "abajo", "izquierda", "derecha")) {
            val f = grosorBorde(fichero, lado)
            val p = grosorBorde(recorte, lado)
            assertTrue(
                abs(f - p) <= 2,
                "borde $lado: $f px en el fichero y $p px en pantalla"
            )
        }
    }

    /** Luminosidad media de una rejilla 5x5: compara dos renders sin pedir igualdad exacta. */
    private fun rejilla(bmp: Bitmap): List<Int> {
        val out = mutableListOf<Int>()
        for (j in 0 until 5) for (i in 0 until 5) {
            var s = 0L
            var n = 0
            var y = bmp.height * j / 5
            val y1 = bmp.height * (j + 1) / 5
            val x0 = bmp.width * i / 5
            val x1 = bmp.width * (i + 1) / 5
            while (y < y1) {
                var x = x0
                while (x < x1) {
                    val c = bmp.getPixel(x, y)
                    s += ((c shr 16 and 0xFF) + (c shr 8 and 0xFF) + (c and 0xFF)) / 3
                    n++
                    x += 3
                }
                y += 3
            }
            out += (s / n).toInt()
        }
        return out
    }

    private companion object {
        val GRIS = Color.rgb(160, 160, 160)
    }
}

package app.revela.render

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.revela.core.Edit
import app.revela.core.EditStack
import app.revela.core.GeometryModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Exportacion de verdad: render a resolucion completa, escritura en MediaStore y
 * metadatos del fichero resultante. Cubre #4 (la orientacion va horneada en los
 * pixeles y el EXIF de salida es normal) y #5 (no se agota la memoria).
 */
@RunWith(AndroidJUnit4::class)
class ExportInstrumentedTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val exported = mutableListOf<Uri>()

    @After
    fun limpiar() {
        exported.forEach { runCatching { context.contentResolver.delete(it, null, null) } }
        exported.clear()
    }

    private fun sourceJpeg(w: Int, h: Int, orientation: Int, name: String): Uri {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        for (y in 0 until h) for (x in 0 until w) {
            bmp.setPixel(x, y, if (y < h / 2) Color.RED else Color.BLUE)
        }
        val file = File(context.cacheDir, name)
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        bmp.recycle()
        ExifInterface(file.absolutePath).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
            saveAttributes()
        }
        return Uri.fromFile(file)
    }

    private fun boundsOf(uri: Uri): Pair<Int, Int> {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, opts) }
        return opts.outWidth to opts.outHeight
    }

    @Test
    fun exporta_con_la_orientacion_horneada_y_exif_normal() = runBlocking {
        val src = sourceJpeg(900, 600, ExifInterface.ORIENTATION_ROTATE_90, "src-cw.jpg")
        val result = ExportProcessor.export(
            context, src, EditStack(), GeometryModel(), ExportOptions(png = false, quality = 90), hidden = emptySet()
        )
        val uri = result.getOrThrow()
        exported += uri

        val (w, h) = boundsOf(uri)
        assertEquals(600, w, "la foto girada debe salir en vertical")
        assertEquals(900, h)

        val orientation = context.contentResolver.openInputStream(uri)!!.use {
            ExifInterface(it).getAttributeInt(
                ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_UNDEFINED
            )
        }
        assertEquals(
            ExifInterface.ORIENTATION_NORMAL, orientation,
            "si la orientacion ya esta en los pixeles, repetirla en el EXIF la aplicaria dos veces"
        )
    }

    @Test
    fun el_giro_manual_se_suma_al_del_exif() = runBlocking {
        val src = sourceJpeg(900, 600, ExifInterface.ORIENTATION_ROTATE_90, "src-giro.jpg")
        val result = ExportProcessor.export(
            context, src, EditStack(), GeometryModel(quarterTurns = 1), ExportOptions(), hidden = emptySet()
        )
        val uri = result.getOrThrow()
        exported += uri
        val (w, h) = boundsOf(uri)
        // 900x600 + EXIF 90 = 600x900; un cuarto de vuelta mas lo devuelve a apaisado.
        assertEquals(900, w)
        assertEquals(600, h)
    }

    @Test
    fun exporta_texto_marco_y_lienzo_ampliado_a_la_vez() = runBlocking {
        // Las tres herramientas que trabajan fuera del pipeline de color, juntas y a
        // resolucion completa: el relleno ensancha el lienzo, el marco se dibuja sobre
        // el lienzo ya ensanchado y el texto encima del todo.
        val src = sourceJpeg(900, 600, ExifInterface.ORIENTATION_NORMAL, "src-overlays.jpg")
        val stack = EditStack().apply {
            apply(Edit.Expand(app.revela.core.ExpandEdges(right = 0.2f), fill = app.revela.core.ExpandFill.SMART))
            apply(Edit.Frame(widthPct = 0.04f, style = app.revela.core.FrameStyle.POLAROID))
            apply(Edit.TextOverlay(content = "Revela", sizePct = 0.12f, font = app.revela.core.TextFont.SERIF))
        }
        val uri = ExportProcessor.export(
            context, src, stack, GeometryModel(), ExportOptions(png = true), hidden = emptySet()
        ).getOrThrow()
        exported += uri

        val (w, h) = boundsOf(uri)
        assertEquals(1080, w, "900 px mas un 20% por la derecha")
        assertEquals(600, h, "el alto no se toca")

        val bmp = context.contentResolver.openInputStream(uri)!!.use {
            android.graphics.BitmapFactory.decodeStream(it)
        }!!
        assertEquals(
            Color.WHITE, bmp.getPixel(5, 5),
            "la esquina tiene que llevar marco, y el marco va despues de ampliar"
        )
        // La banda nueva no puede haberse quedado en negro ni en blanco: sale de copiar
        // trozos de una foto que es roja arriba y azul abajo.
        val banda = bmp.getPixel(1000, 120)
        assertTrue(
            Color.red(banda) > 40 || Color.blue(banda) > 40,
            "el relleno dejo la banda apagada: ${Color.red(banda)},${Color.green(banda)},${Color.blue(banda)}"
        )
        bmp.recycle()
    }

    @Test
    fun una_foto_de_48_megapixeles_se_exporta_sin_agotar_la_memoria() = runBlocking {
        val src = sourceJpeg(8000, 6000, ExifInterface.ORIENTATION_NORMAL, "src-48mp.jpg")
        val result = ExportProcessor.export(
            context, src, EditStack(listOf(Edit.Exposure(0.3f))), GeometryModel(),
            ExportOptions(maxSide = 4096), hidden = emptySet()
        )
        val uri = result.getOrThrow()
        exported += uri
        val (w, h) = boundsOf(uri)
        assertTrue(maxOf(w, h) <= 4096, "maxSide no acoto: salio ${w}x$h")
        assertTrue(maxOf(w, h) > 2048, "submuestreo demasiado agresivo: ${w}x$h")
    }

    @Test
    fun exportar_en_png_produce_un_png() = runBlocking {
        val src = sourceJpeg(300, 200, ExifInterface.ORIENTATION_NORMAL, "src-png.jpg")
        val result = ExportProcessor.export(
            context, src, EditStack(), GeometryModel(), ExportOptions(png = true), hidden = emptySet()
        )
        val uri = result.getOrThrow()
        exported += uri
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, opts) }
        assertEquals("image/png", opts.outMimeType)
    }

    @Test
    fun el_png_exportado_no_lleva_canal_alfa() = runBlocking {
        // El pipeline trabaja en ARGB_8888 y antes de #229 el alfa entero a 255 se
        // escribia igualmente: ~12% del fichero en contenido fotografico, 34% en
        // imagenes planas, sin informacion ninguna. Se mira el IHDR del fichero y no una
        // propiedad del bitmap descodificado, porque BitmapFactory devuelve ARGB_8888
        // para los dos tipos de PNG y no distinguiria.
        val src = sourceJpeg(300, 200, ExifInterface.ORIENTATION_NORMAL, "src-alpha.jpg")
        val uri = ExportProcessor.export(
            context, src, EditStack(), GeometryModel(), ExportOptions(png = true), hidden = emptySet()
        ).getOrThrow()
        exported += uri

        val cabecera = context.contentResolver.openInputStream(uri)!!.use { entrada ->
            ByteArray(26).also { buf ->
                var leidos = 0
                while (leidos < buf.size) {
                    val n = entrada.read(buf, leidos, buf.size - leidos)
                    if (n < 0) break
                    leidos += n
                }
                assertEquals(buf.size, leidos, "el fichero ni siquiera tiene cabecera PNG")
            }
        }
        assertEquals(
            listOf(0x89, 0x50, 0x4E, 0x47).map { it.toByte() },
            cabecera.take(4),
            "sin la firma PNG el resto de la cabecera no significa nada"
        )
        assertEquals("IHDR", String(cabecera.copyOfRange(12, 16)))
        assertEquals(
            2, cabecera[25].toInt(),
            "tipo de color del IHDR: 2 es color verdadero, 6 seria color verdadero CON alfa"
        )

        // Marcar el bitmap como opaco no puede cambiar ningun pixel.
        val bmp = context.contentResolver.openInputStream(uri)!!.use {
            BitmapFactory.decodeStream(it)
        }!!
        // Con margen: la fuente se escribe como JPEG, asi que el rojo puro vuelve como
        // 254,0,0 y no como 255,0,0. Lo que se comprueba es que el color sigue donde
        // estaba y que el alfa sigue opaco, no la cifra exacta del compresor.
        fun parecido(px: Int, r: Int, g: Int, b: Int, donde: String) {
            assertEquals(255, Color.alpha(px), "$donde: el pixel tiene que seguir opaco")
            assertTrue(
                kotlin.math.abs(Color.red(px) - r) <= 8 &&
                    kotlin.math.abs(Color.green(px) - g) <= 8 &&
                    kotlin.math.abs(Color.blue(px) - b) <= 8,
                "$donde: esperaba cerca de ($r,$g,$b) y salio " +
                    "(${Color.red(px)},${Color.green(px)},${Color.blue(px)})"
            )
        }
        parecido(bmp.getPixel(150, 10), 255, 0, 0, "la mitad de arriba")
        parecido(bmp.getPixel(150, 190), 0, 0, 255, "la mitad de abajo")
        bmp.recycle()
    }

    @Test
    fun exportar_un_uri_inexistente_devuelve_un_fallo_no_una_excepcion() = runBlocking {
        val uri = Uri.fromFile(File(context.cacheDir, "no-existe.jpg"))
        val result = ExportProcessor.export(
            context, uri, EditStack(), GeometryModel(), ExportOptions(), hidden = emptySet()
        )
        assertTrue(result.isFailure)
    }


    @Test
    fun una_capa_oculta_no_se_cuela_en_el_fichero() = runBlocking {
        // El fichero tiene que ser la foto que estaba en pantalla. Ocultar una capa es como
        // se compara con y sin un ajuste, y eso no puede dejar de ser cierto justo al guardar.
        val src = sourceJpeg(120, 80, ExifInterface.ORIENTATION_NORMAL, "src-hidden.jpg")
        val stack = EditStack(listOf(Edit.Bnw(filter = "neutral")))

        val conLaCapaOculta = ExportProcessor.export(
            context, src, stack, GeometryModel(), ExportOptions(png = true),
            hidden = setOf(app.revela.core.Tool.BNW)
        ).getOrThrow()
        exported += conLaCapaOculta
        val sinNadaQueOcultar = ExportProcessor.export(
            context, src, EditStack(), GeometryModel(), ExportOptions(png = true),
            hidden = emptySet()
        ).getOrThrow()
        exported += sinNadaQueOcultar

        assertEquals(
            saturacionMedia(sinNadaQueOcultar), saturacionMedia(conLaCapaOculta),
            0.01f,
            "con el blanco y negro oculto el fichero tiene que salir en color"
        )
    }

    /** Saturacion media en HSL, 0 = la imagen no tiene color. */
    private fun saturacionMedia(uri: android.net.Uri): Float {
        val bmp = context.contentResolver.openInputStream(uri)!!.use {
            BitmapFactory.decodeStream(it)
        }!!
        var total = 0.0
        var n = 0
        for (y in 0 until bmp.height step 3) {
            for (x in 0 until bmp.width step 3) {
                val c = bmp.getPixel(x, y)
                val r = ((c shr 16) and 0xFF) / 255f
                val g = ((c shr 8) and 0xFF) / 255f
                val b = (c and 0xFF) / 255f
                val max = maxOf(r, g, b)
                val min = minOf(r, g, b)
                val l = (max + min) / 2f
                total += if (max == min) 0f else (max - min) / (1f - kotlin.math.abs(2f * l - 1f) + 1e-6f)
                n++
            }
        }
        return (total / n).toFloat()
    }

    // --- La 2a foto se exporta a tamano del fichero (#128) --------------------

    /** PNG de damero de [celda] px: detalle fino que no sobrevive a una ampliacion. */
    private fun dameroPng(w: Int, h: Int, celda: Int, name: String): Uri {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        for (y in 0 until h) for (x in 0 until w) {
            val claro = ((x / celda) + (y / celda)) % 2 == 0
            bmp.setPixel(x, y, if (claro) Color.rgb(230, 230, 230) else Color.rgb(30, 30, 30))
        }
        val file = File(context.cacheDir, name)
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        return Uri.fromFile(file)
    }

    // --- Enderezar no deja esquinas vacias (#135) -----------------------------

    /** PNG de un color plano: cualquier pixel que no sea ese color es hueco del giro. */
    private fun planoPng(w: Int, h: Int, name: String): Uri {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.rgb(160, 160, 160))
        val file = File(context.cacheDir, name)
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        return Uri.fromFile(file)
    }

    /** Desviacion tipica de la luminosidad: cuanto contraste fino queda en el fichero. */
    private fun contraste(uri: Uri): Float {
        val bmp = context.contentResolver.openInputStream(uri)!!.use {
            BitmapFactory.decodeStream(it)
        }!!
        var suma = 0.0
        var suma2 = 0.0
        var n = 0
        for (y in 0 until bmp.height) for (x in 0 until bmp.width) {
            val c = bmp.getPixel(x, y)
            val l = (((c shr 16) and 0xFF) + ((c shr 8) and 0xFF) + (c and 0xFF)) / 3.0
            suma += l
            suma2 += l * l
            n++
        }
        val media = suma / n
        return kotlin.math.sqrt(suma2 / n - media * media).toFloat()
    }

    @Test
    fun la_segunda_foto_conserva_su_detalle_fino_en_el_fichero() = runBlocking {
        // La capa guarda la URI, asi que la exportacion abre la foto ella misma al tamano
        // del marco. Antes recibia la del editor, acotada a 1440 px, y el damero de 2 px
        // salia gris liso.
        val base = sourceJpeg(1600, 1200, ExifInterface.ORIENTATION_NORMAL, "de-base.jpg")
        val segunda = dameroPng(1600, 1200, 2, "de-damero.png")
        val stack = EditStack(
            listOf(Edit.DoubleExpo(blend = "normal", opacity = 1f, uri = segunda.toString()))
        )

        val uri = ExportProcessor.export(
            context, base, stack, GeometryModel(), ExportOptions(png = true),
            hidden = emptySet()
        ).getOrThrow()
        exported += uri

        assertEquals(1600 to 1200, boundsOf(uri), "el fichero sale a tamano completo")
        // El damero tiene 100 de contraste y la mezcla a 1:1 llega a 66,7: el muestreador
        // esta medio pixel corrido (#132). Lo que mide esto es la resolucion: con la 2a
        // foto ampliada desde 1440 px, un damero de 2 px sale gris liso, contraste ~0.
        val medido = contraste(uri)
        assertTrue(medido > 60f, "el detalle de 2 px tiene que llegar al fichero (medido $medido)")
    }

    @Test
    fun dos_fotos_grandes_a_la_vez_no_agotan_la_memoria() = runBlocking {
        // El riesgo del cambio: la 2a foto ya no viene acotada a 1440 px, asi que durante
        // la mezcla hay dos imagenes a resolucion de fichero en memoria a la vez.
        val base = sourceJpeg(8000, 6000, ExifInterface.ORIENTATION_NORMAL, "de-base48.jpg")
        val segunda = sourceJpeg(8000, 6000, ExifInterface.ORIENTATION_NORMAL, "de-seg48.jpg")
        val stack = EditStack(
            listOf(Edit.DoubleExpo(blend = "normal", opacity = 0.5f, uri = segunda.toString()))
        )

        val uri = ExportProcessor.export(
            context, base, stack, GeometryModel(), ExportOptions(maxSide = 4096),
            hidden = emptySet()
        ).getOrThrow()
        exported += uri

        val (w, h) = boundsOf(uri)
        assertTrue(maxOf(w, h) <= 4096, "maxSide no acoto: salio ${w}x$h")
        assertTrue(maxOf(w, h) > 2048, "submuestreo demasiado agresivo: ${w}x$h")
    }

    @Test
    fun si_la_segunda_foto_no_se_puede_abrir_se_usa_la_que_tenga_el_editor() = runBlocking {
        // Perder la capa en silencio seria peor que mezclarla con menos resolucion.
        val base = sourceJpeg(800, 600, ExifInterface.ORIENTATION_NORMAL, "de-base2.jpg")
        val stack = EditStack(
            listOf(Edit.DoubleExpo(blend = "normal", opacity = 1f, uri = "file:///no/existe.png"))
        )
        val cargada = BaseImage(IntArray(40 * 30) { Color.rgb(20, 40, 220) }, 40, 30)

        val uri = ExportProcessor.export(
            context, base, stack, GeometryModel(), ExportOptions(png = true),
            hidden = emptySet(), overlays = mapOf("file:///no/existe.png" to cargada)
        ).getOrThrow()
        exported += uri

        val bmp = context.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it) }!!
        val c = bmp.getPixel(bmp.width / 2, bmp.height / 2)
        assertTrue(
            (c and 0xFF) > 150 && ((c shr 16) and 0xFF) < 100,
            "la capa se mezcla igual, con la foto que tuviera cargada el editor"
        )
    }

    @Test
    fun enderezar_no_deja_esquinas_vacias_en_el_fichero() = runBlocking {
        // En pantalla el enderezado es un rotationZ y el visor tapa los huecos, asi que
        // esto solo se veia con la foto ya en disco: el fichero salia 1095x928 con las
        // cuatro esquinas negras.
        val src = planoPng(1200, 900, "enderezar-plano.png")

        val uri = ExportProcessor.export(
            context, src, EditStack(), GeometryModel(straightenDeg = 15f),
            ExportOptions(png = true), hidden = emptySet()
        ).getOrThrow()
        exported += uri

        val bmp = context.contentResolver.openInputStream(uri)!!.use {
            BitmapFactory.decodeStream(it)
        }!!
        val esquinas = listOf(
            bmp.getPixel(0, 0), bmp.getPixel(bmp.width - 1, 0),
            bmp.getPixel(0, bmp.height - 1), bmp.getPixel(bmp.width - 1, bmp.height - 1)
        )
        esquinas.forEachIndexed { i, c ->
            assertTrue(
                (c shr 16 and 0xFF) > 120,
                "esquina $i es hueco del giro: ${Integer.toHexString(c)}"
            )
        }
        // Y sigue siendo 4:3, como la foto de partida.
        val aspecto = bmp.width.toFloat() / bmp.height
        assertTrue(
            kotlin.math.abs(aspecto - 4f / 3f) < 0.02f,
            "enderezar cambio la proporcion: ${bmp.width}x${bmp.height} (aspecto $aspecto)"
        )
    }
}

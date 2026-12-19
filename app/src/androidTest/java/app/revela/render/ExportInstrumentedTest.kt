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
            context, src, EditStack(), GeometryModel(), ExportOptions(png = false, quality = 90)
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
            context, src, EditStack(), GeometryModel(quarterTurns = 1), ExportOptions()
        )
        val uri = result.getOrThrow()
        exported += uri
        val (w, h) = boundsOf(uri)
        // 900x600 + EXIF 90 = 600x900; un cuarto de vuelta mas lo devuelve a apaisado.
        assertEquals(900, w)
        assertEquals(600, h)
    }

    @Test
    fun una_foto_de_48_megapixeles_se_exporta_sin_agotar_la_memoria() = runBlocking {
        val src = sourceJpeg(8000, 6000, ExifInterface.ORIENTATION_NORMAL, "src-48mp.jpg")
        val result = ExportProcessor.export(
            context, src, EditStack(listOf(Edit.Exposure(0.3f))), GeometryModel(),
            ExportOptions(maxSide = 4096)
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
            context, src, EditStack(), GeometryModel(), ExportOptions(png = true)
        )
        val uri = result.getOrThrow()
        exported += uri
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, opts) }
        assertEquals("image/png", opts.outMimeType)
    }

    @Test
    fun exportar_un_uri_inexistente_devuelve_un_fallo_no_una_excepcion() = runBlocking {
        val uri = Uri.fromFile(File(context.cacheDir, "no-existe.jpg"))
        val result = ExportProcessor.export(
            context, uri, EditStack(), GeometryModel(), ExportOptions()
        )
        assertTrue(result.isFailure)
    }
}

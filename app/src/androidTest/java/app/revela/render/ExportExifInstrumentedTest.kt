package app.revela.render

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.revela.core.EditStack
import app.revela.core.ExportExif
import app.revela.core.GeometryModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * La autoria de la foto llega a la copia exportada (#247).
 *
 * Medido antes del arreglo con exiftool sobre lo que exportaba la app: el origen traia
 * `Artist`, `Copyright`, `ImageDescription` y `LensModel`, y la copia no traia ninguno.
 *
 * Esta prueba tambien es la que ata los nombres de etiqueta de [ExportExif] a las
 * constantes de `ExifInterface`: alli estan en crudo para poder probar la politica sin
 * Android delante, y una errata no se veria de otra forma.
 */
@RunWith(AndroidJUnit4::class)
class ExportExifInstrumentedTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val exported = mutableListOf<Uri>()

    @After
    fun limpiar() {
        exported.forEach { runCatching { context.contentResolver.delete(it, null, null) } }
        exported.clear()
    }

    private val autoria = mapOf(
        ExifInterface.TAG_ARTIST to "Nacho Fotografo",
        ExifInterface.TAG_COPYRIGHT to "(c) 2026 Nacho",
        ExifInterface.TAG_IMAGE_DESCRIPTION to "foto de prueba",
        ExifInterface.TAG_LENS_MODEL to "Test 35mm",
        ExifInterface.TAG_MAKE to "camara-de-prueba",
        ExifInterface.TAG_MODEL to "modelo-de-prueba"
    )

    private fun jpegFirmado(name: String): Uri {
        val bmp = Bitmap.createBitmap(120, 80, Bitmap.Config.ARGB_8888)
        for (y in 0 until 80) for (x in 0 until 120) {
            bmp.setPixel(x, y, if (y < 40) Color.RED else Color.BLUE)
        }
        val file = File(context.cacheDir, name)
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        bmp.recycle()
        ExifInterface(file.absolutePath).apply {
            autoria.forEach { (tag, value) -> setAttribute(tag, value) }
            // El programa de la camara, que es justo el que NO debe viajar.
            setAttribute(ExifInterface.TAG_SOFTWARE, "firmware-de-la-camara 2.1")
            saveAttributes()
        }
        return Uri.fromFile(file)
    }

    private fun exif(uri: Uri): ExifInterface =
        context.contentResolver.openInputStream(uri)!!.use { ExifInterface(it) }

    @Test
    fun los_nombres_de_etiqueta_son_los_de_ExifInterface() {
        // Si uno estuviera mal escrito, `getAttribute` devolveria null siempre y la
        // etiqueta se perderia en silencio, que es exactamente el fallo que esto arregla.
        val reales = setOf(
            ExifInterface.TAG_MAKE,
            ExifInterface.TAG_MODEL,
            ExifInterface.TAG_DATETIME_ORIGINAL,
            ExifInterface.TAG_DATETIME,
            ExifInterface.TAG_F_NUMBER,
            ExifInterface.TAG_EXPOSURE_TIME,
            ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
            ExifInterface.TAG_FOCAL_LENGTH,
            ExifInterface.TAG_LENS_MODEL,
            ExifInterface.TAG_ARTIST,
            ExifInterface.TAG_COPYRIGHT,
            ExifInterface.TAG_IMAGE_DESCRIPTION
        )
        assertEquals(reales, ExportExif.COPIED_TAGS.toSet(), "la lista de core se ha ido de las constantes")
        assertEquals(ExifInterface.TAG_SOFTWARE, ExportExif.SOFTWARE_TAG)
    }

    @Test
    fun la_autoria_y_la_optica_sobreviven_a_la_exportacion() = runBlocking {
        val src = jpegFirmado("exif-src.jpg")
        val entrada = exif(src)
        // Si el origen no las trae, la prueba no mide nada.
        autoria.forEach { (tag, value) ->
            assertEquals(value, entrada.getAttribute(tag), "el JPEG de partida tenia que traer $tag")
        }

        val uri = ExportProcessor.export(
            context, src, EditStack(), GeometryModel(),
            ExportOptions(png = false, quality = 90), hidden = emptySet()
        ).getOrThrow()
        exported += uri

        val salida = exif(uri)
        autoria.forEach { (tag, value) ->
            assertEquals(value, salida.getAttribute(tag), "la copia perdio $tag")
        }
    }

    @Test
    fun el_Software_lo_firma_la_app_y_no_la_camara() = runBlocking {
        val src = jpegFirmado("exif-sw.jpg")
        assertEquals("firmware-de-la-camara 2.1", exif(src).getAttribute(ExifInterface.TAG_SOFTWARE))

        val uri = ExportProcessor.export(
            context, src, EditStack(), GeometryModel(),
            ExportOptions(png = false, quality = 90), hidden = emptySet()
        ).getOrThrow()
        exported += uri

        val escrito = exif(uri).getAttribute(ExifInterface.TAG_SOFTWARE)
        assertTrue(
            escrito != null && escrito.startsWith("revela"),
            "la copia tenia que ir firmada por la app, y dice: $escrito"
        )
    }
}

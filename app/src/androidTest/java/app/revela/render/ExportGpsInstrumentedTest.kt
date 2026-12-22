package app.revela.render

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.revela.core.EditStack
import app.revela.core.GeometryModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * La ubicacion de la foto sobrevive a la exportacion, o no se escribe (#246).
 *
 * Medido antes del arreglo con exiftool 13.68 sobre lo que exporto la app en el emulador:
 * el origen decia 38 30' N, 0 30' W y la copia decia 0 0' 0" con las letras de referencia
 * vacias. No es que se perdiera la ubicacion: es que el fichero afirmaba otra.
 */
@RunWith(AndroidJUnit4::class)
class ExportGpsInstrumentedTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val exported = mutableListOf<Uri>()

    @After
    fun limpiar() {
        exported.forEach { runCatching { context.contentResolver.delete(it, null, null) } }
        exported.clear()
    }

    /** JPEG con ubicacion, de los que saca cualquier telefono con el GPS puesto. */
    private fun jpegConGps(name: String, lat: Double, lon: Double): Uri {
        val bmp = Bitmap.createBitmap(120, 80, Bitmap.Config.ARGB_8888)
        for (y in 0 until 80) for (x in 0 until 120) {
            bmp.setPixel(x, y, if (y < 40) Color.RED else Color.BLUE)
        }
        val file = File(context.cacheDir, name)
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        bmp.recycle()
        ExifInterface(file.absolutePath).apply {
            setLatLong(lat, lon)
            setAttribute(ExifInterface.TAG_MAKE, "revela-test")
            saveAttributes()
        }
        return Uri.fromFile(file)
    }

    private fun exif(uri: Uri): ExifInterface =
        context.contentResolver.openInputStream(uri)!!.use { ExifInterface(it) }

    @Test
    fun la_ubicacion_de_la_foto_llega_entera_a_la_copia_exportada() = runBlocking {
        val lat = 38.5
        val lon = -0.5
        val src = jpegConGps("gps-src.jpg", lat, lon)
        // El origen la lleva, que si no esta prueba no mide nada.
        assertNotNull(exif(src).latLong, "el JPEG de partida tenia que traer ubicacion")

        val uri = ExportProcessor.export(
            context, src, EditStack(), GeometryModel(),
            ExportOptions(png = false, quality = 90), hidden = emptySet()
        ).getOrThrow()
        exported += uri

        val salida = exif(uri)
        val sitio = salida.latLong
        assertNotNull(
            sitio,
            "la copia no dice donde se hizo la foto, y las etiquetas GPS que lleva son: " +
                "lat=${salida.getAttribute(ExifInterface.TAG_GPS_LATITUDE)} " +
                "ref=${salida.getAttribute(ExifInterface.TAG_GPS_LATITUDE_REF)}"
        )
        assertTrue(
            Math.abs(sitio[0] - lat) < 0.001 && Math.abs(sitio[1] - lon) < 0.001,
            "la copia se fue a otro sitio: ${sitio.toList()} en vez de [$lat, $lon]"
        )
        assertEquals("revela-test", salida.getAttribute(ExifInterface.TAG_MAKE))
    }

    @Test
    fun una_foto_sin_ubicacion_no_estrena_una_en_la_copia() = runBlocking {
        val bmp = Bitmap.createBitmap(120, 80, Bitmap.Config.ARGB_8888)
        val file = File(context.cacheDir, "gps-ninguno.jpg")
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        bmp.recycle()

        val uri = ExportProcessor.export(
            context, Uri.fromFile(file), EditStack(), GeometryModel(),
            ExportOptions(png = false, quality = 90), hidden = emptySet()
        ).getOrThrow()
        exported += uri

        val salida = exif(uri)
        assertEquals(null, salida.latLong?.toList(), "no habia ubicacion que copiar")
        assertEquals(null, salida.getAttribute(ExifInterface.TAG_GPS_LATITUDE))
        assertEquals(null, salida.getAttribute(ExifInterface.TAG_GPS_LATITUDE_REF))
    }

    /**
     * El caso de verdad: el MediaStore entrega las fotos de otras apps con la ubicacion
     * redactada cuando la app no pide ACCESS_MEDIA_LOCATION, y redactada no quiere decir
     * ausente: las cuatro etiquetas llegan puestas a cero y con las letras vacias. Medido
     * en el emulador con una foto empujada por adb y abierta con ACTION_EDIT.
     */
    @Test
    fun una_ubicacion_redactada_no_se_copia_como_si_fuera_el_golfo_de_guinea() = runBlocking {
        val bmp = Bitmap.createBitmap(120, 80, Bitmap.Config.ARGB_8888)
        val file = File(context.cacheDir, "gps-redactado.jpg")
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        bmp.recycle()
        ExifInterface(file.absolutePath).apply {
            setAttribute(ExifInterface.TAG_GPS_LATITUDE, "0/1,0/1,0/1")
            setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, "")
            setAttribute(ExifInterface.TAG_GPS_LONGITUDE, "0/1,0/1,0/1")
            setAttribute(ExifInterface.TAG_GPS_LONGITUDE_REF, "")
            setAttribute(ExifInterface.TAG_MAKE, "revela-test")
            saveAttributes()
        }

        val uri = ExportProcessor.export(
            context, Uri.fromFile(file), EditStack(), GeometryModel(),
            ExportOptions(png = false, quality = 90), hidden = emptySet()
        ).getOrThrow()
        exported += uri

        val salida = exif(uri)
        assertEquals(
            null, salida.getAttribute(ExifInterface.TAG_GPS_LATITUDE),
            "una ubicacion que no se puede leer no se escribe"
        )
        assertEquals(null, salida.getAttribute(ExifInterface.TAG_GPS_LATITUDE_REF))
        assertEquals(null, salida.getAttribute(ExifInterface.TAG_GPS_LONGITUDE))
        assertEquals(null, salida.getAttribute(ExifInterface.TAG_GPS_LONGITUDE_REF))
        assertEquals(null, salida.latLong?.toList(), "y la copia no afirma ningun sitio")
        assertEquals(
            "revela-test", salida.getAttribute(ExifInterface.TAG_MAKE),
            "lo demas se sigue copiando"
        )
    }
}

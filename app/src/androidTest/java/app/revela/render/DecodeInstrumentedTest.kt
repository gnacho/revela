package app.revela.render

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Lo que no se puede probar en la JVM: BitmapFactory, ExifInterface y el
 * ContentResolver de verdad. Estas pruebas cubren el camino real de [PreviewRender.decode],
 * que es donde vivian los fallos #4 (orientacion ignorada) y #6 (maxSide no acotaba).
 */
@RunWith(AndroidJUnit4::class)
class DecodeInstrumentedTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    /** Escribe un JPEG de [w]x[h] con la orientacion EXIF indicada y devuelve su uri. */
    private fun jpegWithOrientation(w: Int, h: Int, orientation: Int, name: String): Uri {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        // Mitad superior roja, inferior azul: asi un giro se nota en los pixeles, no solo
        // en las dimensiones.
        for (y in 0 until h) {
            for (x in 0 until w) {
                bmp.setPixel(x, y, if (y < h / 2) Color.RED else Color.BLUE)
            }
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

    @Test
    fun orientacion_normal_no_cambia_las_dimensiones() = runBlocking {
        val uri = jpegWithOrientation(90, 60, ExifInterface.ORIENTATION_NORMAL, "normal.jpg")
        val img = PreviewRender.decode(context.contentResolver, uri)
        assertNotNull(img)
        assertEquals(90, img.width)
        assertEquals(60, img.height)
    }

    @Test
    fun orientacion_90_grados_intercambia_ancho_y_alto() = runBlocking {
        val uri = jpegWithOrientation(90, 60, ExifInterface.ORIENTATION_ROTATE_90, "cw.jpg")
        val img = PreviewRender.decode(context.contentResolver, uri)
        assertNotNull(img)
        assertEquals(60, img.width)
        assertEquals(90, img.height)
    }

    @Test
    fun orientacion_270_grados_tambien_intercambia() = runBlocking {
        val uri = jpegWithOrientation(90, 60, ExifInterface.ORIENTATION_ROTATE_270, "ccw.jpg")
        val img = PreviewRender.decode(context.contentResolver, uri)
        assertNotNull(img)
        assertEquals(60, img.width)
        assertEquals(90, img.height)
    }

    @Test
    fun orientacion_180_conserva_las_dimensiones_pero_voltea_los_pixeles() = runBlocking {
        val recta = jpegWithOrientation(90, 60, ExifInterface.ORIENTATION_NORMAL, "n180.jpg")
        val girada = jpegWithOrientation(90, 60, ExifInterface.ORIENTATION_ROTATE_180, "r180.jpg")
        val a = PreviewRender.decode(context.contentResolver, recta)
        val b = PreviewRender.decode(context.contentResolver, girada)
        assertNotNull(a); assertNotNull(b)
        assertEquals(a.width, b.width)
        assertEquals(a.height, b.height)
        // Arriba era rojo en la recta y azul en la girada.
        assertTrue(Color.red(a.pixels[0]) > Color.blue(a.pixels[0]))
        assertTrue(Color.blue(b.pixels[0]) > Color.red(b.pixels[0]))
    }

    @Test
    fun una_foto_grande_se_submuestrea_por_debajo_del_tope_de_preview() = runBlocking {
        val uri = jpegWithOrientation(4000, 3000, ExifInterface.ORIENTATION_NORMAL, "grande.jpg")
        val img = PreviewRender.decode(context.contentResolver, uri)
        assertNotNull(img)
        val maxSide = maxOf(img.width, img.height)
        assertTrue(
            maxSide <= PreviewRender.PREVIEW_MAX_SIDE,
            "la preview deberia caber en ${PreviewRender.PREVIEW_MAX_SIDE}, salio $maxSide"
        )
        // inSampleSize es potencia de dos, asi que tampoco debe pasarse de pequena.
        assertTrue(maxSide > PreviewRender.PREVIEW_MAX_SIDE / 2, "submuestreo demasiado agresivo: $maxSide")
    }

    @Test
    fun el_tope_que_se_pide_es_el_que_manda() = runBlocking {
        // La segunda foto de una miniatura del carrusel se mezcla sobre 220 px, asi que se
        // pide a 220 y no a los 1440 de la previa: por el camino hay 42 veces mas pixeles de
        // los que caben (#198). En la JVM esto no se puede ver, BitmapFactory no corre alli.
        val uri = jpegWithOrientation(4000, 3000, ExifInterface.ORIENTATION_NORMAL, "tope.jpg")
        val chica = PreviewRender.decode(context.contentResolver, uri, ThumbRender.MAX_SIDE)
        assertNotNull(chica)
        val ladoChico = maxOf(chica.width, chica.height)
        assertTrue(
            ladoChico <= ThumbRender.MAX_SIDE * 2,
            "pedida a ${ThumbRender.MAX_SIDE} salio de $ladoChico"
        )
        val grande = PreviewRender.decode(context.contentResolver, uri)
        assertNotNull(grande)
        assertTrue(
            maxOf(grande.width, grande.height) > ladoChico * 2,
            "el default tiene que seguir dando una previa, no una miniatura"
        )
    }

    @Test
    fun un_uri_que_no_existe_devuelve_null_en_vez_de_reventar() = runBlocking {
        val uri = Uri.fromFile(File(context.cacheDir, "no-existe-jamas.jpg"))
        assertEquals(null, PreviewRender.decode(context.contentResolver, uri))
    }
}

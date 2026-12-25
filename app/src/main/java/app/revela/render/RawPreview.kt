package app.revela.render

import android.content.ContentResolver
import android.net.Uri
import app.revela.core.Tiff
import java.io.Closeable
import java.io.FileInputStream

/**
 * Abre un DNG por su previa incrustada (#67).
 *
 * Lo que la app soporta es lo que `BitmapFactory` sabe decodificar, y eso no incluye los
 * datos del sensor. Un revelado de verdad lleva demosaicing, nivel de negro, matrices de
 * color y curva: es una aplicacion entera, no una funcion de un editor de filtros, y
 * prometerlo aqui seria mentir. Lo que si tiene todo DNG escrito por una camara o un
 * movil es una previa JPEG dentro, muchas veces a tamano completo, y con esa se puede
 * trabajar con lo que ya hay montado.
 */
object RawPreview {

    /** Tope de lo que se trae a memoria de una previa. */
    private const val MAX_PREVIEW_BYTES = 32 * 1024 * 1024

    /** Lo que hay dentro del fichero, si hay algo. */
    data class Found(val jpeg: ByteArray, val width: Int, val height: Int, val orientation: Int)

    /**
     * Devuelve la previa mas grande del fichero, o null si no es un TIFF/DNG o no lleva
     * ninguna. El caso de "es un DNG pero no trae previa" se distingue con [isRaw].
     */
    fun open(resolver: ContentResolver, uri: Uri): Found? {
        source(resolver, uri)?.use { src ->
            val previews = Tiff.previews(src)
            for (p in previews) {
                if (p.length <= 0 || p.length > MAX_PREVIEW_BYTES) continue
                val buf = ByteArray(p.length)
                if (src.read(p.offset, buf, p.length) < p.length) continue
                // Una previa de verdad empieza por el marcador de inicio de JPEG. Si no,
                // el directorio apuntaba a otra cosa y es mejor probar la siguiente.
                if (buf.size < 4 || buf[0] != 0xFF.toByte() || buf[1] != 0xD8.toByte()) continue
                return Found(buf, p.width, p.height, Tiff.orientation(src))
            }
        }
        return null
    }

    /** Si el fichero es un TIFF/DNG, traiga previa o no. */
    fun isRaw(resolver: ContentResolver, uri: Uri): Boolean {
        source(resolver, uri)?.use { src ->
            val head = ByteArray(4)
            if (src.read(0, head, 4) < 4) return false
            val little = head[0] == 0x49.toByte() && head[1] == 0x49.toByte()
            val big = head[0] == 0x4D.toByte() && head[1] == 0x4D.toByte()
            if (!little && !big) return false
            val magic = if (little) {
                (head[2].toInt() and 0xFF) or ((head[3].toInt() and 0xFF) shl 8)
            } else {
                ((head[2].toInt() and 0xFF) shl 8) or (head[3].toInt() and 0xFF)
            }
            return magic == 42
        }
        return false
    }

    internal fun source(resolver: ContentResolver, uri: Uri): Source? = try {
        resolver.openFileDescriptor(uri, "r")?.let { Source(it) }
    } catch (e: Exception) {
        android.util.Log.w("revela", "raw: no se pudo abrir ${e.javaClass.simpleName}")
        null
    }

    /**
     * Lectura por rangos sobre el descriptor.
     *
     * Hace falta posicionarse: los directorios de un DNG pueden estar al final del
     * fichero, y un DNG pasa facilmente de 50 MB. Leerlo entero para mirar una cabecera
     * de unos pocos kilobytes es justo lo que no se puede hacer en un movil.
     */
    internal class Source(
        private val pfd: android.os.ParcelFileDescriptor
    ) : Tiff.ByteSource, Closeable {
        private val stream = FileInputStream(pfd.fileDescriptor)
        private val channel = stream.channel

        override val size: Long = try {
            channel.size()
        } catch (e: java.io.IOException) {
            android.util.Log.w("revela", "raw: sin tamano", e)
            0L
        }

        override fun read(offset: Long, into: ByteArray, len: Int): Int {
            if (offset < 0 || len <= 0) return 0
            return try {
                val buf = java.nio.ByteBuffer.wrap(into, 0, minOf(len, into.size))
                var read = 0
                var at = offset
                while (buf.hasRemaining()) {
                    val n = channel.read(buf, at)
                    if (n <= 0) break
                    read += n
                    at += n
                }
                read
            } catch (e: java.io.IOException) {
                android.util.Log.w("revela", "raw: lectura fallida", e)
                0
            }
        }

        override fun close() {
            runCatching { channel.close() }
            runCatching { stream.close() }
            runCatching { pfd.close() }
        }
    }
}

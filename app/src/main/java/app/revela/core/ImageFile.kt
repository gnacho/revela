package app.revela.core

import java.io.File
import java.io.IOException
import java.io.OutputStream

/**
 * Escribe una imagen con [compress], que devuelve false si no ha podido terminar. Con el disco
 * lleno `Bitmap.compress` no lanza nada, solo lo dice asi, y quedaba un fichero a medias que se
 * daba por bueno.
 */
fun File.writeImage(compress: (OutputStream) -> Boolean) {
    val done = try {
        outputStream().use(compress)
    } catch (e: IOException) {
        delete()
        throw e
    }
    if (!done) {
        delete()
        throw IOException("No se pudo escribir la imagen")
    }
}

package app.revela.core

import java.io.File
import java.io.FileOutputStream

private val writeLock = Any()

/**
 * Escribe [text] de forma que el fichero tenga siempre lo de antes o lo nuevo entero. Con un
 * `writeText` directo, si el proceso muere o se llena el disco queda un JSON cortado.
 */
fun File.writeAtomic(text: String) = synchronized(writeLock) {
    val tmp = File(parentFile, "$name.tmp")
    try {
        FileOutputStream(tmp).use {
            it.write(text.toByteArray())
            it.fd.sync()
        }
        if (!tmp.renameTo(this)) throw java.io.IOException("No se pudo sustituir $name")
    } finally {
        tmp.delete()
    }
}

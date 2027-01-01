package app.revela.core

import java.io.File
import java.io.IOException
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class ImageFileTest {

    private val file = File(createTempDirectory("revela-export").toFile(), "a.jpg")

    @Test
    fun `una compresion completa deja el fichero`() {
        file.writeImage { it.write(7); true }
        assertContentEquals(byteArrayOf(7), file.readBytes())
    }

    @Test
    fun `una compresion a medias falla y no deja el fichero`() {
        assertFailsWith<IOException> { file.writeImage { it.write(7); false } }
        assertFalse(file.exists())
    }

    @Test
    fun `un error al escribir no deja el fichero`() {
        assertFailsWith<IOException> { file.writeImage { it.write(7); throw IOException("lleno") } }
        assertFalse(file.exists())
    }
}

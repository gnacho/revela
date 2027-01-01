package app.revela.core

import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AtomicWriteTest {

    private val dir = createTempDirectory("revela-atomic").toFile()
    private val file = File(dir, "a.json").apply { writeText("antes") }

    @Test
    fun `sustituye el contenido y no deja restos`() {
        file.writeAtomic("despues")
        assertEquals("despues", file.readText())
        assertEquals(listOf("a.json"), dir.list()?.toList())
    }

    @Test
    fun `si no se puede escribir queda lo de antes`() {
        // Un directorio con el nombre del temporal impide crearlo.
        File(dir, "a.json.tmp/x").mkdirs()
        assertTrue(runCatching { file.writeAtomic("despues") }.isFailure)
        assertEquals("antes", file.readText())
    }
}

package app.revela.render

import app.revela.core.Edit
import app.revela.core.EditStack
import app.revela.core.GeometryModel
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Constancia de que el original lo borro el usuario desde la app (#233).
 *
 * Medido en el emulador antes de esto: menu, "Delete original photo", confirmar, y al
 * reabrir la tarjeta salia "Where is this photo?" diciendo que Android no deja llevarse
 * el permiso en una copia de seguridad y ofreciendo buscar una foto que la propia app
 * acababa de borrar. El log decia FileNotFoundException, no SecurityException, pero las
 * dos ramas acababan en el mismo texto.
 */
class OriginalDeletedTest {

    private fun tmpDir(): File = createTempDirectory("revela-borrada").toFile()

    private fun stack(): EditStack = EditStack(listOf(Edit.Exposure(0.5f)))

    private val uri = "content://media/external/images/media/1000"

    private fun sesion(dir: File, u: String = uri): String =
        SessionIndexStore.upsert(dir, u, stack(), GeometryModel(), now = 1000L)

    @Test
    fun `una sesion recien creada no dice que su foto este borrada`() {
        val dir = tmpDir()
        val id = sesion(dir)
        assertFalse(SessionIndexStore.originalWasDeleted(dir, id))
    }

    @Test
    fun `borrar el original queda apuntado en la sesion de esa foto`() {
        val dir = tmpDir()
        val id = sesion(dir)
        SessionIndexStore.markOriginalDeleted(dir, uri)
        assertTrue(SessionIndexStore.originalWasDeleted(dir, id))
    }

    @Test
    fun `solo se marca la foto borrada, no las demas`() {
        val dir = tmpDir()
        val otra = sesion(dir, "content://media/external/images/media/2000")
        val id = sesion(dir)
        SessionIndexStore.markOriginalDeleted(dir, uri)
        assertTrue(SessionIndexStore.originalWasDeleted(dir, id))
        assertFalse(SessionIndexStore.originalWasDeleted(dir, otra), "la otra sesion no se toca")
    }

    @Test
    fun `seguir ajustando despues de borrar el original no borra la marca`() {
        // El editor sigue vivo con la foto en memoria: se puede ajustar y confirmar, y cada
        // confirmacion reescribe la entrada. Si la marca se perdiera ahi, la sesion volveria
        // a contar la historia del permiso.
        val dir = tmpDir()
        val id = sesion(dir)
        SessionIndexStore.markOriginalDeleted(dir, uri)
        SessionIndexStore.upsert(dir, uri, EditStack(listOf(Edit.Exposure(1.5f))), GeometryModel(), now = 2000L)
        assertTrue(SessionIndexStore.originalWasDeleted(dir, id))
    }

    @Test
    fun `senalar otra copia deja de contarse como borrada`() {
        val dir = tmpDir()
        val id = sesion(dir)
        SessionIndexStore.markOriginalDeleted(dir, uri)
        val nuevo = SessionIndexStore.relocate(dir, id, "content://media/external/images/media/3000", now = 3000L)
        assertEquals(1, SessionIndexStore.list(dir).size)
        assertFalse(
            SessionIndexStore.originalWasDeleted(dir, nuevo!!),
            "la sesion ya apunta a una foto que si esta"
        )
    }

    @Test
    fun `borrar una foto sin sesion guardada no inventa ninguna`() {
        val dir = tmpDir()
        SessionIndexStore.markOriginalDeleted(dir, uri)
        assertEquals(emptyList(), SessionIndexStore.list(dir), "no hay tarjeta que vaya a reabrirse")
    }

    @Test
    fun `un indice escrito antes de esto se lee sin la marca`() {
        // El campo es nuevo: las entradas viejas no lo traen y tienen que seguir leyendose.
        val dir = tmpDir()
        val id = sesion(dir)
        val viejo = File(dir, "revela_index.json")
        viejo.writeText(
            """[{"id":"$id","uri":"$uri","displayName":"foto.jpg","thumbPath":"","lastOpenedAt":1000}]"""
        )
        assertEquals(1, SessionIndexStore.list(dir).size)
        assertFalse(SessionIndexStore.originalWasDeleted(dir, id))
    }
}

package app.revela

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.revela.core.BackupArchive
import app.revela.core.Edit
import app.revela.core.EditStack
import app.revela.core.GeometryModel
import app.revela.render.SessionIndexStore
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * La copia de seguridad sobre el dispositivo, no sobre la JVM del portatil. Lo que cambia aqui
 * es que serializa ART y que el zip se escribe en almacenamiento de verdad, que es donde fallan
 * las sorpresas que un test de JVM no ve.
 */
@RunWith(AndroidJUnit4::class)
class BackupInstrumentedTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val work = File(context.cacheDir, "backup-instrumented")

    private fun fresh(name: String): File =
        File(work, name).apply { deleteRecursively(); mkdirs() }

    @After
    fun cleanUp() {
        work.deleteRecursively()
    }

    @Test
    fun aBackupWrittenOnDeviceRestoresTheSameSessions() {
        val source = fresh("source")
        val id = SessionIndexStore.upsert(
            source,
            "content://media/external/images/media/4242",
            EditStack(listOf(Edit.Exposure(0.25f), Edit.Contrast(0.1f))),
            GeometryModel(),
            now = 1_700_000_000_000L,
            resolvedName = "familia.jpg",
        )
        File(source, "thumbs").mkdirs()
        File(File(source, "thumbs"), "$id.png").writeBytes(ByteArray(64) { 7 })

        val zip = ByteArrayOutputStream()
        val written = BackupArchive.export(source, zip, appVersion = BuildConfig.VERSION_NAME)
        assertEquals("one session in the backup", 1, written.sessions)

        val target = fresh("target")
        val result = BackupArchive.import(target, ByteArrayInputStream(zip.toByteArray()))
        assertTrue("import succeeded", result is BackupArchive.ImportResult.Imported)

        assertEquals(
            "the restored library lists the same photo",
            SessionIndexStore.list(source).map { it.id to it.displayName },
            SessionIndexStore.list(target).map { it.id to it.displayName },
        )
        assertEquals(
            "with the same edits",
            SessionIndexStore.load(source, id)?.first?.toJson(),
            SessionIndexStore.load(target, id)?.first?.toJson(),
        )
        assertTrue(
            "and its thumbnail",
            File(File(target, "thumbs"), "$id.png").readBytes().contentEquals(ByteArray(64) { 7 }),
        )
    }

    @Test
    fun theBackupCarriesNoPhotos() {
        // A session points at a MediaStore URI, so the archive stays tiny no matter how big the
        // photo is. If this ever grows, something started copying pixels into it.
        val source = fresh("tiny")
        repeat(5) { i ->
            SessionIndexStore.upsert(
                source,
                "content://media/external/images/media/90$i",
                EditStack(listOf(Edit.Exposure(0.1f))),
                GeometryModel(),
                now = 1_000L + i,
                resolvedName = "foto$i.jpg",
            )
        }
        val zip = ByteArrayOutputStream()
        BackupArchive.export(source, zip)
        assertTrue(
            "five sessions took ${zip.size()} bytes",
            zip.size() < 32 * 1024,
        )
    }
}

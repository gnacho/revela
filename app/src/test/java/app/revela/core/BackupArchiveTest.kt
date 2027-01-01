package app.revela.core

import app.revela.render.SessionIndexStore
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class BackupArchiveTest {

    private fun tmpDir(): File = createTempDirectory("revela-backup").toFile()

    /** Una biblioteca con dos sesiones, sus miniaturas, un estilo y las preferencias. */
    private fun populate(dir: File): List<String> {
        val ids = listOf(
            SessionIndexStore.upsert(
                dir, "content://media/external/images/media/1001",
                EditStack(listOf(Edit.Exposure(0.4f))), GeometryModel(),
                now = 1_000L, resolvedName = "playa.jpg",
            ),
            SessionIndexStore.upsert(
                dir, "content://media/external/images/media/1002",
                EditStack(listOf(Edit.Contrast(0.2f))), GeometryModel(),
                now = 2_000L, resolvedName = "monte.jpg",
            ),
        )
        File(dir, "thumbs").mkdirs()
        ids.forEach { File(File(dir, "thumbs"), "$it.png").writeBytes(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47)) }
        CustomStylesCodec.toJson(listOf(CustomStyle("s1", "Tarde", "[]"))).let {
            File(dir, "revela_estilos.json").writeText(it)
        }
        FavoritesStore.save(dir, listOf("curves", "crop"))
        File(dir, "revela_settings.json").writeText("""{"exportPng":true,"exportQuality":77}""")
        return ids
    }

    private fun exportToBytes(dir: File): ByteArray {
        val out = ByteArrayOutputStream()
        BackupArchive.export(dir, out, now = 5_000L, appVersion = "0.1.11")
        return out.toByteArray()
    }

    @Test
    fun `lo exportado se vuelve a leer entero en una instalacion vacia`() {
        val source = tmpDir()
        val ids = populate(source)
        val bytes = exportToBytes(source)

        val target = tmpDir()
        val result = BackupArchive.import(target, ByteArrayInputStream(bytes))

        val imported = assertIs<BackupArchive.ImportResult.Imported>(result)
        assertEquals(2, imported.added.sessions, "ambas sesiones")
        assertEquals(1, imported.added.looks, "el estilo guardado")
        assertTrue(imported.added.settings, "los ajustes")
        assertTrue(imported.added.favourites, "los favoritos")

        assertEquals(
            SessionIndexStore.list(source).map { it.id to it.displayName },
            SessionIndexStore.list(target).map { it.id to it.displayName },
            "el indice restaurado describe las mismas fotos",
        )
        ids.forEach {
            assertTrue(File(File(target, "sessions"), "$it.json").isFile, "sesion $it")
            assertTrue(File(File(target, "thumbs"), "$it.png").isFile, "miniatura $it")
        }
        assertEquals(listOf("curves", "crop"), FavoritesStore.load(target), "los favoritos tal cual")
        assertEquals(
            File(source, "revela_settings.json").readText(),
            File(target, "revela_settings.json").readText(),
            "los ajustes tal cual",
        )
    }

    @Test
    fun `la pila de ediciones sobrevive al viaje`() {
        val source = tmpDir()
        val id = SessionIndexStore.upsert(
            source, "content://media/external/images/media/7",
            EditStack(listOf(Edit.Exposure(0.33f), Edit.Contrast(-0.1f))), GeometryModel(),
            now = 10L, resolvedName = "x.jpg",
        )
        val target = tmpDir()
        BackupArchive.import(target, ByteArrayInputStream(exportToBytes(source)))

        val restored = SessionIndexStore.load(target, id)
        assertEquals(
            SessionIndexStore.load(source, id)?.first?.toJson(),
            restored?.first?.toJson(),
            "las mismas ediciones en el mismo orden",
        )
    }

    @Test
    fun `importar no pisa un estilo que ya tiene ese nombre`() {
        val source = tmpDir()
        File(source, "revela_estilos.json")
            .writeText(CustomStylesCodec.toJson(listOf(CustomStyle("a", "Tarde", "[\"del zip\"]"))))
        val bytes = exportToBytes(source)

        val target = tmpDir()
        File(target, "revela_estilos.json")
            .writeText(CustomStylesCodec.toJson(listOf(CustomStyle("b", "tarde", "[\"el mio\"]"))))

        val imported = assertIs<BackupArchive.ImportResult.Imported>(
            BackupArchive.import(target, ByteArrayInputStream(bytes))
        )
        assertEquals(0, imported.added.looks, "no se anade ninguno")
        assertEquals(1, imported.skippedLooks, "y se cuenta el que choco")

        val after = CustomStylesCodec.fromJson(File(target, "revela_estilos.json").readText())
        assertEquals(1, after.size, "sigue habiendo uno solo")
        assertEquals("[\"el mio\"]", after.single().editsJson, "y es el local, no el del zip")
    }

    @Test
    fun `importar no pisa una sesion que ya existe con ese id`() {
        val source = tmpDir()
        val id = SessionIndexStore.upsert(
            source, "content://media/external/images/media/55",
            EditStack(listOf(Edit.Exposure(0.9f))), GeometryModel(), now = 1L, resolvedName = "a.jpg",
        )
        val bytes = exportToBytes(source)

        val target = tmpDir()
        SessionIndexStore.upsert(
            target, "content://media/external/images/media/55",
            EditStack(listOf(Edit.Exposure(-0.9f))), GeometryModel(), now = 2L, resolvedName = "a.jpg",
        )

        val imported = assertIs<BackupArchive.ImportResult.Imported>(
            BackupArchive.import(target, ByteArrayInputStream(bytes))
        )
        assertEquals(0, imported.added.sessions, "nada que anadir")
        assertEquals(1, imported.skippedSessions, "la que choco se cuenta")
        assertEquals(
            EditStack(listOf(Edit.Exposure(-0.9f))).toJson(),
            SessionIndexStore.load(target, id)?.first?.toJson(),
            "la sesion local se queda como estaba",
        )
    }

    @Test
    fun `una entrada que apunta fuera del directorio se ignora`() {
        val dir = tmpDir()
        val escape = File(dir.parentFile, "robado.txt")
        escape.delete()

        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(BackupArchive.MANIFEST))
            zip.write("""{"format":1,"app":"revela"}""".toByteArray())
            zip.closeEntry()
            for (name in listOf("../robado.txt", "../../robado.txt", "/etc/passwd", "sessions/../../robado.txt")) {
                zip.putNextEntry(ZipEntry(name))
                zip.write("deberia no existir".toByteArray())
                zip.closeEntry()
            }
            zip.putNextEntry(ZipEntry("revela_favoritos.json"))
            zip.write("""["crop"]""".toByteArray())
            zip.closeEntry()
        }

        val imported = assertIs<BackupArchive.ImportResult.Imported>(
            BackupArchive.import(dir, ByteArrayInputStream(out.toByteArray()))
        )
        assertFalse(escape.exists(), "nada escrito fuera del directorio de la aplicacion")
        assertEquals(listOf("crop"), FavoritesStore.load(dir), "y lo legitimo del mismo zip si entra")
    }

    @Test
    fun `un zip cualquiera no es una copia de revela`() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("vacaciones.jpg"))
            zip.write(ByteArray(16))
            zip.closeEntry()
        }
        assertEquals(
            BackupArchive.ImportResult.NotABackup,
            BackupArchive.import(tmpDir(), ByteArrayInputStream(out.toByteArray())),
        )
    }

    @Test
    fun `algo que no es ni un zip se rechaza sin explotar`() {
        assertEquals(
            BackupArchive.ImportResult.NotABackup,
            BackupArchive.import(tmpDir(), ByteArrayInputStream("hola".toByteArray())),
        )
    }

    @Test
    fun `una copia de una version futura se rechaza diciendo por que`() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry(BackupArchive.MANIFEST))
            zip.write("""{"format":99,"app":"revela"}""".toByteArray())
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("revela_favoritos.json"))
            zip.write("""["crop"]""".toByteArray())
            zip.closeEntry()
        }
        val dir = tmpDir()
        val result = BackupArchive.import(dir, ByteArrayInputStream(out.toByteArray()))
        assertEquals(BackupArchive.ImportResult.TooNew(99), result)
        assertFalse(File(dir, "revela_favoritos.json").exists(), "y no deja nada a medias")
    }

    @Test
    fun `el tope de sesiones de la copia es el mismo que el de la biblioteca`() {
        assertEquals(SessionIndexStore.MAX_SESSIONS, BackupArchive.SESSION_LIMIT)
    }

    private fun library(dir: java.io.File, n: Int, prefix: String, base: Long, name: String) =
        repeat(n) { i ->
            SessionIndexStore.upsert(
                dir, "content://media/external/images/media/$prefix$i",
                EditStack(listOf(Edit.Exposure(0.1f))), GeometryModel(),
                now = base + i, resolvedName = "$name$i.jpg",
            )
        }

    @Test
    fun `al fusionar no se pasa del tope y las sesiones del movil no se tocan`() {
        // #503: antes se quedaban las mas recientes de la mezcla, y como las de la copia eran
        // mas nuevas se caian 20 sesiones del movil sin avisar.
        val source = tmpDir()
        library(source, 40, "9", 1_000_000L, "nueva")
        val bytes = exportToBytes(source)
        val target = tmpDir()
        library(target, 40, "1", 1_000L, "vieja")

        val result = BackupArchive.import(target, ByteArrayInputStream(bytes)) as BackupArchive.ImportResult.Imported
        val after = SessionIndexStore.list(target)
        assertEquals(BackupArchive.SESSION_LIMIT, after.size, "recortado al tope")
        assertEquals(40, after.count { it.displayName.startsWith("vieja") }, "las del movil se quedan todas")
        assertEquals(20, result.added.sessions)
        assertEquals(20, result.leftOutSessions)
        // De la copia entran las mas recientes: nueva20..nueva39.
        val entran = after.filter { it.displayName.startsWith("nueva") }.map { it.displayName }.toSet()
        assertEquals((20 until 40).map { "nueva$it.jpg" }.toSet(), entran)
        // Y lo que no entra no deja ficheros sueltos.
        assertEquals(60, java.io.File(target, "sessions").listFiles()!!.size)
    }

    @Test
    fun `con la biblioteca llena no entra ninguna y se dice cuantas`() {
        val source = tmpDir()
        library(source, 5, "9", 1_000_000L, "nueva")
        val bytes = exportToBytes(source)
        val target = tmpDir()
        library(target, BackupArchive.SESSION_LIMIT, "1", 1_000L, "vieja")
        val before = java.io.File(target, "revela_index.json").readText()

        val result = BackupArchive.import(target, ByteArrayInputStream(bytes)) as BackupArchive.ImportResult.Imported
        assertEquals(0, result.added.sessions)
        assertEquals(5, result.leftOutSessions)
        assertEquals(before, java.io.File(target, "revela_index.json").readText(), "el indice no cambia")
    }

    @Test
    fun `si todo cabe no queda ninguna fuera`() {
        val source = tmpDir()
        library(source, 3, "9", 1_000_000L, "nueva")
        val target = tmpDir()
        library(target, 3, "1", 1_000L, "vieja")
        val result = BackupArchive.import(target, ByteArrayInputStream(exportToBytes(source))) as BackupArchive.ImportResult.Imported
        assertEquals(3, result.added.sessions)
        assertEquals(0, result.leftOutSessions)
        assertEquals(6, SessionIndexStore.list(target).size)
    }

    @Test
    fun `exportar una instalacion recien estrenada produce una copia vacia pero valida`() {
        val dir = tmpDir()
        val contents = BackupArchive.export(dir, ByteArrayOutputStream(), now = 1L)
        assertTrue(contents.isEmpty, "no hay nada que guardar todavia")

        val bytes = exportToBytes(dir)
        val imported = assertIs<BackupArchive.ImportResult.Imported>(
            BackupArchive.import(tmpDir(), ByteArrayInputStream(bytes))
        )
        assertTrue(imported.added.isEmpty, "y restaurarla no inventa nada")
    }

    @Test
    fun `el manifiesto dice de que aplicacion y de que version es la copia`() {
        val dir = tmpDir()
        populate(dir)
        val bytes = exportToBytes(dir)

        val manifest = java.util.zip.ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            generateSequence { zip.nextEntry }
                .firstOrNull { it.name == BackupArchive.MANIFEST }
                ?.let { String(zip.readBytes()) }
        }
        assertTrue(manifest != null && "\"app\":\"revela\"" in manifest, "se escribe de quien es: $manifest")
        assertTrue("\"format\":1" in manifest!!, "y con que version del formato")
        assertTrue("0.1.11" in manifest, "y que version de la aplicacion lo hizo")
    }

    /** Los nombres que hay dentro del zip. */
    private fun entryNames(bytes: ByteArray): List<String> {
        val names = mutableListOf<String>()
        java.util.zip.ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                names += e.name
                zip.closeEntry()
            }
        }
        return names
    }

    @Test
    fun `la copia no se lleva la sesion unica de las versiones viejas`() {
        // Duplicaba byte a byte un sessions/<id>.json y nadie la leia al importar (#209).
        val source = tmpDir()
        populate(source)
        File(source, "revela_session.json").writeText("""{"uri":"content://a/1","edits":[]}""")

        val names = entryNames(exportToBytes(source))

        assertFalse("revela_session.json" in names, "esta en la copia: $names")
        assertTrue("revela_index.json" in names, "el indice si va, que es el que se restaura")
    }

    @Test
    fun `una copia vieja que la trae se importa igual y no la escribe`() {
        val source = tmpDir()
        populate(source)
        val conLegacy = ByteArrayOutputStream()
        ZipOutputStream(conLegacy).use { zip ->
            java.util.zip.ZipInputStream(ByteArrayInputStream(exportToBytes(source))).use { old ->
                while (true) {
                    val e = old.nextEntry ?: break
                    zip.putNextEntry(ZipEntry(e.name))
                    old.copyTo(zip)
                    zip.closeEntry()
                    old.closeEntry()
                }
            }
            zip.putNextEntry(ZipEntry("revela_session.json"))
            zip.write("""{"uri":"content://borrada/9","edits":[]}""".toByteArray())
            zip.closeEntry()
        }

        val target = tmpDir()
        val result = BackupArchive.import(target, ByteArrayInputStream(conLegacy.toByteArray()))

        assertIs<BackupArchive.ImportResult.Imported>(result, "la copia vieja sigue valiendo")
        assertEquals(2, result.added.sessions, "y trae sus sesiones")
        assertFalse(
            File(target, "revela_session.json").exists(),
            "restaurarla resucitaria la edicion de una sesion que quiza ya no existe"
        )
    }

    @Test
    fun `la copia no lleva las fotos, solo lo que pesa poco`() {
        val source = tmpDir()
        populate(source)
        val bytes = exportToBytes(source)
        assertTrue(bytes.size < 64 * 1024, "una copia de dos sesiones ocupa ${bytes.size} bytes")
    }


    @Test
    fun `importar no pisa las capas ocultas de una sesion que ya estaba aqui`() {
        val source = tmpDir()
        populate(source)
        HiddenLayers.save(source, "sesion-del-backup", setOf(Tool.GRAIN))

        val target = tmpDir()
        HiddenLayers.save(target, "sesion-mia", setOf(Tool.VIGNETTE))
        BackupArchive.import(target, ByteArrayInputStream(exportToBytes(source)))

        assertEquals(
            setOf(Tool.VIGNETTE), HiddenLayers.load(target, "sesion-mia"),
            "mi sesion sigue aqui tras importar, asi que su ocultacion tiene que seguir tambien"
        )
        assertEquals(
            setOf(Tool.GRAIN), HiddenLayers.load(target, "sesion-del-backup"),
            "y la de la copia se suma"
        )
    }

    @Test
    fun `reimportar la misma copia no recupera nada`() {
        // Lo que hace cualquiera que dude de si la importacion anterior entro: volver a darle.
        // La respuesta tiene que ser que no hay nada nuevo, no un recuento de cero (#340).
        val source = tmpDir()
        populate(source)
        val bytes = exportToBytes(source)

        val target = tmpDir()
        val primera = assertIs<BackupArchive.ImportResult.Imported>(
            BackupArchive.import(target, ByteArrayInputStream(bytes))
        )
        assertFalse(primera.added.isEmpty, "la primera si trae cosas")

        val segunda = assertIs<BackupArchive.ImportResult.Imported>(
            BackupArchive.import(target, ByteArrayInputStream(bytes))
        )
        assertEquals(0, segunda.added.sessions, "ninguna sesion nueva")
        assertEquals(0, segunda.added.looks, "ningun estilo nuevo")
        assertFalse(segunda.added.settings, "los ajustes ya eran esos")
        assertFalse(segunda.added.favourites, "los favoritos ya eran esos")
        assertTrue(segunda.added.isEmpty, "la copia no aporta nada")
    }

    @Test
    fun `una copia con otros ajustes si los recupera`() {
        // El contrapeso del test de arriba: lo que no se puede es dejar de contar un cambio real
        // por no reescribir un fichero identico.
        val source = tmpDir()
        populate(source)
        val target = tmpDir()
        populate(target)
        File(target, "revela_settings.json").writeText("""{"exportPng":false,"exportQuality":40}""")
        FavoritesStore.save(target, listOf("glow"))

        val result = assertIs<BackupArchive.ImportResult.Imported>(
            BackupArchive.import(target, ByteArrayInputStream(exportToBytes(source)))
        )
        assertTrue(result.added.settings, "los ajustes eran otros")
        assertTrue(result.added.favourites, "los favoritos eran otros")
        assertEquals(
            File(source, "revela_settings.json").readText(),
            File(target, "revela_settings.json").readText(),
            "y se han escrito los de la copia",
        )
    }

    @Test
    fun `unas capas ocultas que ya estaban aqui no cuentan como recuperadas`() {
        val source = tmpDir()
        val id = SessionIndexStore.upsert(
            source, "content://media/external/images/media/9",
            EditStack(listOf(Edit.Exposure(0.2f))), GeometryModel(),
            now = 10L, resolvedName = "y.jpg",
        )
        HiddenLayers.save(source, id, setOf(Tool.EXPOSURE))
        val bytes = exportToBytes(source)

        val target = tmpDir()
        BackupArchive.import(target, ByteArrayInputStream(bytes))
        val segunda = assertIs<BackupArchive.ImportResult.Imported>(
            BackupArchive.import(target, ByteArrayInputStream(bytes))
        )
        assertFalse(segunda.added.hiddenLayers, "las mismas capas ocultas no se recuperan dos veces")
    }

    @Test
    fun `el aviso nombra solo lo que ha vuelto`() {
        // #342: una copia que solo traia los ajustes contestaba "0 sesiones y 0 estilos"
        // mientras la calidad de exportacion cambiaba a la vista. Un cero no es informacion.
        assertEquals(
            listOf(BackupArchive.Part.SETTINGS),
            BackupArchive.Contents(settings = true).parts,
        )
        assertEquals(
            listOf(BackupArchive.Part.SESSIONS),
            BackupArchive.Contents(sessions = 6).parts,
        )
        assertEquals(
            listOf(BackupArchive.Part.FAVOURITES, BackupArchive.Part.HIDDEN_LAYERS),
            BackupArchive.Contents(favourites = true, hiddenLayers = true).parts,
        )
    }

    @Test
    fun `las piezas salen en el orden del aviso`() {
        // El orden no es el de llegada ni el alfabetico: primero lo que tiene numero, que es
        // lo que el usuario fue a buscar, y detras lo que o esta o no esta.
        assertEquals(
            listOf(
                BackupArchive.Part.SESSIONS,
                BackupArchive.Part.LOOKS,
                BackupArchive.Part.SETTINGS,
                BackupArchive.Part.FAVOURITES,
                BackupArchive.Part.HIDDEN_LAYERS,
            ),
            BackupArchive.Contents(2, 3, settings = true, favourites = true, hiddenLayers = true).parts,
        )
    }

    @Test
    fun `sin nada que decir la lista esta vacia y el aviso es el otro`() {
        // La lista vacia y `isEmpty` tienen que ir juntas: si no, habria un aviso que dice
        // "Recuperado:" y luego nada.
        val nada = BackupArchive.Contents()
        assertTrue(nada.isEmpty)
        assertEquals(emptyList(), nada.parts)
        for (algo in listOf(
            BackupArchive.Contents(sessions = 1),
            BackupArchive.Contents(looks = 1),
            BackupArchive.Contents(settings = true),
            BackupArchive.Contents(favourites = true),
            BackupArchive.Contents(hiddenLayers = true),
        )) {
            assertFalse(algo.isEmpty)
            assertEquals(1, algo.parts.size, "$algo")
        }
    }
}

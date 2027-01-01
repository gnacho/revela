package app.revela.render

import app.revela.core.Edit
import app.revela.core.EditStack
import app.revela.core.GeometryModel
import app.revela.core.HiddenLayers
import app.revela.core.SessionIndexCodec
import app.revela.core.Tool
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SessionIndexStoreTest {

    private fun tmpDir(): File = createTempDirectory("revela-index").toFile()

    private fun stackWithExposure(): EditStack = EditStack(listOf(Edit.Exposure(0.5f)))

    /** Escribe el `revela_session.json` que dejaban las versiones anteriores al indice. */
    private fun legacySession(dir: File, uri: String) {
        File(dir, "revela_session.json").writeText(
            """{"uri":"$uri","editsJson":"","geometry":{}}"""
        )
    }

    @Test
    fun `upsert crea entrada con nombre decodificado y la lista la devuelve`() {
        val dir = tmpDir()
        val id = SessionIndexStore.upsert(
            dir, "content://media/external/images/media/1000", stackWithExposure(), GeometryModel(),
            now = 1000L, resolvedName = "mi foto.jpg"
        )
        val entries = SessionIndexStore.list(dir)
        assertEquals(1, entries.size)
        assertEquals(id, entries[0].id)
        assertEquals("mi foto.jpg", entries[0].displayName)
        assertEquals(1000L, entries[0].lastOpenedAt)
    }

    @Test
    fun `sin nombre del proveedor el id de MediaStore no se usa como titulo`() {
        val dir = tmpDir()
        SessionIndexStore.upsert(
            dir, "content://media/external/images/media/1000", stackWithExposure(), GeometryModel(),
            now = 1000L
        )
        // 1000 es el id de la fila, no el nombre de la foto: cae a la fecha
        assertFalse(SessionIndexStore.list(dir).single().displayName == "1000")
    }

    @Test
    fun `display name decodifica escapes y acorta`() {
        assertEquals("mi foto.jpg", SessionIndexCodec.displayNameFromUri("file:///sdcard/DCIM/mi%20foto.jpg"))
        assertEquals("1000", SessionIndexCodec.displayNameFromUri("content://media/external/images/media/1000"))
        val long = "a".repeat(60)
        assertEquals(42, SessionIndexCodec.displayNameFromUri("file:///x/$long").length)
    }

    @Test
    fun `segundo upsert de la misma uri no duplica y sube lastOpenedAt`() {
        val dir = tmpDir()
        val uri = "content://media/external/images/media/2000"
        val id1 = SessionIndexStore.upsert(dir, uri, stackWithExposure(), GeometryModel(), now = 1000L)
        val id2 = SessionIndexStore.upsert(dir, uri, stackWithExposure(), GeometryModel(), now = 2000L)
        assertEquals(id1, id2)
        val entries = SessionIndexStore.list(dir)
        assertEquals(1, entries.size)
        assertEquals(2000L, entries[0].lastOpenedAt)
    }

    @Test
    fun `list ordena por ultimo uso descendente`() {
        val dir = tmpDir()
        SessionIndexStore.upsert(dir, "content://a/1", stackWithExposure(), GeometryModel(), now = 1000L, resolvedName = "una.jpg")
        SessionIndexStore.upsert(dir, "content://a/2", stackWithExposure(), GeometryModel(), now = 3000L, resolvedName = "dos.jpg")
        SessionIndexStore.upsert(dir, "content://a/3", stackWithExposure(), GeometryModel(), now = 2000L, resolvedName = "tres.jpg")
        val names = SessionIndexStore.list(dir).map { it.displayName }
        assertEquals(listOf("dos.jpg", "tres.jpg", "una.jpg"), names)
    }

    @Test
    fun `load devuelve el stack y la geometry guardados`() {
        val dir = tmpDir()
        val geo = GeometryModel(quarterTurns = 1)
        val id = SessionIndexStore.upsert(dir, "content://a/9", stackWithExposure(), geo, now = 1000L)
        val loaded = SessionIndexStore.load(dir, id)
        assertNotNull(loaded)
        assertEquals(1, loaded.first.edits.size)
        assertTrue(loaded.first.edits.any { it is Edit.Exposure && it.stops == 0.5f })
        assertEquals(1, loaded.second.quarterTurns)
    }

    @Test
    fun `delete borra entrada sesion y thumb`() {
        val dir = tmpDir()
        val id = SessionIndexStore.upsert(dir, "content://a/5", stackWithExposure(), GeometryModel(), now = 1000L)
        SessionIndexStore.saveThumb(dir, id, byteArrayOf(1, 2, 3))
        assertTrue(File(dir, "thumbs/$id.png").exists())
        SessionIndexStore.delete(dir, id)
        assertEquals(emptyList(), SessionIndexStore.list(dir))
        assertFalse(File(dir, "sessions/$id.json").exists())
        assertFalse(File(dir, "thumbs/$id.png").exists())
    }

    @Test
    fun `saveThumb enlaza la ruta en el indice`() {
        val dir = tmpDir()
        val id = SessionIndexStore.upsert(dir, "content://a/7", stackWithExposure(), GeometryModel(), now = 1000L)
        SessionIndexStore.saveThumb(dir, id, byteArrayOf(9))
        val entry = SessionIndexStore.list(dir).single()
        assertEquals("thumbs/$id.png", entry.thumbPath)
        assertTrue(File(dir, entry.thumbPath).exists())
    }

    @Test
    fun `prune recorta a MAX_SESSIONS borrando las mas viejas con su thumb`() {
        val dir = tmpDir()
        val total = SessionIndexStore.MAX_SESSIONS + 2
        // Flujo real: por cada sesion, upsert + thumb ANTES de la siguiente
        val ids = (1..total).map {
            val id = SessionIndexStore.upsert(dir, "content://a/$it", stackWithExposure(), GeometryModel(), now = it.toLong())
            SessionIndexStore.saveThumb(dir, id, byteArrayOf(0))
            id
        }
        val entries = SessionIndexStore.list(dir)
        assertEquals(SessionIndexStore.MAX_SESSIONS, entries.size)
        // Las dos mas viejas (now=1 y now=2) fueron evictadas
        assertFalse(entries.any { it.lastOpenedAt <= 2L })
        val evictedIds = ids.take(2)
        for (id in evictedIds) {
            assertFalse(File(dir, "sessions/$id.json").exists())
            assertFalse(File(dir, "thumbs/$id.png").exists())
        }
        // El resto de thumbs sigue vivo
        assertTrue(File(dir, "thumbs/${ids.last()}.png").exists())
    }

    @Test
    fun `migrateLegacy importa revela_sessionjson cuando no hay indice`() {
        val dir = tmpDir()
        @Serializable
        data class LegacySession(val uri: String, val editsJson: String, val geometry: GeometryModel)

        val legacy = File(dir, "revela_session.json")
        legacy.writeText(
            Json.encodeToString(
                LegacySession.serializer(),
                LegacySession("content://media/legacy/1", stackWithExposure().toJson(), GeometryModel())
            )
        )
        SessionIndexStore.migrateLegacy(dir)
        val entries = SessionIndexStore.list(dir)
        assertEquals(1, entries.size)
        // El URI legacy acaba en el id de la fila: el titulo cae a la fecha, no a "1"
        assertFalse(entries[0].displayName == "1")
        assertFalse(legacy.exists(), "el legacy se borra tras importar")
        val loaded = SessionIndexStore.load(dir, entries[0].id)
        assertNotNull(loaded)
        assertEquals(1, loaded.first.edits.size)
    }

    @Test
    fun `migrateLegacy no toca nada si el indice ya existe`() {
        val dir = tmpDir()
        @Serializable
        data class LegacySession(val uri: String, val editsJson: String, val geometry: GeometryModel)

        SessionIndexStore.upsert(dir, "content://a/1", stackWithExposure(), GeometryModel(), now = 1000L, resolvedName = "una.jpg")
        File(dir, "revela_session.json").writeText(
            Json.encodeToString(
                LegacySession.serializer(),
                LegacySession("content://media/legacy/9", "[]", GeometryModel())
            )
        )
        SessionIndexStore.migrateLegacy(dir)
        assertEquals(listOf("una.jpg"), SessionIndexStore.list(dir).map { it.displayName })
    }

    @Test
    fun `load de id inexistente devuelve null`() {
        assertNull(SessionIndexStore.load(tmpDir(), "nope"))
    }

    @Test
    fun `setNote persiste la nota y upsert la conserva`() {
        val dir = tmpDir()
        val uri = "content://a/nota"
        val id = SessionIndexStore.upsert(dir, uri, stackWithExposure(), GeometryModel(), now = 1000L)
        SessionIndexStore.setNote(dir, id, "probar recorte 4:3")
        assertEquals("probar recorte 4:3", SessionIndexStore.list(dir).single().note)
        // Un upsert posterior (mismo id) no debe borrar la nota
        SessionIndexStore.upsert(dir, uri, stackWithExposure(), GeometryModel(), now = 2000L)
        assertEquals("probar recorte 4:3", SessionIndexStore.list(dir).single().note)
    }

    @Test
    fun `indice antiguo sin campo note decodifica con nota vacia`() {
        val dir = tmpDir()
        File(dir, "revela_index.json").writeText(
            """[{"id":"abc","uri":"content://a/1","displayName":"1","thumbPath":"","lastOpenedAt":1000}]"""
        )
        assertEquals("", SessionIndexStore.list(dir).single().note)
    }

    @Test
    fun `volver a guardar no mueve la fecha de la tarjeta`() {
        // La tarjeta dice cuando se hizo la foto, o cuando se abrio si eso no se sabe. Lo
        // que no puede decir es cuando se movio el ultimo deslizador: sin esto, cada
        // guardado reescribia labelDateAt con el momento de guardar, y una foto de hace
        // tres meses pasaba a ser de hoy por retocarle el contraste (#243).
        val dir = tmpDir()
        val uri = "content://media/picker/0/com.android.providers.media.photopicker/media/143"
        val abierta = 1_797_000_000_000L
        SessionIndexStore.upsert(dir, uri, stackWithExposure(), GeometryModel(), now = abierta)

        SessionIndexStore.upsert(
            dir, uri, EditStack(listOf(Edit.Exposure(0.9f))), GeometryModel(),
            now = abierta + 86_400_000L
        )

        val entrada = SessionIndexStore.list(dir).single()
        assertEquals(abierta, entrada.labelDateAt, "la fecha de la tarjeta se queda")
        assertEquals(
            abierta + 86_400_000L, entrada.lastOpenedAt,
            "y la de la ultima vez sigue siendo la de hoy"
        )
    }

    @Test
    fun `la fecha que llega del proveedor manda sobre la guardada`() {
        val dir = tmpDir()
        val uri = "content://media/picker/0/com.android.providers.media.photopicker/media/143"
        val hecha = 1_600_000_000_000L
        SessionIndexStore.upsert(
            dir, uri, stackWithExposure(), GeometryModel(), now = 1_797_000_000_000L
        )

        SessionIndexStore.upsert(
            dir, uri, stackWithExposure(), GeometryModel(),
            now = 1_797_100_000_000L, takenAt = hecha
        )

        assertEquals(hecha, SessionIndexStore.list(dir).single().labelDateAt)
    }

    @Test
    fun `una fecha congelada se descongela y se reescribe ya como instante`() {
        // La entrada es la medida en el emulador: URI del selector, sin nombre que ensenar,
        // con la fecha escrita en ingles dentro del nombre (#243).
        val dir = tmpDir()
        val uri = "content://media/picker_get_content/0/" +
            "com.android.providers.media.photopicker/media/1093"
        val id = SessionIndexStore.idFor(uri)
        File(dir, "revela_index.json").writeText(
            """[{"id":"$id","uri":"$uri","displayName":"12/21/26 9:24 PM",""" +
                """"thumbPath":"","lastOpenedAt":1797892076625}]"""
        )

        val leida = SessionIndexStore.list(dir).single()
        assertEquals("", leida.displayName, "al leer ya no lleva texto")
        val instante = leida.labelDateAt
        assertTrue(instante > 0, "y lleva el instante que se rescato del texto")

        // Y al guardar otra vez, que es donde volvia a colarse, queda escrito en disco.
        SessionIndexStore.upsert(
            dir, uri, stackWithExposure(), GeometryModel(), now = 1_797_999_000_000L
        )

        val enDisco = SessionIndexCodec.fromJson(File(dir, "revela_index.json").readText()).single()
        assertEquals("", enDisco.displayName)
        assertEquals(instante, enDisco.labelDateAt, "y la fecha rescatada no se pierde")
        assertFalse(
            File(dir, "revela_index.json").readText().contains("9:24 PM"),
            "el texto en ingles ya no esta en el indice"
        )
    }

    @Test
    fun `relocate se lleva la fecha de la tarjeta a la foto reencontrada`() {
        val dir = tmpDir()
        val hecha = 1_600_000_000_000L
        val viejo = SessionIndexStore.upsert(
            dir, "content://media/external/images/media/1", stackWithExposure(), GeometryModel(),
            now = 1_797_000_000_000L, takenAt = hecha
        )

        val nuevo = SessionIndexStore.relocate(
            dir, viejo, "content://media/external/images/media/2", now = 1_797_100_000_000L
        )

        assertNotNull(nuevo)
        assertEquals(
            hecha, SessionIndexStore.list(dir).single { it.id == nuevo }.labelDateAt,
            "volver a encontrar una foto no la hace de hoy"
        )
    }

    @Test
    fun `hasLook detecta sesiones con EditLook`() {
        val dir = tmpDir()
        val sinLook = SessionIndexStore.upsert(dir, "content://a/sin", stackWithExposure(), GeometryModel(), now = 1000L)
        val conLook = SessionIndexStore.upsert(
            dir, "content://a/con", EditStack(listOf(Edit.Look("warm"))), GeometryModel(), now = 2000L
        )
        assertFalse(SessionIndexStore.hasLook(dir, sinLook))
        assertTrue(SessionIndexStore.hasLook(dir, conLook))
    }

    @Test
    fun `relocate muda la sesion a otra foto conservando ediciones, miniatura y nota`() {
        val dir = tmpDir()
        val old = SessionIndexStore.upsert(
            dir, "content://media/external/images/media/1", stackWithExposure(), GeometryModel(),
            now = 1000L, resolvedName = "vieja.jpg"
        )
        SessionIndexStore.saveThumb(dir, old, byteArrayOf(1, 2, 3, 4))
        SessionIndexStore.setNote(dir, old, "la del verano")

        val nuevo = SessionIndexStore.relocate(
            dir, old, "content://media/external/images/media/2",
            now = 2000L, resolvedName = "nueva.jpg"
        )

        assertNotNull(nuevo, "devuelve el id nuevo")
        assertEquals(
            stackWithExposure().toJson(),
            SessionIndexStore.load(dir, nuevo!!)?.first?.toJson(),
            "las ediciones viajan enteras"
        )
        val entry = SessionIndexStore.list(dir).single()
        assertEquals(nuevo, entry.id, "y en el indice solo queda la mudada")
        assertEquals("content://media/external/images/media/2", entry.uri, "apuntando a la foto nueva")
        assertEquals("nueva.jpg", entry.displayName, "con el nombre de la foto nueva")
        assertEquals("la del verano", entry.note, "la nota se conserva")
        assertTrue(
            File(File(dir, "thumbs"), "$nuevo.png").readBytes().contentEquals(byteArrayOf(1, 2, 3, 4)),
            "la miniatura se conserva"
        )
        assertFalse(File(File(dir, "sessions"), "$old.json").exists(), "la vieja no se queda duplicada")
        assertFalse(File(File(dir, "thumbs"), "$old.png").exists(), "ni su miniatura")
    }

    @Test
    fun `relocate a la misma foto no hace nada`() {
        val dir = tmpDir()
        val id = SessionIndexStore.upsert(
            dir, "content://a/1", stackWithExposure(), GeometryModel(), now = 1000L
        )
        assertEquals(id, SessionIndexStore.relocate(dir, id, "content://a/1", now = 2000L))
        assertEquals(1, SessionIndexStore.list(dir).size, "sigue habiendo una sola sesion")
    }

    @Test
    fun `relocate respeta la sesion que ya tiene la foto de destino`() {
        val dir = tmpDir()
        val origen = SessionIndexStore.upsert(
            dir, "content://a/origen", stackWithExposure(), GeometryModel(), now = 1000L
        )
        val destino = SessionIndexStore.upsert(
            dir, "content://a/destino", EditStack(listOf(Edit.Contrast(0.7f))), GeometryModel(), now = 2000L
        )

        assertNull(
            SessionIndexStore.relocate(dir, origen, "content://a/destino", now = 3000L),
            "no se mueve nada"
        )
        assertEquals(
            EditStack(listOf(Edit.Contrast(0.7f))).toJson(),
            SessionIndexStore.load(dir, destino)?.first?.toJson(),
            "lo que ya habia para esa foto sigue igual"
        )
        // #377: antes la de origen se borraba, y con ella el trabajo de un toque equivocado.
        assertEquals(
            stackWithExposure().toJson(),
            SessionIndexStore.load(dir, origen)?.first?.toJson(),
            "y la de origen conserva sus ediciones"
        )
        assertEquals(setOf(origen, destino), SessionIndexStore.list(dir).map { it.id }.toSet())
    }

    @Test
    fun `sessionOf dice que sesion tiene ya una foto`() {
        val dir = tmpDir()
        val id = SessionIndexStore.upsert(dir, "content://a/tiene", stackWithExposure(), GeometryModel(), now = 1000L)
        assertEquals(id, SessionIndexStore.sessionOf(dir, "content://a/tiene"))
        assertNull(SessionIndexStore.sessionOf(dir, "content://a/otra"))
    }

    @Test
    fun `sessionOf sin indice no encuentra nada`() {
        assertNull(SessionIndexStore.sessionOf(tmpDir(), "content://a/1"))
    }

    @Test
    fun `relocate de una sesion que no existe devuelve null`() {
        val dir = tmpDir()
        assertNull(SessionIndexStore.relocate(dir, "noexiste", "content://a/1", now = 1000L))
    }

    @Test
    fun `loadFor encuentra la sesion por la URI cuando nadie le dice el id`() {
        val dir = tmpDir()
        SessionIndexStore.upsert(dir, "content://a/1", stackWithExposure(), GeometryModel(), now = 1000L)
        // Otra sesion posterior: la vieja SessionStore solo guardaba la ultima, y por eso
        // abrir cualquier otra foto fuera de la biblioteca perdia lo guardado.
        SessionIndexStore.upsert(
            dir, "content://a/2", EditStack(listOf(Edit.Contrast(0.7f))), GeometryModel(), now = 2000L
        )

        assertEquals(
            stackWithExposure().toJson(),
            SessionIndexStore.loadFor(dir, null, "content://a/1")?.first?.toJson(),
            "la foto abierta por URI recupera SU pila, no la de la ultima editada"
        )
    }

    @Test
    fun `loadFor prefiere el id cuando viene dado`() {
        val dir = tmpDir()
        val id = SessionIndexStore.upsert(
            dir, "content://a/1", stackWithExposure(), GeometryModel(), now = 1000L
        )
        assertEquals(
            stackWithExposure().toJson(),
            SessionIndexStore.loadFor(dir, id, "content://a/otra-distinta")?.first?.toJson(),
            "manda el id de la tarjeta que se ha tocado"
        )
    }

    @Test
    fun `loadFor de una foto sin sesion devuelve null`() {
        val dir = tmpDir()
        SessionIndexStore.upsert(dir, "content://a/1", stackWithExposure(), GeometryModel(), now = 1000L)
        assertNull(
            SessionIndexStore.loadFor(dir, null, "content://a/nunca-editada"),
            "una foto nueva empieza vacia"
        )
    }


    @Test
    fun `una foto del selector se etiqueta con la fecha en que se hizo, no con la de hoy`() {
        val dir = tmpDir()
        val hecha = 1_600_000_000_000L   // 2020
        val abierta = 1_797_000_000_000L // 2026

        // La de arriba se abre en 2026 pero se hizo en 2020. La de abajo no dice cuando se
        // hizo y se abre en 2020. Si la etiqueta sale de la foto y no del momento de
        // guardarla, las dos tienen que acabar diciendo lo mismo, sea cual sea el formato.
        val conCaptura = SessionIndexStore.upsert(
            dir, "content://media/picker/0/com.android.providers.media.photopicker/media/143",
            stackWithExposure(), GeometryModel(),
            now = abierta, resolvedName = "143.jpg", takenAt = hecha
        )
        val referencia = SessionIndexStore.upsert(
            dir, "content://media/picker/0/com.android.providers.media.photopicker/media/144",
            stackWithExposure(), GeometryModel(),
            now = hecha, resolvedName = "144.jpg", takenAt = null
        )

        val fechas = SessionIndexStore.list(dir).associate { it.id to it.labelDateAt }
        assertEquals(
            fechas[referencia], fechas[conCaptura],
            "la fecha de la tarjeta sale de cuando se hizo la foto"
        )
        assertEquals(hecha, fechas[conCaptura])
        val nombres = SessionIndexStore.list(dir).associate { it.id to it.displayName }
        assertFalse(
            nombres[conCaptura]!!.contains("143"),
            "y el id disfrazado de nombre no se ensena, era: ${nombres[conCaptura]}"
        )
    }

    @Test
    fun `sin fecha de captura se cae a la del momento`() {
        val dir = tmpDir()
        val abierta = 1_797_000_000_000L
        val sinDato = SessionIndexStore.upsert(
            dir, "content://media/picker/0/com.android.providers.media.photopicker/media/143",
            stackWithExposure(), GeometryModel(),
            now = abierta, resolvedName = "143.jpg", takenAt = null
        )
        val mismoMomento = SessionIndexStore.upsert(
            dir, "content://media/picker/0/com.android.providers.media.photopicker/media/144",
            stackWithExposure(), GeometryModel(),
            now = abierta, resolvedName = "144.jpg", takenAt = abierta
        )
        val fechas = SessionIndexStore.list(dir).associate { it.id to it.labelDateAt }
        assertEquals(fechas[mismoMomento], fechas[sinDato], "algo hay que ensenar")
        assertEquals(abierta, fechas[sinDato])
    }


    @Test
    fun `borrar una sesion olvida sus capas ocultas, para que no revivan al reabrir la foto`() {
        val dir = tmpDir()
        val uri = "content://media/external/images/media/117"
        val id = SessionIndexStore.upsert(dir, uri, stackWithExposure(), GeometryModel(), now = 1000L)
        HiddenLayers.save(dir, id, setOf("look"))

        SessionIndexStore.delete(dir, id)

        // Reabrir la misma foto da el MISMO id, porque es un hash del URI. Si la ocultacion
        // sigue aqui, el siguiente estilo que se aplique nace invisible.
        assertTrue(
            HiddenLayers.load(dir, SessionIndexStore.idFor(uri)).isEmpty(),
            "la foto reabierta empieza con todas sus capas visibles"
        )
    }

    @Test
    fun `las sesiones evictadas por el tope tampoco dejan capas ocultas detras`() {
        val dir = tmpDir()
        val primera = SessionIndexStore.upsert(
            dir, "content://a/0", stackWithExposure(), GeometryModel(), now = 1L
        )
        HiddenLayers.save(dir, primera, setOf("look"))

        // La mas antigua se cae al pasar del tope: con 61 entradas sobra exactamente una.
        for (i in 1..SessionIndexStore.MAX_SESSIONS) {
            SessionIndexStore.upsert(
                dir, "content://a/$i", stackWithExposure(), GeometryModel(), now = 1000L + i
            )
        }

        assertNull(SessionIndexStore.list(dir).firstOrNull { it.id == primera }, "se ha evictado")
        assertTrue(
            HiddenLayers.load(dir, primera).isEmpty(),
            "si no, revela_ocultas.json crece sin tope y cada entrada es una trampa"
        )
    }

    @Test
    fun `reconectar una foto se lleva sus capas ocultas a la sesion nueva`() {
        val dir = tmpDir()
        val viejo = SessionIndexStore.upsert(
            dir, "content://a/perdida", stackWithExposure(), GeometryModel(), now = 1000L
        )
        HiddenLayers.save(dir, viejo, setOf("look"))

        val nuevo = SessionIndexStore.relocate(dir, viejo, "content://a/encontrada", now = 2000L)

        assertNotNull(nuevo)
        assertEquals(
            setOf("look"), HiddenLayers.load(dir, nuevo!!),
            "la sesion llega entera, como ya llegaban la miniatura y la nota"
        )
        assertTrue(HiddenLayers.load(dir, viejo).isEmpty(), "y no se queda duplicada en la vieja")
    }


    @Test
    fun `borrar una sesion borra tambien el vestigio de la ultima foto editada`() {
        val dir = tmpDir()
        val uri = "content://media/external/images/media/117"
        val id = SessionIndexStore.upsert(dir, uri, stackWithExposure(), GeometryModel(), now = 1000L)
        legacySession(dir, uri)

        SessionIndexStore.delete(dir, id)

        // La restauracion cae en el vestigio cuando el indice no tiene nada, que es justo lo
        // que pasa tras borrar: mientras siga ahi, la foto vuelve con sus ediciones puestas.
        assertFalse(
            File(dir, "revela_session.json").exists(),
            "la foto borrada tiene que quedarse limpia"
        )
    }

    @Test
    fun `el vestigio de OTRA foto no se toca al borrar`() {
        val dir = tmpDir()
        val id = SessionIndexStore.upsert(
            dir, "content://a/1", stackWithExposure(), GeometryModel(), now = 1000L
        )
        legacySession(dir, "content://a/2")

        SessionIndexStore.delete(dir, id)

        assertTrue(
            File(dir, "revela_session.json").readText().contains("content://a/2"),
            "borrar una foto no puede llevarse por delante la sesion de otra"
        )
    }

    @Test
    fun `evictar por el tope tambien se lleva el vestigio de esa foto`() {
        val dir = tmpDir()
        SessionIndexStore.upsert(dir, "content://a/0", stackWithExposure(), GeometryModel(), now = 1L)
        legacySession(dir, "content://a/0")

        for (i in 1..SessionIndexStore.MAX_SESSIONS) {
            SessionIndexStore.upsert(
                dir, "content://a/$i", stackWithExposure(), GeometryModel(), now = 1000L + i
            )
        }

        assertFalse(File(dir, "revela_session.json").exists())
    }

    @Test
    fun `la misma foto abierta de otra manera adopta la sesion que ya hay`() {
        val dir = tmpDir()
        val porElSelector =
            "content://media/picker_get_content/0/com.android.providers.media.photopicker/media/143"
        val porEditar = "content://media/external/images/media/143"
        val viejo = SessionIndexStore.upsert(
            dir, porElSelector, stackWithExposure(), GeometryModel(), now = 1000L
        )

        val adoptada = SessionIndexStore.adopt(dir, porEditar, now = 2000L)

        assertEquals(SessionIndexStore.idFor(porEditar), adoptada)
        assertNotNull(
            SessionIndexStore.loadFor(dir, null, porEditar),
            "las ediciones son las mismas: es la misma foto"
        )
        assertEquals(
            1, SessionIndexStore.list(dir).size,
            "una foto, una tarjeta en la biblioteca"
        )
        assertNull(SessionIndexStore.load(dir, viejo), "y la sesion vieja se muda, no se duplica")
    }

    @Test
    fun `las capas ocultas se mudan con la sesion adoptada`() {
        val dir = tmpDir()
        val porElSelector =
            "content://media/picker/0/com.android.providers.media.photopicker/media/143"
        val porEditar = "content://media/external/images/media/143"
        val viejo = SessionIndexStore.upsert(
            dir, porElSelector, stackWithExposure(), GeometryModel(), now = 1000L
        )
        HiddenLayers.save(dir, viejo, setOf(Tool.EXPOSURE))

        val adoptada = SessionIndexStore.adopt(dir, porEditar, now = 2000L)!!

        assertEquals(setOf(Tool.EXPOSURE), HiddenLayers.load(dir, adoptada))
    }

    @Test
    fun `una foto que ya tiene su propia sesion no adopta nada`() {
        val dir = tmpDir()
        val uri = "content://media/external/images/media/143"
        SessionIndexStore.upsert(dir, uri, stackWithExposure(), GeometryModel(), now = 1000L)

        assertNull(
            SessionIndexStore.adopt(dir, uri, now = 2000L),
            "lo que el usuario tiene para esta foto manda"
        )
    }

    @Test
    fun `adoptar no inventa una sesion donde no habia ninguna`() {
        val dir = tmpDir()

        assertNull(SessionIndexStore.adopt(dir, "content://media/external/images/media/143"))
        assertEquals(0, SessionIndexStore.list(dir).size, "abrir una foto nueva no crea tarjeta")
    }

    @Test
    fun `una foto de otro proveedor con el mismo numero no se adopta`() {
        val dir = tmpDir()
        SessionIndexStore.upsert(
            dir, "content://media/picker/0/com.example.cloud/media/143",
            stackWithExposure(), GeometryModel(), now = 1000L
        )

        // Ese 143 es del proveedor, no de MediaStore: fusionarlas seria meter las ediciones
        // de una foto en otra.
        assertNull(SessionIndexStore.adopt(dir, "content://media/external/images/media/143"))
    }

    @Test
    fun `al caducar una sesion solo se borran sus propios ficheros`() {
        val dir = tmpDir()
        val other = File(dir, "otro.txt").apply { writeText("x") }
        fun save(n: Int) = SessionIndexStore.upsert(
            dir, "content://media/external/images/media/$n", stackWithExposure(), GeometryModel(), now = n.toLong()
        )
        val first = save(1)
        SessionIndexStore.saveThumb(dir, first, byteArrayOf(1))
        val index = File(dir, "revela_index.json")
        index.writeText(index.readText().replace("thumbs/$first.png", "otro.txt"))

        (2..SessionIndexStore.MAX_SESSIONS + 1).forEach(::save)

        assertTrue(SessionIndexStore.list(dir).none { it.id == first })
        assertTrue(other.exists())
        assertFalse(File(dir, "thumbs/$first.png").exists())
    }

    @Test
    fun `un indice cortado no pierde las demas sesiones`() {
        val dir = tmpDir()
        fun save(n: Int) = SessionIndexStore.upsert(
            dir, "content://media/external/images/media/$n", stackWithExposure(), GeometryModel(), now = n.toLong()
        )
        val ids = (1..5).map(::save)
        SessionIndexStore.saveThumb(dir, ids[0], byteArrayOf(1))
        val index = File(dir, "revela_index.json")
        index.writeText(index.readText().let { it.take(it.length / 2) })

        val last = save(6)

        val entries = SessionIndexStore.list(dir)
        assertEquals((ids + last).toSet(), entries.map { it.id }.toSet())
        assertEquals("thumbs/${ids[0]}.png", entries.first { it.id == ids[0] }.thumbPath)
    }
}

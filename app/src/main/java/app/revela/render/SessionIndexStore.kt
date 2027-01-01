package app.revela.render

import app.revela.core.Edit
import app.revela.core.EditStack
import app.revela.core.GeometryModel
import app.revela.core.SessionEntry
import app.revela.core.SessionIndexCodec
import app.revela.core.HiddenLayers
import app.revela.core.MediaIdentity
import app.revela.core.writeAtomic
import java.io.File
import java.security.MessageDigest
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Biblioteca de sesiones (HOME): un fichero JSON de indice + una sesion por fichero
 * (sessions/<id>.json) + una miniatura por fichero (thumbs/<id>.png), todo bajo filesDir.
 * Trabaja sobre File para ser testeable en JVM.
 */
object SessionIndexStore {
    const val MAX_SESSIONS = 60

    private const val INDEX_FILE = "revela_index.json"
    private const val LEGACY_FILE = "revela_session.json"

    @Serializable
    private data class SessionData(
        val uri: String,
        val editsJson: String,
        val geometry: GeometryModel
    )

    private val json = Json { ignoreUnknownKeys = true }

    private fun indexFile(dir: File) = File(dir, INDEX_FILE)
    private fun sessionsDir(dir: File) = File(dir, "sessions").apply { mkdirs() }
    private fun thumbsDir(dir: File) = File(dir, "thumbs").apply { mkdirs() }
    private fun sessionFile(dir: File, id: String) = File(sessionsDir(dir), "$id.json")
    private fun thumbFile(dir: File, id: String) = File(thumbsDir(dir), "$id.png")
    private fun thumbRelPath(id: String) = "thumbs/$id.png"

    /**
     * Las entradas del indice. Si el fichero esta pero no se entiende, se rehace con las
     * sesiones que hay en disco: darlo por vacio hacia que el siguiente guardado dejara la
     * biblioteca con una sola foto.
     */
    private fun readIndex(dir: File): List<SessionEntry> {
        val file = indexFile(dir)
        if (!file.exists()) return emptyList()
        SessionIndexCodec.fromJsonOrNull(file.readText())?.let { return it }
        val rebuilt = sessionsDir(dir).listFiles { f -> f.extension == "json" }.orEmpty().mapNotNull { f ->
            val id = f.nameWithoutExtension
            val uri = runCatching { json.decodeFromString(SessionData.serializer(), f.readText()).uri }
                .getOrNull() ?: return@mapNotNull null
            SessionEntry(
                id = id,
                uri = uri,
                displayName = SessionIndexCodec.readableName(resolved = null, uri = uri).orEmpty(),
                thumbPath = if (thumbFile(dir, id).exists()) thumbRelPath(id) else "",
                lastOpenedAt = f.lastModified(),
                labelDateAt = f.lastModified()
            )
        }
        runCatching { file.writeAtomic(SessionIndexCodec.toJson(rebuilt)) }
        return rebuilt
    }

    fun idFor(uri: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(uri.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }.take(16)
    }

    fun list(dir: File): List<SessionEntry> =
        readIndex(dir)
            .sortedByDescending { it.lastOpenedAt }

    /**
     * Recupera la sesion de una foto sepa el llamante su id o no.
     *
     * Desde la biblioteca se toca una tarjeta y el id viene dado. Pero una foto tambien se
     * abre desde el selector de la app, desde el boton de editar de otra aplicacion, o al
     * recrearse la actividad despues de que el sistema mate el proceso, y en esos casos lo
     * unico que hay es la URI. Como el id es el hash de la URI, con eso basta: por aqui
     * pasan todas las entradas y todas encuentran lo que ya estaba guardado.
     */
    fun loadFor(dir: File, sessionId: String?, uri: String): Pair<EditStack, GeometryModel>? =
        sessionId?.let { load(dir, it) } ?: load(dir, idFor(uri))

    fun load(dir: File, id: String): Pair<EditStack, GeometryModel>? = runCatching {
        val data = json.decodeFromString(SessionData.serializer(), sessionFile(dir, id).readText())
        Pair(EditStack.fromJson(data.editsJson), data.geometry)
    }.getOrNull()

    /** Guarda/actualiza la sesion de una URI y devuelve su id en el indice. */
    fun upsert(
        dir: File,
        uri: String,
        stack: EditStack,
        geometry: GeometryModel,
        now: Long = System.currentTimeMillis(),
        /** Nombre que da el proveedor de contenido; null si no se ha podido consultar. */
        resolvedName: String? = null,
        /**
         * Cuando se hizo la foto, si el proveedor lo dice. Se usa para etiquetarla cuando no
         * hay nombre que ensenar: el selector no lo da, y la fecha de la foto le dice al
         * usuario mucho mas que la de hoy, que es cuando resulta que la abrio.
         */
        takenAt: Long? = null
    ): String {
        val id = idFor(uri)
        runCatching {
            sessionFile(dir, id).writeAtomic(
                json.encodeToString(
                    SessionData.serializer(),
                    SessionData(uri, stack.toJson(), geometry)
                )
            )
            val prev = readIndex(dir)
            val thumbPath = prev.firstOrNull { it.id == id }?.thumbPath
                ?: if (thumbFile(dir, id).exists()) thumbRelPath(id) else ""
            val note = prev.firstOrNull { it.id == id }?.note ?: ""
            // Se conserva como la nota: borrar el original y seguir ajustando vuelve a
            // pasar por aqui, y la marca no puede perderse en ese camino (#233).
            val borrada = prev.firstOrNull { it.id == id }?.originalDeleted == true
            val entries = prev.filterNot { it.id == id }
            val updated = entries + SessionEntry(
                id = id,
                uri = uri,
                displayName = SessionIndexCodec.readableName(
                    resolved = resolvedName ?: prev.firstOrNull { it.id == id }?.displayName,
                    uri = uri
                ).orEmpty(),
                thumbPath = thumbPath,
                lastOpenedAt = now,
                note = note,
                // La fecha va como instante: el formato lo pone quien pinta la tarjeta,
                // con el idioma de la pantalla y no con el de hace tres meses (#221).
                // Si ya habia una y el proveedor no dice cuando se hizo la foto, se
                // conserva: la tarjeta dice cuando se hizo o cuando se abrio por primera
                // vez, no cuando se movio el ultimo deslizador (#243).
                labelDateAt = takenAt ?: prev.firstOrNull { it.id == id }?.labelDateAt
                    ?.takeIf { it > 0 } ?: now,
                originalDeleted = borrada
            )
            indexFile(dir).writeAtomic(SessionIndexCodec.toJson(updated))
            prune(dir, updated)
        }
        return id
    }

    /** Escribe la miniatura (PNG ya comprimido) de una sesion y la enlaza en el indice. */
    fun saveThumb(dir: File, id: String, pngBytes: ByteArray) {
        runCatching {
            val f = thumbFile(dir, id)
            f.writeBytes(pngBytes)
            val entries = readIndex(dir)
            val updated = entries.map {
                if (it.id == id) it.copy(thumbPath = thumbRelPath(id)) else it
            }
            indexFile(dir).writeAtomic(SessionIndexCodec.toJson(updated))
        }
    }

    /** Id de la sesion guardada que ya tiene esta foto, o null si no tiene ninguna (#377). */
    fun sessionOf(dir: File, uri: String): String? {
        val id = idFor(uri)
        return readIndex(dir).firstOrNull { it.id == id }?.id
    }

    /**
     * Adopta la sesion que ya existe para esta misma foto abierta de otra manera.
     *
     * La misma foto tiene URI distinta segun entre por el selector o por el boton de editar
     * de otra app, y como el id de sesion es un hash de la URI salian dos sesiones, dos
     * tarjetas en la biblioteca y dos juegos de ediciones (#111). Se muda la que hay a la
     * URI de ahora en vez de crear otra, que es lo que ya hacia `relocate` para una foto
     * que se habia movido.
     *
     * Devuelve el id adoptado, o null si no habia nada que adoptar: ni se crea sesion ni se
     * toca nada cuando esta foto ya tiene la suya, cuando de la URI no consta el id de
     * MediaStore, o cuando ninguna sesion guardada es esta foto.
     *
     * NO se toca `idFor`, que seria lo obvio y es justo lo que no se puede hacer: los
     * ficheros de sesion se llaman como ese hash, y cambiarlo dejaria huerfanas todas las
     * sesiones que ya hay en disco.
     */
    fun adopt(
        dir: File,
        uri: String,
        now: Long = System.currentTimeMillis(),
        resolvedName: String? = null,
        takenAt: Long? = null,
    ): String? {
        val id = idFor(uri)
        if (sessionFile(dir, id).exists()) return null
        if (MediaIdentity.mediaStoreId(uri) == null) return null
        val entries = readIndex(dir)
        val same = entries.firstOrNull { MediaIdentity.samePhoto(it.uri, uri) } ?: return null
        return relocate(dir, same.id, uri, now, resolvedName, takenAt)
    }

    /**
     * Apunta una sesion existente a otra foto, conservando ediciones, miniatura y nota.
     *
     * Hace falta porque Android no deja exportar los permisos de lectura de una URI: al
     * restaurar una copia en una instalacion nueva, o tras un cambio de applicationId, las
     * sesiones siguen ahi pero sus fotos ya no abren. Entonces el usuario vuelve a senalar la
     * foto y la sesion se muda, en lugar de perderse.
     *
     * El id depende de la URI, asi que mudarse significa id nuevo. Devuelve ese id, o null si
     * no se ha movido nada: la sesion de origen no existe, o el destino ya tiene sesion
     * propia. En ese caso no se toca ninguna de las dos (#377); quien llama lo comprueba
     * antes con [sessionOf] para poder explicarlo.
     */
    fun relocate(
        dir: File,
        oldId: String,
        newUri: String,
        now: Long = System.currentTimeMillis(),
        resolvedName: String? = null,
        takenAt: Long? = null,
    ): String? {
        val entries = readIndex(dir)
        val old = entries.firstOrNull { it.id == oldId } ?: return null
        val newId = idFor(newUri)
        if (newId == oldId) return oldId

        val restored = load(dir, oldId)
        if (restored == null) {
            delete(dir, oldId)
            return null
        }
        // La foto ya tiene su sesion: no se mueve nada y no se borra nada (#377). Antes se
        // descartaba la de origen, y un toque equivocado en el selector se llevaba el
        // trabajo de esa sesion sin aviso y sin forma de deshacerlo.
        if (entries.any { it.id == newId }) return null

        // La fecha de la tarjeta viaja con la sesion, como la miniatura y la nota: volver a
        // encontrar una foto no la hace de hoy (#243).
        val id = upsert(
            dir, newUri, restored.first, restored.second, now, resolvedName,
            takenAt ?: old.labelDateAt.takeIf { it > 0 }
        )
        if (old.thumbPath.isNotEmpty() && thumbFile(dir, oldId).exists()) {
            runCatching { saveThumb(dir, id, thumbFile(dir, oldId).readBytes()) }
        }
        if (old.note.isNotEmpty()) setNote(dir, id, old.note)
        HiddenLayers.move(dir, oldId, id)
        delete(dir, oldId)
        return id
    }

    /**
     * Deja constancia de que el original de esta foto lo borro el usuario desde la app (#233).
     *
     * Por URI y no por id de sesion porque quien borra es el editor, que tiene la foto
     * abierta y no siempre el id. No crea nada: si esa foto no tenia sesion guardada no
     * hay tarjeta que vaya a reabrirse y no hay nada que explicar.
     */
    fun markOriginalDeleted(dir: File, uri: String) {
        val id = idFor(uri)
        val entries = readIndex(dir)
        if (entries.none { it.id == id }) return
        indexFile(dir).writeAtomic(
            SessionIndexCodec.toJson(
                entries.map { if (it.id == id) it.copy(originalDeleted = true) else it }
            )
        )
    }

    /** Si consta que el original de esta sesion lo borro el usuario desde la app (#233). */
    fun originalWasDeleted(dir: File, id: String): Boolean =
        readIndex(dir)
            .firstOrNull { it.id == id }?.originalDeleted == true

    fun delete(dir: File, id: String) {
        sessionFile(dir, id).delete()
        thumbFile(dir, id).delete()
        // Si no, reabrir esa misma foto resucita las capas que estaban ocultas
        HiddenLayers.clearAll(dir, setOf(id))
        val entries = readIndex(dir)
        // Y esto, o la foto vuelve con sus ediciones puestas pese a haberlas borrado
        entries.firstOrNull { it.id == id }?.let { SessionStore.forget(dir, setOf(it.uri)) }
        indexFile(dir).writeAtomic(SessionIndexCodec.toJson(entries.filterNot { it.id == id }))
    }

    /** Nota libre asociada a una sesion (cadena vacia = sin nota). Devuelve true si actualizo una entrada. */
    fun setNote(dir: File, id: String, note: String): Boolean = runCatching {
        val entries = readIndex(dir)
        if (entries.none { it.id == id }) return@runCatching false
        val updated = entries.map { if (it.id == id) it.copy(note = note) else it }
        indexFile(dir).writeAtomic(SessionIndexCodec.toJson(updated))
        true
    }.getOrDefault(false)

    /** True si la sesion tiene al menos un Edit.Look aplicado. */
    fun hasLook(dir: File, id: String): Boolean =
        load(dir, id)?.first?.edits?.any { it is Edit.Look } == true

    /** Importa la sesion unica legacy (revela_session.json) si el indice todavia no existe. */
    fun migrateLegacy(dir: File) {
        if (indexFile(dir).exists()) return
        val legacy = File(dir, LEGACY_FILE)
        if (!legacy.exists()) return
        runCatching {
            val data = json.decodeFromString(SessionData.serializer(), legacy.readText())
            val id = upsert(dir, data.uri, EditStack.fromJson(data.editsJson), data.geometry)
            if (sessionFile(dir, id).exists()) legacy.delete()
        }
    }

    private fun prune(dir: File, entries: List<SessionEntry>) {
        if (entries.size <= MAX_SESSIONS) return
        val evict = entries.sortedByDescending { it.lastOpenedAt }.drop(MAX_SESSIONS)
        val keep = entries.toMutableList()
        for (e in evict) {
            sessionFile(dir, e.id).delete()
            if (e.thumbPath.isNotEmpty()) File(dir, e.thumbPath).delete()
            keep.removeAll { it.id == e.id }
        }
        HiddenLayers.clearAll(dir, evict.map { it.id }.toSet())
        SessionStore.forget(dir, evict.map { it.uri }.toSet())
        indexFile(dir).writeAtomic(SessionIndexCodec.toJson(keep))
    }
}

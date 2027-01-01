package app.revela.render

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import app.revela.core.EditStack
import app.revela.core.GeometryModel
import app.revela.core.writeAtomic
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Persistencia ligera de la ultima sesion de edicion (solo se restaura si es la misma imagen). */
object SessionStore {
    @Serializable
    private data class SessionData(
        val uri: String,
        val editsJson: String,
        val geometry: GeometryModel
    )

    private val json = Json { ignoreUnknownKeys = true }

    private fun file(dir: java.io.File) = java.io.File(dir, "revela_session.json")

    private fun file(context: Context) = file(context.filesDir)

    /**
     * Olvida el vestigio si guarda una de estas fotos.
     *
     * Hace falta al borrar una sesion: si no, la foto vuelve con sus ediciones puestas pese
     * a que la biblioteca ha dicho que las borraba, porque al no encontrar nada en el indice
     * la restauracion acaba cayendo aqui.
     */
    fun forget(dir: java.io.File, uris: Set<String>) {
        if (uris.isEmpty()) return
        val f = file(dir)
        if (!f.exists()) return
        val data = runCatching {
            json.decodeFromString(SessionData.serializer(), f.readText())
        }.getOrNull() ?: return
        if (data.uri in uris) runCatching { f.delete() }
    }

    fun save(context: Context, uri: Uri, stack: EditStack, geometry: GeometryModel) {
        runCatching {
            val data = SessionData(uri.toString(), stack.toJson(), geometry)
            file(context).writeAtomic(json.encodeToString(SessionData.serializer(), data))
        }
    }

    fun load(context: Context, uri: Uri): Pair<EditStack, GeometryModel>? = runCatching {
        val f = file(context)
        if (!f.exists()) return null
        val data = json.decodeFromString(SessionData.serializer(), f.readText())
        if (data.uri != uri.toString()) return null
        val stack = EditStack.fromJson(data.editsJson)
        Pair(stack, data.geometry)
    }.getOrNull()

    fun clear(context: Context) {
        runCatching { file(context).delete() }
    }
}

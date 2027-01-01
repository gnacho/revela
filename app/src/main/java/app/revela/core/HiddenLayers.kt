package app.revela.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Capas ocultas de una sesion, por id de capa ([EditStack.layerIds]). En una sesion de
 * antes de #409 el id de cada capa es su herramienta, asi que los ficheros viejos valen tal
 * cual. Se guardan aparte del stack para no cambiar el formato de las sesiones ya
 * existentes: ocultar una capa es reversible sin perder sus valores, y volver a mostrarla
 * la deja como estaba.
 */
@Serializable
data class HiddenLayersState(val hidden: List<String> = emptyList())

object HiddenLayers {

    private const val FILE = "revela_ocultas.json"
    private val json = Json { ignoreUnknownKeys = true }

    /** Todas las capas ocultas por sesion (clave: id de sesion). */
    fun loadAll(dir: File): Map<String, Set<String>> =
        runCatching { decode(File(dir, FILE).readText()) }.getOrDefault(emptyMap())

    /** Lee el formato del fichero sin pasar por disco, para fusionar una copia de seguridad. */
    fun decode(text: String): Map<String, Set<String>> = runCatching {
        json.decodeFromString(HiddenLayersState.serializer(), text)
            .hidden
            .mapNotNull { row ->
                val parts = row.split('|', limit = 2)
                if (parts.size == 2) parts[0] to parts[1] else null
            }
            .groupBy({ it.first }, { it.second })
            .mapValues { it.value.toSet() }
    }.getOrDefault(emptyMap())

    fun encode(all: Map<String, Set<String>>): String {
        val rows = all.flatMap { (id, set) -> set.map { "$id|$it" } }
        return json.encodeToString(HiddenLayersState.serializer(), HiddenLayersState(rows))
    }

    fun load(dir: File, sessionId: String): Set<String> = loadAll(dir)[sessionId].orEmpty()

    fun save(dir: File, sessionId: String, hidden: Set<String>) {
        val all = loadAll(dir).toMutableMap()
        if (hidden.isEmpty()) all.remove(sessionId) else all[sessionId] = hidden
        writeAll(dir, all)
    }

    fun clear(dir: File, sessionId: String) = save(dir, sessionId, emptySet())

    /**
     * Olvida las capas ocultas de varias sesiones de golpe.
     *
     * Hace falta porque el id de sesion es un hash del URI y no cambia nunca: si al borrar
     * una sesion se dejan aqui sus capas ocultas, reabrir esa misma foto las recupera. Y
     * como la clave es el id de herramienta, la ocultacion no se queda quieta, se pega a la
     * siguiente capa del mismo tipo: aplicas un estilo y no se ve nada.
     */
    fun clearAll(dir: File, sessionIds: Set<String>) {
        if (sessionIds.isEmpty()) return
        val all = loadAll(dir)
        if (all.keys.none { it in sessionIds }) return
        writeAll(dir, all - sessionIds)
    }

    /** Lleva las capas ocultas de una sesion a otra, al reconectar una foto movida. */
    fun move(dir: File, fromId: String, toId: String) {
        if (fromId == toId) return
        val all = loadAll(dir)
        val hidden = all[fromId] ?: return
        writeAll(dir, all - fromId + (toId to hidden))
    }

    private fun writeAll(dir: File, all: Map<String, Set<String>>) {
        runCatching { File(dir, FILE).writeAtomic(encode(all)) }
    }
}

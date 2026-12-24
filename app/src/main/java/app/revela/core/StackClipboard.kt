package app.revela.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Pila copiada, a la espera de pegarse en otra foto (#409).
 *
 * [stack] es el JSON de [EditStack] (con ids y mascaras), y [hidden] las capas ocultas por
 * id, que viven fuera de la pila (ver [HiddenLayers]). Los defaults vacios hacen que un
 * fichero escrito por una version anterior, o a medias, se lea como "sin portapapeles" y no
 * como un error.
 */
@Serializable
data class CopiedStack(
    val stack: String = "",
    val hidden: List<String> = emptyList()
)

/**
 * Portapapeles de pila: un fichero que guarda la ultima pila copiada hasta que se copie
 * otra. Vive en [File] como [HiddenLayers], para poder probarlo en la JVM sin Context.
 */
object StackClipboard {

    private const val FILE = "revela_portapapeles.json"
    private val json = Json { ignoreUnknownKeys = true }

    /** Guarda [stack] con sus capas ocultas [hidden], reemplazando la copia anterior. */
    fun save(dir: File, stack: EditStack, hidden: Set<String>) {
        val estado = CopiedStack(
            stack = stack.toJson(),
            hidden = LayerList.prunedHidden(stack.layerIds, hidden).toList()
        )
        runCatching { File(dir, FILE).writeText(json.encodeToString(CopiedStack.serializer(), estado)) }
    }

    /**
     * Lee el portapapeles, o null si el fichero falta, no se puede leer o no lleva pila.
     * Una clave desconocida no estorba: se ignora, como en el resto de formatos persistidos.
     */
    fun load(dir: File): CopiedStack? = runCatching {
        val c = json.decodeFromString(CopiedStack.serializer(), File(dir, FILE).readText())
        c.takeIf { it.stack.isNotEmpty() }
    }.getOrNull()

    /** La pila del portapapeles, reconstruida desde su JSON. */
    fun stackOf(c: CopiedStack): EditStack = EditStack.fromJson(c.stack)

    /**
     * Las capas ocultas tras pegar: las copiadas, trasladadas por [idMap] (las que no casan se
     * descartan), solas en Replace o sumadas a las actuales en Insert.
     */
    fun pastedHidden(
        current: Set<String>,
        copied: CopiedStack,
        idMap: Map<String, String>,
        replace: Boolean
    ): Set<String> {
        val mapped = copied.hidden.mapNotNull { idMap[it] }.toSet()
        return if (replace) mapped else current + mapped
    }
}

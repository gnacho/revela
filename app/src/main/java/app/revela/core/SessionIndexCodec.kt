package app.revela.core

import java.net.URLDecoder
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** Entrada de la biblioteca de sesiones (HOME): identidad por URI, miniatura y fecha de ultimo uso. */
@Serializable
data class SessionEntry(
    val id: String,
    val uri: String,
    val displayName: String,
    val thumbPath: String,
    val lastOpenedAt: Long,
    val note: String = "",
    /**
     * Fecha que se ensena en la tarjeta cuando la foto no trae un nombre legible (#221).
     *
     * Es un instante, no un texto: antes se guardaba ya formateado con el idioma que
     * hubiera en ese momento, asi que cambiar de idioma dejaba la biblioteca con dos
     * formatos mezclados y las tarjetas viejas en el idioma anterior para siempre.
     *
     * 0 son las entradas escritas antes de esto, que llevan la fecha congelada dentro de
     * [displayName] y se siguen ensenando tal cual.
     */
    val labelDateAt: Long = 0,
    /**
     * La foto original la borro el usuario desde la propia app (#233).
     *
     * Se guarda porque despues no se puede deducir: abrir una foto borrada y abrir una
     * cuyo permiso se perdio fallan las dos con FileNotFoundException, y la sesion
     * acababa diciendo que habia que volver a dar un permiso que nadie habia quitado,
     * sobre una foto que ya no existe. Quien si lo sabe es el momento del borrado.
     */
    val originalDeleted: Boolean = false
)

/** Codec JSON puro (testeable en JVM) del indice de sesiones. */
object SessionIndexCodec {
    private val json = Json { ignoreUnknownKeys = true }

    fun toJson(entries: List<SessionEntry>): String =
        json.encodeToString(ListSerializer(SessionEntry.serializer()), entries)

    fun fromJson(text: String): List<SessionEntry> = fromJsonOrNull(text).orEmpty()

    /** Como [fromJson], pero null si el texto no es un indice, para distinguirlo de uno vacio. */
    fun fromJsonOrNull(text: String): List<SessionEntry>? =
        runCatching { json.decodeFromString(ListSerializer(SessionEntry.serializer()), text) }
            .getOrNull()?.let(::thaw)

    /**
     * Devuelve las fechas congeladas antes de #221 a ser un instante (#243).
     *
     * Hasta #221 la fecha se escribia ya formateada dentro de [SessionEntry.displayName],
     * con el idioma que hubiera ese dia. Esas entradas se quedaron con el texto dentro y
     * [SessionLabel] las ensena tal cual, asi que en una biblioteca en castellano salia
     * una tarjeta suelta en ingles. Y no era un resto inerte: quien guarda vuelve a pasar
     * ese nombre por [readableName] como si lo hubiera dicho el proveedor, de modo que la
     * fecha vieja se reescribia en cada guardado.
     *
     * Se hace aqui, al leer el indice, para que lo vean todos los caminos a la vez: la
     * biblioteca, el guardado y la importacion de una copia de seguridad.
     *
     * Solo se toca lo que no tiene nada mejor que ensenar: si el URI ya da un nombre
     * legible, el texto guardado es ese nombre y no una fecha.
     */
    fun thaw(entries: List<SessionEntry>): List<SessionEntry> = entries.map { entry ->
        if (entry.labelDateAt > 0 || entry.displayName.isBlank()) return@map entry
        if (readableName(resolved = null, uri = entry.uri) != null) return@map entry
        val instante = SessionLabel.parseFrozen(entry.displayName) ?: return@map entry
        entry.copy(displayName = "", labelDateAt = instante)
    }

    /** Nombre visible a partir de la URI: ultimo segmento decodificado, acortado. */
    fun displayNameFromUri(uri: String): String {
        val seg = uri.trimEnd('/').substringAfterLast('/').ifBlank { "foto" }
        val decoded = runCatching { URLDecoder.decode(seg, Charsets.UTF_8.name()) }.getOrDefault(seg)
        val name = decoded.substringAfterLast(':').ifBlank { decoded }
        return if (name.length > 42) name.take(39) + "..." else name
    }

    /**
     * Un URI de MediaStore acaba en el id numerico de la fila
     * (`content://media/external/images/media/267`), asi que el ultimo segmento NO es
     * el nombre de la foto. Lo mismo con los ids opacos de los documentos de Drive.
     */
    fun isOpaqueId(name: String): Boolean {
        if (name.isBlank()) return true
        if (name.all { it.isDigit() }) return true
        // Ids de Documents UI tipo "msf:1000000033" o "image:42": todo digitos tras los dos puntos.
        val tail = name.substringAfterLast(':')
        return tail.isNotEmpty() && tail.all { it.isDigit() } && tail != name
    }

    /**
     * El selector de fotos no da el nombre del fichero: devuelve el id de la fila con la
     * extension pegada, "143.jpg" para `.../photopicker/media/143`. Medido igual por
     * `GetContent` que por `PickVisualMedia`, asi que no es cosa del contrato.
     *
     * Se exige que el numero sea EXACTAMENTE el ultimo segmento del URI, y no cualquier
     * nombre numerico: una foto que de verdad se llame `20261220.jpg` conserva su nombre.
     */
    fun isUriIdWithExtension(resolved: String, uri: String): Boolean {
        val stem = resolved.substringBeforeLast('.')
        if (stem == resolved || stem.isEmpty()) return false
        return stem.all { it.isDigit() } && stem == displayNameFromUri(uri)
    }

    /**
     * El nombre del fichero, o null si lo que da el proveedor no es un nombre.
     *
     * Hay dos sitios que quieren saberlo: la biblioteca, que si no lo tiene ensena la fecha,
     * y los detalles de la imagen, que prefieren callarse a ensenar "1083.png" como si ese
     * fuera el nombre de la foto (#210).
     */
    fun realFileName(resolved: String?, uri: String): String? {
        val provider = resolved?.trim().orEmpty()
        if (provider.isEmpty()) return null
        if (isOpaqueId(provider) || isUriIdWithExtension(provider, uri)) return null
        return provider
    }

    /**
     * Nombre que se ensena en la biblioteca, por orden de preferencia:
     * el que devuelve el proveedor, el ultimo segmento del URI si es legible, y si no
     * la fecha de la foto.
     */
    /**
     * Nombre legible de la foto, o null si no hay ninguno (#221).
     *
     * Lo mismo que [displayName] pero sin inventarse una fecha: quien escribe el indice
     * guarda el instante aparte y el formato se decide al pintar, con el idioma que este
     * puesto entonces.
     */
    fun readableName(resolved: String?, uri: String): String? {
        realFileName(resolved, uri)?.let { return clamp(it) }
        val fromUri = displayNameFromUri(uri)
        return if (isOpaqueId(fromUri)) null else clamp(fromUri)
    }

    fun displayName(resolved: String?, uri: String, fallbackDate: String): String {
        realFileName(resolved, uri)?.let { return clamp(it) }
        val fromUri = displayNameFromUri(uri)
        if (!isOpaqueId(fromUri)) return clamp(fromUri)
        return clamp(fallbackDate.ifBlank { fromUri })
    }

    private fun clamp(name: String): String =
        if (name.length > 42) name.take(39) + "..." else name
}

package app.revela.core

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Copia de seguridad del trabajo del usuario en un unico zip: sesiones de edicion con sus
 * miniaturas, estilos guardados, favoritos, capas ocultas y ajustes.
 *
 * Lo que NO entra son las fotos. Las sesiones referencian imagenes por URI de MediaStore, asi
 * que el zip pesa poco y no le sirve de nada a quien no tenga ya las fotos. Esa misma razon
 * tiene su cara mala: restaurado en OTRO telefono, esas URI no resuelven y las sesiones quedan
 * apuntando a fotos que ahi no existen. En el mismo telefono (reinstalar, o el cambio de
 * applicationId de la issue #95) resuelven perfectamente, que es el caso que importa.
 *
 * Trabaja sobre File y streams, sin tocar Android, para poder probarlo en la JVM.
 */
object BackupArchive {

    /** Version del formato del zip. Un numero mayor en el fichero significa que no sabemos leerlo. */
    const val FORMAT = 1

    const val MANIFEST = "revela_backup.json"

    /** Tope de lo que aceptamos descomprimir, para que un zip hostil no llene el disco. */
    const val MAX_TOTAL_BYTES = 200L * 1024 * 1024

    /**
     * Lista blanca de nombres sueltos. Al escribir solo estos y validar el resto contra las dos
     * expresiones de abajo, una entrada tipo "../../algo" no tiene por donde colarse: no se
     * normaliza ninguna ruta, simplemente no se reconoce y se ignora.
     */
    private val PLAIN_FILES = listOf(
        "revela_settings.json",
        "revela_favoritos.json",
        "revela_estilos.json",
        "revela_ocultas.json",
        "revela_index.json",
        // `revela_session.json` NO esta aqui a proposito (#209). Es la sesion unica que
        // guardaban las versiones anteriores al indice, la copia se lo llevaba duplicando
        // byte a byte un `sessions/<id>.json`, y la importacion no lo miraba nunca. Y no
        // es un olvido que haya que reparar: escribirlo al restaurar resucitaria la ultima
        // edicion aunque su sesion se hubiera borrado, que es justo lo que `SessionStore.forget`
        // existe para evitar.
    )

    private val SESSION_ENTRY = Regex("^sessions/[0-9a-f]{1,32}\\.json$")
    private val THUMB_ENTRY = Regex("^thumbs/[0-9a-f]{1,32}\\.png$")

    @Serializable
    data class Manifest(
        val format: Int,
        val app: String = "revela",
        val createdAt: Long = 0L,
        val appVersion: String = "",
    )

    /** Que hay dentro de un zip, o que se acaba de anadir al importarlo. */
    data class Contents(
        val sessions: Int = 0,
        val looks: Int = 0,
        val settings: Boolean = false,
        val favourites: Boolean = false,
        val hiddenLayers: Boolean = false,
    ) {
        val isEmpty: Boolean
            get() = sessions == 0 && looks == 0 && !settings && !favourites && !hiddenLayers

        /**
         * Lo que de verdad ha vuelto, para que el aviso lo diga (#342). Antes el texto solo
         * nombraba sesiones y estilos, asi que una copia que solo traia los ajustes contestaba
         * "0 sesiones y 0 estilos" mientras la calidad de exportacion cambiaba a la vista.
         *
         * Las piezas que no han vuelto no salen: un cero no es informacion, y si no ha vuelto
         * nada el aviso es otro ([isEmpty]), no esta lista vacia.
         */
        val parts: List<Part>
            get() = buildList {
                if (sessions > 0) add(Part.SESSIONS)
                if (looks > 0) add(Part.LOOKS)
                if (settings) add(Part.SETTINGS)
                if (favourites) add(Part.FAVOURITES)
                if (hiddenLayers) add(Part.HIDDEN_LAYERS)
            }
    }

    /** Cada cosa que una copia puede devolver. El orden es el del aviso. */
    enum class Part { SESSIONS, LOOKS, SETTINGS, FAVOURITES, HIDDEN_LAYERS }

    sealed interface ImportResult {
        /**
         * Lo que entro y lo que se respeto. Importar nunca pisa lo que ya tienes: las sesiones
         * se reconocen por id y los estilos por nombre, y los que chocan se cuentan en skipped.
         */
        data class Imported(
            val added: Contents,
            val skippedSessions: Int = 0,
            val skippedLooks: Int = 0,
            /**
             * Sesiones de la copia que no cabian en la biblioteca (#503). Las del movil no se
             * tocan nunca para hacer sitio: entra lo que quepa, empezando por las mas recientes.
             */
            val leftOutSessions: Int = 0,
        ) : ImportResult

        /** No es un zip de revela, o esta roto. */
        data object NotABackup : ImportResult

        /** Lo hizo una version mas nueva de la aplicacion y no sabemos leerlo. */
        data class TooNew(val format: Int) : ImportResult

        /** Pasa del tope que aceptamos descomprimir. */
        data object TooBig : ImportResult
    }

    private class TooBigException : Exception()

    // encodeDefaults para que el manifiesto diga de que app es aunque el valor sea el de siempre:
    // un fichero de copia que no se describe a si mismo no sirve de nada dentro de un ano.
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    // ---------------------------------------------------------------- export

    fun export(
        dir: File,
        out: OutputStream,
        now: Long = System.currentTimeMillis(),
        appVersion: String = "",
    ): Contents {
        var sessions = 0
        var looks = 0
        var settings = false
        var favourites = false
        var hidden = false

        ZipOutputStream(out.buffered()).use { zip ->
            val manifest = Manifest(format = FORMAT, createdAt = now, appVersion = appVersion)
            zip.writeFile(MANIFEST, json.encodeToString(Manifest.serializer(), manifest).toByteArray())

            for (name in PLAIN_FILES) {
                val f = File(dir, name)
                if (!f.isFile) continue
                zip.writeFile(name, f.readBytes())
                when (name) {
                    "revela_settings.json" -> settings = true
                    "revela_favoritos.json" -> favourites = true
                    "revela_ocultas.json" -> hidden = true
                    "revela_estilos.json" ->
                        looks = CustomStylesCodec.fromJson(f.readText()).size
                }
            }

            // Solo lo que el indice reconoce: si hay basura suelta en sessions/ o thumbs/ de
            // alguna version anterior, no tiene sentido arrastrarla a la copia.
            val index = SessionIndexCodec.fromJson(File(dir, "revela_index.json").textOrEmpty())
            for (entry in index) {
                val session = File(File(dir, "sessions"), "${entry.id}.json")
                if (!session.isFile) continue
                zip.writeFile("sessions/${entry.id}.json", session.readBytes())
                sessions++
                val thumb = File(File(dir, "thumbs"), "${entry.id}.png")
                if (thumb.isFile) zip.writeFile("thumbs/${entry.id}.png", thumb.readBytes())
            }
        }

        return Contents(sessions, looks, settings, favourites, hidden)
    }

    // ---------------------------------------------------------------- import

    fun import(dir: File, input: InputStream): ImportResult {
        val read = runCatching { readWhitelisted(input) }
        if (read.exceptionOrNull() is TooBigException) return ImportResult.TooBig
        val files = read.getOrNull() ?: return ImportResult.NotABackup
        val manifestBytes = files[MANIFEST] ?: return ImportResult.NotABackup
        val manifest = runCatching {
            json.decodeFromString(Manifest.serializer(), String(manifestBytes))
        }.getOrNull() ?: return ImportResult.NotABackup
        if (manifest.app != "revela") return ImportResult.NotABackup
        if (manifest.format > FORMAT) return ImportResult.TooNew(manifest.format)

        var looksAdded = 0
        var looksSkipped = 0
        files["revela_estilos.json"]?.let { bytes ->
            val incoming = CustomStylesCodec.fromJson(String(bytes))
            val mine = CustomStylesCodec.fromJson(File(dir, "revela_estilos.json").textOrEmpty())
            val taken = mine.map { it.name.trim().lowercase() }.toMutableSet()
            val merged = mine.toMutableList()
            for (style in incoming) {
                if (!taken.add(style.name.trim().lowercase())) {
                    looksSkipped++
                } else {
                    merged += style
                    looksAdded++
                }
            }
            if (looksAdded > 0) {
                File(dir, "revela_estilos.json").writeAtomic(CustomStylesCodec.toJson(merged))
            }
        }

        val sessionMerge = mergeSessions(dir, files)

        // Preferencias: estas si se aplican tal cual. Restaurar una copia y que el idioma o la
        // calidad de exportacion se queden en los de este telefono seria la sorpresa contraria.
        var settings = false
        var favourites = false
        var hidden = false
        // `settings` y `favourites` cuentan lo que la copia APORTA, no lo que se escribe: toda
        // copia de revela trae estos dos ficheros, asi que marcarlos por su mera presencia dejaba
        // `Contents.isEmpty` en falso siempre y el aviso de "no hay nada nuevo" sin salir nunca
        // (#340). Reimportar la misma copia respondia "0 sesiones y 0 estilos", que con la palabra
        // "recuperado" delante parece un fallo.
        files["revela_settings.json"]?.let { settings = overwriteIfDifferent(File(dir, "revela_settings.json"), it) }
        files["revela_favoritos.json"]?.let { favourites = overwriteIfDifferent(File(dir, "revela_favoritos.json"), it) }
        // Las capas ocultas NO son una preferencia: van por sesion, y las sesiones se fusionan
        // sin pisar. Escribir el fichero entero borraria la ocultacion de sesiones que la
        // importacion ha dejado a proposito como estaban.
        files["revela_ocultas.json"]?.let { bytes ->
            val incoming = HiddenLayers.decode(String(bytes))
            val mine = HiddenLayers.loadAll(dir)
            val merged = incoming + mine
            val cambia = merged != mine
            if (cambia) File(dir, "revela_ocultas.json").writeAtomic(HiddenLayers.encode(merged))
            // Lo que aporta, no lo que trae: si las capas ocultas de la copia ya estaban todas
            // aqui, no se ha recuperado nada (#340).
            hidden = cambia
        }

        return ImportResult.Imported(
            added = Contents(sessionMerge.added, looksAdded, settings, favourites, hidden),
            skippedSessions = sessionMerge.skipped,
            skippedLooks = looksSkipped,
            leftOutSessions = sessionMerge.leftOut,
        )
    }

    /**
     * Deja [bytes] en [file] y dice si eso ha cambiado algo. Cuando el contenido ya es ese, no se
     * reescribe: el resultado en disco es el mismo y asi la fecha del fichero no miente sobre
     * cuando se toco por ultima vez.
     */
    private fun overwriteIfDifferent(file: File, bytes: ByteArray): Boolean {
        if (file.isFile && file.readBytes().contentEquals(bytes)) return false
        file.writeBytes(bytes)
        return true
    }

    private data class SessionMerge(val added: Int, val skipped: Int, val leftOut: Int = 0)

    private fun mergeSessions(dir: File, files: Map<String, ByteArray>): SessionMerge {
        val incomingIndex = files["revela_index.json"]
            ?.let { SessionIndexCodec.fromJson(String(it)) }
            ?: return SessionMerge(0, 0)

        val indexFile = File(dir, "revela_index.json")
        val mine = SessionIndexCodec.fromJson(indexFile.textOrEmpty())
        val mineIds = mine.map { it.id }.toSet()
        val known = mineIds.toMutableSet()
        val merged = mine.toMutableList()
        var skipped = 0

        // Lo que la copia puede aportar: sesiones con su fichero y que aqui no existen.
        val candidates = mutableListOf<Pair<SessionEntry, ByteArray>>()
        for (entry in incomingIndex) {
            val body = files["sessions/${entry.id}.json"] ?: continue
            if (!known.add(entry.id)) {
                skipped++
                continue
            }
            candidates += entry to body
        }

        // Importar nunca borra lo que ya tienes (#503): antes, al pasar del tope, se quedaban
        // las mas recientes de la mezcla y podian caerse sesiones del movil sin avisar. Ahora
        // las del movil se quedan todas y de la copia entra lo que quepa, las mas recientes
        // primero. Las que no caben se cuentan para decirlo.
        val room = (SESSION_LIMIT - mine.size).coerceAtLeast(0)
        val ordered = candidates.sortedByDescending { it.first.lastOpenedAt }
        val fits = ordered.take(room)
        val leftOut = ordered.size - fits.size

        for ((entry, body) in fits) {
            File(dir, "sessions").mkdirs()
            File(File(dir, "sessions"), "${entry.id}.json").writeBytes(body)
            val thumbName = "thumbs/${entry.id}.png"
            val thumb = files[thumbName]
            if (thumb != null) {
                File(dir, "thumbs").mkdirs()
                File(dir, thumbName).writeBytes(thumb)
            }
            merged += entry.copy(thumbPath = if (thumb != null) thumbName else "")
        }

        if (fits.isEmpty()) return SessionMerge(0, skipped, leftOut)
        indexFile.writeAtomic(SessionIndexCodec.toJson(merged.sortedByDescending { it.lastOpenedAt }))
        return SessionMerge(fits.size, skipped, leftOut)
    }

    /**
     * Mismo tope que SessionIndexStore.MAX_SESSIONS. Vive aqui duplicado a proposito: este
     * fichero no depende de la capa de render, y un test lo ata a la constante de verdad.
     */
    const val SESSION_LIMIT = 60

    // ---------------------------------------------------------------- lectura

    /** Lee el zip quedandose solo con los nombres que reconocemos, y parando si se pasa de tamano. */
    private fun readWhitelisted(input: InputStream): Map<String, ByteArray> {
        val out = HashMap<String, ByteArray>()
        var total = 0L
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name
                val wanted = name == MANIFEST ||
                    name in PLAIN_FILES ||
                    SESSION_ENTRY.matches(name) ||
                    THUMB_ENTRY.matches(name)
                if (!wanted || entry.isDirectory) {
                    zip.closeEntry()
                    continue
                }
                val bytes = zip.readBoundedBytes(MAX_TOTAL_BYTES - total)
                total += bytes.size
                out[name] = bytes
                zip.closeEntry()
            }
        }
        return out
    }

    private fun InputStream.readBoundedBytes(limit: Long): ByteArray {
        if (limit <= 0) throw TooBigException()
        val buffer = ByteArrayOutputStream()
        val chunk = ByteArray(16 * 1024)
        var left = limit
        while (left > 0) {
            val n = read(chunk, 0, minOf(chunk.size.toLong(), left).toInt())
            if (n <= 0) break
            buffer.write(chunk, 0, n)
            left -= n
        }
        // Si se agoto el presupuesto justo y aun queda algo que leer, el zip se pasa del tope.
        if (left == 0L && read() != -1) throw TooBigException()
        return buffer.toByteArray()
    }

    private fun ZipOutputStream.writeFile(name: String, bytes: ByteArray) {
        putNextEntry(ZipEntry(name))
        write(bytes)
        closeEntry()
    }

    private fun File.textOrEmpty(): String = if (isFile) readText() else ""
}

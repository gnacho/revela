package app.revela.core

import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.Inflater

/**
 * Formato de intercambio de un estilo (#68).
 *
 * Un estilo guardado es un nombre y una pila de edits en JSON. Para moverlo de un movil a
 * otro hace falta que quepa en algo que se pueda mandar por un chat o meter en un QR, y
 * el JSON a pelo no cabe: una pila con unos cuantos edits pasa del kilobyte.
 *
 * Asi que el texto va comprimido y en base64 de la variante de URL, sin relleno. Y lleva
 * delante una version y detras un CRC: si alguien corta el texto a la mitad al copiarlo,
 * que es lo que pasa de verdad, se nota al abrirlo en vez de dejar medio estilo aplicado.
 *
 * Con una pila de dos o tres ajustes el texto sale MAS largo que el JSON: medido, 147
 * caracteres contra 113. No hay nada que comprimir ahi y el base64 anade un tercio. Da
 * igual: lo que importa es que una pila de verdad quepa en un QR comodo de leer, y una
 * pila de tres ajustes cabe de cualquier manera. Con una pila de dieciseis herramientas,
 * que es de lo mas gordo que se guarda, el texto baja de 662 caracteres a 427.
 */
object LookCodec {

    /** Lo que identifica al formato, y lo que habra que cambiar si deja de ser compatible. */
    const val PREFIX = "REVELA1:"

    /** Tope de lo que se acepta descomprimir, para no reventar con un texto hecho a mano. */
    private const val MAX_PAYLOAD = 256 * 1024

    /** Por que no se pudo leer un texto. */
    enum class Problem {
        /** Ni siquiera empieza por la marca: no es un estilo de revela. */
        NOT_A_LOOK,

        /** La marca es de otra version del formato. */
        WRONG_VERSION,

        /** Esta cortado, retocado o no es base64. */
        CORRUPT,

        /** Se lee, pero dentro no hay una pila de edits que valga. */
        BAD_STACK
    }

    sealed interface Result {
        data class Ok(val style: CustomStyle) : Result
        data class Failed(val problem: Problem) : Result
    }

    /** Pasa un estilo a texto. */
    fun encode(style: CustomStyle): String {
        val body = "${escape(style.name)}\n${style.editsJson}"
        val raw = body.toByteArray(Charsets.UTF_8)
        val crc = CRC32().apply { update(raw) }.value
        val packed = deflate(raw)
        // El CRC va dentro del paquete, no fuera: si fuera solo lo que se ve, un texto
        // cortado por el final perderia el CRC y la comprobacion no llegaria a hacerse.
        val withCrc = ByteArray(packed.size + 4)
        packed.copyInto(withCrc)
        for (i in 0 until 4) withCrc[packed.size + i] = ((crc shr (8 * i)) and 0xFF).toByte()
        return PREFIX + base64(withCrc)
    }

    /** Lee un texto, diciendo que le pasa si no se puede. */
    fun decode(text: String): Result {
        val clean = text.trim()
        // El estilo casi nunca llega solo: llega dentro de un mensaje, con un "mira esto"
        // delante. Se busca dentro del texto en vez de exigir que empiece por la marca.
        val at = clean.indexOf(PREFIX, ignoreCase = true)
        if (at < 0) {
            // Un texto que lleva REVELA con otro numero es de otra version, y merece
            // decirlo: no es basura, es que esta app todavia no lo entiende.
            val other = Regex("REVELA(\\d+):", RegexOption.IGNORE_CASE).find(clean)
            return Result.Failed(if (other != null) Problem.WRONG_VERSION else Problem.NOT_A_LOOK)
        }
        val bytes = unbase64(bodyAt(clean, at + PREFIX.length))
            ?: return Result.Failed(Problem.CORRUPT)
        if (bytes.size < 5) return Result.Failed(Problem.CORRUPT)
        val packed = bytes.copyOfRange(0, bytes.size - 4)
        var crc = 0L
        for (i in 0 until 4) {
            crc = crc or ((bytes[bytes.size - 4 + i].toLong() and 0xFF) shl (8 * i))
        }
        val raw = inflate(packed) ?: return Result.Failed(Problem.CORRUPT)
        if (CRC32().apply { update(raw) }.value != crc) return Result.Failed(Problem.CORRUPT)
        val body = String(raw, Charsets.UTF_8)
        val cut = body.indexOf('\n')
        if (cut <= 0) return Result.Failed(Problem.CORRUPT)
        val name = unescape(body.substring(0, cut)).trim()
        val editsJson = body.substring(cut + 1)
        if (name.isEmpty()) return Result.Failed(Problem.CORRUPT)
        // Media pila no se aplica nunca: o entra el estilo entero o no entra.
        val stack = runCatching { EditStack.fromJson(editsJson) }.getOrNull()
            ?: return Result.Failed(Problem.BAD_STACK)
        if (stack.edits.isEmpty()) return Result.Failed(Problem.BAD_STACK)
        // Las capas atadas a una posicion se quedan fuera (#192), y tambien la doble
        // exposicion, que apunta a una foto del movil de quien comparte (#196). Aqui importa
        // mas que al guardar: esto viene de OTRO telefono, y ni su trazo de curado tiene
        // nada que frotar en tu foto ni su segunda foto existe en tu galeria. Si no queda
        // nada que aplicar, el codigo no trae un estilo.
        val reusables = StyleLayers.shareable(stack.edits)
        if (reusables.isEmpty()) return Result.Failed(Problem.BAD_STACK)
        return Result.Ok(
            CustomStyle(
                id = java.util.UUID.randomUUID().toString(),
                name = name,
                editsJson = if (reusables.size == stack.edits.size) editsJson
                else EditStack.editsJson(reusables)
            )
        )
    }

    /**
     * El codigo que empieza en [from], hasta donde llega.
     *
     * Los saltos de linea se saltan porque los clientes de correo parten los textos
     * largos; un espacio en cambio TERMINA el codigo, que es como se separa de las
     * palabras que vengan detras en el mensaje.
     */
    private fun bodyAt(text: String, from: Int): String = buildString {
        for (i in from until text.length) {
            val c = text[i]
            if (c == '\n' || c == '\r') continue
            if (c == '=' || ALPHABET.indexOf(c) >= 0) append(c) else break
        }
    }

    /** El nombre va en la primera linea, asi que sus saltos de linea se escapan. */
    private fun escape(s: String) = s.replace("\\", "\\\\").replace("\n", "\\n")

    private fun unescape(s: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                i++
                out.append(if (s[i] == 'n') '\n' else s[i])
            } else {
                out.append(c)
            }
            i++
        }
        return out.toString()
    }

    private fun deflate(raw: ByteArray): ByteArray {
        // Sin cabecera de zlib: son seis bytes que no hacen falta cuando los dos lados
        // del formato son esta misma app.
        val d = Deflater(Deflater.BEST_COMPRESSION, true)
        d.setInput(raw)
        d.finish()
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(4096)
        while (!d.finished()) {
            val n = d.deflate(buf)
            if (n <= 0) break
            out.write(buf, 0, n)
        }
        d.end()
        return out.toByteArray()
    }

    private fun inflate(packed: ByteArray): ByteArray? {
        val inf = Inflater(true)
        inf.setInput(packed)
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(4096)
        try {
            while (!inf.finished()) {
                val n = inf.inflate(buf)
                if (n == 0 && (inf.needsInput() || inf.needsDictionary())) return null
                out.write(buf, 0, n)
                if (out.size() > MAX_PAYLOAD) return null
            }
        } catch (e: java.util.zip.DataFormatException) {
            return null
        } finally {
            inf.end()
        }
        return out.toByteArray()
    }

    private const val ALPHABET =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    /** Base64 de la variante de URL y sin relleno, para que sobreviva a un chat. */
    private fun base64(data: ByteArray): String {
        val out = StringBuilder((data.size + 2) / 3 * 4)
        var i = 0
        while (i < data.size) {
            val b0 = data[i].toInt() and 0xFF
            val b1 = if (i + 1 < data.size) data[i + 1].toInt() and 0xFF else -1
            val b2 = if (i + 2 < data.size) data[i + 2].toInt() and 0xFF else -1
            out.append(ALPHABET[b0 shr 2])
            out.append(ALPHABET[((b0 and 0x03) shl 4) or (if (b1 >= 0) b1 shr 4 else 0)])
            if (b1 >= 0) {
                out.append(ALPHABET[((b1 and 0x0F) shl 2) or (if (b2 >= 0) b2 shr 6 else 0)])
            }
            if (b2 >= 0) out.append(ALPHABET[b2 and 0x3F])
            i += 3
        }
        return out.toString()
    }

    private fun unbase64(text: String): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        var buffer = 0
        var bits = 0
        for (c in text) {
            // El relleno se acepta por si alguien lo pega desde otra herramienta.
            if (c == '=') continue
            val v = ALPHABET.indexOf(c)
            if (v < 0) return null
            buffer = (buffer shl 6) or v
            bits += 6
            if (bits >= 8) {
                bits -= 8
                out.write((buffer shr bits) and 0xFF)
            }
        }
        return out.toByteArray()
    }
}

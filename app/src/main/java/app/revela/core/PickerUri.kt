package app.revela.core

/**
 * Lo que se puede saber de un URI del selector de fotos sin preguntarle al sistema (#212).
 *
 * El selector solo concede lectura sobre un URI suyo, asi que borrar la foto por ahi no
 * funciona nunca: ni `createDeleteRequest`, que no acepta esos URI, ni un `delete` directo.
 * Lo que si se puede es mirar que fila de MediaStore hay detras, porque el ultimo segmento
 * de un URI del selector LOCAL es el id de esa fila, y pedir el borrado de la fila.
 *
 * Aqui solo se mira la cadena. Que la fila exista y sea la misma foto se comprueba fuera,
 * contra el proveedor, antes de borrar nada.
 */
object PickerUri {

    /**
     * El proveedor que sirve las fotos del telefono.
     *
     * Las de nube llegan con el suyo (Google Photos, por ejemplo) y pueden no tener fila
     * en MediaStore, asi que para esas no se deduce ningun id.
     */
    const val LOCAL_PROVIDER = "com.android.providers.media.photopicker"

    /**
     * True si el URI lo dio el selector de fotos, en cualquiera de sus dos formas.
     *
     * `PickVisualMedia` da `content://media/picker/0/<proveedor>/media/<id>` y
     * `GetContent` da `content://media/picker_get_content/0/<proveedor>/media/<id>`.
     * La app abre las fotos con el segundo, que es el que se colaba por el filtro viejo.
     */
    fun isPicker(uri: String): Boolean {
        val segments = segments(uri)
        val first = segments.firstOrNull() ?: return false
        if (first == "picker" || first == "picker_get_content") return true
        // Android 13 servia el selector desde su propia autoridad.
        return authority(uri).contains("photopicker")
    }

    /**
     * Id de la fila de MediaStore que hay detras de un URI del selector local, o null si
     * el URI no es del selector, no es del proveedor local o no acaba en un id.
     */
    fun mediaStoreId(uri: String): Long? {
        if (!isPicker(uri)) return null
        val segments = segments(uri)
        if (segments.size < 5) return null
        if (segments[segments.size - 3] != LOCAL_PROVIDER) return null
        if (segments[segments.size - 2] != "media") return null
        val last = segments.last()
        if (last.isEmpty() || !last.all { it.isDigit() }) return null
        return last.toLongOrNull()
    }

    private fun authority(uri: String): String =
        uri.substringAfter("://", "").substringBefore('/')

    private fun segments(uri: String): List<String> {
        val afterAuthority = uri.substringAfter("://", "").substringAfter('/', "")
        return afterAuthority
            .substringBefore('?')
            .substringBefore('#')
            .split('/')
            .filter { it.isNotEmpty() }
    }
}

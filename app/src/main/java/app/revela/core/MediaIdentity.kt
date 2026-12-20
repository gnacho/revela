package app.revela.core

/**
 * Cuando dos URI distintas son la misma foto.
 *
 * La misma foto llega con una forma u otra segun por donde entre: el selector da
 * `content://media/picker/0/com.android.providers.media.photopicker/media/143` y el boton
 * de editar de otra app da `content://media/external/images/media/143`. El numero final es
 * el mismo `_id` de MediaStore en los dos casos, asi que la app tiene con que saber que es
 * una sola foto; comparando la cadena entera le salian dos (#111).
 *
 * El emparejado es A PROPOSITO estrecho. Un proveedor en la nube aparece en el selector
 * como `content://media/picker/0/<otra-autoridad>/media/143`, donde ese 143 es suyo y no de
 * MediaStore: seria otra foto distinta. Solo se reconocen las dos formas en las que consta
 * que el id es el de MediaStore, y cualquier otra cosa se queda separada, que es el lado
 * seguro por el que equivocarse.
 */
object MediaIdentity {

    private val MEDIASTORE = Regex("""^content://media/external/images/media/(\d+)$""")

    /** `picker` y `picker_get_content` son dos prefijos para lo mismo. */
    private val PICKER = Regex(
        """^content://media/picker(?:_get_content)?/\d+/com\.android\.providers\.media\.photopicker/media/(\d+)$"""
    )

    /** El `_id` de MediaStore que lleva la URI, o null si no consta que lo lleve. */
    fun mediaStoreId(uri: String): Long? {
        val clean = uri.substringBefore('?').substringBefore('#').trimEnd('/').lowercase()
        val match = MEDIASTORE.find(clean) ?: PICKER.find(clean) ?: return null
        return match.groupValues[1].toLongOrNull()
    }

    /** Dos URI que son la misma foto. Si de alguna no consta el id, la respuesta es no. */
    fun samePhoto(a: String, b: String): Boolean {
        val id = mediaStoreId(a) ?: return false
        return id == mediaStoreId(b)
    }
}

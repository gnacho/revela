package app.revela.core

/**
 * De donde sale la imagen cuando otra app nos lanza.
 * Separado de android.content.Intent para poder probarlo sin dispositivo.
 */
enum class ImageSource { DATA, STREAM, NONE }

object IncomingImage {
    const val ACTION_EDIT = "android.intent.action.EDIT"
    const val ACTION_VIEW = "android.intent.action.VIEW"
    const val ACTION_ATTACH_DATA = "android.intent.action.ATTACH_DATA"
    const val ACTION_SEND = "android.intent.action.SEND"

    /**
     * Decide que campo del intent lleva la imagen.
     *
     * EDIT / VIEW / ATTACH_DATA la traen en `data`; SEND en el extra `EXTRA_STREAM`.
     * Un tipo que no sea de imagen se rechaza; un tipo ausente se acepta en las
     * acciones basadas en `data`, porque algunos gestores de archivos no lo ponen.
     */
    fun sourceOf(action: String?, type: String?): ImageSource = when (action) {
        ACTION_EDIT, ACTION_VIEW, ACTION_ATTACH_DATA ->
            if (type == null || isImage(type)) ImageSource.DATA else ImageSource.NONE
        ACTION_SEND ->
            if (isImage(type)) ImageSource.STREAM else ImageSource.NONE
        else -> ImageSource.NONE
    }

    fun isImage(type: String?): Boolean =
        type != null && type.startsWith("image/")
}

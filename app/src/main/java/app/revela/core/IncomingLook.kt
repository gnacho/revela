package app.revela.core

/**
 * Un estilo compartido desde otro movil, que llega como texto (#68).
 *
 * Separado de android.content.Intent para poder probarlo sin dispositivo, igual que
 * [IncomingImage].
 */
object IncomingLook {

    /**
     * El texto del estilo que trae el intent, o null si no trae ninguno.
     *
     * Solo SEND de texto: una imagen compartida va por el otro camino. El texto no se
     * valida aqui, que de eso ya se encarga [LookCodec]; lo que se mira es que al menos
     * lleve la marca, para no abrir el dialogo de importar cada vez que alguien comparte
     * un enlace cualquiera con esta app.
     */
    fun textOf(action: String?, type: String?, extra: String?): String? {
        if (action != IncomingImage.ACTION_SEND) return null
        if (type == null || !type.startsWith("text/")) return null
        val text = extra?.trim().orEmpty()
        if (text.isEmpty()) return null
        return if (Regex("REVELA\\d+:", RegexOption.IGNORE_CASE).containsMatchIn(text)) text else null
    }
}

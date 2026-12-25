package app.revela.core

/**
 * Herramientas cuyo trazo en curso se ve en la foto segun se pinta (#455): Pincel y la
 * mascara de capa. Sanacion no entra: cura al levantar el dedo (#421), y curar a cada punto
 * seria buscar parches sin parar con el dedo encima.
 */
object LiveStroke {
    /** "mask" es el id de la herramienta de mascara, que no es una capa y no esta en [Tool]. */
    private val TOOLS = setOf(Tool.BRUSH, "mask")

    fun previews(toolId: String?): Boolean = toolId in TOOLS
}

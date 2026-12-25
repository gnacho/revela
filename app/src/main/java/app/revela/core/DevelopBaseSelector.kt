package app.revela.core

/**
 * Que base usa la foto: la de siempre, el revelado neutro o el de una capa Develop (#429).
 *
 * Regla unica, compartida por preview, miniaturas y exportacion para que las tres cuenten lo
 * mismo. Los dos datos de entrada son si la pila visible lleva una capa Develop y si el
 * fichero es un raw que solo se abre por el camino de revelado (sin previa usable).
 *
 * Vive en el nucleo, sin tipos de Android, para poder fijar los tres resultados con un test.
 */
enum class DevelopBaseChoice { TODAY, NEUTRAL, DEVELOPED }

object DevelopBaseSelector {

    /**
     * [hasDevelop] es "la pila visible lleva una capa Develop". [previewlessRaw] es "el
     * fichero no tiene previa usable y se abrio por el revelado".
     */
    fun choose(hasDevelop: Boolean, previewlessRaw: Boolean): DevelopBaseChoice = when {
        hasDevelop -> DevelopBaseChoice.DEVELOPED
        previewlessRaw -> DevelopBaseChoice.NEUTRAL
        else -> DevelopBaseChoice.TODAY
    }

    /**
     * La capa Develop que manda en la base: la del paso en curso, si no la comprometida
     * visible, y con la herramienta abierta, el neutro si no hay ninguna (#435).
     */
    fun visibleDevelop(working: Edit.Develop?, committed: Edit.Develop?, toolOpen: Boolean): Edit.Develop? =
        working ?: committed ?: if (toolOpen) Edit.Develop() else null
}

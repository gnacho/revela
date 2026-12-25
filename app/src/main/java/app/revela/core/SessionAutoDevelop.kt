package app.revela.core

/**
 * Cuando abrir Revelar solo al abrir un raw (#429): si no hay sesion, o si la que hay esta
 * vacia (ni capas ni encuadre). Una sesion vacia sale, por ejemplo, de abrir la foto y
 * deshacerlo todo, y ahi no hay nada que proteger. Con cualquier edicion guardada se respeta
 * lo que el usuario dejo y no se abre nada.
 */
object SessionAutoDevelop {
    fun opens(edits: List<Edit>?, geometry: GeometryModel?): Boolean =
        edits.isNullOrEmpty() && (geometry == null || geometry == GeometryModel())
}

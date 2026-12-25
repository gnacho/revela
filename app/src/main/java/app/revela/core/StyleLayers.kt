package app.revela.core

/**
 * Que se lleva un estilo personal, y que se queda en la foto (#192).
 *
 * Un estilo existe para ir a OTRAS fotos: el dialogo lo llama "los ajustes actuales como un
 * estilo reutilizable". Pero se guardaba la pila entera, y hay capas cuyo significado es una
 * posicion sobre LA foto en la que se pintaron. En otra foto esas coordenadas siguen
 * queriendo decir algo, solo que no lo que nadie pidio.
 *
 * Medido: un estilo cuya receta era un solo trazo de curado, aplicado a una foto plana con un
 * disco negro, dejo la foto en **cero pixeles oscuros** (antes 3087, centrados en 0.349 /
 * 0.399). El curado clona lo que tiene al lado, el trazo cayo donde estaba el disco y el
 * disco desaparecio. Un estilo guardado para reutilizar AJUSTES borro parte de la foto.
 *
 * Y los looks que se comparten por QR llevan el mismo `editsJson`, asi que el de otra persona
 * podia traer sus trazos y frotar un trozo de tu foto.
 *
 * La app ya resolvio esta misma pregunta una vez, en #172: la capa de Retrato de un look
 * alisaba un ovalo en medio del encuadre hubiera cara ahi o no, y lo que se arreglo fue que
 * una receta dejara de traer escritas las posiciones de otra foto. El curado y el pincel son
 * lo mismo con los dientes mas afilados, porque cambian pixeles en vez de suavizarlos.
 *
 * Lo que se queda dentro: texto, Expand y Doble exposicion. Ahi la geometria puede ser justo
 * lo que el usuario quiere repetir (una marca de agua en la misma esquina, por ejemplo).
 */
object StyleLayers {

    /**
     * Capas cuyo valor es una posicion sobre la foto en la que se pintaron.
     *
     * Curado y pincel pintan, asi que destruyen. El selectivo y la pose de cabeza no
     * destruyen, pero aclaran, oscurecen o deforman un sitio concreto que en la foto nueva
     * es un sitio cualquiera, y la pose ademas tira de unos ojos y una boca que son los de
     * otra cara.
     */
    val POSITION_BOUND = setOf(Tool.HEAL, Tool.BRUSH, Tool.SELECTIVE, Tool.HEAD_POSE)

    /**
     * Si el id de una capa es de las que no viajan.
     *
     * Mira tambien el prefijo porque el pincel no usa su id a secas: apila un edit por
     * parametro y su `toolId` es `brush:exposure`, `brush:saturation`... Comparando por
     * igualdad, el pincel seguia colandose en los estilos, que es justo la capa que PINTA.
     * Lo cazo el test al primer intento.
     */
    fun isPositionBound(toolId: String): Boolean =
        POSITION_BOUND.any { toolId == it || toolId.startsWith("$it:") }

    /** La parte de una pila que vale en cualquier foto. */
    fun reusable(edits: List<Edit>): List<Edit> =
        edits.filterNot { isPositionBound(it.toolId) || it is Edit.Develop }

    /**
     * Lo mismo sobre el JSON que se guarda en un estilo, que es como viaja.
     *
     * Las mascaras se van TODAS, no solo las de las capas que se filtran: una mascara es un
     * pincel que recorta su capa a una zona, o sea posicion pura. Dejarla haria que el estilo
     * aplicara su exposicion a un trozo cualquiera de la foto nueva, que es el mismo problema
     * que el del punto selectivo, sin el consuelo de verse.
     *
     * Un texto que no se puede leer se devuelve tal cual: no hay nada que filtrar y no es
     * aqui donde se decide que un estilo esta roto.
     */
    fun reusableJson(editsJson: String): String {
        val stack = runCatching { EditStack.fromJson(editsJson) }.getOrNull() ?: return editsJson
        return EditStack.editsJson(reusable(stack.edits))
    }

    /** Si una pila lleva alguna capa que un estilo no se puede llevar. */
    fun hasPositionBound(edits: List<Edit>): Boolean = edits.any { isPositionBound(it.toolId) }

    /**
     * La parte de una pila que puede cruzar a OTRO movil, o sea viajar en un codigo (#196).
     *
     * Es [reusable] menos la doble exposicion, que apunta a una foto de la galeria de quien
     * comparte. El uri que guarda la app lo da el selector de fotos y es un id del MediaStore
     * del remitente mas un permiso concedido a SU instalacion:
     *
     *     content://media/picker/0/com.android.providers.media.photopicker/media/914
     *
     * Ninguna de las dos cosas cruza. Medido: un codigo con una doble exposicion llegaba con
     * el uri intacto, y al aplicarlo saltaba el aviso "la 2a foto ya no esta" y quedaba una
     * capa que no pinta nada y que el editor sigue ofreciendo enmascarar, ocultar y borrar.
     * Eso es exactamente lo que arreglo #126; lo que pasa es que `EditStack.fromState` solo
     * tira el `DoubleExpo` con el uri NULO, y aqui el uri existe, solo que no se resuelve.
     *
     * En el movil de uno la capa se queda: ahi el uri resuelve, y reutilizar la misma segunda
     * foto (una textura, un grano escaneado) es justo para lo que alguien guarda un estilo.
     */
    fun shareable(edits: List<Edit>): List<Edit> = reusable(edits).filterNot { it is Edit.DoubleExpo }
}

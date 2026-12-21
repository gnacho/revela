package app.revela.render

import app.revela.core.Edit

/**
 * Las segundas fotos que les tocan a las miniaturas del carrusel de estilos (#198).
 *
 * La tira se repinta con cada cambio de la pila, asi que cada edicion volveria a abrir las
 * mismas fotos: esto las abre UNA vez por uri distinto. Guarda tambien el fallo, como nulo,
 * porque un estilo cuya segunda foto ya no esta reintentaria la lectura para siempre.
 *
 * Quien decide que foto le toca a una pila es [Edit.DoubleExpo.uriIn], el mismo criterio que
 * usa el editor: asi la miniatura ensena lo que va a pasar al tocarla. Antes el carrusel
 * pasaba un nulo y la miniatura de un estilo que era solo una mezcla salia casi igual que la
 * foto sin tocar, mientras la tarjeta de la biblioteca si la pintaba.
 *
 * El cargador se inyecta porque abrir fotos es cosa de Android y la cuenta de aperturas, que
 * es lo unico delicado de aqui, se tiene que poder medir.
 */
class StyleOverlays(private val load: suspend (String) -> BaseImage?) {

    private val cache = mutableMapOf<String, BaseImage?>()

    /** Aperturas de verdad, las que no salieron de la cache. Para medir, no para decidir. */
    var opened: Int = 0
        private set

    suspend fun forEdits(edits: List<Edit>): BaseImage? {
        val uri = Edit.DoubleExpo.uriIn(edits) ?: return null
        if (cache.containsKey(uri)) return cache[uri]
        opened++
        val loaded = load(uri)
        cache[uri] = loaded
        return loaded
    }
}

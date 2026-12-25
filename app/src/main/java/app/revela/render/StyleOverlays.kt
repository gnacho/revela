package app.revela.render

import app.revela.core.Edit

/**
 * Las segundas fotos que les tocan a las miniaturas del carrusel de estilos (#198, #416).
 *
 * La tira se repinta con cada cambio de la pila, asi que cada edicion volveria a abrir las
 * mismas fotos: esto las abre UNA vez por uri distinto. Guarda tambien el fallo, como nulo,
 * porque un estilo cuya segunda foto ya no esta reintentaria la lectura para siempre.
 *
 * Quien decide que fotos le tocan a una pila es [Edit.DoubleExpo.neededUris], el mismo
 * criterio que usa el editor: asi la miniatura ensena lo que va a pasar al tocarla. Antes el
 * carrusel pasaba un nulo y la miniatura de un estilo que era solo una mezcla salia casi
 * igual que la foto sin tocar, mientras la tarjeta de la biblioteca si la pintaba.
 *
 * El cargador se inyecta porque abrir fotos es cosa de Android y la cuenta de aperturas, que
 * es lo unico delicado de aqui, se tiene que poder medir.
 */
class StyleOverlays(private val load: suspend (String) -> BaseImage?) {

    private val cache = mutableMapOf<String, BaseImage?>()

    /** Aperturas de verdad, las que no salieron de la cache. Para medir, no para decidir. */
    var opened: Int = 0
        private set

    suspend fun forEdits(edits: List<Edit>): Map<String, BaseImage> {
        val uris = Edit.DoubleExpo.neededUris(edits)
        for (uri in uris) {
            if (cache.containsKey(uri)) continue
            opened++
            cache[uri] = load(uri)
        }
        // Solo las que de verdad se pudieron abrir; el fallo se recuerda para no reintentar.
        return buildMap { for (uri in uris) cache[uri]?.let { put(uri, it) } }
    }
}

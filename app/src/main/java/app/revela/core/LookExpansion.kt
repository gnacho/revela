package app.revela.core

/**
 * Convierte cada [Edit.Look] de la pila en el look mas sus capas de efecto (#159).
 *
 * Los looks de fabrica eran cuatro numeros: exposicion, contraste, saturacion y
 * temperatura. Con eso se puede hacer "mas calido" y "mas contrastado", y se acaba ahi: no
 * hay forma de dar estructura, resplandor, vineta ni grano, que es de lo que esta hecho un
 * estilo de verdad.
 *
 * El look sigue siendo un identificador en la pila, y eso no cambia: lo que se guarda, lo
 * que viaja por QR y lo que se ve en "Ver ediciones" es una sola capa con su nombre. Lo que
 * cambia es que al pintar, justo detras de esa capa, se cuelan las de su receta.
 *
 * El [Edit.Look] se queda en la lista: sus cuatro deltas los sigue resolviendo
 * [EffectiveAdjustments], que los SUMA a los ajustes que ya hubiera en vez de pisarlos.
 */
object LookExpansion {

    /**
     * Devuelve la lista con las capas de cada look metidas detras de el.
     *
     * Si ningun look de la lista tiene capas, se devuelve la MISMA lista, sin copiarla: es
     * el caso de las siete recetas de siempre y de cualquier pila sin looks, o sea casi
     * todas las pasadas de render.
     */
    fun expand(edits: List<Edit>): List<Edit> {
        if (edits.none { it is Edit.Look && Look.byId(it.id).layers.isNotEmpty() }) return edits
        val out = ArrayList<Edit>(edits.size + 4)
        for (e in edits) {
            out.add(e)
            if (e is Edit.Look) out.addAll(Look.byId(e.id).layers)
        }
        return out
    }
}

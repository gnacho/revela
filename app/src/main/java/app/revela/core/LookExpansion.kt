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
     *
     * [face] es la cara que haya encontrado el detector en ESTA foto. Las capas de Retrato
     * de una receta no pueden traerla escrita, porque un look es un identificador y esto es
     * una funcion pura que no sabe que foto se esta pintando: sin ella, el look de Retrato
     * alisaba un ovalo en el centro del encuadre hubiera cara ahi o no (#172). Null o una
     * cara con `found = false` dejan el ovalo de fabrica, que es lo que habia.
     *
     * Y se re-ancla TAMBIEN la capa de Retrato que este suelta en la pila (#194), no solo
     * las que salen de un look. En la foto en la que se pinto da igual, porque lleva escrita
     * esa misma cara. Pero una capa de Retrato viaja en un estilo personal, y entonces llega
     * con `faceX`/`faceY` de la foto de OTRO. Medido: un estilo anclado en 0.75/0.25 sobre
     * una foto cuya cara esta en 0.142/0.263 dejo el foco centrado en 0.747/0.263 y la cara
     * de la persona a 0.317 de su brillo, de lo mas oscuro del encuadre, mientras alisaba e
     * iluminaba un trozo vacio de fondo.
     *
     * Re-anclar no pisa nada del usuario: `faceX`/`faceY`/`faceRadius` no se escriben desde
     * ningun sitio de la interfaz, el ovalo no se puede arrastrar y lo unico que los pone es
     * [withFace]. Asi que la posicion SIEMPRE ha sido "donde esta la cara", y aqui solo se
     * contesta la pregunta con la foto que se esta pintando de verdad.
     */
    fun expand(edits: List<Edit>, face: PortraitMath.Face? = null): List<Edit> {
        val hayRecetas = edits.any { it is Edit.Look && Look.byId(it.id).layers.isNotEmpty() }
        // Sin cara no hay nada que re-anclar: [withFace] devolveria la misma capa y copiar la
        // lista seria trabajo tirado en cada pasada de render.
        val hayRetrato = face != null && face.found && edits.any { it is Edit.Portrait }
        if (!hayRecetas && !hayRetrato) return edits
        val out = ArrayList<Edit>(edits.size + 4)
        for (e in edits) {
            out.add(if (e is Edit.Portrait) e.withFace(face) else e)
            if (e is Edit.Look) {
                for (capa in Look.byId(e.id).layers) {
                    // Solo las capas de Retrato dependen de la foto. El resto de una receta
                    // (estructura, resplandor, vineta, grano) se pinta igual en cualquiera.
                    out.add(if (capa is Edit.Portrait) capa.withFace(face) else capa)
                }
            }
        }
        return out
    }

    /**
     * Si para pintar esta pila hace falta buscar la cara (#172).
     *
     * La respuesta vive aqui y no en el Composable para poder fijarla con un test: de ella
     * depende que se arranque el detector, y un detector que no arranca no se nota hasta que
     * alguien mira el alisado de cerca.
     *
     * Cuenta cualquier capa de Retrato, este suelta en la pila o dentro de la receta de un
     * look. La suelta entro en #194: la escribe la herramienta con la cara de ESTA foto, si,
     * pero tambien llega dentro de un estilo personal con la cara de otra, y sin arrancar el
     * detector [expand] no tiene con que re-anclarla. El detector mira una previa reducida
     * (medido: 23-33 ms), y la miniatura lo necesita por lo mismo, para ensenar lo que de
     * verdad se va a aplicar.
     */
    fun needsFace(edits: List<Edit>): Boolean = edits.any { e ->
        e is Edit.Portrait || (e is Edit.Look && Look.byId(e.id).layers.any { it is Edit.Portrait })
    }
}

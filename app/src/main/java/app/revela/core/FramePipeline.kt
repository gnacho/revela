package app.revela.core

/** 2a capa de doble exposicion en sus dimensiones originales (la transformacion la aplica el pase). */
data class OverlayFrame(val pixels: IntArray, val w: Int, val h: Int)

/**
 * Pipeline de render del marco (espacio de imagen girada, ANTES del recorte),
 * compartido por preview y export para que el resultado sea identico.
 *
 * Las capas se aplican EN EL ORDEN DE LA PILA: cada una lee la salida de la anterior.
 * Por eso subir la saturacion despues de pasar a blanco y negro no hace nada, y hacerlo
 * antes si: es el mismo comportamiento que tendria revelando por capas a mano.
 *
 * Los ajustes de color global CONSECUTIVOS se pliegan en una sola pasada de LUT (son
 * conmutativos entre si y asi se evita acumular redondeo de 8 bits en cada paso). Una
 * pila que solo lleve color produce exactamente el mismo resultado que antes de #8.
 *
 * Cada capa puede llevar su MASCARA (#21): se aplica sobre una copia y se mezcla con lo
 * que habia segun la densidad pintada. Una capa de color con mascara no se puede plegar
 * con sus vecinas, asi que corta la pasada y va por su cuenta.
 *
 * El recorte y el enderezado fino se aplican fuera. El texto y el marco tambien, salvo los
 * que van en su sitio de la pila (#420), que se pintan aqui con el [OverlayPainter].
 */
object FramePipeline {

    /** Herramientas que solo mueven los valores de color y se pueden plegar entre si. */
    fun isGlobalColour(e: Edit): Boolean = when (e) {
        is Edit.Exposure, is Edit.Contrast, is Edit.Saturation, is Edit.WhiteBalance,
        is Edit.Highlights, is Edit.Shadows, is Edit.Ambiance,
        is Edit.Curves, is Edit.TonalContrast, is Edit.Look -> true
        else -> false
    }

    /**
     * Capas que admiten mascara: las que pinta este pase. Geometria, texto y marco se
     * aplican fuera y cambian el tamano del lienzo, asi que una mascara del marco no
     * tendria donde encajar.
     */
    /**
     * Capas que dependen del ENCUADRE: tienen un centro o un tamano propio, asi que les
     * importa que trozo del lienzo va a sobrevivir al recorte (#130, #137). Sirve para no
     * rehacer la vista previa al mover el recorte cuando no hay ninguna en la pila.
     */
    fun isWindowSensitive(e: Edit): Boolean = when (e) {
        is Edit.Vignette, is Edit.Vintage, is Edit.Retrolux, is Edit.LensBlur,
        is Edit.Frame, is Edit.TextOverlay,
        // La 2a foto se ajusta al encuadre y su centro, su escala y su giro se miden ahi
        // (#282), asi que mover el recorte la mueve y hay que rehacer la previa.
        is Edit.DoubleExpo -> true
        else -> false
    }

    fun isMaskable(e: Edit): Boolean = when (e) {
        is Edit.Perspective, is Edit.Expand, is Edit.TextOverlay, is Edit.Frame, is Edit.HeadPose,
        is Edit.Develop -> false
        else -> true
    }

    fun apply(
        pixels: IntArray,
        w: Int,
        h: Int,
        stack: EditStack,
        edits: List<Edit> = stack.edits,
        identity: Boolean = false,
        // Segundas fotos de doble exposicion por uri de capa (#416). Cada capa mezcla la
        // suya, asi que el pase las recibe por uri en vez de una sola para toda la pila.
        overlays: Map<String, OverlayFrame> = emptyMap(),
        masks: Map<String, LayerMask> = stack.layerMasks,
        // Trozo del lienzo que sobrevive al recorte; los pases con tamano o centro propio
        // se miden contra el, no contra el lienzo entero (#130, #137). Null = el lienzo.
        window: FrameWindow? = null,
        // La cara que encontro el detector en esta foto, para las capas de Retrato que
        // traigan los looks (#172). Null = el ovalo de fabrica en el centro del encuadre.
        face: PortraitMath.Face? = null,
        // Cuartos de vuelta que el renderizador ya ha horneado en el lienzo, contados desde
        // la imagen en la que se midieron las caras (#176). Las caras llegan en fracciones
        // de esa imagen, asi que sin esto un cuarto de vuelta dejaba el alisado y el foco a
        // medio ancho de donde estaba la cara. Cero = el lienzo es el que vio el detector.
        quarterTurns: Int = 0,
        // Grados de enderezado que el renderizador ya ha horneado DESPUES de los cuartos,
        // recorte al rectangulo inscrito incluido (#179). Misma historia que [quarterTurns]:
        // sin esto, a 20 grados el foco caia cerca de un sexto del alto por debajo de la
        // cara. Cero = el lienzo no se ha enderezado.
        straightenDeg: Float = 0f,
        // El espejo que el renderizador hornea ENTRE los cuartos y el enderezado (#302).
        // Sin esto, voltear la foto dejaba el alisado y el foco al otro lado de ella.
        mirror: Boolean = false,
        // El recorte, para poder volver a medir [window] cuando Expand cambia el lienzo a
        // mitad de la pila (#275). Sin el, la ventana se queda como llego, que es lo que
        // hacia antes: bueno para los tests que pasan la ventana a mano y para las pilas
        // sin Expand, que son casi todas.
        geometry: GeometryModel? = null,
        // Quien pinta el texto y el marco que van en su sitio de la pila (#420). Null = no
        // se pintan aqui, que es lo que necesitan los tests de JVM sin Canvas. Los que van
        // encima de todo no pasan nunca por aqui: los pone TextCompositor al final.
        overlayPainter: OverlayPainter? = null
    ): Triple<IntArray, Int, Int> {
        // El lienzo deja de ser fijo: Expand lo agranda EN SU SITIO de la pila (#275), asi
        // que a partir de ahi los pases corren sobre el lienzo nuevo y quien llama recibe el
        // que de verdad ha salido.
        @Suppress("NAME_SHADOWING") var pixels = pixels
        @Suppress("NAME_SHADOWING") var w = w
        @Suppress("NAME_SHADOWING") var h = h
        @Suppress("NAME_SHADOWING") var window = window
        if (identity) return Triple(pixels, w, h)

        val giro = ((quarterTurns % 4) + 4) % 4
        // Lo que median de ancho y alto cuando se midieron las caras, que es a lo que se
        // refieren sus fracciones.
        val caraW = if (giro % 2 == 0) w else h
        val caraH = if (giro % 2 == 0) h else w

        // Donde ha quedado el lienzo original dentro del que se esta pintando ahora. Mientras
        // no haya pasado ningun Expand es el lienzo entero, y todo lo que mira esto se queda
        // exactamente como estaba.
        var margenX = 0
        var margenY = 0
        var lienzoW = w
        var lienzoH = h

        // Un look es un identificador en la pila; sus capas de efecto se cuelan aqui, al
        // pintar, y no en la pila del usuario (#159). Se expande CAPA A CAPA para que la
        // mascara siga al id de la capa de entrada y no a su herramienta (#409): la primera
        // capa de cada expansion conserva la mascara de la de entrada, las de receta no.
        val ids = stack.layerIds
        val expandedEdits = ArrayList<Edit>(edits.size + 4)
        val expandedMasks = ArrayList<LayerMask?>(edits.size + 4)
        for ((i, entrada) in edits.withIndex()) {
            val mask = masks[ids.getOrNull(i)]
            LookExpansion.expand(listOf(entrada), face).forEachIndexed { j, e ->
                expandedEdits.add(e)
                expandedMasks.add(if (j == 0) mask else null)
            }
        }

        val colourRun = ArrayList<Edit>(4)
        val colourTools = HashSet<String>()

        fun flushColour() {
            if (colourRun.isEmpty()) return
            val adj = EffectiveAdjustments.fromEdits(colourRun)
            ColorMath.applyInPlace(
                pixels, ColorMath.buildLuts(adj), adj.saturation, adj.ambiance,
                CurveMath.lutOrNull(adj.curveLuma)
            )
            colourRun.clear()
            colourTools.clear()
        }

        for ((k, e) in expandedEdits.withIndex()) {
            // Texto y marco en su sitio (#420): el color pendiente se vuelca antes, porque
            // lo que va delante de la capa no le afecta y lo que va detras si. Sin mascara,
            // igual que cuando van encima de todo: no son capas que admitan una.
            if (OverlayOrder.isPositional(e)) {
                flushColour()
                overlayPainter?.paint(pixels, w, h, e, window ?: FrameWindow.whole(w, h))
                continue
            }

            val density = MaskMath.density(expandedMasks[k], w, h, window)

            if (isGlobalColour(e) && density == null) {
                // Una herramienta repetida dentro de la pasada no se pliega con "la ultima
                // gana": se vuelca antes y se aplica encima, capa a capa (#409).
                if (colourTools.contains(e.toolId)) flushColour()
                colourRun.add(e)
                colourTools.add(e.toolId)
                continue
            }
            // Lo que viene no se puede plegar con el color pendiente: o no es color, o
            // lleva su propia mascara y necesita una pasada para ella sola.
            flushColour()

            // Con mascara hay que guardar como estaba el marco para poder mezclar despues.
            val before = if (density != null) pixels.copyOf() else null

            if (isGlobalColour(e)) {
                val adj = EffectiveAdjustments.fromEdits(listOf(e))
                ColorMath.applyInPlace(
                pixels, ColorMath.buildLuts(adj), adj.saturation, adj.ambiance,
                CurveMath.lutOrNull(adj.curveLuma)
            )
                if (before != null && density != null) MaskMath.blendInPlace(pixels, before, density)
                continue
            }

            when (e) {
                is Edit.Heal ->
                    if (e.strokes.isNotEmpty()) {
                        HealMath.inpaint(pixels, HealMath.buildMask(e.strokes, w, h, window), w, h)
                    }

                is Edit.DoubleExpo -> {
                    val overlay = overlays[e.uri]
                    if (overlay != null) {
                        FrameMath.applyDoubleExpo(
                            pixels, overlay.pixels, overlay.w, overlay.h, w, h,
                            e.blend, e.opacity, e.scale, e.rotationDeg, e.offsetX, e.offsetY,
                            window
                        )
                    }
                }

                is Edit.Bnw -> applyBnw(pixels, e.filter, e.brightness, e.contrast, e.grain, w, h)
                is Edit.Develop -> FrameMath.applyDetails(pixels, w, h, e.structure, 0f)
                is Edit.Details -> FrameMath.applyDetails(pixels, w, h, e.structure, e.sharpening)
                is Edit.Drama -> FrameMath.applyDrama(pixels, w, h, e.strength, e.saturation, e.style)
                is Edit.Portrait -> FrameMath.applyPortrait(
                    // La cara se gira AQUI, al usarla, y no al expandir el look: asi da
                    // igual si viene del detector por la via del look o si la lleva escrita
                    // el edit de la herramienta, que tampoco sabe de giros porque lo que se
                    // guarda son fracciones de la foto tal cual se abrio (#176).
                    //
                    // En el mismo orden en que el renderizador hornea el lienzo: primero los
                    // cuartos de vuelta y despues el enderezado, que ademas recorta (#179).
                    pixels, w, h, e.strength, e.smoothing, e.eyes, e.spotlight,
                    e.face.turned(giro, caraW, caraH)
                        .let { if (mirror) it.mirrored() else it }
                        .straightened(straightenDeg, lienzoW, lienzoH)
                        // Y por ultimo el margen que haya anadido un Expand ANTERIOR a esta
                        // capa en la pila: si el Expand va despues, aqui todavia no hay
                        // margen y esto no hace nada (#275).
                        .expanded(margenX, margenY, lienzoW, lienzoH, w, h),
                    e.style,
                    e.skinTone
                )
                is Edit.Noir -> FrameMath.applyNoir(
                    pixels, w, h, e.strength, e.brightness, e.wash, e.grain, e.style
                )
                is Edit.Grunge -> FrameMath.applyGrunge(
                    pixels, w, h, e.strength, e.brightness, e.contrast,
                    e.texture, e.blur, e.seed, e.style, saturation = e.saturation,
                    styleNumber = e.styleNumber
                )
                is Edit.Retrolux -> FrameMath.applyRetrolux(
                    pixels, w, h, e.strength, e.brightness, e.saturation,
                    e.scratches, e.leaks, e.seed, e.style, window, contrast = e.contrast
                )
                is Edit.GrainyFilm ->
                    FrameMath.applyGrainyFilm(pixels, w, h, e.strength, e.grain, e.style, e.grainAlone)
                is Edit.Vintage -> FrameMath.applyVintage(
                    pixels, w, h, e.strength, e.brightness, e.saturation,
                    e.vignette, e.centerX, e.centerY, e.style, window, e.vignetteBlur
                )
                is Edit.Hdr -> FrameMath.applyHdr(
                    pixels, w, h, e.strength, e.brightness, e.saturation, e.smoothing, e.style
                )
                is Edit.Glow -> FrameMath.applyGlow(
                    pixels, w, h, e.strength, e.saturation, e.warmth, e.style
                )
                is Edit.LensBlur -> FrameMath.applyLensBlur(
                    pixels, w, h, e.strength, e.shape, e.centerX, e.centerY,
                    e.radius, e.transition, e.angleDeg, e.vignette, window, e.highlightShape
                )
                is Edit.Selective -> FrameMath.applySelective(pixels, w, h, e.points)
                is Edit.Vignette -> FrameMath.applyVignette(
                    pixels, w, h, e.strength, e.inner, e.centerX, e.centerY, window, e.size
                )
                is Edit.Grain -> FrameMath.applyGrain(pixels, w, h, e.strength, e.size, e.colour)

                // Hay un edit de pincel por parametro (toolId = "brush:$param"), asi que la
                // pila puede tener varios a la vez y todos cuentan.
                is Edit.Brush ->
                    if (!BrushStrokes.isEmpty(e)) {
                        BrushMath.applyValue(
                            pixels, w, h, e.param,
                            BrushMath.buildValue(BrushStrokes.dabs(e), w, h, window)
                        )
                    }

                // Los warps van en SU SITIO de la pila (#273). Sacados al final arrastraban
                // todo lo que se hubiera pintado despues de ellos: el trazo se guardaba bien,
                // pero el efecto salia desplazado de donde se habia pintado. Solo hay uno de
                // cada en la pila: [EditStack.apply] reemplaza por `toolId`.
                is Edit.HeadPose -> HeadPoseMath.warp(pixels, w, h, e).copyInto(pixels)

                is Edit.Perspective ->
                    if (!e.corners.isIdentity()) {
                        PerspectiveMath.warp(
                            pixels, w, h, e.corners, e.fill, SmartFill.blends(e.fillVersion)
                        ).copyInto(pixels)
                    }

                // Expand agranda el lienzo, y lo hace AQUI, en su sitio de la pila (#275).
                // Sacado al final arrastraba todo lo pintado despues de el, igual que los
                // otros dos warps (#273), y ademas no dejaba pintar en el margen que anade:
                // el trazo se guarda en fracciones de lo que se ve en pantalla, que es el
                // lienzo ya expandido, y se aplicaba sobre el de antes de expandir.
                //
                // Desde aqui, todo lo que venga detras corre sobre el lienzo nuevo, que es
                // justo lo que hace que pintar en el margen funcione sin tocar nada mas.
                is Edit.Expand ->
                    if (!e.edges.isEmpty()) {
                        val r = ExpandMath.expand(
                            pixels, w, h, e.edges, e.fillMode, SmartFill.blends(e.fillVersion)
                        )
                        val antesW = w
                        val antesH = h
                        pixels = r.first
                        w = r.second
                        h = r.third
                        // El lienzo viejo queda dentro del nuevo, corrido por el margen de
                        // la izquierda y el de arriba. Lo que mida en fracciones del lienzo
                        // de antes (la cara, de momento) se remapea con esto.
                        margenX += ((w - antesW) * e.edges.left /
                            (e.edges.left + e.edges.right).coerceAtLeast(1e-6f)).toInt()
                        margenY += ((h - antesH) * e.edges.top /
                            (e.edges.top + e.edges.bottom).coerceAtLeast(1e-6f)).toInt()
                        // El recorte son fracciones del lienzo, asi que al cambiar el lienzo
                        // cambia la ventana: sin esto la vineta y el marco se siguen midiendo
                        // contra el de antes y salen descentrados respecto al texto, que ya se
                        // media contra el de despues.
                        if (geometry != null) window = FrameWindow.of(geometry, w, h)
                    }

                // El texto y el marco de sesiones viejas no son del pase de marco: los pone
                // TextCompositor despues, cuando el lienzo ya no va a cambiar mas. Los que van
                // en su sitio ya se han pintado arriba.
                else -> {}
            }

            if (before != null && density != null) MaskMath.blendInPlace(pixels, before, density)
        }
        flushColour()
        return Triple(pixels, w, h)
    }
}

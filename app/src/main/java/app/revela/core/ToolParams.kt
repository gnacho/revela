package app.revela.core

/**
 * Que parametros tiene cada capa, en que orden y entre que topes (#318).
 *
 * Es lo que necesita el gesto de [ParamSwipe] para funcionar en cualquier herramienta sin
 * saber de cual se trata: la lista que el panel ya ensena, con el valor que cada uno tiene
 * ahora mismo y una funcion que devuelve la capa con ese parametro cambiado.
 *
 * ## Por que viene atado a una capa concreta
 *
 * Porque asi no hay un solo casteo. Una especificacion suelta tendria que decir "coge el
 * `strength` de un `Edit`" y comprobar en tiempo de ejecucion que ese `Edit` es un
 * `Edit.Glow`. Atada a la instancia, el `when` ya ha resuelto el tipo y el compilador
 * comprueba todo lo demas.
 *
 * ## El pacto con el panel
 *
 * El orden es el del panel, de arriba abajo, porque el gesto vertical recorre la misma
 * lista que se ve. Y los topes son los MISMOS que los del deslizador: si el dedo pudiera
 * dejar un valor que el deslizador no sabe ensenar, el panel diria un numero y la foto
 * ensenaria otro, que es el defecto de #156. [ToolParamsTest] comprueba por reflexion que no
 * se queda ningun campo `Float` fuera sin estar en la lista de exclusiones.
 */
object ToolParams {

    /**
     * Un parametro de la capa que se esta tocando.
     *
     * [id] es estable y viaja a la interfaz solo para elegir la etiqueta; el nucleo no sabe
     * de textos ni de idiomas.
     */
    data class Bound<out T>(
        val id: String,
        val min: Float,
        val max: Float,
        val value: Float,
        val with: (Float) -> T
    )

    // Los ids de los parametros. Estan aqui y no sueltos por el codigo para que la interfaz
    // y el nucleo no puedan dejar de coincidir por una errata.
    const val INTENSITY = "intensity"
    const val EXPOSURE = "exposure"
    const val BRIGHTNESS = "brightness"
    const val CONTRAST = "contrast"
    const val SATURATION = "saturation"
    const val WARMTH = "warmth"
    const val SMOOTHING = "smoothing"
    const val WASH = "wash"
    const val GRAIN = "grain"
    const val GRAIN_SIZE = "grainSize"
    const val TEXTURE = "texture"
    const val BLUR = "blur"
    const val SCRATCHES = "scratches"
    const val LEAKS = "leaks"
    const val VIGNETTE = "vignette"
    const val STRUCTURE = "structure"
    const val SHARPENING = "sharpening"
    const val RADIUS = "radius"
    const val TRANSITION = "transition"
    const val ANGLE = "angle"
    const val EYES = "eyes"
    const val SPOTLIGHT = "spotlight"
    const val INNER = "inner"
    const val OUTER = "outer"
    const val SHADOWS = "shadows"
    const val MIDTONES = "midtones"
    const val HIGHLIGHTS = "highlights"
    const val SHADOW_PROTECT = "shadowProtect"
    const val HIGHLIGHT_PROTECT = "highlightProtect"
    const val TEMPERATURE = "temperature"
    const val TINT = "tint"
    const val THICKNESS = "thickness"

    /** El grado del angulo del desenfoque lineal, que el panel ensena de 0 a 1. */
    const val ANGLE_SPAN_DEG = 180f

    /**
     * Los parametros de [edit], en el orden en el que los ensena su panel.
     *
     * Vacia para las capas que no se tocan con deslizadores: las geometricas, las de pintar,
     * el texto y el marco, que tienen su propio gesto o su propio panel de colores.
     */
    fun of(edit: Edit): List<Bound<Edit>> = when (edit) {
        is Edit.Develop -> listOf(
            Bound(EXPOSURE, -2f, 2f, edit.exposure) { edit.copy(exposure = it) },
            Bound(SHADOWS, -1f, 1f, edit.shadows) { edit.copy(shadows = it) },
            Bound(HIGHLIGHTS, -1f, 1f, edit.highlights) { edit.copy(highlights = it) },
            Bound(CONTRAST, -1f, 1f, edit.contrast) { edit.copy(contrast = it) },
            Bound(STRUCTURE, -1f, 1f, edit.structure) { edit.copy(structure = it) },
            Bound(TEMPERATURE, -1f, 1f, edit.temperature) { edit.copy(temperature = it) },
            Bound(TINT, -1f, 1f, edit.tint) { edit.copy(tint = it) }
        )

        is Edit.Portrait -> listOf(
            Bound(INTENSITY, 0f, 1f, edit.strength) { edit.copy(strength = it) },
            Bound(SMOOTHING, 0f, 1f, edit.smoothing) { edit.copy(smoothing = it) },
            Bound(EYES, 0f, 1f, edit.eyes) { edit.copy(eyes = it) },
            Bound(SPOTLIGHT, 0f, 1f, edit.spotlight) { edit.copy(spotlight = it) }
        )

        is Edit.Noir -> listOf(
            Bound(INTENSITY, 0f, 1f, edit.strength) { edit.copy(strength = it) },
            Bound(BRIGHTNESS, -1f, 1f, edit.brightness) { edit.copy(brightness = it) },
            Bound(WASH, 0f, 1f, edit.wash) { edit.copy(wash = it) },
            Bound(GRAIN, 0f, 1f, edit.grain) { edit.copy(grain = it) }
        )

        is Edit.Hdr -> listOf(
            Bound(INTENSITY, 0f, 1f, edit.strength) { edit.copy(strength = it) },
            Bound(BRIGHTNESS, -1f, 1f, edit.brightness) { edit.copy(brightness = it) },
            Bound(SATURATION, -1f, 1f, edit.saturation) { edit.copy(saturation = it) },
            Bound(SMOOTHING, 0f, 1f, edit.smoothing) { edit.copy(smoothing = it) }
        )

        is Edit.Glow -> listOf(
            Bound(INTENSITY, 0f, 1f, edit.strength) { edit.copy(strength = it) },
            Bound(SATURATION, -1f, 1f, edit.saturation) { edit.copy(saturation = it) },
            Bound(WARMTH, -1f, 1f, edit.warmth) { edit.copy(warmth = it) }
        )

        is Edit.Grain -> listOf(
            Bound(INTENSITY, 0f, 1f, edit.strength) { edit.copy(strength = it) },
            Bound(GRAIN_SIZE, 0f, 1f, edit.size) { edit.copy(size = it) }
        )

        // Una capa vieja se pasa al grano independiente al tocarla (#399), con su mismo render.
        is Edit.GrainyFilm -> edit.upgraded().let { e ->
            listOf(
                Bound(INTENSITY, 0f, 1f, e.strength) { e.copy(strength = it) },
                Bound(GRAIN, 0f, 1f, e.grain) { e.copy(grain = it) }
            )
        }

        is Edit.Drama -> listOf(
            Bound(INTENSITY, 0f, 1f, edit.strength) { edit.copy(strength = it) },
            Bound(SATURATION, -1f, 1f, edit.saturation) { edit.copy(saturation = it) }
        )

        is Edit.Vintage -> listOf(
            Bound(INTENSITY, 0f, 1f, edit.strength) { edit.copy(strength = it) },
            Bound(BRIGHTNESS, -1f, 1f, edit.brightness) { edit.copy(brightness = it) },
            Bound(SATURATION, -1f, 1f, edit.saturation) { edit.copy(saturation = it) },
            Bound(VIGNETTE, 0f, 1f, edit.vignette) { edit.copy(vignette = it) }
        )

        is Edit.Retrolux -> listOf(
            Bound(INTENSITY, 0f, 1f, edit.strength) { edit.copy(strength = it) },
            Bound(BRIGHTNESS, -1f, 1f, edit.brightness) { edit.copy(brightness = it) },
            Bound(SATURATION, -1f, 1f, edit.saturation) { edit.copy(saturation = it) },
            Bound(CONTRAST, -1f, 1f, edit.contrast) { edit.copy(contrast = it) },
            Bound(SCRATCHES, 0f, 1f, edit.scratches) { edit.copy(scratches = it) },
            Bound(LEAKS, 0f, 1f, edit.leaks) { edit.copy(leaks = it) }
        )

        is Edit.Grunge -> listOf(
            Bound(INTENSITY, 0f, 1f, edit.strength) { edit.copy(strength = it) },
            Bound(BRIGHTNESS, -1f, 1f, edit.brightness) { edit.copy(brightness = it) },
            Bound(CONTRAST, -1f, 1f, edit.contrast) { edit.copy(contrast = it) },
            Bound(TEXTURE, 0f, 1f, edit.texture) { edit.copy(texture = it) },
            Bound(SATURATION, -1f, 1f, edit.saturation) { edit.copy(saturation = it) },
            Bound(BLUR, 0f, 1f, edit.blur) { edit.copy(blur = it) }
        )

        is Edit.Bnw -> listOf(
            Bound(BRIGHTNESS, -1f, 1f, edit.brightness) { edit.copy(brightness = it) },
            Bound(CONTRAST, -1f, 1f, edit.contrast) { edit.copy(contrast = it) },
            Bound(GRAIN, 0f, 1f, edit.grain) { edit.copy(grain = it) }
        )

        is Edit.Details -> listOf(
            Bound(STRUCTURE, -1f, 1f, edit.structure) { edit.copy(structure = it) },
            Bound(SHARPENING, -1f, 1f, edit.sharpening) { edit.copy(sharpening = it) }
        )

        is Edit.LensBlur -> buildList {
            add(Bound(INTENSITY, 0f, 1f, edit.strength) { edit.copy(strength = it) })
            add(Bound(RADIUS, 0f, 1f, edit.radius) { edit.copy(radius = it) })
            add(Bound(TRANSITION, 0f, 1f, edit.transition) { edit.copy(transition = it) })
            // El angulo solo manda si la forma tiene orientacion: en un circulo girar no
            // hace nada, y por eso su deslizador tampoco aparece en el panel. El gesto tiene
            // que recorrer exactamente lo que se ve, asi que aqui se mira la MISMA
            // condicion; si cambia una, el test de paridad con el panel se cae.
            if (edit.shape != BlurShape.CIRCULAR) {
                add(
                    Bound(ANGLE, 0f, 1f, edit.angleDeg / ANGLE_SPAN_DEG) {
                        edit.copy(angleDeg = it * ANGLE_SPAN_DEG)
                    }
                )
            }
            add(Bound(VIGNETTE, 0f, 1f, edit.vignette) { edit.copy(vignette = it) })
        }

        is Edit.Vignette -> ofVignette(edit)

        // El marco tiene un solo parametro: el grosor. El gesto vertical no elige entre
        // nada (solo hay uno), asi que sirve para mover el grosor deslizando en horizontal,
        // en sincronia con su deslizador (#426).
        is Edit.Frame -> listOf(
            Bound(THICKNESS, 0.01f, 0.25f, edit.widthPct) { edit.copy(widthPct = it) }
        )

        else -> emptyList()
    }

    /**
     * Los parametros de la vineta, con su tipo exacto.
     *
     * La vineta se toca por su propio estado de trabajo y no por el comun, asi que quien la
     * escribe necesita un `Edit.Vignette` y no un `Edit` cualquiera. Devolverlo tipado
     * ahorra el unico casteo que habria en toda la interfaz, y [of] delega aqui para que no
     * haya dos listas que puedan separarse.
     */
    fun ofVignette(edit: Edit.Vignette): List<Bound<Edit.Vignette>> = listOf(
        // Brillo exterior como en Snapseed (#405): a la derecha aclara, a la izquierda
        // oscurece. Se guarda como `strength` = cuanto oscurece, que es lo que ya hay en las
        // sesiones, asi que lo que se ensena es su opuesto.
        Bound(OUTER, -1f, 1f, -edit.strength) { edit.copy(strength = -it) },
        Bound(INNER, -1f, 1f, edit.inner) { edit.copy(inner = it) }
    )

    /** Si el gesto de parametros tiene algo que hacer en esta herramienta. */
    fun hasParams(edit: Edit?): Boolean = edit != null && of(edit).isNotEmpty()

    /**
     * Los parametros del Contraste tonal, que no vive en una capa propia mientras se toca.
     *
     * Contraste tonal y Balance de blancos escriben en [ColorMath.Adjustments], el estado de
     * trabajo que comparte toda la parte de color, y solo se vuelcan a una capa al
     * confirmar. Por eso no pueden salir de [of]: ahi no hay ningun `Edit` todavia. El gesto
     * es el mismo, lo unico que cambia es sobre que escribe, y de eso se encarga el tipo.
     */
    fun ofTone(a: ColorMath.Adjustments): List<Bound<ColorMath.Adjustments>> = listOf(
        Bound(SHADOWS, -1f, 1f, a.tonalShadows) { a.copy(tonalShadows = it) },
        Bound(MIDTONES, -1f, 1f, a.tonalMidtones) { a.copy(tonalMidtones = it) },
        Bound(HIGHLIGHTS, -1f, 1f, a.tonalHighlights) { a.copy(tonalHighlights = it) },
        Bound(SHADOW_PROTECT, 0f, 1f, a.tonalShadowProtect) { a.copy(tonalShadowProtect = it) },
        Bound(HIGHLIGHT_PROTECT, 0f, 1f, a.tonalHighlightProtect) {
            a.copy(tonalHighlightProtect = it)
        }
    )

    /** Los dos parametros del Balance de blancos, en el orden del panel. */
    fun ofWhiteBalance(a: ColorMath.Adjustments): List<Bound<ColorMath.Adjustments>> = listOf(
        Bound(TEMPERATURE, -1f, 1f, a.temperature) { a.copy(temperature = it) },
        Bound(TINT, -1f, 1f, a.tint) { a.copy(tint = it) }
    )
}

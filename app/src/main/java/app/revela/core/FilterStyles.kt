package app.revela.core

/**
 * Estilos de los filtros de panel (#22).
 *
 * Los seis filtros nacieron como recetas de `Presets`: escribian edits que ya existian
 * a una sola intensidad, y el panel era un deslizador. Eso dejaba fuera lo que en
 * Snapseed distingue un estilo de otro, que no es la cantidad de efecto sino POR DONDE
 * se reparte: dos estilos de Drama con la misma fuerza mueven extremos distintos del
 * rango tonal, y ningun deslizador expone eso.
 */

/**
 * Estilos de Drama.
 *
 * Los dos primeros son el mismo gesto a dos durezas; los otros cuatro eligen que mitad
 * del rango tonal se lleva la luz. Las escalas estan referidas a la receta antigua
 * (contraste 0,35, saturacion -0,15, estructura 0,5), de modo que el estilo de fabrica
 * con todas a 1 reproduce exactamente el render anterior.
 */
object DramaStyle {
    const val DRAMA_1 = "drama1"
    const val DRAMA_2 = "drama2"
    const val BRIGHT_1 = "bright1"
    const val BRIGHT_2 = "bright2"
    const val DARK_1 = "dark1"
    const val DARK_2 = "dark2"

    /** El de fabrica reproduce el render de la receta anterior a #54. */
    const val DEFAULT = DRAMA_1

    val ids = listOf(DRAMA_1, DRAMA_2, BRIGHT_1, BRIGHT_2, DARK_1, DARK_2)

    /**
     * @param contrast escala del contraste de la receta.
     * @param structure escala de la estructura.
     * @param saturation escala de la bajada de saturacion propia del filtro.
     * @param exposure paradas de exposicion por unidad de fuerza.
     * @param shadows cuanto se levanta (+) o se hunde (-) el negro.
     * @param highlights idem en el blanco.
     * @param radiusScale escala del radio con el que se mide la estructura: corto coge
     *   la textura, largo trabaja sobre masas.
     */
    data class Spec(
        val contrast: Float,
        val structure: Float,
        val saturation: Float,
        val exposure: Float,
        val shadows: Float,
        val highlights: Float,
        val radiusScale: Float
    )

    @Suppress("MagicNumber")
    fun spec(id: String): Spec = when (id) {
        // Drama 2: el mismo gesto llevado lejos. La estructura sube y, para que no se
        // vea plana, los dos extremos se cierran un poco.
        DRAMA_2 -> Spec(
            contrast = 1.35f, structure = 1.70f, saturation = 1.60f,
            exposure = 0f, shadows = -0.20f, highlights = -0.12f, radiusScale = 0.6f
        )
        // Claro 1: el negro se levanta y el blanco se frena, que es como se consigue el
        // aire sin quemar. Baja menos la saturacion porque el lavado ya la come.
        BRIGHT_1 -> Spec(
            contrast = 0.75f, structure = 0.90f, saturation = 0.50f,
            exposure = 0.20f, shadows = 0.40f, highlights = -0.15f, radiusScale = 1f
        )
        // Claro 2: mas lavado todavia, casi sin contraste, con la estructura marcando el
        // dibujo que el contraste ya no da.
        BRIGHT_2 -> Spec(
            contrast = 0.40f, structure = 1.20f, saturation = 0.30f,
            exposure = 0.35f, shadows = 0.60f, highlights = -0.25f, radiusScale = 0.8f
        )
        // Oscuro 1: el negro se hunde y el blanco se mantiene, asi que la foto se cierra
        // sin perder las luces.
        DARK_1 -> Spec(
            contrast = 1.10f, structure = 1.20f, saturation = 1.30f,
            exposure = -0.15f, shadows = -0.45f, highlights = 0.05f, radiusScale = 1f
        )
        // Oscuro 2: casi un claroscuro, con el detalle corto para que lo poco que queda
        // iluminado se vea mordido.
        DARK_2 -> Spec(
            contrast = 1.25f, structure = 1.50f, saturation = 1.70f,
            exposure = -0.30f, shadows = -0.65f, highlights = -0.05f, radiusScale = 0.5f
        )
        // Drama 1: la receta de siempre.
        else -> Spec(
            contrast = 1f, structure = 1f, saturation = 1f,
            exposure = 0f, shadows = 0f, highlights = 0f, radiusScale = 1f
        )
    }

    /** Contraste de la receta original a fuerza plena. */
    const val BASE_CONTRAST = 0.35f

    /** Bajada de saturacion de la receta original a fuerza plena. */
    const val BASE_SATURATION = -0.15f

    /** Estructura de la receta original a fuerza plena. */
    const val BASE_STRUCTURE = 0.5f
}

/** Dominante de color: cuanto se desplaza cada canal, -1..1. */
data class Cast(val r: Float = 0f, val g: Float = 0f, val b: Float = 0f) {
    val isEmpty: Boolean get() = r == 0f && g == 0f && b == 0f
}

/**
 * Estilos de Vintage.
 *
 * Lo que separa una foto vieja de una foto simplemente calentada es que la dominante
 * NO es la misma en toda la foto: la emulsion vira las sombras hacia un lado y las
 * luces hacia otro, y el negro no llega a ser negro. Por eso cada estilo son tres
 * dominantes (sombras, medios, luces) mas un lavado, y no un numero de temperatura.
 *
 * Las escalas estan referidas a la receta anterior a #55 (temperatura 0,4, saturacion
 * -0,2, vineta 0,35, grano 0,25), asi que el estilo de fabrica reproduce aquel render.
 */
object VintageStyle {
    const val CLASSIC = "classic"
    const val FADED = "faded"
    const val WARM = "warm"
    const val PINK = "pink"
    const val CROSS = "cross"
    const val COOL = "cool"
    const val SEPIA = "sepia"
    const val MAGENTA = "magenta"

    /** El de fabrica reproduce el render de la receta anterior a #55. */
    const val DEFAULT = CLASSIC

    val ids = listOf(CLASSIC, FADED, WARM, PINK, CROSS, COOL, SEPIA, MAGENTA)

    /**
     * @param temperature escala de la temperatura calida de la receta.
     * @param saturation escala de la bajada de saturacion.
     * @param grain escala del grano.
     * @param shadows dominante en el negro, @param mids en los medios, @param highs en el blanco.
     * @param fade cuanto se levanta el negro (0 = sin lavar).
     */
    data class Spec(
        val temperature: Float,
        val saturation: Float,
        val grain: Float,
        val shadows: Cast,
        val mids: Cast,
        val highs: Cast,
        val fade: Float
    )

    @Suppress("MagicNumber")
    fun spec(id: String): Spec = when (id) {
        // Lavado: el negro sube y las sombras se van a cian, que es como envejece un
        // papel guardado a la luz.
        FADED -> Spec(
            temperature = 0.5f, saturation = 1.5f, grain = 1.2f,
            shadows = Cast(r = -0.35f, b = 0.30f), mids = Cast(), highs = Cast(r = 0.10f),
            fade = 0.55f
        )
        // Calido: amarillo en medios y luces, con el negro quieto para que no se
        // confunda con subir la temperatura entera.
        WARM -> Spec(
            temperature = 1.4f, saturation = 0.8f, grain = 1f,
            shadows = Cast(), mids = Cast(r = 0.25f, g = 0.12f, b = -0.25f),
            highs = Cast(r = 0.30f, g = 0.18f, b = -0.30f), fade = 0.15f
        )
        // Rosa: la dominante se mete solo en el blanco, que es donde se ve el papel.
        PINK -> Spec(
            temperature = 0.8f, saturation = 1.1f, grain = 1f,
            shadows = Cast(b = 0.12f), mids = Cast(r = 0.10f),
            highs = Cast(r = 0.35f, g = -0.08f, b = 0.18f), fade = 0.30f
        )
        // Revelado cruzado: verde en las sombras y amarillo en las luces, los dos
        // extremos en direcciones opuestas.
        CROSS -> Spec(
            temperature = 0.3f, saturation = 0.6f, grain = 0.8f,
            shadows = Cast(r = -0.25f, g = 0.25f, b = -0.10f), mids = Cast(g = 0.08f),
            highs = Cast(r = 0.30f, g = 0.22f, b = -0.35f), fade = 0.25f
        )
        // Frio: azul en todo el rango bajo, de diapositiva guardada en frio.
        COOL -> Spec(
            temperature = -0.4f, saturation = 1.3f, grain = 1.1f,
            shadows = Cast(r = -0.20f, b = 0.35f), mids = Cast(b = 0.15f),
            highs = Cast(r = -0.05f, b = 0.10f), fade = 0.35f
        )
        // Sepia: una sola dominante parda en todo el rango. La saturacion se apaga del
        // todo (5 x 0,2 = 1) porque un sepia es un gris virado, no una foto en color con
        // menos color: con la saturacion a media asta, un azul saturado seguia saliendo
        // azul debajo del viraje.
        SEPIA -> Spec(
            temperature = 1.6f, saturation = 5f, grain = 1.3f,
            shadows = Cast(r = 0.25f, g = 0.05f, b = -0.25f),
            mids = Cast(r = 0.30f, g = 0.10f, b = -0.35f),
            highs = Cast(r = 0.25f, g = 0.12f, b = -0.30f), fade = 0.30f
        )
        // Magenta: el viraje vive en los medios, que es donde esta la piel.
        MAGENTA -> Spec(
            temperature = 0.6f, saturation = 1.2f, grain = 1f,
            shadows = Cast(r = 0.12f, b = 0.12f), mids = Cast(r = 0.28f, g = -0.15f, b = 0.22f),
            highs = Cast(r = 0.10f, b = 0.08f), fade = 0.20f
        )
        // Clasico: la receta de siempre, sin dominante por rangos.
        else -> Spec(
            temperature = 1f, saturation = 1f, grain = 1f,
            shadows = Cast(), mids = Cast(), highs = Cast(), fade = 0f
        )
    }

    /** Temperatura de la receta original a fuerza plena. */
    const val BASE_TEMPERATURE = 0.4f

    /** Bajada de saturacion de la receta original a fuerza plena. */
    const val BASE_SATURATION = -0.2f

    /** Vineta de la receta original a fuerza plena (y valor de fabrica del deslizador). */
    const val BASE_VIGNETTE = 0.35f

    /** Grano de la receta original a fuerza plena. */
    const val BASE_GRAIN = 0.25f
}

/**
 * Estilos de Pelicula granulada.
 *
 * Lo que hace que una foto se lea como pelicula no es el ruido, es la respuesta de la
 * emulsion: los negros no cierran del todo, las luces se frenan antes de llegar al
 * blanco y cada emulsion tiene su viraje. El ruido encima de una foto digital sin tocar
 * sigue pareciendo una foto digital con ruido.
 *
 * Las escalas estan referidas a la receta anterior a #56 (saturacion -0,25, contraste
 * 0,1, grano 0,6).
 */
object GrainyFilmStyle {
    const val CLASSIC = "classic"
    const val WARM = "warm"
    const val COOL = "cool"
    const val FADED = "faded"
    const val PUNCH = "punch"
    const val GREEN = "green"
    const val AMBER = "amber"
    const val PUSHED = "pushed"

    /** El de fabrica deja el color donde lo dejaba la receta anterior a #56. */
    const val DEFAULT = CLASSIC

    val ids = listOf(CLASSIC, WARM, COOL, FADED, PUNCH, GREEN, AMBER, PUSHED)

    /**
     * @param contrast escala del contraste de la receta.
     * @param saturation escala de la bajada de saturacion.
     * @param grainSize tamano del grumo, 0..1.
     * @param grainScale cuanto grano trae el estilo de serie. Sin esto, el estilo solo
     *   decidia el TAMANO del grumo y una pelicula forzada salia tan limpia como una
     *   diapositiva de 50 ISO, que es justo lo contrario de lo que pasa al forzarla.
     * @param colourGrain grano moteado de color, de emulsion en color forzada.
     */
    data class Spec(
        val contrast: Float,
        val saturation: Float,
        val shadows: Cast,
        val mids: Cast,
        val highs: Cast,
        val fade: Float,
        val grainSize: Float,
        val grainScale: Float,
        val colourGrain: Boolean
    )

    @Suppress("MagicNumber")
    fun spec(id: String): Spec = when (id) {
        // Calido: negativo de consumo, con los medios hacia el amarillo.
        WARM -> Spec(
            contrast = 1.5f, saturation = 0.7f,
            shadows = Cast(r = 0.10f, b = -0.10f), mids = Cast(r = 0.20f, g = 0.08f, b = -0.22f),
            highs = Cast(r = 0.15f, b = -0.15f), fade = 0.18f, grainSize = 0.2f, grainScale = 1f, colourGrain = false
        )
        // Frio: diapositiva, sombras azules y luces limpias.
        COOL -> Spec(
            contrast = 2f, saturation = 0.5f,
            shadows = Cast(r = -0.18f, b = 0.28f), mids = Cast(b = 0.10f),
            highs = Cast(r = -0.05f, b = 0.08f), fade = 0.12f, grainSize = 0.1f, grainScale = 0.7f, colourGrain = false
        )
        // Lavado: el negro no cierra, que es el defecto clasico de un negativo viejo.
        FADED -> Spec(
            contrast = 0.3f, saturation = 1.6f,
            shadows = Cast(r = -0.20f, g = 0.05f, b = 0.25f), mids = Cast(),
            highs = Cast(r = 0.12f, g = 0.05f), fade = 0.60f, grainSize = 0.45f, grainScale = 1.3f,
            colourGrain = false
        )
        // Contrastada: emulsion dura, poco grano y los dos extremos cerrados.
        PUNCH -> Spec(
            contrast = 4f, saturation = 0.2f,
            shadows = Cast(b = 0.08f), mids = Cast(), highs = Cast(r = 0.06f),
            fade = 0f, grainSize = 0.05f, grainScale = 0.35f, colourGrain = false
        )
        // Verde: el viraje de un negativo de cine, verde en las sombras.
        GREEN -> Spec(
            contrast = 1.2f, saturation = 1.1f,
            shadows = Cast(r = -0.22f, g = 0.22f, b = -0.05f), mids = Cast(g = 0.10f, b = -0.08f),
            highs = Cast(r = 0.10f, g = 0.10f, b = -0.15f), fade = 0.30f,
            grainSize = 0.3f, grainScale = 1.1f, colourGrain = false
        )
        // Ambar: todo hacia el naranja quemado, con el grano grueso.
        AMBER -> Spec(
            contrast = 1.8f, saturation = 2.2f,
            shadows = Cast(r = 0.28f, b = -0.20f), mids = Cast(r = 0.35f, g = 0.12f, b = -0.35f),
            highs = Cast(r = 0.30f, g = 0.15f, b = -0.28f), fade = 0.25f,
            grainSize = 0.55f, grainScale = 1.4f, colourGrain = false
        )
        // Forzada: la que de verdad tiene grano, y ademas de color, que es lo que sale
        // al revelar una pelicula por encima de su sensibilidad.
        PUSHED -> Spec(
            contrast = 3f, saturation = 0.8f,
            shadows = Cast(g = 0.10f, b = 0.10f), mids = Cast(), highs = Cast(r = 0.08f),
            fade = 0.35f, grainSize = 0.7f, grainScale = 2f, colourGrain = true
        )
        // Clasica: el color de la receta de siempre, sin viraje por rangos.
        else -> Spec(
            contrast = 1f, saturation = 1f,
            shadows = Cast(), mids = Cast(), highs = Cast(), fade = 0f,
            grainSize = 0f, grainScale = 1f, colourGrain = false
        )
    }

    /** Contraste de la receta original a fuerza plena. */
    const val BASE_CONTRAST = 0.1f

    /** Bajada de saturacion de la receta original a fuerza plena. */
    const val BASE_SATURATION = -0.25f

    /** Grano de la receta original a fuerza plena (y valor de fabrica del deslizador). */
    const val BASE_GRAIN = 0.6f
}

/**
 * Estilos de Retrolux.
 *
 * Un retro no es solo un viraje: es una camara barata. Por eso aqui el estilo decide
 * ademas cuanta vineta trae de serie y de que color entra la fuga de luz, que es lo
 * que distingue una Lomo de un carrete velado por el sol.
 *
 * Las escalas estan referidas a la receta anterior a #57 (contraste 0,3, temperatura
 * 0,25, vineta 0,5, grano 0,4).
 */
object RetroluxStyle {
    const val CLASSIC = "classic"
    const val SUNSET = "sunset"
    const val LOMO = "lomo"
    const val FADED = "faded"
    const val COLD = "cold"
    const val VIOLET = "violet"
    const val BLEACH = "bleach"
    const val TOY = "toy"

    /** El de fabrica reproduce el render de la receta anterior a #57. */
    const val DEFAULT = CLASSIC

    val ids = listOf(CLASSIC, SUNSET, LOMO, FADED, COLD, VIOLET, BLEACH, TOY)

    /**
     * @param vignette escala de la vineta de la receta.
     * @param grain escala del grano.
     * @param leak color con el que entra la fuga de luz en este estilo.
     */
    @Suppress("LongParameterList")
    data class Spec(
        val contrast: Float,
        val temperature: Float,
        val saturation: Float,
        val vignette: Float,
        val grain: Float,
        val shadows: Cast,
        val mids: Cast,
        val highs: Cast,
        val fade: Float,
        val leak: Cast
    )

    /** Fuga naranja de sol, la de toda la vida. */
    private val WARM_LEAK = Cast(r = 1f, g = 0.62f, b = 0.22f)

    @Suppress("MagicNumber")
    fun spec(id: String): Spec = when (id) {
        // Atardecer: todo hacia el naranja, con el negro levantado.
        SUNSET -> Spec(
            contrast = 0.8f, temperature = 1.8f, saturation = -0.1f, vignette = 0.9f, grain = 1f,
            shadows = Cast(r = 0.20f, b = -0.10f), mids = Cast(r = 0.25f, g = 0.05f, b = -0.25f),
            highs = Cast(r = 0.30f, g = 0.15f, b = -0.20f), fade = 0.35f, leak = WARM_LEAK
        )
        // Lomo: contraste duro, colores subidos y la vineta bien marcada.
        LOMO -> Spec(
            contrast = 1.8f, temperature = 0.6f, saturation = 0.35f, vignette = 1.8f, grain = 1.2f,
            shadows = Cast(g = 0.12f, b = 0.10f), mids = Cast(), highs = Cast(r = 0.10f, g = 0.08f),
            fade = 0.10f, leak = WARM_LEAK
        )
        // Velado: el negro no cierra y la foto queda plana, de carrete pasado.
        FADED -> Spec(
            contrast = 0.2f, temperature = 0.8f, saturation = -0.3f, vignette = 0.5f, grain = 1.3f,
            shadows = Cast(r = -0.15f, b = 0.25f), mids = Cast(), highs = Cast(r = 0.15f, g = 0.08f),
            fade = 0.65f, leak = Cast(r = 1f, g = 0.80f, b = 0.55f)
        )
        // Frio: el viraje se va al azul y la fuga entra blanca, de flash.
        COLD -> Spec(
            contrast = 1.2f, temperature = -1.2f, saturation = -0.05f, vignette = 0.8f, grain = 0.9f,
            shadows = Cast(r = -0.20f, b = 0.30f), mids = Cast(b = 0.12f), highs = Cast(b = 0.10f),
            fade = 0.25f, leak = Cast(r = 0.85f, g = 0.92f, b = 1f)
        )
        // Violeta: el clasico velo morado de los carretes caducados.
        VIOLET -> Spec(
            contrast = 1f, temperature = 0.4f, saturation = 0.1f, vignette = 1f, grain = 1.1f,
            shadows = Cast(r = 0.20f, b = 0.30f), mids = Cast(r = 0.15f, g = -0.12f, b = 0.25f),
            highs = Cast(r = 0.12f, b = 0.15f), fade = 0.40f, leak = Cast(r = 0.95f, g = 0.45f, b = 1f)
        )
        // Blanqueado: casi sin color, con mucho contraste, de revelado saltandose el
        // blanqueo.
        BLEACH -> Spec(
            contrast = 2.2f, temperature = 0.3f, saturation = -0.6f, vignette = 1.2f, grain = 1.4f,
            shadows = Cast(b = 0.10f), mids = Cast(), highs = Cast(r = 0.08f, g = 0.08f),
            fade = 0.15f, leak = Cast(r = 1f, g = 0.95f, b = 0.85f)
        )
        // Camara de juguete: vineta enorme, color subido y grano grueso.
        TOY -> Spec(
            contrast = 1.5f, temperature = 1.2f, saturation = 0.3f, vignette = 2.4f, grain = 1.5f,
            shadows = Cast(g = 0.15f), mids = Cast(r = 0.12f, b = -0.10f), highs = Cast(r = 0.18f),
            fade = 0.20f, leak = WARM_LEAK
        )
        // Clasico: la receta de siempre.
        else -> Spec(
            contrast = 1f, temperature = 1f, saturation = 0f, vignette = 1f, grain = 1f,
            shadows = Cast(), mids = Cast(), highs = Cast(), fade = 0f, leak = WARM_LEAK
        )
    }

    /** Contraste de la receta original a fuerza plena. */
    const val BASE_CONTRAST = 0.3f

    /** Temperatura de la receta original a fuerza plena. */
    const val BASE_TEMPERATURE = 0.25f

    /** Vineta de la receta original a fuerza plena. */
    const val BASE_VIGNETTE = 0.5f

    /** Grano de la receta original a fuerza plena. */
    const val BASE_GRAIN = 0.4f
}

/**
 * Estilos de Grunge.
 *
 * Aqui el estilo decide sobre todo QUE suciedad se pinta encima: una mancha de humedad,
 * un veteado de superficie rozada, grano de papel o emulsion levantada. El color viene
 * despues, porque lo que hace que una foto se lea como sucia es la textura, no el tinte.
 *
 * Las escalas estan referidas a la receta anterior a #58 (contraste 0,5, saturacion
 * 0,2, grano 0,5).
 */
object GrungeStyle {
    const val CLASSIC = "classic"
    const val DAMP = "damp"
    const val CONCRETE = "concrete"
    const val PAPER = "paper"
    const val RUST = "rust"
    const val BURNT = "burnt"
    const val ASHEN = "ashen"
    const val TOXIC = "toxic"

    /** El de fabrica reproduce el render de la receta anterior a #58. */
    const val DEFAULT = CLASSIC

    val ids = listOf(CLASSIC, DAMP, CONCRETE, PAPER, RUST, BURNT, ASHEN, TOXIC)

    /** Cuantas variaciones numeradas de color y tonalidad hay, como en Snapseed (#425). */
    const val STYLE_COUNT = 1500

    /**
     * Siguiente variacion numerada tras un paso de [delta] (+1 o -1), con el 0 como "estilo
     * con nombre". Desde 0 se entra al modo numerado por el extremo que toque, y despues el
     * recorrido se envuelve por los extremos, como el carrusel de Snapseed (#425).
     */
    fun stepStyleNumber(current: Int, delta: Int): Int {
        if (current == 0) return if (delta > 0) 1 else STYLE_COUNT
        val n = current + delta
        return when {
            n < 1 -> STYLE_COUNT
            n > STYLE_COUNT -> 1
            else -> n
        }
    }

    /**
     * @param contrast escala del contraste de la receta.
     * @param saturation escala de la saturacion de la receta.
     * @param grain escala del grano.
     * @param texture la suciedad que pinta este estilo.
     */
    @Suppress("LongParameterList")
    data class Spec(
        val contrast: Float,
        val saturation: Float,
        val grain: Float,
        val shadows: Cast,
        val mids: Cast,
        val highs: Cast,
        val fade: Float,
        val texture: Textures.Spec
    )

    @Suppress("MagicNumber")
    fun spec(id: String): Spec = when (id) {
        // Humedad: manchas grandes y pardas que solo oscurecen.
        DAMP -> Spec(
            contrast = 0.8f, saturation = 0.5f, grain = 0.8f,
            shadows = Cast(r = 0.10f, g = 0.05f, b = -0.10f), mids = Cast(r = 0.12f, b = -0.15f),
            highs = Cast(r = 0.08f, g = 0.04f), fade = 0.25f,
            texture = Textures.Spec(Textures.BLOTCHES, scale = 3f, bias = 0.8f, colour = Cast(r = 0.85f, g = 0.72f, b = 0.5f))
        )
        // Hormigon: veteado gris en los dos sentidos, sin color.
        CONCRETE -> Spec(
            contrast = 1.4f, saturation = -1f, grain = 1.2f,
            shadows = Cast(b = 0.08f), mids = Cast(), highs = Cast(),
            fade = 0.15f,
            texture = Textures.Spec(Textures.SCRATCHED, scale = 8f, bias = 0f, colour = Cast(r = 0.9f, g = 0.9f, b = 0.95f))
        )
        // Papel: grano menudo por toda la foto, como una copia sobre papel basto.
        PAPER -> Spec(
            contrast = 0.6f, saturation = 0.2f, grain = 0.6f,
            shadows = Cast(r = 0.06f), mids = Cast(r = 0.08f, g = 0.04f, b = -0.10f),
            highs = Cast(r = 0.10f, g = 0.06f, b = -0.08f), fade = 0.35f,
            texture = Textures.Spec(Textures.PAPER, scale = 14f, bias = 0.3f, colour = Cast(r = 0.8f, g = 0.78f, b = 0.72f))
        )
        // Oxido: manchas duras y naranjas de emulsion levantada.
        RUST -> Spec(
            contrast = 1.2f, saturation = 1.6f, grain = 1f,
            shadows = Cast(r = 0.18f, b = -0.12f), mids = Cast(r = 0.25f, g = 0.05f, b = -0.28f),
            highs = Cast(r = 0.20f, g = 0.08f, b = -0.20f), fade = 0.2f,
            texture = Textures.Spec(Textures.SPOTS, scale = 5f, bias = 0.6f, colour = Cast(r = 1f, g = 0.45f, b = 0.12f))
        )
        // Quemado: la suciedad ACLARA, que es lo que hace el calor sobre una copia.
        BURNT -> Spec(
            contrast = 2f, saturation = -0.3f, grain = 1.1f,
            shadows = Cast(r = 0.15f), mids = Cast(r = 0.20f, g = 0.08f, b = -0.25f),
            highs = Cast(r = 0.15f, g = 0.10f), fade = 0.1f,
            texture = Textures.Spec(Textures.BLOTCHES, scale = 2.5f, bias = -0.7f, colour = Cast(r = 1f, g = 0.85f, b = 0.6f))
        )
        // Ceniza: gris apagado con manchas blandas y frias.
        ASHEN -> Spec(
            contrast = 0.9f, saturation = -0.8f, grain = 1.3f,
            shadows = Cast(r = -0.08f, b = 0.15f), mids = Cast(b = 0.08f), highs = Cast(),
            fade = 0.45f,
            texture = Textures.Spec(Textures.BLOTCHES, scale = 4f, bias = 0.4f, colour = Cast(r = 0.8f, g = 0.85f, b = 0.95f))
        )
        // Toxico: verde de deposito quimico, con manchas duras.
        TOXIC -> Spec(
            contrast = 1.6f, saturation = 1.2f, grain = 1f,
            shadows = Cast(r = -0.20f, g = 0.22f, b = -0.05f), mids = Cast(g = 0.18f, b = -0.12f),
            highs = Cast(g = 0.12f, b = -0.10f), fade = 0.2f,
            texture = Textures.Spec(Textures.SPOTS, scale = 6f, bias = 0.5f, colour = Cast(r = 0.35f, g = 1f, b = 0.3f))
        )
        // Clasico: la receta de siempre, con un veteado neutro encima.
        else -> Spec(
            contrast = 1f, saturation = 1f, grain = 1f,
            shadows = Cast(), mids = Cast(), highs = Cast(), fade = 0f,
            texture = Textures.Spec(Textures.SCRATCHED, scale = 6f, bias = 0.3f, colour = Cast(r = 0.9f, g = 0.9f, b = 0.9f))
        )
    }

    /**
     * Variacion numerada de color y tonalidad, como en Snapseed (#425).
     *
     * Snapseed llama "Style" a 1500 variaciones de color y tonalidad que se recorren
     * deslizando. Aqui cada numero de 1 a 1500 deriva de forma determinista una receta
     * completa: el numero se mezcla para sacar el tinte (matiz), el contraste, la
     * saturacion, el grano y el lavado, y la textura sale de un juego fijo de cuatro. La
     * misma entrada da SIEMPRE la misma salida, que es lo que permite leer el numero y
     * volver a el.
     */
    @Suppress("MagicNumber")
    fun specFromNumber(number: Int): Spec {
        val n = number.coerceIn(1, STYLE_COUNT)
        val h = mix(n)
        val hue = (h ushr 24) and 0xFF
        val contrast = 0.5f + ((h ushr 16) and 0xFF) / 255f * 1.5f   // 0.5..2.0
        val saturation = -0.6f + ((h ushr 8) and 0xFF) / 255f * 1.8f // -0.6..1.2
        val grain = 0.6f + (h and 0xFF) / 255f * 0.9f                // 0.6..1.5
        val fade = ((h ushr 6) and 0x3F) / 63f * 0.5f                // 0..0.5
        val (sr, sg, sb) = hueOffsets(hue / 255f * 360f)
        val amp = 0.3f
        val shadows = Cast(r = sr * amp, g = sg * amp, b = sb * amp)
        val mids = Cast(r = sr * amp * 0.6f, g = sg * amp * 0.6f, b = sb * amp * 0.6f)
        val highs = Cast(r = sr * amp * 0.35f, g = sg * amp * 0.35f, b = sb * amp * 0.35f)
        val tex = NUMERIC_TEXTURES[(h ushr 3) and 0x3]
        return Spec(contrast, saturation, grain, shadows, mids, highs, fade, tex)
    }

    /** Texturas entre las que reparte las variaciones numeradas. */
    private val NUMERIC_TEXTURES = listOf(
        Textures.Spec(Textures.BLOTCHES, scale = 4f, bias = 0.5f, colour = Cast(r = 0.9f, g = 0.9f, b = 0.9f)),
        Textures.Spec(Textures.SCRATCHED, scale = 6f, bias = 0.3f, colour = Cast(r = 0.9f, g = 0.9f, b = 0.9f)),
        Textures.Spec(Textures.PAPER, scale = 12f, bias = 0.3f, colour = Cast(r = 0.8f, g = 0.78f, b = 0.72f)),
        Textures.Spec(Textures.SPOTS, scale = 5f, bias = 0.6f, colour = Cast(r = 0.9f, g = 0.9f, b = 0.9f))
    )

    /** Mezcla determinista de un entero a otro de 32 bits, estable entre plataformas (#425). */
    private fun mix(n: Int): Int {
        var x = n * 0x9E3779B9.toInt()
        x = x xor (x ushr 16)
        x *= 0x85EBCA6B.toInt()
        x = x xor (x ushr 13)
        return x
    }

    /**
     * Desplazamiento de canal (suma cero) para un matiz, de modo que el tinte no suba ni baje
     * la luminancia de la foto. Devuelve offsets en -0.67..0.67.
     */
    private fun hueOffsets(hueDeg: Float): Triple<Float, Float, Float> {
        val h = hueDeg / 60f
        val x = 1f - kotlin.math.abs((h % 2f) - 1f)
        val (r, g, b) = when ((h.toInt() % 6 + 6) % 6) {
            0 -> Triple(1f, x, 0f)
            1 -> Triple(x, 1f, 0f)
            2 -> Triple(0f, 1f, x)
            3 -> Triple(0f, x, 1f)
            4 -> Triple(x, 0f, 1f)
            else -> Triple(1f, 0f, x)
        }
        val mid = (r + g + b) / 3f
        return Triple(r - mid, g - mid, b - mid)
    }

    /** Contraste de la receta original a fuerza plena. */
    const val BASE_CONTRAST = 0.5f

    /** Saturacion de la receta original a fuerza plena. */
    const val BASE_SATURATION = 0.2f

    /** Grano de la receta original a fuerza plena. */
    const val BASE_GRAIN = 0.5f
}

/**
 * Estilos de Noir.
 *
 * Lo que distingue a una pelicula en blanco y negro de otra es a que color responde y
 * como reparte los tonos: con un filtro rojo el cielo se va a negro y con uno azul sale
 * palido, y la MISMA escena da dos fotos distintas. Por eso aqui el estilo es una mezcla
 * de canales mas una curva, y no un numero de contraste.
 *
 * Las escalas estan referidas a la receta anterior a #59 (blanco y negro neutro +
 * contraste 0,35).
 */
object NoirStyle {
    const val CLASSIC = "classic"
    const val HARD = "hard"
    const val RED = "red"
    const val ORANGE = "orange"
    const val GREEN = "green"
    const val BLUE = "blue"
    const val FLAT = "flat"
    const val SILVER = "silver"

    /** El de fabrica reproduce el render de la receta anterior a #59. */
    const val DEFAULT = CLASSIC

    val ids = listOf(CLASSIC, HARD, RED, ORANGE, GREEN, BLUE, FLAT, SILVER)

    /**
     * @param weights cuanto pesa cada canal al pasar a gris; suman uno.
     * @param contrast escala del contraste de la receta.
     * @param toe cuanto hunde las sombras la curva de la pelicula.
     * @param shoulder cuanto frena las luces antes de llegar al blanco.
     * @param wash tinte del lavado que trae este estilo de serie.
     */
    @Suppress("LongParameterList")
    data class Spec(
        val weights: FloatArray,
        val contrast: Float,
        val toe: Float,
        val shoulder: Float,
        val wash: Cast
    ) {
        override fun equals(other: Any?): Boolean =
            other is Spec && weights.contentEquals(other.weights) &&
                contrast == other.contrast && toe == other.toe &&
                shoulder == other.shoulder && wash == other.wash

        override fun hashCode(): Int = weights.contentHashCode() * 31 + contrast.hashCode()
    }

    /** Lavado neutro: solo levanta, sin virar. */
    private val GREY_WASH = Cast(r = 1f, g = 1f, b = 1f)

    @Suppress("MagicNumber")
    fun spec(id: String): Spec = when (id) {
        // Dura: mucho contraste y las sombras cerradas, de copia a grado alto.
        HARD -> Spec(
            weights = floatArrayOf(0.30f, 0.59f, 0.11f), contrast = 2.2f,
            toe = 0.45f, shoulder = 0.12f, wash = GREY_WASH
        )
        // Filtro rojo: el cielo se va a negro y la piel se aclara.
        RED -> Spec(
            weights = floatArrayOf(0.72f, 0.26f, 0.02f), contrast = 1.3f,
            toe = 0.2f, shoulder = 0.1f, wash = GREY_WASH
        )
        // Filtro naranja: el clasico de retrato, a medio camino del rojo.
        ORANGE -> Spec(
            weights = floatArrayOf(0.55f, 0.40f, 0.05f), contrast = 1.1f,
            toe = 0.1f, shoulder = 0.15f, wash = Cast(r = 1.1f, g = 1f, b = 0.85f)
        )
        // Filtro verde: aclara el follaje y marca la piel.
        GREEN -> Spec(
            weights = floatArrayOf(0.22f, 0.65f, 0.13f), contrast = 1f,
            toe = 0.05f, shoulder = 0.1f, wash = GREY_WASH
        )
        // Filtro azul: el cielo sale palido y la bruma se come el fondo, que es como se
        // veian las peliculas ortocromaticas antiguas.
        BLUE -> Spec(
            weights = floatArrayOf(0.12f, 0.28f, 0.60f), contrast = 0.8f,
            toe = 0f, shoulder = 0.25f, wash = Cast(r = 0.9f, g = 0.97f, b = 1.15f)
        )
        // Plana: poco contraste y mucho hombro, de negativo revelado flojo.
        FLAT -> Spec(
            weights = floatArrayOf(0.299f, 0.587f, 0.114f), contrast = 0.35f,
            toe = 0f, shoulder = 0.28f, wash = GREY_WASH
        )
        // Plata: medios densos y luces largas, de copia virada al selenio.
        SILVER -> Spec(
            weights = floatArrayOf(0.33f, 0.52f, 0.15f), contrast = 1.5f,
            toe = 0.3f, shoulder = 0.05f, wash = Cast(r = 0.95f, g = 0.98f, b = 1.1f)
        )
        // Clasico: la receta de siempre, gris neutro y nada de curva.
        else -> Spec(
            weights = floatArrayOf(0.299f, 0.587f, 0.114f), contrast = 1f,
            toe = 0f, shoulder = 0f, wash = GREY_WASH
        )
    }

    /** Contraste de la receta original a fuerza plena. */
    const val BASE_CONTRAST = 0.35f
}

/**
 * Estilos de Retrato.
 *
 * Las escalas estan referidas a la receta anterior a #66 (estructura -0,3, saturacion
 * -0,05, brillo 0,15).
 */
object PortraitStyle {
    const val NATURAL = "natural"
    const val SMOOTH = "smooth"
    const val BRIGHT = "bright"
    const val GLOW = "glow"
    const val MATTE = "matte"
    const val WARM = "warm"
    const val COOL = "cool"
    const val STUDIO = "studio"

    /** El de fabrica reproduce el render de la receta anterior a #66. */
    const val DEFAULT = NATURAL

    val ids = listOf(NATURAL, SMOOTH, BRIGHT, GLOW, MATTE, WARM, COOL, STUDIO)

    /**
     * @param structure escala de la estructura de la receta (negativa: alisa).
     * @param saturation escala de la saturacion de la receta.
     * @param glow escala del brillo glamuroso.
     * @param smoothing cuanto alisa la piel este estilo, sobre lo que pida el deslizador.
     * @param spotlight cuanto foco trae de serie.
     * @param skin viraje de la piel.
     */
    @Suppress("LongParameterList")
    data class Spec(
        val structure: Float,
        val saturation: Float,
        val glow: Float,
        val smoothing: Float,
        val spotlight: Float,
        val skin: Cast
    )

    /** Piel sin virar. */
    private val PLAIN = Cast(r = 1f, g = 1f, b = 1f)
    private val ROSY = Cast(r = 1.04f, g = 1.02f, b = 1f)
    private val GOLDEN = Cast(r = 1.12f, g = 1.02f, b = 0.88f)
    private val WINDOW = Cast(r = 0.94f, g = 1f, b = 1.1f)

    /** Tono de piel elegido aparte del estilo (#398). Vacio = el que trae el estilo. */
    const val SKIN_FROM_STYLE = ""
    const val SKIN_NONE = "none"
    const val SKIN_ROSY = "rosy"
    const val SKIN_WARM = "warm"
    const val SKIN_COOL = "cool"

    val skinTones = listOf(SKIN_FROM_STYLE, SKIN_NONE, SKIN_ROSY, SKIN_WARM, SKIN_COOL)

    /** Viraje de piel que se aplica: el del tono elegido o, si no hay, el del estilo. */
    fun skinCast(style: String, tone: String): Cast = when (tone) {
        SKIN_NONE -> PLAIN
        SKIN_ROSY -> ROSY
        SKIN_WARM -> GOLDEN
        SKIN_COOL -> WINDOW
        else -> spec(style).skin
    }

    @Suppress("MagicNumber")
    fun spec(id: String): Spec = when (id) {
        // Suave: alisa de verdad, que es lo que se espera al tocar retrato. La estructura
        // global casi se apaga a proposito: la receta antigua difuminaba TODA la foto, y
        // eso es lo contrario de un retrato, donde lo que se aliso es la cara. El fondo se
        // queda con su detalle y el trabajo lo hace el alisado de piel.
        SMOOTH -> Spec(
            structure = 0.25f, saturation = 1f, glow = 0.8f,
            smoothing = 1.6f, spotlight = 0.2f, skin = PLAIN
        )
        // Claro: la cara levantada y el fondo caido.
        BRIGHT -> Spec(
            structure = 0.5f, saturation = 0.8f, glow = 1.2f,
            smoothing = 1f, spotlight = 1f, skin = ROSY
        )
        // Brillo: mucho halo, de retrato de revista.
        GLOW -> Spec(
            structure = 0.5f, saturation = 1.4f, glow = 2.4f,
            smoothing = 1.1f, spotlight = 0.4f, skin = Cast(r = 1.03f, g = 1f, b = 0.98f)
        )
        // Mate: poco brillo y poca saturacion, de copia mate.
        MATTE -> Spec(
            structure = 0.6f, saturation = 2.5f, glow = 0.3f,
            smoothing = 0.9f, spotlight = 0.3f, skin = PLAIN
        )
        // Calido: la piel hacia el dorado.
        WARM -> Spec(
            structure = 0.5f, saturation = 0.6f, glow = 1f,
            smoothing = 1f, spotlight = 0.4f, skin = GOLDEN
        )
        // Frio: piel de luz de ventana.
        COOL -> Spec(
            structure = 0.5f, saturation = 1.2f, glow = 1f,
            smoothing = 1f, spotlight = 0.4f, skin = WINDOW
        )
        // Estudio: foco fuerte y piel limpia, con la estructura casi entera.
        STUDIO -> Spec(
            structure = 0.25f, saturation = 1f, glow = 0.6f,
            smoothing = 1.2f, spotlight = 1.8f, skin = Cast(r = 1.02f, g = 1f, b = 1f)
        )
        // Natural: la receta de siempre, estructura global incluida. Es el unico que la
        // conserva entera, porque es el que tiene que reproducir el render anterior.
        else -> Spec(
            structure = 1f, saturation = 1f, glow = 1f,
            smoothing = 1f, spotlight = 0f, skin = PLAIN
        )
    }

    /** Estructura de la receta original a fuerza plena (negativa: alisa). */
    const val BASE_STRUCTURE = -0.3f

    /** Saturacion de la receta original a fuerza plena. */
    const val BASE_SATURATION = -0.05f

    /** Brillo glamuroso de la receta original a fuerza plena. */
    const val BASE_GLOW = 0.15f
}

/**
 * Preajustes de blanco y negro (#74): el revelado, no el filtro.
 *
 * Son combinaciones del brillo, el contraste y el grano que la herramienta ya tenia
 * sueltos, igual que [TextPreset] lo es de los campos del texto. Rellenan TODOS los
 * campos que les tocan en vez de heredar parte de lo anterior: si heredasen, el mismo
 * boton daria un resultado distinto segun lo que se hubiera tocado antes.
 *
 * El filtro de color NO se toca aqui. Son dos preguntas distintas (con que cristal se
 * tomo y como se revelo), y se elige una de cada. La unica excepcion es Cielo oscuro
 * (#383): oscurecer el cielo es restar azul al pasar a gris, y eso solo lo hace el
 * filtro. Pone el rojo, y la fila de filtros ensena lo que ha pasado.
 */
object BnwStyle {
    const val NEUTRAL = "neutral"
    const val CONTRAST = "contrast"
    const val BRIGHT = "bright"
    const val DARK = "dark"
    const val FILM = "film"
    const val DARKEN_SKY = "darken_sky"

    val ids = listOf(NEUTRAL, CONTRAST, BRIGHT, DARK, FILM, DARKEN_SKY)

    /** Devuelve el edit con el revelado del preajuste puesto; el filtro solo lo toca Cielo oscuro. */
    fun applyTo(e: Edit.Bnw, id: String): Edit.Bnw = when (id) {
        CONTRAST -> e.copy(brightness = 0f, contrast = 0.45f, grain = 0f)
        BRIGHT -> e.copy(brightness = 0.3f, contrast = 0.15f, grain = 0f)
        DARK -> e.copy(brightness = -0.28f, contrast = 0.3f, grain = 0f)
        // Pelicula: el grano no es un extra, es lo que distingue una copia de papel de
        // un gris digital, asi que viene puesto.
        FILM -> e.copy(brightness = 0.05f, contrast = 0.25f, grain = 0.35f)
        // Cielo oscuro, el sexto de Snapseed: filtro rojo, el clasico para hundir el azul,
        // y algo de contraste para que las nubes se despeguen (#383).
        DARKEN_SKY -> e.copy(filter = "red", brightness = 0f, contrast = 0.3f, grain = 0f)
        // Neutro: los valores de fabrica, que son el render anterior a #74.
        else -> e.copy(brightness = 0f, contrast = 0f, grain = 0f)
    }
}

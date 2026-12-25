package app.revela.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Identificadores estables de herramienta (uno por edit; reajustar una herramienta reemplaza su edit). */
object Tool {
    const val EXPOSURE = "exposure"
    const val CONTRAST = "contrast"
    const val SATURATION = "saturation"
    const val HIGHLIGHTS = "highlights"
    const val SHADOWS = "shadows"
    const val AMBIANCE = "ambiance"
    const val WHITE_BALANCE = "whiteBalance"
    const val CURVES = "curves"
    const val CROP = "crop"
    const val SELECTIVE = "selective"
    const val VIGNETTE = "vignette"
    const val HEAL = "heal"
    const val LOOK = "look"
    const val BNW = "bnw"
    const val TONAL = "tonalContrast"
    const val DETAILS = "details"
    const val DEVELOP = "develop"
    const val HDR = "hdr"
    const val GRAIN = "grain"
    const val GLOW = "glow"
    const val LENS_BLUR = "lensBlur"
    const val PERSPECTIVE = "perspective"
    const val EXPAND = "expand"
    const val BRUSH = "brush"
    const val HEAD_POSE = "headPose"
    const val DOUBLE_EXPO = "doubleExpo"
    const val TEXT = "textOverlay"
    const val FRAME = "frame"
    const val DRAMA = "drama"
    const val VINTAGE = "vintage"
    const val GRAINY_FILM = "grainyFilm"
    const val RETROLUX = "retrolux"
    const val GRUNGE = "grunge"
    const val NOIR = "noir"
    const val PORTRAIT = "portrait"
}

/** Punto de control selectivo (coordenadas normalizadas al marco). */
@Serializable
data class ControlPoint(
    val x: Float,
    val y: Float,
    val brightness: Float = 0f,   // -1..1
    val contrast: Float = 0f,     // -1..1
    val saturation: Float = 0f,   // -1..1
    val structure: Float = 0f,    // -1..1 (contraste local dentro del radio)
    val radius: Float = 0.25f     // fraccion del lado menor del marco
)

@Serializable
sealed interface Edit {
    val toolId: String

    /**
     * Si esta capa cambia algo de la foto.
     *
     * Casi todas si: una exposicion a 0 o un contraste a 0 no se comprometen nunca, porque
     * esas herramientas solo llaman a [EditStack.apply] cuando el usuario mueve el control.
     * Las dos que no eran Perspectiva y Ampliar: se abren sin efecto ninguno (la foto se ve
     * igual que antes de abrirlas) y confirmarlas sin tocar nada dejaba una capa identidad
     * en la pila. Medido en #312: `View edits` listaba "1 Perspective" en una foto sin
     * perspectiva, con su paso de deshacer gastado y su pase de render, aunque el fichero
     * exportado salia identico pixel a pixel.
     *
     * NO vale para Vineta ni Desenfoque: esas dos ensenan su efecto por defecto nada mas
     * abrirlas, asi que aceptarlas es una decision del usuario y su capa es real.
     */
    val hasVisibleEffect: Boolean get() = true

    @Serializable
    @SerialName("exposure")
    data class Exposure(val stops: Float = 0f) : Edit {
        override val toolId: String get() = Tool.EXPOSURE
    }

    @Serializable
    @SerialName("contrast")
    data class Contrast(val amount: Float = 0f) : Edit {
        override val toolId: String get() = Tool.CONTRAST
    }

    @Serializable
    @SerialName("saturation")
    data class Saturation(val amount: Float = 0f) : Edit {
        override val toolId: String get() = Tool.SATURATION
    }

    @Serializable
    @SerialName("highlights")
    data class Highlights(val amount: Float = 0f) : Edit {
        override val toolId: String get() = Tool.HIGHLIGHTS
    }

    @Serializable
    @SerialName("shadows")
    data class Shadows(val amount: Float = 0f) : Edit {
        override val toolId: String get() = Tool.SHADOWS
    }

    @Serializable
    @SerialName("ambiance")
    data class Ambiance(val amount: Float = 0f) : Edit {
        override val toolId: String get() = Tool.AMBIANCE
    }

    @Serializable
    @SerialName("whiteBalance")
    data class WhiteBalance(val temperature: Float = 0f, val tint: Float = 0f) : Edit {
        override val toolId: String get() = Tool.WHITE_BALANCE
    }

    @Serializable
    @SerialName("curves")
    data class Curves(
        val points: List<CurvePoint> = listOf(CurvePoint(0f, 0f), CurvePoint(1f, 1f)),
        val red: List<CurvePoint>? = null,
        val green: List<CurvePoint>? = null,
        val blue: List<CurvePoint>? = null,
        val luma: List<CurvePoint>? = null
    ) : Edit {
        override val toolId: String get() = Tool.CURVES
    }

    @Serializable
    @SerialName("selective")
    data class Selective(val points: List<ControlPoint> = emptyList()) : Edit {
        override val toolId: String get() = Tool.SELECTIVE
    }

    @Serializable
    @SerialName("vignette")
    data class Vignette(
        val strength: Float = 0f,
        val inner: Float = 0f,       // -1..1 (brillo del centro)
        val centerX: Float = 0.5f,   // 0..1 sobre el marco
        val centerY: Float = 0.5f,
        /**
         * Hasta donde llega el centro, en fraccion del camino del centro a la esquina mas
         * lejana del encuadre (#303). Por defecto [VignetteSize.DEFAULT], que es la
         * constante dura que habia antes: una sesion guardada antes sale igual que siempre.
         */
        val size: Float = VignetteSize.DEFAULT
    ) : Edit {
        override val toolId: String get() = Tool.VIGNETTE
    }

    @Serializable
    @SerialName("heal")
    data class Heal(val strokes: List<HealStroke> = emptyList()) : Edit {
        override val toolId: String get() = Tool.HEAL
    }

    @Serializable
    @SerialName("look")
    data class Look(val id: String = "none") : Edit {
        override val toolId: String get() = Tool.LOOK
    }

    @Serializable
    @SerialName("bnw")
    data class Bnw(
        val filter: String = "neutral",
        val brightness: Float = 0f,  // -1..1 sobre el gris ya convertido
        val contrast: Float = 0f,    // -1..1
        val grain: Float = 0f        // 0..1
    ) : Edit {
        override val toolId: String get() = Tool.BNW
    }

    @Serializable
    @SerialName("tonalContrast")
    data class TonalContrast(
        val shadows: Float = 0f,
        val midtones: Float = 0f,
        val highlights: Float = 0f,
        val shadowProtect: Float = 0f,   // 0..1, frena el efecto en el negro
        val highlightProtect: Float = 0f // 0..1, frena el efecto en el blanco
    ) : Edit {
        override val toolId: String get() = Tool.TONAL
    }

    @Serializable
    @SerialName("details")
    data class Details(val structure: Float = 0f, val sharpening: Float = 0f) : Edit {
        override val toolId: String get() = Tool.DETAILS
    }

    /**
     * Revelar (#429): el revelado del raw con los siete controles de Snapseed.
     *
     * Es una capa real: aunque todos sus campos esten a cero cambia la base de la foto de la
     * previa incrustada al raw revelado. Vive SIEMPRE al principio de la pila, como la base
     * sobre la que se pinta todo lo demas, y es una por foto.
     */
    @Serializable
    @SerialName("develop")
    data class Develop(
        val exposure: Float = 0f,    // -2..2 EV
        val shadows: Float = 0f,     // -1..1
        val highlights: Float = 0f,  // -1..1
        val contrast: Float = 0f,    // -1..1
        val structure: Float = 0f,   // -1..1
        val temperature: Float = 0f, // -1..1
        val tint: Float = 0f         // -1..1
    ) : Edit {
        override val toolId: String get() = Tool.DEVELOP
    }

    /**
     * Retrato (#66): alisado de piel, claridad de ojos y foco, sobre la cara.
     *
     * Donde cae la cara se guarda en la pila, no se vuelve a buscar en cada render: la
     * busqueda cuesta y, sobre todo, un detector puede dar un resultado distinto sobre
     * la vista previa reducida y sobre la foto entera, con lo que la foto exportada
     * tendria el foco en otro sitio. Se busca una vez, al abrir la herramienta.
     */
    @Serializable
    @SerialName("portrait")
    data class Portrait(
        val strength: Float = 0f,    // 0..1
        val smoothing: Float = 0f,   // 0..1
        val eyes: Float = 0f,        // 0..1
        val spotlight: Float = 0f,   // 0..1
        val faceX: Float = 0.5f,
        val faceY: Float = 0.45f,
        val faceRadius: Float = 0.3f,
        val eyeDistance: Float = 0f,
        val faceFound: Boolean = false,
        val style: String = PortraitStyle.DEFAULT,
        /** Tono de piel aparte del estilo, como en Snapseed (#398). Vacio = el del estilo. */
        val skinTone: String = PortraitStyle.SKIN_FROM_STYLE
    ) : Edit {
        override val toolId: String get() = Tool.PORTRAIT

        val face: PortraitMath.Face
            get() = PortraitMath.Face(faceX, faceY, faceRadius, eyeDistance, faceFound)
    }

    /**
     * Noir (#59): pelicula en blanco y negro con su lavado.
     */
    @Serializable
    @SerialName("noir")
    data class Noir(
        val strength: Float = 0f,    // 0..1
        val brightness: Float = 0f,  // -1..1, en paradas
        val wash: Float = 0f,        // 0..1
        val grain: Float = 0f,       // 0..1
        val style: String = NoirStyle.DEFAULT
    ) : Edit {
        override val toolId: String get() = Tool.NOIR
    }

    /**
     * Grunge (#58): color sucio + una textura generada a partir de la semilla.
     *
     * La textura no viene empaquetada: se genera, asi que barajar es cambiar la semilla
     * y no hay nada que descargar ni que se repita de una foto a otra.
     */
    @Serializable
    @SerialName("grunge")
    data class Grunge(
        val strength: Float = 0f,    // 0..1
        val brightness: Float = 0f,  // -1..1, en paradas
        val contrast: Float = 0f,    // -1..1, encima del del estilo
        val texture: Float = 0f,     // 0..1
        val saturation: Float = 0f,  // -1..1, encima de la del estilo (#378)
        val blur: Float = 0f,        // 0..1
        val seed: Int = 1,
        val style: String = GrungeStyle.DEFAULT,
        /**
         * Variacion numerada de color y tonalidad, como en Snapseed (#425).
         *
         * 0 = el camino de siempre, el estilo con nombre de [style], byte a byte igual que
         * antes de existir este campo. De 1 a 1500 deriva el tinte y la tonalidad del numero
         * con [GrungeStyle.specFromNumber], y entonces [style] no pinta nada. Las capas
         * guardadas antes no traen el campo y se leen con 0, asi que se dibujan igual.
         */
        val styleNumber: Int = 0
    ) : Edit {
        override val toolId: String get() = Tool.GRUNGE
    }

    /**
     * Retrolux (#57): camara barata, con rozones y fugas de luz.
     *
     * La semilla se guarda en la pila porque los defectos son parte del render: sin
     * ella, cada vez que se recalculase la vista previa saldrian rozones distintos y la
     * foto exportada no seria la que se estaba mirando. Barajar es cambiar la semilla.
     */
    @Serializable
    @SerialName("retrolux")
    data class Retrolux(
        val strength: Float = 0f,     // 0..1
        val brightness: Float = 0f,   // -1..1, en paradas
        val saturation: Float = 0f,   // -1..1, encima de la del estilo
        val contrast: Float = 0f,     // -1..1, encima del del estilo (#378)
        val scratches: Float = 0f,    // 0..1
        val leaks: Float = 0f,        // 0..1
        val seed: Int = 1,
        val style: String = RetroluxStyle.DEFAULT
    ) : Edit {
        override val toolId: String get() = Tool.RETROLUX
    }

    /**
     * Pelicula granulada (#56): respuesta de emulsion + su grano.
     */
    @Serializable
    @SerialName("grainyFilm")
    data class GrainyFilm(
        val strength: Float = 0f,   // 0..1
        val grain: Float = GrainyFilmStyle.BASE_GRAIN, // 0..1
        val style: String = GrainyFilmStyle.DEFAULT,
        /**
         * Grano independiente de la intensidad, como en Snapseed (#399): a intensidad 0 queda
         * solo el grano. Falso = la cuenta de antes (grano x intensidad, y nada a 0), que es
         * como se siguen dibujando las capas guardadas antes de este campo.
         */
        val grainAlone: Boolean = false
    ) : Edit {
        override val toolId: String get() = Tool.GRAINY_FILM

        /**
         * La misma capa con el grano independiente y el MISMO render: el grano efectivo de
         * antes era grano x intensidad. Se aplica al volver a editar una capa vieja.
         */
        fun upgraded(): GrainyFilm =
            if (grainAlone) this
            else copy(grain = grain * strength.coerceIn(0f, 1f), grainAlone = true)
    }

    /**
     * Vintage (#55): viraje de emulsion vieja, con su propia vineta.
     *
     * La vineta va DENTRO del filtro y no como capa aparte porque en una foto vieja el
     * oscurecimiento de las esquinas es parte del mismo defecto que el viraje, y
     * separarlos obligaba a reajustar dos capas para mover una sola cosa.
     */
    @Serializable
    @SerialName("vintage")
    data class Vintage(
        val strength: Float = 0f,       // 0..1
        val brightness: Float = 0f,     // -1..1, en paradas
        val saturation: Float = 0f,     // -1..1, ENCIMA de la que ya baja el filtro
        val vignette: Float = VintageStyle.BASE_VIGNETTE, // 0..1, escalado por la fuerza
        val centerX: Float = 0.5f,
        val centerY: Float = 0.5f,
        val style: String = VintageStyle.DEFAULT,
        /** Desenfoca tambien los bordes que oscurece la vineta, como en Snapseed (#400). */
        val vignetteBlur: Boolean = false
    ) : Edit {
        override val toolId: String get() = Tool.VINTAGE
    }

    /**
     * Drama (#54): contraste duro + estructura, con el estilo decidiendo por donde.
     *
     * Hasta #54 era una receta que escribia tres edits sueltos en la pila. Como capa
     * propia se puede reajustar, enmascarar y reordenar de una pieza, y el estilo deja
     * de ser un nombre para ser un parametro del render.
     */
    @Serializable
    @SerialName("drama")
    data class Drama(
        val strength: Float = 0f,      // 0..1
        val saturation: Float = 0f,    // -1..1, ENCIMA de la que ya baja el filtro
        val style: String = DramaStyle.DEFAULT
    ) : Edit {
        override val toolId: String get() = Tool.DRAMA
    }

    @Serializable
    @SerialName("hdr")
    data class Hdr(
        val strength: Float = 0f,
        val brightness: Float = 0f,  // -1..1
        val saturation: Float = 0f,  // -1..1
        val smoothing: Float = 0f,   // 0..1 (detalle fino -> escala grande)
        val style: String = HdrStyle.DEFAULT
    ) : Edit {
        override val toolId: String get() = Tool.HDR
    }

    @Serializable
    @SerialName("grain")
    data class Grain(
        val strength: Float = 0f,
        val size: Float = 0f,        // 0..1 (fino -> grueso)
        val colour: Boolean = false  // grano de color en vez de monocromo
    ) : Edit {
        override val toolId: String get() = Tool.GRAIN
    }

    @Serializable
    @SerialName("glow")
    data class Glow(
        val strength: Float = 0f,
        val saturation: Float = 0f, // -1..1
        val warmth: Float = 0f,     // -1..1 (frio -> calido)
        val style: String = GlowStyle.DEFAULT
    ) : Edit {
        override val toolId: String get() = Tool.GLOW
    }

    @Serializable
    @SerialName("lensBlur")
    data class LensBlur(
        val strength: Float = 0f,
        val shape: String = BlurShape.CIRCULAR,
        val centerX: Float = 0.5f,
        val centerY: Float = 0.5f,
        val radius: Float = 0f,      // 0..1, zona nitida; 0 = sin zona nitida (render antiguo)
        val transition: Float = 1f,  // 0..1, ancho de la transicion
        val angleDeg: Float = 0f,    // orientacion de la elipse o de la banda lineal
        val vignette: Float = 0f,    // 0..1, oscurecido de los bordes que acompana al desenfoque
        /**
         * Forma de los brillos desenfocados ([HighlightShape]). Vacio = sin bokeh, el
         * render de antes de #393, asi que las sesiones guardadas se ven igual.
         */
        val highlightShape: String = HighlightShape.NONE
    ) : Edit {
        override val toolId: String get() = Tool.LENS_BLUR
    }

    @Serializable
    @SerialName("doubleExpo")
    data class DoubleExpo(
        val blend: String = "normal",
        val opacity: Float = 0.5f,
        val scale: Float = 1f,
        val rotationDeg: Float = 0f,
        val offsetX: Float = 0f,
        val offsetY: Float = 0f,
        /**
         * La segunda foto, la que se mezcla (#126).
         *
         * Antes solo vivia en memoria, asi que la capa sobrevivia a cerrar la foto y la
         * foto no: quedaba una capa en la pila que no pintaba nada y que el editor seguia
         * ofreciendo enmascarar y ocultar. Nula en las sesiones escritas antes de esto, que
         * es exactamente lo que eran: una doble exposicion sin con que hacerla.
         */
        val uri: String? = null
    ) : Edit {
        override val toolId: String get() = Tool.DOUBLE_EXPO

        /**
         * Sin segunda foto no hay nada que mezclar, asi que la capa no pinta un solo pixel
         * (#319). Tocar la foto con el panel diciendo "Sin imagen" creaba la capa igual, y
         * confirmar la dejaba en la pila: un paso de deshacer y una capa que el editor
         * seguia ofreciendo enmascarar y ocultar, encima de una foto sin tocar.
         *
         * Con la segunda foto puesta compromete siempre, aunque la opacidad siga en la
         * mitad de fabrica, porque entonces la herramienta SI esta ensenando su efecto y
         * confirmarla es una decision.
         */
        override val hasVisibleEffect: Boolean get() = uri != null

        companion object {
            /**
             * Las segundas fotos que las capas de doble exposicion de [edits] necesitan, en
             * orden de pila y sin repetir (#416).
             *
             * Cada capa pinta con la SUYA, asi que ya no hay una unica foto por pila: el pase
             * busca cada capa por su uri, y quien carga (el editor, la exportacion, la tira de
             * estilos) pide exactamente estas. Sin foto la capa no mezcla nada, asi que su uri
             * nula no entra en la lista.
             */
            fun neededUris(edits: List<Edit>): List<String> =
                edits.filterIsInstance<DoubleExpo>().mapNotNull { it.uri }.distinct()

            /**
             * Las uris de [loaded] cuya capa ya no esta en [edits], y por tanto se pueden
             * soltar. Es lo que impide que las caches de fotos crezcan sin tope: deshacer o
             * borrar una capa deja su foto sin dueño, y no hay por que retenerla (#416).
             */
            fun <T> staleUris(loaded: Map<String, T>, edits: List<Edit>): Set<String> {
                val needed = neededUris(edits).toSet()
                return loaded.keys.filterTo(HashSet()) { it !in needed }
            }
        }
    }

    @Serializable
    @SerialName("textOverlay")
    data class TextOverlay(
        val content: String = "",
        val colorInt: Long = 0xFFFFFFFFL,
        val sizePct: Float = 0.08f,
        /**
         * Donde se coloca el texto cuando no se ha arrastrado: arriba, en medio o abajo,
         * siempre centrado a lo ancho. Manda solo si [posX] y [posY] son negativos.
         */
        val gravity: String = "center",
        /**
         * Posicion libre del texto, 0..1 sobre el marco (#75). Negativo = sin colocar, y
         * entonces manda [gravity], que es exactamente como se dibujaba antes.
         *
         * El texto va donde la foto deja sitio, y ese sitio es distinto en cada foto: el
         * cielo arriba a la izquierda, el agua bajo el horizonte, la pared lisa detras del
         * sujeto. Con tres posiciones centradas cae encima de la cara demasiadas veces.
         */
        val posX: Float = -1f,
        val posY: Float = -1f,
        /** Tipografia; la de fabrica es la del sistema, con la que se dibujaba antes. */
        val font: String = TextFont.DEFAULT,
        /** 0 = transparente, 1 = opaco. */
        val opacity: Float = 1f,
        /** Giro en grados alrededor del propio texto. */
        val rotationDeg: Float = 0f,
        /** Grosor del contorno como fraccion del tamano de letra; 0 = sin contorno. */
        val outlinePct: Float = 0f,
        /**
         * Recorta el texto sobre un velo del color elegido, en vez de pintarlo: la foto
         * se ve POR DENTRO de las letras.
         */
        val inverted: Boolean = false,
        /**
         * Se compone en SU sitio de la pila y no encima de todo (#420), asi que lo que venga
         * detras (desenfoque, grano, filtros) le afecta. False = encima de todo, que es como
         * se pintaba antes: una sesion vieja no trae el campo y se ve igual. Lo ponen a true
         * las capas nuevas de la herramienta ([OverlayOrder.newLayer]).
         */
        val positional: Boolean = false
    ) : Edit {
        override val toolId: String get() = Tool.TEXT

        /** Si el usuario ya lo arrastro a algun sitio. */
        val placed: Boolean get() = posX >= 0f && posY >= 0f
    }

    @Serializable
    @SerialName("frame")
    data class Frame(
        val colorInt: Long = 0xFFFFFFFFL,
        val widthPct: Float = 0.02f,
        /** Como se reparte ese grosor; el de fabrica es el borde recto de siempre. */
        val style: String = FrameStyle.DEFAULT,
        /**
         * Variacion del estilo (#426): el mismo look con un parametro suyo cambiado. La 0 es
         * la de fabrica, identica al render de antes de que existiera este campo, asi que
         * una sesion vieja se revela pixel a pixel igual. La serializacion la omite en 0.
         */
        val variation: Int = 0,
        /** En su sitio de la pila o encima de todo; ver [TextOverlay.positional] (#420). */
        val positional: Boolean = false
    ) : Edit {
        override val toolId: String get() = Tool.FRAME
    }

    @Serializable
    @SerialName("perspective")
    data class Perspective(
        val corners: PerspectiveCorners = PerspectiveCorners.IDENTITY,
        val mode: String = "free",
        /**
         * Que hay donde la foto ya no llega ([ExpandFill]). Vacio = borde replicado, que
         * es lo unico que habia: asi una pila guardada antes de #76 se sigue viendo igual
         * sin tener que migrar nada.
         */
        val fill: String = "",
        /** Version del relleno inteligente ([SmartFill.VERSION]); 0 = el de antes de #439. */
        val fillVersion: Int = 0
    ) : Edit {
        override val toolId: String get() = Tool.PERSPECTIVE

        /**
         * Sin deformacion no hay lienzo nuevo, asi que ni el modo ni el relleno pintan
         * nada: la capa es identidad aunque esos dos campos vengan puestos.
         */
        override val hasVisibleEffect: Boolean get() = !corners.isIdentity()
    }

    @Serializable
    @SerialName("expand")
    data class Expand(
        val edges: ExpandEdges = ExpandEdges(),
        val mirror: Boolean = false,
        /**
         * Relleno del lienzo nuevo. Vacio = lo que diga [mirror], que es el unico campo
         * que existia: asi una sesion guardada antes de #41 se sigue leyendo entera sin
         * tener que migrar nada.
         */
        val fill: String = "",
        /**
         * Version del relleno inteligente ([SmartFill.VERSION]). 0 = el de antes de #439,
         * con los bloques a su brillo; asi una sesion guardada antes pinta igual.
         */
        val fillVersion: Int = 0
    ) : Edit {
        override val toolId: String get() = Tool.EXPAND

        /** Sin bordes que anadir no hay lienzo nuevo que rellenar. */
        override val hasVisibleEffect: Boolean get() = !edges.isEmpty()

        val fillMode: String
            get() = when {
                fill.isNotEmpty() -> fill
                mirror -> ExpandFill.MIRROR
                else -> ExpandFill.EDGE
            }
    }

    @Serializable
    @SerialName("brush")
    data class Brush(
        val param: String = "exposure",
        /**
         * Intensidad de la capa entera. Desde #270 la que manda es la de cada pincelada
         * ([amounts]); esta se conserva para las sesiones guardadas antes, donde era la
         * unica que habia. Ver [BrushStrokes.dabs].
         */
        val amount: Float = 0f,
        val strokes: List<HealStroke> = emptyList(),
        /**
         * Intensidad de cada pincelada, en el mismo orden que [strokes]. Vacia o mas corta
         * que [strokes] significa que las que faltan van con [amount], que es como se leen
         * las sesiones anteriores a #270.
         */
        val amounts: List<Float> = emptyList()
    ) : Edit {
        // un edit por parametro: cada pincel apila su propio efecto
        override val toolId: String get() = "${Tool.BRUSH}:$param"
    }

    @Serializable
    @SerialName("headPose")
    data class HeadPose(
        val leftEye: ControlPoint? = null,
        val rightEye: ControlPoint? = null,
        val mouth: ControlPoint? = null,
        val yawDeg: Float = 0f,
        val pitchDeg: Float = 0f,
        // Los tres de #264. De -1 a 1 con el 0 en "no tocar", asi que una sesion guardada
        // cuando solo existia el giro se lee igual que antes.
        val pupilSize: Float = 0f,
        val smile: Float = 0f,
        val focalLength: Float = 0f
    ) : Edit {
        override val toolId: String get() = Tool.HEAD_POSE
    }
}

/**
 * Estado serializado de una sesion.
 *
 * [masks] va por id de CAPA y es opcional: las sesiones guardadas antes de las mascaras se
 * leen igual, simplemente sin ninguna.
 *
 * [ids] es el id estable de cada capa, en el orden de [edits] (#409). Una sesion de antes
 * no lo trae y cada capa recibe como id su herramienta: como hasta ahora habia una capa por
 * herramienta, son unicos, y las claves viejas de [masks] y las filas viejas de capas
 * ocultas ya son ids validos sin reescribir nada.
 */
@Serializable
data class EditState(
    val edits: List<Edit> = emptyList(),
    val masks: Map<String, LayerMask> = emptyMap(),
    val ids: List<String> = emptyList()
)

/**
 * Pila de ediciones no destructiva con undo/redo por instantaneas (correcto tambien
 * cuando una herramienta reemplaza su propio edit). Los rangos de undo no se persisten.
 */
class EditStack(
    initialEdits: List<Edit> = emptyList(),
    initialMasks: Map<String, LayerMask> = emptyMap(),
    initialIds: List<String>? = null
) {

    /**
     * Instantanea completa: las mascaras se deshacen con su capa, no por separado, y el
     * encuadre va DENTRO porque recortar tambien es editar (#205).
     */
    private data class Snapshot(
        val edits: List<Edit>,
        val ids: List<String>,
        val masks: Map<String, LayerMask>,
        val geometry: GeometryModel
    )

    private var current: List<Edit> = initialEdits.toList()

    /**
     * Las capas repetidas que metio el ultimo [applyStyle] y la pila tal como la dejo (#417).
     * Si la pila sigue siendo esa misma lista, el siguiente estilo las retira antes de entrar.
     * Cualquier otro cambio (incluido deshacer) asigna una lista nueva y las deja en paz.
     */
    private var styleExtras: Set<String> = emptySet()
    private var styleMark: List<Edit>? = null

    /** Id de cada capa, alineado con [current]. Ids que no casan (tamano, repetidos) se ignoran. */
    private var currentIds: List<String> =
        initialIds?.takeIf { it.size == current.size && it.toSet().size == it.size }?.toList()
            ?: uniqueFallbackIds(current)

    /** Mascaras por id de capa. */
    private var currentMasks: Map<String, LayerMask> = initialMasks.filterValues { !it.isEmpty }
    private val undoStack = ArrayDeque<Snapshot>()
    private val redoStack = ArrayDeque<Snapshot>()

    /**
     * Recorte, enderezado y cuartos de vuelta. Vive aqui, y no suelto en la pantalla, porque
     * si no deshacer no lo ve: medido en #205, con un look aplicado y un recorte encima,
     * deshacer quitaba el LOOK y dejaba el recorte, o sea que revertia una operacion que no
     * era la ultima, y la hoja de ediciones decia "ninguna edicion" sobre una foto recortada
     * y girada 41,7 grados.
     */
    var geometry: GeometryModel = GeometryModel()
        private set

    val edits: List<Edit> get() = current

    /** Id estable de cada capa, en el orden de [edits] (#409). */
    val layerIds: List<String> get() = currentIds

    /** Mascaras por id de capa. Una capa sin entrada se aplica entera. */
    val layerMasks: Map<String, LayerMask> get() = currentMasks

    // --- Estado del paso abierto (#409, fase 2) ---
    //
    // Un paso es la visita a una herramienta. Abrir desde el menu lo empieza SIN anclas, de
    // modo que el primer commit de la herramienta crea una capa nueva. Retocar desde la lista
    // lo abre anclado a la capa de la fila, y entonces los commits la sustituyen en su sitio
    // (#407). El estado del paso no se deshace ni se guarda: vive lo que dura la visita.

    private var stepOpen: Boolean = false
    private var stepAnchors: Set<String> = emptySet()

    /**
     * Slot de insercion: id de la capa detras de la cual cae la proxima capa nueva. Lo pone
     * "Insertar despues" en la hoja de capas. La primera capa creada en un paso cae ahi y el
     * slot avanza a ella, de modo que un commit de varias capas (Ajustar imagen) queda
     * contiguo y en orden. Se limpia al terminar el paso que lo uso.
     */
    var insertAfter: String? = null
    private var insertUsed: Boolean = false

    /** Abre un paso anclado a [anchors] (ids de capa). Sin anclas, el paso nace desde neutro. */
    fun beginStep(anchors: Set<String> = emptySet()) {
        stepOpen = true
        stepAnchors = anchors
        insertUsed = false
    }

    /** Cierra el paso y, si este uso el slot, lo limpia. */
    fun endStep() {
        stepOpen = false
        stepAnchors = emptySet()
        if (insertUsed) insertAfter = null
        insertUsed = false
    }

    /**
     * Capas que pertenecen al paso abierto (las ancladas), en el orden de la pila. Vacias sin
     * paso: es lo que los paneles leen para sembrarse desde neutro en una visita del menu.
     */
    fun stepLayers(): List<Edit> {
        if (!stepOpen) return emptyList()
        return current.indices.filter { currentIds[it] in stepAnchors }.map { current[it] }
    }

    /** Copia sin historial: mismos edits, ids, mascaras, encuadre y estado de paso. */
    fun copy(): EditStack {
        val c = EditStack(current, currentMasks, currentIds)
        c.stepOpen = stepOpen
        c.stepAnchors = stepAnchors
        c.insertAfter = insertAfter
        c.insertUsed = insertUsed
        c.adoptGeometry(geometry)
        return c
    }

    /**
     * Con paso abierto, el indice de la capa de [toolId] que esta anclada, o -1. Sin paso, la
     * primera capa de [toolId], como en la fase 1.
     */
    private fun targetIndex(toolId: String): Int {
        if (!stepOpen) return current.indexOfFirst { it.toolId == toolId }
        return current.indices.firstOrNull { i ->
            current[i].toolId == toolId && currentIds[i] in stepAnchors
        } ?: -1
    }

    /**
     * La capa de [toolId] que [apply] sustituiria ahora mismo, o null si crearia una nueva.
     * Lo que hay que leer para SUMAR a una capa: leer otra (la ultima de esa herramienta, de
     * una visita anterior) copiaba sus trazos dentro de la capa nueva y se pintaban dos veces
     * (#470).
     */
    fun targetOf(toolId: String): Edit? = targetIndex(toolId).takeIf { it >= 0 }?.let { current[it] }

    private fun selectiveLayer(): Edit.Selective? {
        val i = targetIndex(Tool.SELECTIVE)
        return if (i >= 0) current[i] as? Edit.Selective else null
    }

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    /** Instantaneas guardadas ahora mismo. Expuesto para poder comprobar el tope. */
    val undoDepth: Int get() = undoStack.size

    /**
     * Mete [edit] en la pila sustituyendo al de SU herramienta.
     *
     * Una capa sin efecto ([Edit.hasVisibleEffect]) no entra: confirmar Perspectiva o
     * Ampliar sin tocar nada dejaba una capa identidad que el usuario no habia hecho, con
     * su paso de deshacer y su pase de render (#312). Pero si la herramienta YA tenia capa,
     * volver a la identidad significa quitarla, no ignorar la confirmacion: ese es el
     * camino de "abro Perspectiva, toco Reset y confirmo", que tiene que dejar la foto sin
     * perspectiva y es un paso de deshacer legitimo.
     *
     * Devuelve si la pila ha cambiado.
     */
    fun apply(edit: Edit): Boolean {
        // Quitarla por [removeTool] y no a mano: asi la mascara de la capa se va con ella,
        // que es la regla que ya estaba escrita alli.
        if (!edit.hasVisibleEffect) return removeTool(edit.toolId)
        pushUndo()
        val edits = current.toMutableList()
        val ids = currentIds.toMutableList()
        place(edits, ids, edit)
        current = edits
        currentIds = ids
        return true
    }

    /**
     * Coloca [edit] y devuelve el id de la capa que ha escrito.
     *
     * Con paso abierto: si la herramienta tiene una capa anclada, la sustituye en su sitio
     * conservando su id; si no, crea una capa nueva con id nuevo en el slot de insercion (o
     * encima si no hay), y el id nuevo pasa a ser ancla del paso. Sin paso: la regla de la
     * fase 1, sustituir la capa de la herramienta y mandarla al final conservando su id.
     */
    private fun place(edits: MutableList<Edit>, ids: MutableList<String>, edit: Edit): String {
        // Revelar no se inserta detras de nadie: es la base de la foto y vive en el indice 0.
        // Sustituye a la que ya hubiera en su sitio conservando su id.
        if (edit is Edit.Develop) {
            val i = edits.indexOfFirst { it is Edit.Develop }
            val id = if (i >= 0) ids[i] else newId()
            if (i >= 0) {
                edits[i] = edit
                ids[i] = id
            } else {
                edits.add(0, edit)
                ids.add(0, id)
            }
            stepAnchors = stepAnchors + id
            return id
        }
        if (!stepOpen) {
            val i = edits.indexOfFirst { it.toolId == edit.toolId }
            val id = if (i >= 0) ids.removeAt(i).also { edits.removeAt(i) } else newId()
            edits.add(edit)
            ids.add(id)
            return id
        }
        // Se busca en las listas que se estan construyendo, no en [current]: dentro de un
        // [applyAll] una capa nueva ya puede haber entrado en el slot y desplazado los indices.
        val i = edits.indices.firstOrNull { edits[it].toolId == edit.toolId && ids[it] in stepAnchors } ?: -1
        if (i >= 0) {
            edits[i] = edit
            return ids[i]
        }
        val id = newId()
        val slotIndex = insertAfter?.let { ids.indexOf(it) } ?: -1
        val at = if (slotIndex >= 0) slotIndex + 1 else ids.size
        edits.add(at, edit)
        ids.add(at, id)
        stepAnchors = stepAnchors + id
        if (slotIndex >= 0) {
            insertAfter = id
            insertUsed = true
        }
        return id
    }

    /**
     * Varias capas de UNA sola vez: un paso de deshacer para todas (#226).
     *
     * Lo que el usuario ha hecho es una cosa - confirmar una herramienta, tocar un estilo -
     * aunque por dentro toque varias capas. Ajustar exposicion, contraste y saturacion en
     * la misma visita a Ajustar imagen gastaba tres deshaceres, uno por parametro, y el
     * usuario no tenia forma de saber cuantos le iban a hacer falta.
     *
     * Cada edit sustituye al de SU herramienta y se va al final, igual que en [apply].
     * Devuelve false con la lista vacia, sin tocar la pila ni gastar un paso.
     */
    fun applyAll(edits: List<Edit>): Boolean {
        if (edits.isEmpty()) return false
        pushUndo()
        val next = current.toMutableList()
        val ids = currentIds.toMutableList()
        for (e in edits) place(next, ids, e)
        current = next
        currentIds = ids
        return true
    }

    /**
     * Mete las capas de un estilo personal ENCIMA de las que ya tiene la foto (#190).
     *
     * Antes el carrusel hacia `stack = otro` y la foto perdia todo lo editado de golpe, sin
     * aviso y sin vuelta atras: medido, una vineta desaparecia al tocar un estilo y ningun
     * deshacer la traia de vuelta, porque el reemplazo cambiaba el objeto entero y el nuevo
     * venia sin historial. Media hora de pincel se iba en un toque.
     *
     * Cada capa del estilo entra como entraria por [apply]: sustituye a la de SU herramienta
     * y se va al final, dejando en paz al resto de la pila. Asi el carrusel significa lo
     * mismo en sus dos mitades, porque los looks de fabrica ya iban por [apply].
     *
     * Va con UN solo [pushUndo] para todas, que es lo que el usuario entiende por "el
     * estilo": un toque, un deshacer.
     *
     * [styleMasks] son las mascaras del estilo. La mascara de una capa que el estilo trae es
     * la suya o ninguna: conservar la que hubiera recortaria la capa nueva con un pincel
     * pintado para otra cosa, y el usuario no vería donde. Las de las demas capas no se
     * tocan, igual que las capas.
     *
     * Devuelve false si el estilo esta vacio, sin apilar nada ni gastar un paso de deshacer.
     */
    fun applyStyle(styleEdits: List<Edit>, styleMasks: Map<String, LayerMask> = emptyMap()): Boolean {
        if (styleEdits.isEmpty()) return false
        // Si la pila no ha cambiado desde el estilo anterior, el usuario esta pasando por el
        // carrusel: las repeticiones que trajo aquel se van antes de meter las de este, o
        // tocar A, B y A otra vez acumularia capas (#417).
        val prevExtras = if (current === styleMark) styleExtras else emptySet()
        pushUndo()
        val next = current.toMutableList()
        val ids = currentIds.toMutableList()
        for (i in ids.indices.reversed()) {
            if (ids[i] in prevExtras) {
                ids.removeAt(i)
                next.removeAt(i)
            }
        }
        // Solo los ids que este applyAll ha escrito: con herramientas repetidas, tocar por
        // herramienta enganaria a capas de otras visitas que no son de este estilo (#409).
        val written = LinkedHashMap<String, String>() // id -> toolId
        // La PRIMERA capa de cada herramienta sustituye a la de la foto, como siempre; las
        // repeticiones (dos Exposure en el mismo estilo) entran encima como capas nuevas,
        // en su orden. Antes la segunda pisaba a la primera y el estilo salia con una (#417).
        val seen = HashSet<String>()
        val extras = HashSet<String>()
        for (e in styleEdits) {
            if (e is Edit.Develop || seen.add(e.toolId)) {
                written[place(next, ids, e)] = e.toolId
            } else {
                val id = newId()
                next.add(e)
                ids.add(id)
                written[id] = e.toolId
                extras.add(id)
            }
        }
        current = next
        currentIds = ids
        styleExtras = extras
        styleMark = next
        currentMasks = (currentMasks - written.keys) + written.entries.mapNotNull { (id, tool) ->
            styleMasks[tool]?.takeIf { !it.isEmpty }?.let { id to it }
        }
        return true
    }

    /**
     * Pega la pila [source] en esta, reemplazando (Replace) o insertandola (Insert).
     *
     * Cada capa de [source] recibe un id nuevo, para que dos pegados de la misma pila sean
     * independientes y sus mascaras y ocultaciones no se toquen entre si (#409). Las mascaras
     * viajan con su capa, re-claveadas al id nuevo, y las que no casan con una capa pegada se
     * descartan.
     *
     * El Revelar viaja entre RAWs (decision del 25-Dic-2026): sobre un RAW el del origen, si
     * lo trae, sustituye al del destino en el indice 0 con id nuevo. Si el origen no trae
     * ninguno, el del destino se queda (es parte de su base, como el encuadre). Sobre un
     * no-RAW se descarta en ambos modos. Los estilos siguen sin llevarlo (ver [StyleLayers]).
     *
     * Replace deja exactamente las capas y mascaras de [source] (mas el Revelar segun la regla
     * de arriba). El encuadre no se toca, que es lo que "la geometria no se copia" quiere
     * decir aqui. Insert mete el bloque entero justo detras del slot [insertAfter], o encima
     * si no hay, sin tocar lo que ya habia.
     *
     * En Insert, si esta pila ya lleva una doble exposicion, la del origen se salta con su
     * mascara e id oculto: solo puede haber una (#416, decision del 24-Dic-2026). Replace no
     * salta nada.
     *
     * Un solo paso de deshacer para todo, de modo que un deshacer lo revierte entero (#226).
     *
     * Devuelve el mapa id-origen -> id-nuevo de las capas pegadas (vacio si no se pego nada),
     * que es lo que el que llama necesita para trasladar las ocultaciones.
     */
    fun paste(source: EditStack, replace: Boolean, targetIsRaw: Boolean): Map<String, String> {
        if (source.edits.isEmpty()) return emptyMap()
        val srcDevelop = source.edits.firstOrNull { it is Edit.Develop } as? Edit.Develop
        val targetDevelop = current.firstOrNull { it is Edit.Develop } as? Edit.Develop
        val targetDevelopId = if (targetDevelop != null) {
            currentIds[current.indexOfFirst { it is Edit.Develop }]
        } else null
        // El Revelar no entra en el bloque de capas pegadas: se coloca aparte, al final.
        val keep = source.edits.indices.filter { i ->
            source.edits[i] !is Edit.Develop
        }
        val idMap = HashMap<String, String>(keep.size)
        for (i in keep) idMap[source.layerIds[i]] = newId()
        val newEdits = keep.map { source.edits[it] }
        val newIds = keep.map { idMap.getValue(source.layerIds[it]) }
        val newMasks = source.layerMasks.mapNotNull { (id, m) -> idMap[id]?.let { it to m } }.toMap()
        pushUndo()
        if (replace) {
            current = newEdits
            currentIds = newIds
            currentMasks = newMasks
        } else {
            val slotIndex = insertAfter?.let { currentIds.indexOf(it) } ?: -1
            val at = if (slotIndex >= 0) slotIndex + 1 else currentIds.size
            current = current.toMutableList().apply { addAll(at, newEdits) }
            currentIds = currentIds.toMutableList().apply { addAll(at, newIds) }
            currentMasks = currentMasks + newMasks
            if (slotIndex >= 0) insertAfter = null
        }
        if (targetIsRaw) {
            val dev = srcDevelop ?: targetDevelop
            if (dev != null) {
                val devId = if (srcDevelop != null) {
                    val id = newId()
                    idMap[source.layerIds[source.edits.indexOf(srcDevelop)]] = id
                    id
                } else {
                    targetDevelopId!!
                }
                val sinDev = current.filterNot { it is Edit.Develop }
                val sinDevIds = currentIds.filterIndexed { i, _ -> current[i] !is Edit.Develop }
                current = listOf(dev) + sinDev
                currentIds = listOf(devId) + sinDevIds
            }
        }
        return idMap
    }

    /**
     * Adopta lo que se ha construido en [working], una [copy] de esta pila, en UN solo paso
     * de deshacer (#466). Es para las herramientas que ensayan varias operaciones sobre una
     * copia (las pasadas de Pincel, cada una con su apply o su removeTool) y confirman el
     * resultado de golpe: un tick, un deshacer.
     *
     * Se trae tambien el estado del paso (anclas y slot de insercion), para que la pila quede
     * como si las operaciones se hubieran hecho aqui. Devuelve false, sin gastar paso, si la
     * copia no ha cambiado nada.
     */
    fun commit(working: EditStack): Boolean {
        if (working.current == current && working.currentIds == currentIds &&
            working.currentMasks == currentMasks
        ) return false
        pushUndo()
        current = working.current
        currentIds = working.currentIds
        currentMasks = working.currentMasks
        stepAnchors = working.stepAnchors
        insertAfter = working.insertAfter
        insertUsed = working.insertUsed
        return true
    }

    /** Elimina el edit de una herramienta (equivale a restablecerla). Devuelve true si habia algo. */
    fun removeTool(toolId: String): Boolean {
        if (current.none { it.toolId == toolId }) return false
        removeWhere {
            if (stepOpen) current[it].toolId == toolId && currentIds[it] in stepAnchors
            else current[it].toolId == toolId
        }
        return true
    }

    /** Elimina la capa [layerId] con su mascara. Devuelve true si estaba. */
    fun removeLayer(layerId: String): Boolean {
        if (layerId !in currentIds) return false
        removeWhere { currentIds[it] == layerId }
        return true
    }

    private inline fun removeWhere(crossinline gone: (Int) -> Boolean) {
        pushUndo()
        val quitar = current.indices.filter(gone)
        val idsQuitados = quitar.map { currentIds[it] }.toSet()
        current = current.filterIndexed { i, _ -> i !in quitar }
        currentIds = currentIds.filterIndexed { i, _ -> i !in quitar }
        // La mascara se va con la capa: dejarla huerfana reapareceria al volver a aplicar
        // la herramienta, con un recorte que el usuario ya no recuerda haber pintado.
        currentMasks = currentMasks - idsQuitados
        // Y el ancla del paso tambien, si la capa estaba anclada.
        stepAnchors = stepAnchors - idsQuitados
    }

    fun maskFor(layerId: String): LayerMask? = currentMasks[layerId]

    /** Fija (o borra, si queda vacia) la mascara de la capa [layerId]. */
    fun setMask(layerId: String, mask: LayerMask?) {
        pushUndo()
        currentMasks = if (mask == null || mask.isEmpty) currentMasks - layerId
        else currentMasks + (layerId to mask)
    }

    /**
     * Sustituye el edit de la capa [layerId] CONSERVANDO su posicion en la pila (a diferencia
     * de apply, que la manda al final).
     */
    fun replaceInPlace(layerId: String, edit: Edit): Boolean {
        val index = currentIds.indexOf(layerId)
        if (index < 0) return false
        pushUndo()
        current = current.toMutableList().apply { set(index, edit) }
        return true
    }

    /**
     * Gira el marco [quarterTurns] cuartos: los puntos colocados y el encuadre a la vez.
     *
     * Girar cambia el sistema de coordenadas en el que estan escritas TODAS las ediciones
     * (#182), asi que los puntos de la pila y el recorte giran juntos o uno de los dos acaba
     * en otra foto. Antes el historial se giraba entero, instantanea a instantanea, para que
     * el primer deshacer tras un giro no devolviera los puntos al marco de antes. Eso ya no
     * hace falta: ahora cada instantanea lleva SU encuadre, asi que una guardada antes del
     * giro es coherente consigo misma - puntos del marco viejo con el encuadre viejo - y
     * deshacer la restaura entera. Lo que se gana es que el giro se puede deshacer, que es
     * lo que el usuario espera del boton (#205).
     */
    fun turnPoints(quarterTurns: Int) {
        if (((quarterTurns % 4) + 4) % 4 == 0) return
        pushUndo()
        current = current.map { PointTurn.edit(it, quarterTurns) }
        currentMasks = currentMasks.mapValues { (_, m) -> PointTurn.mask(m, quarterTurns) }
        geometry = geometry.turned(quarterTurns)
    }

    /**
     * Voltea la foto con todo lo que lleva puesto (#302).
     *
     * Mismo trato que [turnPoints], que es su hermano: el espejo no es una edicion mas de la
     * pila sino un CAMBIO DEL SISTEMA DE COORDENADAS, asi que los puntos y las mascaras se
     * reflejan donde esten y el encuadre lo hace en [GeometryModel.mirrored]. Y como el giro,
     * se apila para que el boton se pueda deshacer.
     */
    fun mirror() {
        pushUndo()
        current = current.map { PointTurn.edit(it, 0, mirror = true) }
        currentMasks = currentMasks.mapValues { (_, m) -> PointTurn.mask(m, 0, mirror = true) }
        geometry = geometry.mirrored()
    }

    /**
     * Encuadre nuevo, con su paso de deshacer. Devuelve false si no cambia nada, para no
     * gastar un paso en cerrar el recorte sin haberlo tocado.
     */
    fun setGeometry(next: GeometryModel): Boolean {
        if (next == geometry) return false
        pushUndo()
        geometry = next
        return true
    }

    /**
     * Encuadre que YA traia la sesion al abrirla. No es un paso que deshacer: al abrir una
     * foto no hay nada antes a lo que volver, y apilarlo dejaria el boton de deshacer
     * encendido sobre una foto que el usuario no ha tocado todavia.
     */
    fun adoptGeometry(next: GeometryModel) {
        geometry = next
    }

    fun undo(): Boolean {
        val previous = undoStack.removeLastOrNull() ?: return false
        redoStack.addLast(Snapshot(current, currentIds, currentMasks, geometry))
        current = previous.edits
        currentIds = previous.ids
        currentMasks = previous.masks
        geometry = previous.geometry
        return true
    }

    fun redo(): Boolean {
        val next = redoStack.removeLastOrNull() ?: return false
        undoStack.addLast(Snapshot(current, currentIds, currentMasks, geometry))
        current = next.edits
        currentIds = next.ids
        currentMasks = next.masks
        geometry = next.geometry
        return true
    }

    /**
     * Deja la pila en [edits] y el encuadre en [geometry], en UN solo paso de deshacer: es
     * lo que necesita "Quitar todo", que por eso se puede deshacer entero (#120).
     *
     * Cada edit reutiliza el id de la capa de su herramienta, si la hay, y con el su mascara.
     */
    fun reset(edits: List<Edit>, geometry: GeometryModel = this.geometry, ids: List<String>? = null) {
        val (normEdits, normIds) = normalizeDevelop(edits, ids)
        pushUndo()
        val finalIds: List<String>
        if (normIds != null && normIds.size == normEdits.size && normIds.toSet().size == normIds.size) {
            finalIds = normIds
        } else {
            val usados = HashSet<String>()
            finalIds = normEdits.map { e ->
                val i = current.indexOfFirst { it.toolId == e.toolId }
                val id = if (i >= 0) currentIds[i] else newId()
                if (usados.add(id)) id else newId().also { usados.add(it) }
            }
        }
        current = normEdits.toList()
        currentIds = finalIds
        currentMasks = currentMasks.filterKeys { it in finalIds.toHashSet() }
        this.geometry = geometry
    }

    /** Lleva la capa de [toolId] al final con [edit] (o la crea), conservando su id. */
    private fun moveToEnd(toolId: String, edit: Edit) {
        if (stepOpen) {
            val i = targetIndex(toolId)
            if (i >= 0) {
                current = current.toMutableList().apply { set(i, edit) }
                return
            }
            val edits = current.toMutableList()
            val ids = currentIds.toMutableList()
            place(edits, ids, edit)
            current = edits
            currentIds = ids
            return
        }
        val i = current.indexOfFirst { it.toolId == toolId }
        val id = if (i >= 0) currentIds[i] else newId()
        current = current.filterNot { it.toolId == toolId } + edit
        currentIds = currentIds.filterIndexed { j, _ -> j != i } + id
    }

    /** Anade un punto de control selectivo (fusiona en el edit Selective existente). */
    fun applySelectivePoint(point: ControlPoint) {
        pushUndo()
        val existing = selectiveLayer()
        val points = existing?.points.orEmpty() + point
        moveToEnd(Tool.SELECTIVE, Edit.Selective(points))
    }

    /** Sustituye el punto de la posicion index. */
    fun updateSelectivePoint(index: Int, point: ControlPoint) {
        pushUndo()
        val i = targetIndex(Tool.SELECTIVE)
        if (i < 0) return
        current = current.toMutableList().apply {
            val e = get(i) as Edit.Selective
            set(i, Edit.Selective(e.points.toMutableList().apply { set(index.coerceIn(0, size - 1), point) }))
        }
    }

    /** Elimina el punto de la posicion index. */
    fun removeSelectivePoint(index: Int) {
        val i = targetIndex(Tool.SELECTIVE)
        if (i < 0) {
            pushUndo()
            return
        }
        val edit = current[i] as Edit.Selective
        val pts = edit.points.toMutableList().apply { removeAt(index.coerceIn(0, size - 1)) }
        if (pts.isEmpty()) {
            // Sin puntos la capa desaparece, y su mascara con ella, como en [removeTool].
            removeWhere { it == i }
        } else {
            pushUndo()
            current = current.toMutableList().apply { set(i, Edit.Selective(pts)) }
        }
    }

    /** Anade un trazo de sanado (fusiona en el edit Heal existente). */
    fun applyHealStroke(stroke: HealStroke) = applyHealStrokes(listOf(stroke))

    /** Varias pasadas de una vez, con un solo paso de deshacer (#391). */
    fun applyHealStrokes(added: List<HealStroke>) {
        if (added.isEmpty()) return
        pushUndo()
        val i = targetIndex(Tool.HEAL)
        val existing = if (i >= 0) current[i] as? Edit.Heal else null
        val strokes = existing?.strokes.orEmpty() + added
        moveToEnd(Tool.HEAL, Edit.Heal(strokes))
    }

    fun selectivePoints(): List<ControlPoint> =
        selectiveLayer()?.points.orEmpty()

    fun healStrokes(): List<HealStroke> {
        val i = targetIndex(Tool.HEAL)
        return if (i >= 0) (current[i] as? Edit.Heal)?.strokes.orEmpty() else emptyList()
    }

    /**
     * Deja la capa de sanado con exactamente [strokes] (o la quita si queda vacia), en un
     * solo paso de deshacer (#421).
     *
     * Sustituye y no suma porque la sesion de la herramienta ya es la lista completa: al
     * reabrir una capa se siembra con lo que tenia, y Aplicar confirma justo los trazos
     * visibles, deshechos incluidos.
     *
     * Devuelve si la pila ha cambiado.
     */
    fun setHeal(strokes: List<HealStroke>): Boolean {
        val current = healStrokes()
        if (strokes.isEmpty()) {
            return if (current.isNotEmpty()) {
                removeTool(Tool.HEAL)
                true
            } else {
                false
            }
        }
        // Reabrir y confirmar sin tocar nada no debe gastar un deshacer.
        if (strokes == current) return false
        return apply(Edit.Heal(strokes))
    }

    fun toState(): EditState = EditState(current, currentMasks, currentIds)

    fun toJson(): String = json.encodeToString(EditState.serializer(), toState())

    private fun pushUndo() {
        undoStack.addLast(Snapshot(current, currentIds, currentMasks, geometry))
        // Cada trazo de sanado o punto selectivo guarda una instantanea con la lista
        // ACUMULADA, asi que sin tope la memoria crece con el cuadrado del numero de
        // trazos. Al pasar del tope se descarta la instantanea mas antigua.
        while (undoStack.size > MAX_UNDO) undoStack.removeFirst()
        redoStack.clear()
    }

    companion object {
        /**
         * Profundidad maxima de deshacer. 50 pasos cubren de sobra una sesion de retoque
         * y acotan la memoria: mas alla, el coste no lo paga nadie.
         */
        const val MAX_UNDO = 50

        private val json = Json { ignoreUnknownKeys = true; classDiscriminator = "type" }

        /**
         * Una pila que viene de disco (sesion, estilo guardado, look importado).
         *
         * Se cae por el camino la doble exposicion sin segunda foto, que es lo que
         * escribieron las versiones en las que la capa se guardaba y la foto no (#126):
         * una capa que no puede pintar nada y que el editor seguia ofreciendo enmascarar y
         * ocultar. Una capa viva nunca pasa por aqui, y ya no se puede aplicar sin foto,
         * asi que lo unico que esto descarta es ese vestigio.
         */
        fun fromJson(text: String): EditStack {
            val state = json.decodeFromString(EditState.serializer(), text)
            return fromState(state)
        }

        fun fromState(state: EditState): EditStack {
            // La capa descartada se lleva su id: si no, los ids se desalinean y se ignoran.
            val vale = state.edits.map { !(it is Edit.DoubleExpo && it.uri == null) }
            val ids = state.ids.takeIf { it.size == state.edits.size }?.filterIndexed { i, _ -> vale[i] }
            val edits = state.edits.filterIndexed { i, _ -> vale[i] }
            val (normEdits, normIds) = normalizeDevelop(edits, ids)
            return EditStack(normEdits, state.masks, normIds)
        }

        /**
         * Un solo Revelar, al principio de la pila con su id.
         *
         * Lo que viene de disco (o de un fichero extrano) puede traerlo en otro sitio o
         * repetido. Aqui se deja canonico para que [place] y [paste] puedan dar por hecho que
         * el sitio del Revelar es siempre el indice 0 y que no hay dos.
         */
        private fun normalizeDevelop(
            edits: List<Edit>,
            ids: List<String>?
        ): Pair<List<Edit>, List<String>?> {
            val first = edits.indexOfFirst { it is Edit.Develop }
            val count = edits.count { it is Edit.Develop }
            if (first < 0 || (first == 0 && count == 1)) return edits to ids
            val dev = edits[first]
            val kept = edits.filterNot { it is Edit.Develop }
            val newEdits = listOf(dev) + kept
            val newIds = ids?.let { list ->
                listOf(list[first]) + list.filterIndexed { i, _ -> edits[i] !is Edit.Develop }
            }
            return newEdits to newIds
        }

        /**
         * JSON de una lista de capas sin ids ni mascaras: el formato de estilos y codigos de
         * look, que no cambia con #409. Los ids se asignan al aplicarlos.
         */
        fun editsJson(edits: List<Edit>): String =
            json.encodeToString(EditState.serializer(), EditState(edits))

        private fun newId(): String = java.util.UUID.randomUUID().toString()

        /**
         * Ids de arranque para una pila sin ids (sesiones viejas, estilos, codigos de look).
         *
         * La primera capa de cada herramienta conserva su [Edit.toolId] como id, que es lo que
         * valia antes; una herramienta repetida no puede repetir id, asi que las siguientes
         * reciben uno nuevo (#409). Mantiene la lectura de los ficheros viejos pixel a pixel.
         */
        private fun uniqueFallbackIds(edits: List<Edit>): List<String> {
            val seen = HashSet<String>()
            return edits.map { e -> if (seen.add(e.toolId)) e.toolId else newId().also { seen.add(it) } }
        }
    }
}

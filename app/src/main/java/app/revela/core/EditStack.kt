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
        val style: String = GrungeStyle.DEFAULT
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
             * Que segunda foto le toca a una pila: la de su PRIMERA capa de doble exposicion.
             *
             * El pase mezcla una sola, asi que el criterio tiene que ser uno solo, y este es
             * el que ya usaba el editor. Lo mira tambien quien pinta las miniaturas del
             * carrusel de estilos, para que la tira ensene lo mismo que va a pasar al tocarla
             * (#198). Nulo si la pila no lleva ninguna, o si la que lleva no tiene foto, que
             * es lo que son las sesiones anteriores a #126.
             */
            fun uriIn(edits: List<Edit>): String? = layerIn(edits)?.uri

            /** La capa que manda, por el criterio de [uriIn]. */
            fun layerIn(edits: List<Edit>): DoubleExpo? = edits.filterIsInstance<DoubleExpo>().firstOrNull()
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
        val inverted: Boolean = false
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
        val style: String = FrameStyle.DEFAULT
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
        val fill: String = ""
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
        val fill: String = ""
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

    /** Id de cada capa, alineado con [current]. Ids que no casan (tamano, repetidos) se ignoran. */
    private var currentIds: List<String> =
        initialIds?.takeIf { it.size == current.size && it.toSet().size == it.size }?.toList()
            ?: current.map { it.toolId }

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

    /**
     * Mascaras por id de HERRAMIENTA, que es como las busca el render. Exacto mientras haya
     * una capa por herramienta, que es lo que garantiza esta fase.
     */
    val masks: Map<String, LayerMask>
        get() {
            if (currentMasks.isEmpty()) return currentMasks
            val out = HashMap<String, LayerMask>()
            current.forEachIndexed { i, e -> currentMasks[currentIds[i]]?.let { out[e.toolId] = it } }
            return out
        }

    /** Herramientas de las capas [layerIds], para filtrar ocultas en el render. */
    fun toolIdsOf(layerIds: Set<String>): Set<String> {
        if (layerIds.isEmpty()) return emptySet()
        val out = HashSet<String>()
        current.forEachIndexed { i, e -> if (currentIds[i] in layerIds) out.add(e.toolId) }
        return out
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
     * Capas que se estan retocando desde la lista de ediciones (#407). Mientras esten aqui,
     * [apply] y [applyAll] las sustituyen EN SU SITIO, como hace Snapseed al modificar un
     * paso de la pila: lo que habia encima se sigue aplicando encima. Fuera de aqui, una capa
     * confirmada se va al final, que es lo que pasa al abrir la herramienta desde el menu.
     *
     * Son ids de capa ([layerIds]), no herramientas.
     */
    var keepInPlace: Set<String> = emptySet()

    /**
     * [edit] en el sitio de la capa de su herramienta si esta anclada, o al final si no. La
     * capa sustituida conserva su id, y con el su mascara y su marca de oculta.
     */
    private fun place(edits: MutableList<Edit>, ids: MutableList<String>, edit: Edit) {
        val i = edits.indexOfFirst { it.toolId == edit.toolId }
        if (i >= 0 && ids[i] in keepInPlace) {
            edits[i] = edit
            return
        }
        val id = if (i >= 0) ids.removeAt(i).also { edits.removeAt(i) } else newId()
        edits.add(edit)
        ids.add(id)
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
        if (!applyAll(styleEdits)) return false
        // Las mascaras del estilo vienen por herramienta (es su formato) y aqui pasan al id
        // de la capa que ha quedado en la pila para esa herramienta.
        val tocadas = styleEdits.map { it.toolId }.toSet()
        val idsTocados = current.indices.filter { current[it].toolId in tocadas }
        currentMasks = (currentMasks - idsTocados.map { currentIds[it] }.toSet()) +
            idsTocados.mapNotNull { i ->
                styleMasks[current[i].toolId]?.takeIf { !it.isEmpty }?.let { currentIds[i] to it }
            }
        return true
    }

    /** Elimina el edit de una herramienta (equivale a restablecerla). Devuelve true si habia algo. */
    fun removeTool(toolId: String): Boolean {
        if (current.none { it.toolId == toolId }) return false
        removeWhere { current[it].toolId == toolId }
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
    fun reset(edits: List<Edit>, geometry: GeometryModel = this.geometry) {
        pushUndo()
        val usados = HashSet<String>()
        val ids = edits.map { e ->
            val i = current.indexOfFirst { it.toolId == e.toolId }
            val id = if (i >= 0) currentIds[i] else newId()
            if (usados.add(id)) id else newId().also { usados.add(it) }
        }
        current = edits.toList()
        currentIds = ids
        currentMasks = currentMasks.filterKeys { it in usados }
        this.geometry = geometry
    }

    /** Lleva la capa de [toolId] al final con [edit] (o la crea), conservando su id. */
    private fun moveToEnd(toolId: String, edit: Edit) {
        val i = current.indexOfFirst { it.toolId == toolId }
        val id = if (i >= 0) currentIds[i] else newId()
        current = current.filterNot { it.toolId == toolId } + edit
        currentIds = currentIds.filterIndexed { j, _ -> j != i } + id
    }

    /** Anade un punto de control selectivo (fusiona en el edit Selective existente). */
    fun applySelectivePoint(point: ControlPoint) {
        pushUndo()
        val existing = current.filterIsInstance<Edit.Selective>().firstOrNull()
        val points = existing?.points.orEmpty() + point
        moveToEnd(Tool.SELECTIVE, Edit.Selective(points))
    }

    /** Sustituye el punto de la posicion index. */
    fun updateSelectivePoint(index: Int, point: ControlPoint) {
        pushUndo()
        current = current.map { edit ->
            if (edit is Edit.Selective) {
                Edit.Selective(edit.points.toMutableList().apply { set(index.coerceIn(0, size - 1), point) })
            } else {
                edit
            }
        }
    }

    /** Elimina el punto de la posicion index. */
    fun removeSelectivePoint(index: Int) {
        val i = current.indexOfFirst { it is Edit.Selective }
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
        val existing = current.filterIsInstance<Edit.Heal>().firstOrNull()
        val strokes = existing?.strokes.orEmpty() + added
        moveToEnd(Tool.HEAL, Edit.Heal(strokes))
    }

    fun selectivePoints(): List<ControlPoint> =
        current.filterIsInstance<Edit.Selective>().firstOrNull()?.points.orEmpty()

    fun healStrokes(): List<HealStroke> =
        current.filterIsInstance<Edit.Heal>().firstOrNull()?.strokes.orEmpty()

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
            return EditStack(state.edits.filterIndexed { i, _ -> vale[i] }, state.masks, ids)
        }

        /**
         * JSON de una lista de capas sin ids ni mascaras: el formato de estilos y codigos de
         * look, que no cambia con #409. Los ids se asignan al aplicarlos.
         */
        fun editsJson(edits: List<Edit>): String =
            json.encodeToString(EditState.serializer(), EditState(edits))

        private fun newId(): String = java.util.UUID.randomUUID().toString()
    }
}

package app.revela.core

/**
 * Con que valores abre una herramienta de filtro cuando todavia no hay nada suyo en la pila
 * (#156, #157).
 *
 * El problema que resuelve: doce herramientas protegen todo su efecto con
 * `if (strength <= 0f) return`, y las doce abrian con `strength` en cero. El usuario entraba
 * en Retrato, subia "Face spotlight" hasta el tope y no pasaba NADA, porque el deslizador de
 * arriba, el que se llama Intensidad, estaba a cero y multiplicaba por cero todo lo demas.
 * La herramienta parecia rota sin estarlo. Medido: con la intensidad a cero, mover el foco de
 * 0 a 93 cambia CERO pixeles; con la intensidad a 92, cambian 291.735 de 392.700.
 *
 * Asi que ahora se abren con el efecto puesto, que es lo que hace Snapseed: el preajuste por
 * defecto ya esta aplicado y el deslizador de intensidad esta por la mitad, con sitio para
 * subir y para bajar.
 *
 * ## Por que esto vive aqui y no en los valores por defecto de [Edit]
 *
 * Porque un valor por defecto de una `data class` serializable NO es la pantalla: es lo que
 * se usa al leer un fichero al que le falta ese campo. Si se cambiase ahi, una edicion
 * guardada por una version anterior, o un .json escrito a mano sin `strength`, pasaria a
 * dibujarse con medio filtro encima. Los valores por defecto de [Edit] se quedan en cero
 * para siempre; esto es solo el estado inicial de un panel.
 *
 * Es el patron que ya usaba Desenfoque de lente, que se creaba con `radius` y `transition`
 * a 0.35 en el propio sitio de la llamada. Lo unico nuevo es que ahora hay un sitio para
 * todas en vez de uno por panel.
 */
object OpeningLook {

    /**
     * La intensidad con la que abre un filtro: la mitad.
     *
     * No es un numero elegido por su efecto, es el centro del recorrido. Un filtro que abre
     * al maximo no se puede subir y uno que abre al minimo no se puede bajar, y de los dos
     * extremos el malo de verdad es el minimo, porque ademas apaga los controles de abajo.
     */
    const val STRENGTH = 0.5f

    /** La zona nitida y la transicion con las que abre Desenfoque de lente. */
    const val LENS_SHARP = 0.35f

    /**
     * La textura con la que abren los filtros sucios: Grunge y Retrolux (#166).
     *
     * [STRENGTH] no basta para estos dos, porque su caracter no esta en la intensidad sino
     * en la mugre, y la mugre tiene deslizador propio. Grunge abria con `texture` a cero y
     * Retrolux con `scratches` y `leaks` a cero, asi que el filtro de la textura abria sin
     * textura y el boton `Barajar`, que lo unico que hace es cambiar la semilla de esos
     * mismos parametros, no cambiaba NADA: medido, tres barajadas seguidas movian 0 de
     * 435.864 pixeles. Con la textura al 87 %%, dos barajadas movian 341.606 y 304.577.
     *
     * El valor es el mismo que ya traian Pelicula granulada (`BASE_GRAIN`) y Vintage
     * (`BASE_VIGNETTE`): bastante para que se vea de que va el filtro, poco para que sea
     * una declaracion.
     */
    const val TEXTURE = 0.35f

    fun portrait() = Edit.Portrait(strength = STRENGTH)

    fun noir() = Edit.Noir(strength = STRENGTH)

    fun hdr() = Edit.Hdr(strength = STRENGTH)

    fun glow() = Edit.Glow(strength = STRENGTH)

    fun grain() = Edit.Grain(strength = STRENGTH)

    // Grano independiente (#399), abierto con el que salia antes a esta intensidad: la
    // herramienta ensena lo mismo de siempre.
    fun grainyFilm() = Edit.GrainyFilm(strength = STRENGTH).upgraded()

    fun drama() = Edit.Drama(strength = STRENGTH)

    fun vintage() = Edit.Vintage(strength = STRENGTH)

    fun retrolux() = Edit.Retrolux(strength = STRENGTH, scratches = TEXTURE, leaks = TEXTURE)

    fun grunge() = Edit.Grunge(strength = STRENGTH, texture = TEXTURE)

    fun vignette() = Edit.Vignette(strength = STRENGTH)

    fun lensBlur() = Edit.LensBlur(
        strength = STRENGTH,
        radius = LENS_SHARP,
        transition = LENS_SHARP
    )

    /**
     * El marco con el que abre Marcos (#314): el blanco recto del 2 %%, que es justo lo que
     * el panel ya dice al abrirse.
     *
     * Aqui no hace falta elegir numeros nuevos, porque los de [Edit.Frame] ya son los del
     * panel: el deslizador arrancaba en "Grosor: 2 %%" y el estilo en el borde recto encima
     * de una foto SIN marco, y el boton `Aplicar` pintaba ese mismo marco. O sea que el
     * valor estaba bien y lo unico que faltaba era ensenarlo.
     *
     * Va en su sitio de la pila (#420): es la capa NUEVA que crea la herramienta.
     */
    fun frame() = OverlayOrder.newLayer(Edit.Frame())

    /**
     * El texto con el que arranca Texto cuando crea una capa nueva: vacio, como siempre, y
     * en su sitio de la pila (#420). No cuenta como efecto de apertura porque vacio no pinta.
     */
    fun text() = OverlayOrder.newLayer(Edit.TextOverlay())

    /** El efecto de apertura de una herramienta, o null si no tiene (geometria, texto, color). */
    fun forTool(toolId: String): Edit? =
        (all() + canvasOnly()).firstOrNull { it.toolId == toolId }

    /**
     * Las herramientas que abren con algo puesto, para poder comprobar de una sola pasada
     * que ninguna se queda en cero.
     *
     * Solo las que pinta [FramePipeline], que es lo que se puede medir pixel a pixel en la
     * JVM. Las que pinta el Canvas de Android van en [canvasOnly].
     */
    fun all(): List<Edit> = listOf(
        portrait(), noir(), hdr(), glow(), grain(), grainyFilm(),
        drama(), vintage(), retrolux(), grunge(), vignette(), lensBlur()
    )

    /**
     * Lo mismo que [all], pero para las que no pasan por [FramePipeline] sino por el
     * compositor de Canvas, asi que su "aqui pasa algo" se comprueba en un test
     * instrumentado y no en uno de JVM.
     */
    fun canvasOnly(): List<Edit> = listOf(frame())
}

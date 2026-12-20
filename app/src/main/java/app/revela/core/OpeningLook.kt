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

    fun portrait() = Edit.Portrait(strength = STRENGTH)

    fun noir() = Edit.Noir(strength = STRENGTH)

    fun hdr() = Edit.Hdr(strength = STRENGTH)

    fun glow() = Edit.Glow(strength = STRENGTH)

    fun grain() = Edit.Grain(strength = STRENGTH)

    fun grainyFilm() = Edit.GrainyFilm(strength = STRENGTH)

    fun drama() = Edit.Drama(strength = STRENGTH)

    fun vintage() = Edit.Vintage(strength = STRENGTH)

    fun retrolux() = Edit.Retrolux(strength = STRENGTH)

    fun grunge() = Edit.Grunge(strength = STRENGTH)

    fun vignette() = Edit.Vignette(strength = STRENGTH)

    fun lensBlur() = Edit.LensBlur(
        strength = STRENGTH,
        radius = LENS_SHARP,
        transition = LENS_SHARP
    )

    /** El efecto de apertura de una herramienta, o null si no tiene (geometria, texto, color). */
    fun forTool(toolId: String): Edit? = all().firstOrNull { it.toolId == toolId }

    /**
     * Las herramientas que abren con algo puesto, para poder comprobar de una sola pasada
     * que ninguna se queda en cero.
     */
    fun all(): List<Edit> = listOf(
        portrait(), noir(), hdr(), glow(), grain(), grainyFilm(),
        drama(), vintage(), retrolux(), grunge(), vignette(), lensBlur()
    )
}

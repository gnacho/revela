package app.revela

/**
 * Tips de una linea por herramienta, al estilo del primer uso de Snapseed. El texto esta en
 * los recursos (`tip_<id>` y `tip_new_step`) para que se traduzca como el resto (#499).
 */
object Tutorials {

    /** Consejo de cada herramienta: el texto vive en `strings.xml`, `tip_<id>` (#499). */
    private val tips: Map<String, Int> = mapOf(
        "develop" to R.string.tip_develop,
        "tune" to R.string.tip_tune,
        "curves" to R.string.tip_curves,
        "tone" to R.string.tip_tone,
        "vignette" to R.string.tip_vignette,
        "heal" to R.string.tip_heal,
        "crop" to R.string.tip_crop,
        "rotate" to R.string.tip_rotate,
        "perspective" to R.string.tip_perspective,
        "expand" to R.string.tip_expand,
        "selective" to R.string.tip_selective,
        "brush" to R.string.tip_brush,
        "headPose" to R.string.tip_headPose,
        "bnw" to R.string.tip_bnw,
        "whiteBalance" to R.string.tip_whiteBalance,
        "details" to R.string.tip_details,
        "hdr" to R.string.tip_hdr,
        "grain" to R.string.tip_grain,
        "glow" to R.string.tip_glow,
        "lensBlur" to R.string.tip_lensBlur,
        "doubleExpo" to R.string.tip_doubleExpo,
        "textOverlay" to R.string.tip_textOverlay,
        "frame" to R.string.tip_frame,
        "tonalContrast" to R.string.tip_tonalContrast,
        "drama" to R.string.tip_drama,
        "vintage" to R.string.tip_vintage,
        "grainyFilm" to R.string.tip_grainyFilm,
        "retrolux" to R.string.tip_retrolux,
        "grunge" to R.string.tip_grunge,
        "noir" to R.string.tip_noir,
        "portrait" to R.string.tip_portrait,
        "looks" to R.string.tip_looks
    )

    /**
     * Los ids que tienen consejo. Existe para que el test pueda recorrerlos todos (#350):
     * [toolCatalog] trae menos herramientas que consejos, asi que mirar solo el catalogo
     * dejaba alguno sin revisar.
     */
    val ids: Set<String> get() = tips.keys

    /** Ids de herramientas que no abren un paso nuevo: recortar, girar y los looks. */
    private val sinPasoNuevo = setOf("crop", "rotate", "looks")

    /** Recurso del consejo de [toolId]; el pincel con parametro (`brush:x`) usa el suyo. */
    fun tipRes(toolId: String): Int? = tips[toolId.substringBefore(':')]

    /**
     * Si al consejo se le anade el aviso [R.string.tip_new_step] (#409): cada visita a la
     * herramienta anade un paso, salvo en las que no lo abren.
     */
    fun addsStep(toolId: String): Boolean = toolId.substringBefore(':') !in sinPasoNuevo
}

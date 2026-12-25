package app.revela

import androidx.annotation.StringRes
import app.revela.core.withFace
import app.revela.core.Tool
import app.revela.core.WbParam
import app.revela.core.Edit
import app.revela.core.EditStack
import app.revela.core.LayerRow
import app.revela.core.PortraitMath

/**
 * Catalogo de herramientas del editor: identidades, presets y los parametros que
 * ensena cada barra.
 *
 * Vive fuera de MainActivity porque no depende de su estado (#17).
 */
/** Nombre legible de la herramienta que genero una capa (0 si no tiene mapeo). */
@StringRes
fun toolLabelRes(toolId: String): Int = when (toolId.substringBefore(':')) {
    Tool.EXPOSURE, Tool.CONTRAST, Tool.SATURATION,
    Tool.AMBIANCE, Tool.HIGHLIGHTS, Tool.SHADOWS -> R.string.tool_tune
    Tool.DEVELOP -> R.string.tool_develop
    Tool.CURVES -> R.string.tool_curves
    Tool.TONAL -> R.string.tool_tone
    Tool.VIGNETTE -> R.string.tool_vignette
    Tool.HEAL -> R.string.tool_heal
    Tool.CROP -> R.string.tool_crop
    Tool.PERSPECTIVE -> R.string.tool_perspective
    Tool.EXPAND -> R.string.tool_expand
    Tool.SELECTIVE -> R.string.tool_selective
    Tool.BRUSH -> R.string.tool_brush
    Tool.HEAD_POSE -> R.string.tool_head_pose
    Tool.BNW -> R.string.tool_bnw
    Tool.WHITE_BALANCE -> R.string.tool_white_balance
    Tool.DETAILS -> R.string.tool_details
    Tool.DRAMA -> R.string.tool_drama
    Tool.VINTAGE -> R.string.tool_vintage
    Tool.GRAINY_FILM -> R.string.tool_grainy_film
    Tool.RETROLUX -> R.string.tool_retrolux
    Tool.GRUNGE -> R.string.tool_grunge
    Tool.NOIR -> R.string.tool_noir
    Tool.PORTRAIT -> R.string.tool_portrait
    Tool.HDR -> R.string.tool_hdr
    Tool.GRAIN -> R.string.tool_grain
    Tool.GLOW -> R.string.tool_glow
    Tool.LENS_BLUR -> R.string.tool_lens_blur
    Tool.DOUBLE_EXPO -> R.string.tool_double_expo
    Tool.TEXT -> R.string.tool_text
    Tool.FRAME -> R.string.tool_frame
    Tool.LOOK -> R.string.tool_looks
    else -> 0
}

/**
 * Nombre del parametro que distingue una capa de sus hermanas de la misma herramienta, o 0
 * si la herramienta solo deja una capa.
 *
 * Ajustar imagen y Pincel escriben una capa POR PARAMETRO (`ambiance`, `brush:saturation`),
 * y [toolLabelRes] les da a todas el nombre de la herramienta. Con dos parametros tocados
 * la hoja enseñaba dos filas "Ajustar imagen" iguales, cada una con su papelera, su ojo y
 * su mascara actuando sobre un parametro distinto, y nada decia cual era cual (#368).
 *
 * `whiteBalance` se queda fuera a proposito: Temperatura y Matiz escriben la MISMA capa, que
 * ya se llama "Balance de blancos", y ponerle uno de los dos nombres seria mentir sobre el otro.
 */
@StringRes
fun layerParamLabelRes(toolId: String): Int {
    val base = toolId.substringBefore(':')
    if (base == Tool.BRUSH) {
        val param = toolId.substringAfter(':', "")
        return app.revela.core.BrushMath.PARAMS.firstOrNull { it.first == param }?.second ?: 0
    }
    if (base == Tool.WHITE_BALANCE) return 0
    return TuneParam.entries.firstOrNull { it.toolId == base }?.labelRes ?: 0
}

/**
 * Herramienta que reabre una capa ("brush:temperature" -> BRUSH), o null si esa capa no se
 * reabre con una herramienta.
 *
 * Vive aqui al lado de [toolLabelRes] porque las dos responden a la misma pregunta desde la
 * misma fila de la hoja de capas, y cuando se separaron se separaron tambien sus listas:
 * [toolLabelRes] agrupaba los seis parametros de [TuneParam] bajo "Ajustar imagen" mientras
 * que esta solo reconocia tres, asi que la fila decia el nombre de una herramienta que no
 * abria (#366). Ahora los parametros salen del propio enum y no de una lista a mano.
 *
 * El orden de las dos consultas importa: las herramientas van primero para que
 * `whiteBalance` siga abriendo Balance de blancos, que es lo que hacia antes de esto.
 *
 * `Tool.LOOK` devuelve null a proposito: un look no es una herramienta, se reabre su
 * pestaña. Quien llama tiene que distinguir ese caso, y lo fija `LayerReopenTest`.
 */
fun toolForLayer(toolId: String): EditorTool? {
    val base = toolId.substringBefore(':')
    EditorTool.entries.firstOrNull { it.id == base }?.let { return it }
    // Las capas de valor suelto viven dentro de Ajustar imagen
    return TuneParam.entries.firstOrNull { it.toolId == base }?.let { EditorTool.TUNE }
}

/**
 * Las capas que se quedan en su sitio al reabrir [tool] desde la fila [row] (#407, #409).
 * El resto de herramientas tiene una sola capa, la de la fila. Ajustar imagen confirma de
 * una vez todas sus capas de valor suelto, y con dos visitas hay dos capas por parametro:
 * se ancla la de cada parametro mas cercana a la fila tocada, con el empate a la superior.
 */
/**
 * Anclas con las que se abre el paso de [tool]. Son [anchors] (vacias desde el menu, la capa
 * de la fila desde la lista). La doble exposicion es repetible como el resto (#416): abrirla
 * desde el menu crea una capa nueva, y retocarla desde la lista reabre la de su fila.
 */
fun openStepAnchors(stack: EditStack, tool: EditorTool, anchors: Set<String>): Set<String> = anchors

fun layersKeptInPlace(stack: EditStack, tool: EditorTool, row: LayerRow): Set<String> {
    if (tool != EditorTool.TUNE) return setOf(row.layerId)
    val selectedIndex = stack.layerIds.indexOf(row.layerId)
    if (selectedIndex < 0) return setOf(row.layerId)
    return TuneParam.entries.mapNotNull { param ->
        val candidates = stack.edits.indices.filter { stack.edits[it].toolId == param.toolId }
        candidates.minByOrNull { kotlin.math.abs(it - selectedIndex) }?.let { stack.layerIds[it] }
    }.toSet()
}

/**
 * Que hacer al tocar la fila de una capa.
 *
 * Esto podria ser un `if` en el sitio donde se pulsa, y lo era: el `if` decidia mal para
 * cuatro tipos de capa y nadie se enteraba porque la decision no se podia probar sin un
 * telefono delante (#366). Siendo un valor, la decide [layerReopen] y la fija un test.
 */
sealed interface LayerReopen {
    /** Abrir la herramienta que hizo la capa. */
    data class OpenTool(val tool: EditorTool) : LayerReopen

    /** Abrir la pestaña ESTILOS: la capa es un look y los looks no son herramientas. */
    data object OpenLooks : LayerReopen

    /**
     * No hacer nada, y en particular NO cerrar la hoja de capas: cerrarla sin abrir nada es
     * lo que hacia que la fila pareciese rota en vez de inerte.
     */
    data object Nothing : LayerReopen
}

/** Que abre la fila de una capa; [LayerReopen.Nothing] si no abre nada. */
fun layerReopen(toolId: String): LayerReopen {
    if (toolId.substringBefore(':') == Tool.LOOK) return LayerReopen.OpenLooks
    return toolForLayer(toolId)?.let { LayerReopen.OpenTool(it) } ?: LayerReopen.Nothing
}

enum class EditorTool(val id: String) {
    TUNE("tune"),
    DEVELOP(Tool.DEVELOP),
    CURVES(Tool.CURVES),
    TONE(Tool.TONAL),
    VIGNETTE(Tool.VIGNETTE),
    HEAL(Tool.HEAL),
    CROP(Tool.CROP),
    ROTATE("rotate"),
    PERSPECTIVE(Tool.PERSPECTIVE),
    EXPAND(Tool.EXPAND),
    SELECTIVE(Tool.SELECTIVE),
    BRUSH(Tool.BRUSH),
    HEAD_POSE(Tool.HEAD_POSE),
    BNW(Tool.BNW),
    WB(Tool.WHITE_BALANCE),
    DETAILS(Tool.DETAILS),
    HDR(Tool.HDR),
    GRAIN(Tool.GRAIN),
    GLOW(Tool.GLOW),
    LENS_BLUR(Tool.LENS_BLUR),
    DRAMA(Tool.DRAMA),
    VINTAGE(Tool.VINTAGE),
    GRAINY_FILM(Tool.GRAINY_FILM),
    RETROLUX(Tool.RETROLUX),
    GRUNGE(Tool.GRUNGE),
    NOIR(Tool.NOIR),
    PORTRAIT(Tool.PORTRAIT),
    DOUBLE_EXPO(Tool.DOUBLE_EXPO),
    TEXT(Tool.TEXT),
    FRAME(Tool.FRAME),

    /**
     * Pintar la mascara de una capa ya aplicada (#21). No aparece en la rejilla ni en
     * favoritos: se entra desde la hoja de capas, sobre una capa concreta.
     */
    MASK("mask")
}

/** Pestañas inferiores disponibles. */
enum class BottomTab { NONE, LOOKS, TOOLS }

/**
 * Parametros de la herramienta Ajustar (gesto vertical para elegir, horizontal para valor).
 *
 * El primero se llama Brillo, como en Snapseed ("Brightness: Darken or lighten the entire
 * image", #477), aunque por dentro sea la capa de exposicion de siempre: solo cambia la
 * etiqueta, las sesiones y el render no se tocan. Revelar y Pincel siguen diciendo
 * Exposicion, que es lo que Snapseed dice en ellos.
 */
enum class TuneParam(val toolId: String, val wbParam: WbParam, @StringRes val labelRes: Int) {
    EXPOSURE(Tool.EXPOSURE, WbParam.TEMPERATURE, R.string.brightness),
    CONTRAST(Tool.CONTRAST, WbParam.TEMPERATURE, R.string.contrast),
    SATURATION(Tool.SATURATION, WbParam.TEMPERATURE, R.string.saturation),
    AMBIANCE(Tool.AMBIANCE, WbParam.TEMPERATURE, R.string.ambiance),
    HIGHLIGHTS(Tool.HIGHLIGHTS, WbParam.TEMPERATURE, R.string.highlights),
    SHADOWS(Tool.SHADOWS, WbParam.TEMPERATURE, R.string.shadows),
    TEMPERATURE(Tool.WHITE_BALANCE, WbParam.TEMPERATURE, R.string.temperature),
    TINT(Tool.WHITE_BALANCE, WbParam.TINT, R.string.tint)
}

enum class SelParam(@StringRes val labelRes: Int) {
    BRIGHTNESS(R.string.brightness), CONTRAST(R.string.contrast),
    SATURATION(R.string.saturation), STRUCTURE(R.string.structure)
}

/** Etiqueta de cada estilo de HDR; el id vive en el nucleo y es estable (#40). */
@StringRes
fun hdrStyleLabel(id: String): Int = when (id) {
    app.revela.core.HdrStyle.PEOPLE -> R.string.hdr_people
    app.revela.core.HdrStyle.FINE -> R.string.hdr_fine
    app.revela.core.HdrStyle.STRONG -> R.string.hdr_strong
    else -> R.string.hdr_nature
}

/** Etiqueta de cada estilo de Retrato (#66). */
@StringRes
fun portraitStyleLabel(id: String): Int = when (id) {
    app.revela.core.PortraitStyle.SMOOTH -> R.string.portrait_smooth
    app.revela.core.PortraitStyle.BRIGHT -> R.string.portrait_bright
    app.revela.core.PortraitStyle.GLOW -> R.string.portrait_glow
    app.revela.core.PortraitStyle.MATTE -> R.string.portrait_matte
    app.revela.core.PortraitStyle.WARM -> R.string.portrait_warm
    app.revela.core.PortraitStyle.COOL -> R.string.portrait_cool
    app.revela.core.PortraitStyle.STUDIO -> R.string.portrait_studio
    else -> R.string.portrait_natural
}

/** Etiqueta de cada tono de piel de Retrato (#398). */
@StringRes
fun skinToneLabel(id: String): Int = when (id) {
    app.revela.core.PortraitStyle.SKIN_NONE -> R.string.skin_tone_none
    app.revela.core.PortraitStyle.SKIN_ROSY -> R.string.skin_tone_rosy
    app.revela.core.PortraitStyle.SKIN_WARM -> R.string.portrait_warm
    app.revela.core.PortraitStyle.SKIN_COOL -> R.string.portrait_cool
    else -> R.string.skin_tone_from_style
}

/** Etiqueta de cada preajuste de revelado del blanco y negro (#74). */
@StringRes
fun bnwStyleLabel(id: String): Int = when (id) {
    app.revela.core.BnwStyle.CONTRAST -> R.string.bnw_style_contrast
    app.revela.core.BnwStyle.BRIGHT -> R.string.bnw_style_bright
    app.revela.core.BnwStyle.DARK -> R.string.bnw_style_dark
    app.revela.core.BnwStyle.FILM -> R.string.bnw_style_film
    app.revela.core.BnwStyle.DARKEN_SKY -> R.string.bnw_style_darken_sky
    else -> R.string.bnw_style_neutral
}

/** Etiqueta de cada estilo de Noir (#59). */
@StringRes
fun noirStyleLabel(id: String): Int = when (id) {
    app.revela.core.NoirStyle.HARD -> R.string.noir_hard
    app.revela.core.NoirStyle.RED -> R.string.noir_red
    app.revela.core.NoirStyle.ORANGE -> R.string.noir_orange
    app.revela.core.NoirStyle.GREEN -> R.string.noir_green
    app.revela.core.NoirStyle.BLUE -> R.string.noir_blue
    app.revela.core.NoirStyle.FLAT -> R.string.noir_flat
    app.revela.core.NoirStyle.SILVER -> R.string.noir_silver
    else -> R.string.noir_classic
}

/** Etiqueta de cada estilo de Grunge (#58). */
@StringRes
fun grungeStyleLabel(id: String): Int = when (id) {
    app.revela.core.GrungeStyle.DAMP -> R.string.grunge_damp
    app.revela.core.GrungeStyle.CONCRETE -> R.string.grunge_concrete
    app.revela.core.GrungeStyle.PAPER -> R.string.grunge_paper
    app.revela.core.GrungeStyle.RUST -> R.string.grunge_rust
    app.revela.core.GrungeStyle.BURNT -> R.string.grunge_burnt
    app.revela.core.GrungeStyle.ASHEN -> R.string.grunge_ashen
    app.revela.core.GrungeStyle.TOXIC -> R.string.grunge_toxic
    else -> R.string.grunge_classic
}

/** Etiqueta de cada estilo de Retrolux (#57). */
@StringRes
fun retroluxStyleLabel(id: String): Int = when (id) {
    app.revela.core.RetroluxStyle.SUNSET -> R.string.retro_sunset
    app.revela.core.RetroluxStyle.LOMO -> R.string.retro_lomo
    app.revela.core.RetroluxStyle.FADED -> R.string.retro_faded
    app.revela.core.RetroluxStyle.COLD -> R.string.retro_cold
    app.revela.core.RetroluxStyle.VIOLET -> R.string.retro_violet
    app.revela.core.RetroluxStyle.BLEACH -> R.string.retro_bleach
    app.revela.core.RetroluxStyle.TOY -> R.string.retro_toy
    else -> R.string.retro_classic
}

/** Etiqueta de cada estilo de Pelicula granulada (#56). */
@StringRes
fun grainyFilmStyleLabel(id: String): Int = when (id) {
    app.revela.core.GrainyFilmStyle.WARM -> R.string.film_warm
    app.revela.core.GrainyFilmStyle.COOL -> R.string.film_cool
    app.revela.core.GrainyFilmStyle.FADED -> R.string.film_faded
    app.revela.core.GrainyFilmStyle.PUNCH -> R.string.film_punch
    app.revela.core.GrainyFilmStyle.GREEN -> R.string.film_green
    app.revela.core.GrainyFilmStyle.AMBER -> R.string.film_amber
    app.revela.core.GrainyFilmStyle.PUSHED -> R.string.film_pushed
    else -> R.string.film_classic
}

/** Etiqueta de cada estilo de Vintage (#55). */
@StringRes
fun vintageStyleLabel(id: String): Int = when (id) {
    app.revela.core.VintageStyle.FADED -> R.string.vintage_faded
    app.revela.core.VintageStyle.WARM -> R.string.vintage_warm
    app.revela.core.VintageStyle.PINK -> R.string.vintage_pink
    app.revela.core.VintageStyle.CROSS -> R.string.vintage_cross
    app.revela.core.VintageStyle.COOL -> R.string.vintage_cool
    app.revela.core.VintageStyle.SEPIA -> R.string.vintage_sepia
    app.revela.core.VintageStyle.MAGENTA -> R.string.vintage_magenta
    else -> R.string.vintage_classic
}

/** Etiqueta de cada estilo de Drama (#54). */
@StringRes
fun dramaStyleLabel(id: String): Int = when (id) {
    app.revela.core.DramaStyle.DRAMA_2 -> R.string.drama_2
    app.revela.core.DramaStyle.BRIGHT_1 -> R.string.drama_bright_1
    app.revela.core.DramaStyle.BRIGHT_2 -> R.string.drama_bright_2
    app.revela.core.DramaStyle.DARK_1 -> R.string.drama_dark_1
    app.revela.core.DramaStyle.DARK_2 -> R.string.drama_dark_2
    else -> R.string.drama_1
}

/** Etiqueta de cada estilo de brillo glamuroso. */
@StringRes
fun glowStyleLabel(id: String): Int = when (id) {
    app.revela.core.GlowStyle.WIDE -> R.string.glow_wide
    app.revela.core.GlowStyle.FINE -> R.string.glow_fine
    app.revela.core.GlowStyle.WARM -> R.string.glow_warm
    app.revela.core.GlowStyle.COOL -> R.string.glow_cool
    else -> R.string.glow_soft
}

/** Etiqueta de cada forma de los brillos del desenfoque de lente (#393). */
@StringRes
fun highlightShapeLabel(id: String): Int = when (id) {
    app.revela.core.HighlightShape.DISC -> R.string.bokeh_disc
    app.revela.core.HighlightShape.HEXAGON -> R.string.bokeh_hexagon
    else -> R.string.bokeh_off
}

/** Etiqueta de cada forma de la zona nitida del desenfoque de lente. */
@StringRes
fun blurShapeLabel(id: String): Int = when (id) {
    app.revela.core.BlurShape.ELLIPTICAL -> R.string.blur_elliptical
    app.revela.core.BlurShape.LINEAR -> R.string.blur_linear
    else -> R.string.blur_circular
}

/** Etiqueta de cada tipografia del texto. */
@StringRes
fun textFontLabel(id: String): Int = when (id) {
    app.revela.core.TextFont.SANS_LIGHT -> R.string.font_sans_light
    app.revela.core.TextFont.SANS_BLACK -> R.string.font_sans_black
    app.revela.core.TextFont.CONDENSED -> R.string.font_condensed
    app.revela.core.TextFont.SERIF -> R.string.font_serif
    app.revela.core.TextFont.SERIF_BOLD -> R.string.font_serif_bold
    app.revela.core.TextFont.MONO -> R.string.font_mono
    app.revela.core.TextFont.CURSIVE -> R.string.font_cursive
    else -> R.string.font_sans
}

/** Etiqueta de cada preajuste de texto. */
@StringRes
fun textPresetLabel(id: String): Int = when (id) {
    app.revela.core.TextPreset.BOLD_WHITE -> R.string.text_preset_bold
    app.revela.core.TextPreset.HEADLINE -> R.string.text_preset_headline
    app.revela.core.TextPreset.QUOTE -> R.string.text_preset_quote
    app.revela.core.TextPreset.TYPEWRITER -> R.string.text_preset_typewriter
    app.revela.core.TextPreset.OUTLINE -> R.string.text_preset_outline
    app.revela.core.TextPreset.STAMP -> R.string.text_preset_stamp
    app.revela.core.TextPreset.SUBTITLE -> R.string.text_preset_subtitle
    else -> R.string.text_preset_plain
}

/** Etiqueta de cada estilo de marco. */
@StringRes
fun frameStyleLabel(id: String): Int = when (id) {
    app.revela.core.FrameStyle.INSET -> R.string.frame_inset
    app.revela.core.FrameStyle.DOUBLE -> R.string.frame_double
    app.revela.core.FrameStyle.ROUNDED -> R.string.frame_rounded
    app.revela.core.FrameStyle.CORNERS -> R.string.frame_corners
    app.revela.core.FrameStyle.FILM -> R.string.frame_film
    app.revela.core.FrameStyle.POLAROID -> R.string.frame_polaroid
    app.revela.core.FrameStyle.HAIRLINE -> R.string.frame_hairline
    else -> R.string.frame_solid
}

/** Etiqueta de cada relleno de la ampliacion de lienzo. */
@StringRes
fun expandFillLabel(id: String): Int = when (id) {
    app.revela.core.ExpandFill.MIRROR -> R.string.mirror_fill
    app.revela.core.ExpandFill.SMART -> R.string.smart_fill
    app.revela.core.ExpandFill.WHITE -> R.string.white_fill
    app.revela.core.ExpandFill.BLACK -> R.string.black_fill
    else -> R.string.edge_fill
}

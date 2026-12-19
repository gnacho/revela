package app.revela

import androidx.annotation.StringRes
import app.revela.core.Tool
import app.revela.core.WbParam
import app.revela.core.Presets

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

enum class EditorTool(val id: String) {
    TUNE("tune"),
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
    DRAMA("drama"),
    VINTAGE("vintage"),
    GRAINY_FILM("grainyFilm"),
    RETROLUX("retrolux"),
    GRUNGE("grunge"),
    NOIR("noir"),
    PORTRAIT("portrait"),
    DOUBLE_EXPO(Tool.DOUBLE_EXPO),
    TEXT(Tool.TEXT),
    FRAME(Tool.FRAME),

    /**
     * Pintar la mascara de una capa ya aplicada (#21). No aparece en la rejilla ni en
     * favoritos: se entra desde la hoja de capas, sobre una capa concreta.
     */
    MASK("mask")
}

/** Receta de preset asociada a una herramienta (solo las 7 de preset). */
fun EditorTool.presetKind(): Presets.Kind? = when (this) {
    EditorTool.DRAMA -> Presets.Kind.DRAMA
    EditorTool.VINTAGE -> Presets.Kind.VINTAGE
    EditorTool.GRAINY_FILM -> Presets.Kind.GRAINY_FILM
    EditorTool.RETROLUX -> Presets.Kind.RETROLUX
    EditorTool.GRUNGE -> Presets.Kind.GRUNGE
    EditorTool.NOIR -> Presets.Kind.NOIR
    EditorTool.PORTRAIT -> Presets.Kind.PORTRAIT
    else -> null
}

/** Pestañas inferiores disponibles. */
enum class BottomTab { NONE, LOOKS, TOOLS }

/** Parametros de la herramienta Ajustar (gesto vertical para elegir, horizontal para valor). */
enum class TuneParam(val toolId: String, val wbParam: WbParam, @StringRes val labelRes: Int) {
    EXPOSURE(Tool.EXPOSURE, WbParam.TEMPERATURE, R.string.exposure),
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

/** Etiqueta de cada estilo de brillo glamuroso. */
@StringRes
fun glowStyleLabel(id: String): Int = when (id) {
    app.revela.core.GlowStyle.WIDE -> R.string.glow_wide
    app.revela.core.GlowStyle.FINE -> R.string.glow_fine
    app.revela.core.GlowStyle.WARM -> R.string.glow_warm
    app.revela.core.GlowStyle.COOL -> R.string.glow_cool
    else -> R.string.glow_soft
}

/** Etiqueta de cada forma de la zona nitida del desenfoque de lente. */
@StringRes
fun blurShapeLabel(id: String): Int = when (id) {
    app.revela.core.BlurShape.ELLIPTICAL -> R.string.blur_elliptical
    app.revela.core.BlurShape.LINEAR -> R.string.blur_linear
    else -> R.string.blur_circular
}

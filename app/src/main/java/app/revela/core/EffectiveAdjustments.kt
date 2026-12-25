package app.revela.core

import app.revela.core.Look

/** Plega la pila de edits en ajustes globales efectivos (la ultima entrada de cada herramienta gana). */
object EffectiveAdjustments {

    fun from(stack: EditStack): ColorMath.Adjustments = fromEdits(stack.edits)

    fun fromEdits(edits: List<Edit>): ColorMath.Adjustments {
        var a = ColorMath.Adjustments()
        for (edit in edits) {
            a = when (edit) {
                is Edit.Exposure -> a.copy(exposureStops = edit.stops)
                is Edit.Contrast -> a.copy(contrast = edit.amount)
                is Edit.Saturation -> a.copy(saturation = edit.amount)
                is Edit.Highlights -> a.copy(highlights = edit.amount)
                is Edit.Shadows -> a.copy(shadows = edit.amount)
                is Edit.Ambiance -> a.copy(ambiance = edit.amount)
                is Edit.WhiteBalance -> a.copy(temperature = edit.temperature, tint = edit.tint)
                is Edit.Curves -> a.copy(
                    curve = edit.points,
                    curveR = edit.red,
                    curveG = edit.green,
                    curveB = edit.blue,
                    curveLuma = edit.luma
                )
                is Edit.Look -> {
                    val look = Look.byId(edit.id)
                    a.copy(
                        exposureStops = (a.exposureStops + look.dExposure).coerceIn(-2f, 2f),
                        contrast = (a.contrast + look.dContrast).coerceIn(-1f, 1f),
                        saturation = (a.saturation + look.dSaturation).coerceIn(-1f, 1f),
                        temperature = (a.temperature + look.dTemperature).coerceIn(-1f, 1f)
                    )
                }
                // sanar/selectivo/vineta/efectos espaciales/compositores no son ajustes globales
                is Edit.TonalContrast -> a.copy(
                    tonalShadows = edit.shadows,
                    tonalMidtones = edit.midtones,
                    tonalHighlights = edit.highlights,
                    tonalShadowProtect = edit.shadowProtect,
                    tonalHighlightProtect = edit.highlightProtect
                )
                is Edit.Heal, is Edit.Selective, is Edit.Vignette, is Edit.Bnw,
                is Edit.Details, is Edit.Hdr, is Edit.Grain, is Edit.Glow, is Edit.LensBlur,
                is Edit.Drama, is Edit.Vintage, is Edit.GrainyFilm, is Edit.Retrolux, is Edit.Grunge, is Edit.Noir, is Edit.Portrait,
                is Edit.DoubleExpo, is Edit.TextOverlay, is Edit.Frame,
                is Edit.Perspective, is Edit.Expand, is Edit.Brush, is Edit.HeadPose, is Edit.Develop -> a
            }
        }
        return a
    }

    /**
     * Varias herramientas en curso a la vez (#226).
     *
     * Ajustar imagen es un panel con ocho parametros y una sola visita: desde que confirma
     * en el tick en vez de en cada dedo levantado, el preview tiene que ensenar TODOS los
     * que se hayan tocado, no solo el que se arrastra ahora.
     */
    fun withWorking(
        base: ColorMath.Adjustments,
        toolIds: List<String>,
        working: ColorMath.Adjustments?
    ): ColorMath.Adjustments {
        if (working == null) return base
        var out = base
        for (id in toolIds) out = withWorking(out, id, working)
        return out
    }

    /** Edits en curso de varias herramientas, en el orden en que se pidan (#226). */
    fun workingEditsFor(toolIds: List<String>, a: ColorMath.Adjustments): List<Edit> =
        toolIds.flatMap { workingEditsFor(it, a) }

    /** Sustituye SOLO el campo de la herramienta activa por el valor en curso (pre-commit). */
    fun withWorking(base: ColorMath.Adjustments, toolId: String, working: ColorMath.Adjustments?): ColorMath.Adjustments {
        if (working == null) return base
        return when (toolId) {
            Tool.EXPOSURE -> base.copy(exposureStops = working.exposureStops)
            Tool.CONTRAST -> base.copy(contrast = working.contrast)
            Tool.SATURATION -> base.copy(saturation = working.saturation)
            Tool.HIGHLIGHTS -> base.copy(highlights = working.highlights)
            Tool.SHADOWS -> base.copy(shadows = working.shadows)
            Tool.AMBIANCE -> base.copy(ambiance = working.ambiance)
            Tool.WHITE_BALANCE -> base.copy(temperature = working.temperature, tint = working.tint)
            Tool.CURVES -> base.copy(
                curve = working.curve,
                curveR = working.curveR,
                curveG = working.curveG,
                curveB = working.curveB,
                curveLuma = working.curveLuma
            )
            Tool.TONAL -> base.copy(
                tonalShadows = working.tonalShadows,
                tonalMidtones = working.tonalMidtones,
                tonalHighlights = working.tonalHighlights,
                tonalShadowProtect = working.tonalShadowProtect,
                tonalHighlightProtect = working.tonalHighlightProtect
            )
            else -> base
        }
    }

    /**
     * Edits que representan el valor EN CURSO de la herramienta de color activa.
     *
     * El preview en vivo no puede pasar un Adjustments por fuera de la pila: desde #8 el
     * orden de las capas importa, asi que el valor que se esta arrastrando tiene que
     * entrar en la lista en la posicion que ocupa su capa.
     */
    fun workingEditsFor(toolId: String, a: ColorMath.Adjustments): List<Edit> = when (toolId) {
        Tool.EXPOSURE -> listOf(Edit.Exposure(a.exposureStops))
        Tool.CONTRAST -> listOf(Edit.Contrast(a.contrast))
        Tool.SATURATION -> listOf(Edit.Saturation(a.saturation))
        Tool.HIGHLIGHTS -> listOf(Edit.Highlights(a.highlights))
        Tool.SHADOWS -> listOf(Edit.Shadows(a.shadows))
        Tool.AMBIANCE -> listOf(Edit.Ambiance(a.ambiance))
        Tool.WHITE_BALANCE -> listOf(Edit.WhiteBalance(a.temperature, a.tint))
        Tool.CURVES -> listOf(
            Edit.Curves(a.curve ?: defaultCurvePoints(), a.curveR, a.curveG, a.curveB, a.curveLuma)
        )
        Tool.TONAL -> listOf(
            Edit.TonalContrast(
                a.tonalShadows, a.tonalMidtones, a.tonalHighlights,
                a.tonalShadowProtect, a.tonalHighlightProtect
            )
        )
        else -> emptyList()
    }

    /**
     * Mete [working] en [list] respetando el sitio: si esa capa ya existe se sustituye en
     * su posicion (para que la foto no cambie de orden a mitad del gesto); si no, va al final.
     */
    fun mergeWorking(list: List<Edit>, working: List<Edit>): List<Edit> {
        if (working.isEmpty()) return list
        var out = list
        for (w in working) {
            val index = out.indexOfFirst { it.toolId == w.toolId }
            out = if (index >= 0) out.toMutableList().apply { set(index, w) } else out + w
        }
        return out
    }

    /** Valor actual del parametro de la herramienta para inicializar el gesto. */
    fun valueOf(a: ColorMath.Adjustments, toolId: String, wbParam: WbParam): Float = when (toolId) {
        Tool.EXPOSURE -> a.exposureStops
        Tool.CONTRAST -> a.contrast
        Tool.SATURATION -> a.saturation
        Tool.HIGHLIGHTS -> a.highlights
        Tool.SHADOWS -> a.shadows
        Tool.AMBIANCE -> a.ambiance
        Tool.WHITE_BALANCE -> if (wbParam == WbParam.TEMPERATURE) a.temperature else a.tint
        else -> 0f
    }

    /** Construye el edit correspondiente a una herramienta con el valor final del gesto. */
    fun buildEdit(toolId: String, base: ColorMath.Adjustments, wbParam: WbParam, value: Float): Edit? =
        when (toolId) {
            Tool.EXPOSURE -> Edit.Exposure(value)
            Tool.CONTRAST -> Edit.Contrast(value)
            Tool.SATURATION -> Edit.Saturation(value)
            Tool.HIGHLIGHTS -> Edit.Highlights(value)
            Tool.SHADOWS -> Edit.Shadows(value)
            Tool.AMBIANCE -> Edit.Ambiance(value)
            Tool.WHITE_BALANCE ->
                if (wbParam == WbParam.TEMPERATURE) {
                    Edit.WhiteBalance(temperature = value, tint = base.tint)
                } else {
                    Edit.WhiteBalance(temperature = base.temperature, tint = value)
                }
            else -> null
        }

    /**
     * Mismo ajuste con UN parametro cambiado (#226).
     *
     * Ajustar imagen encadena varios parametros antes de confirmar, asi que cada uno
     * tiene que entrar sobre el resultado del anterior. Vive aqui, y no en la pantalla,
     * porque esa cadena es justo lo que hay que poder probar.
     */
    fun withParam(
        base: ColorMath.Adjustments,
        toolId: String,
        wbParam: WbParam,
        value: Float
    ): ColorMath.Adjustments = when (toolId) {
        Tool.EXPOSURE -> base.copy(exposureStops = value)
        Tool.CONTRAST -> base.copy(contrast = value)
        Tool.SATURATION -> base.copy(saturation = value)
        Tool.AMBIANCE -> base.copy(ambiance = value)
        Tool.HIGHLIGHTS -> base.copy(highlights = value)
        Tool.SHADOWS -> base.copy(shadows = value)
        Tool.WHITE_BALANCE ->
            if (wbParam == WbParam.TEMPERATURE) base.copy(temperature = value)
            else base.copy(tint = value)
        else -> base
    }

    fun rangeFor(toolId: String): ClosedFloatingPointRange<Float> = when (toolId) {
        Tool.EXPOSURE -> -2f..2f
        else -> -1f..1f
    }

    fun formatValue(toolId: String, wbParam: WbParam, value: Float): String = when (toolId) {
        Tool.EXPOSURE -> {
            val stops = (value * 10).toInt() / 10f
            (if (stops > 0) "+" else "") + "$stops EV"
        }
        else -> {
            val pct = (value * 100).toInt()
            (if (pct > 0) "+" else "") + "$pct"
        }
    }

    fun defaultCurvePoints(): List<CurvePoint> = listOf(CurvePoint(0f, 0f), CurvePoint(1f, 1f))
}

enum class WbParam { TEMPERATURE, TINT }

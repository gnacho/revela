package app.revela.core

/**
 * Como se escribe el valor de un parametro cuando el dedo lo mueve sobre la foto (#324).
 *
 * El indicador que flota sobre la foto y el deslizador del panel ensenan el MISMO numero, y
 * tienen que escribirlo igual. Si uno dijera "+0.5" y el otro "+50" para el mismo valor, el
 * indicador dejaria de ser informacion y pasaria a ser una segunda version de la verdad.
 *
 * Por eso esto no inventa un formato: copia el que ya usa cada deslizador. En la interfaz hay
 * dos, y cada parametro usa uno u otro segun lo que mida:
 *
 * - [Style.DECIMAL], el de `TonalSlider`: un sesgo tonal (sombras, temperatura, estructura),
 *   que se lee como un numero con un decimal y signo siempre.
 * - [Style.PERCENT], el de `ParamSlider`: un "cuanto" (intensidad, grano, viniete), que se
 *   lee como porcentaje entero y solo lleva signo si el parametro puede ser negativo.
 *
 * La lista de los que van en decimal sale de mirar que deslizador pinta cada panel, asi que
 * es un pacto con la interfaz igual que el orden de [ToolParams]: si un panel cambia de
 * deslizador, esto tiene que cambiar con el.
 */
object ParamFormat {

    enum class Style { PERCENT, DECIMAL }

    /**
     * Los parametros que su panel pinta con `TonalSlider`, por (herramienta, parametro).
     *
     * Van por pareja y no por nombre suelto a proposito: `structure` es un sesgo tonal en
     * Detalles y un "cuanto" en Selectivo, asi que el nombre solo no basta para saber como
     * se escribe.
     */
    val DECIMAL_PARAMS: Set<Pair<String, String>> = setOf(
        Tool.TONAL to ToolParams.SHADOWS,
        Tool.TONAL to ToolParams.MIDTONES,
        Tool.TONAL to ToolParams.HIGHLIGHTS,
        Tool.WHITE_BALANCE to ToolParams.TEMPERATURE,
        Tool.WHITE_BALANCE to ToolParams.TINT,
        Tool.DETAILS to ToolParams.STRUCTURE,
        Tool.DETAILS to ToolParams.SHARPENING
    )

    /** Con que formato se escribe este parametro. */
    fun styleOf(toolId: String, paramId: String): Style =
        if ((toolId to paramId) in DECIMAL_PARAMS) Style.DECIMAL else Style.PERCENT

    /**
     * El valor tal y como lo escribe el deslizador de ese parametro.
     *
     * [min] es el tope de abajo del propio parametro, que es lo que decide si el signo "+"
     * aporta algo: en un parametro de 0 a 1 no hay nada de lo que distinguirlo, y por eso
     * `ParamSlider` no lo pone.
     */
    fun text(toolId: String, paramId: String, min: Float, value: Float): String =
        when (styleOf(toolId, paramId)) {
            Style.DECIMAL -> decimal(value)
            Style.PERCENT -> percent(min, value)
        }

    /** El formato de `TonalSlider`: un decimal, con signo siempre. */
    fun decimal(value: Float): String =
        if (value >= 0f) "+${"%.1f".format(value)}" else "%.1f".format(value)

    /** El formato de `ParamSlider`: porcentaje entero, con signo solo si puede ser negativo. */
    fun percent(min: Float, value: Float): String {
        val pct = (value * 100).toInt()
        return if (min < 0f && pct > 0) "+$pct" else "$pct"
    }
}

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

    enum class Style { PERCENT, DECIMAL, DEGREES }

    /**
     * Los parametros que su panel pinta con `TonalSlider`, por (herramienta, parametro).
     *
     * Van por pareja y no por nombre suelto a proposito: `structure` es un sesgo tonal en
     * Detalles y un "cuanto" en Selectivo, asi que el nombre solo no basta para saber como
     * se escribe.
     */
    val DECIMAL_PARAMS: Set<Pair<String, String>> = setOf(
        Tool.DEVELOP to ToolParams.EXPOSURE,
        Tool.DEVELOP to ToolParams.SHADOWS,
        Tool.DEVELOP to ToolParams.HIGHLIGHTS,
        Tool.DEVELOP to ToolParams.CONTRAST,
        Tool.DEVELOP to ToolParams.STRUCTURE,
        Tool.DEVELOP to ToolParams.TEMPERATURE,
        Tool.DEVELOP to ToolParams.TINT,
        Tool.TONAL to ToolParams.SHADOWS,
        Tool.TONAL to ToolParams.MIDTONES,
        Tool.TONAL to ToolParams.HIGHLIGHTS,
        Tool.WHITE_BALANCE to ToolParams.TEMPERATURE,
        Tool.WHITE_BALANCE to ToolParams.TINT,
        Tool.DETAILS to ToolParams.STRUCTURE,
        Tool.DETAILS to ToolParams.SHARPENING
    )

    /**
     * Los parametros que son un angulo y se escriben en grados (#326).
     *
     * El desenfoque lineal guarda su angulo en grados pero lo ensena en la escala 0..1 del
     * deslizador, asi que sin esto decia "31" teniendo 56,9 grados dentro: ni grados ni nada
     * que se pueda volver a traducir a grados mirandolo. Toda la app escribe los angulos en
     * grados (girar, perspectiva, el giro de la capa de doble exposicion y el del texto), y
     * este era el unico que no.
     */
    val DEGREE_PARAMS: Set<Pair<String, String>> = setOf(
        Tool.LENS_BLUR to ToolParams.ANGLE
    )

    /** Con que formato se escribe este parametro. */
    fun styleOf(toolId: String, paramId: String): Style = when (toolId to paramId) {
        in DEGREE_PARAMS -> Style.DEGREES
        in DECIMAL_PARAMS -> Style.DECIMAL
        else -> Style.PERCENT
    }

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
            Style.DEGREES -> degrees(value)
            Style.PERCENT -> percent(min, value)
        }

    /** El formato de `TonalSlider`: un decimal, con signo siempre. */
    fun decimal(value: Float): String =
        if (value >= 0f) "+${"%.1f".format(value)}" else "%.1f".format(value)

    /**
     * Grados a partir de la escala 0..1 del deslizador (#326).
     *
     * El simbolo no pasa por `strings.xml` porque no se traduce: el grado se escribe igual en
     * los dos idiomas. Y se trunca, como el resto de los grados de la app (girar y
     * perspectiva escriben `toInt()`), para que el mismo angulo no salga con un grado de
     * diferencia segun por donde se mire.
     */
    fun degrees(value: Float): String =
        "${(value * ToolParams.ANGLE_SPAN_DEG).toInt()}\u00B0"

    /**
     * Grados de un valor que YA esta en grados y puede ir a los dos lados (#328).
     *
     * Es lo que necesita el enderezado fino, que va de -45 a 45 y hasta ahora no ensenaba
     * ningun numero: ahi el signo es la mitad de la informacion, porque dice hacia que lado
     * esta girando la foto. El mismo criterio que [percent] con los parametros que pueden ser
     * negativos.
     */
    fun signedDegrees(deg: Float): String {
        val entero = deg.toInt()
        return if (entero > 0) "+$entero\u00B0" else "$entero\u00B0"
    }

    /**
     * El valor suelto que oye el lector de pantalla en los deslizadores cuyo panel escribe
     * el nombre y el valor en la misma linea (#334): "Brocha: 60%", "Horizontal: +21°".
     *
     * Ahi la descripcion de accesibilidad lleva solo el nombre, asi que la unidad tiene que
     * viajar con el valor o se pierde: sin ella, el lector diria "Brocha, 60" y 60 de que.
     * Van aqui y no escritas en cada panel porque son 23 deslizadores y el formato tiene que
     * ser el mismo en los 23.
     */
    fun percentValue(value: Int): String = "$value%"

    // El valor suelto en grados era `degreesValue`, sin signo. Desde #345 no existe: los
    // angulos, en el panel y en el lector, pasan por [signedDegrees], que es el formato que
    // ya usaban el enderezado y el indicador flotante. Un solo formato para los angulos.

    /** El formato de `ParamSlider`: porcentaje entero, con signo solo si puede ser negativo. */
    fun percent(min: Float, value: Float): String {
        val pct = (value * 100).toInt()
        return if (min < 0f && pct > 0) "+$pct" else "$pct"
    }
}

package app.revela.core

/**
 * Estilos de los filtros de panel (#22).
 *
 * Los seis filtros nacieron como recetas de `Presets`: escribian edits que ya existian
 * a una sola intensidad, y el panel era un deslizador. Eso dejaba fuera lo que en
 * Snapseed distingue un estilo de otro, que no es la cantidad de efecto sino POR DONDE
 * se reparte: dos estilos de Drama con la misma fuerza mueven extremos distintos del
 * rango tonal, y ningun deslizador expone eso.
 */

/**
 * Estilos de Drama.
 *
 * Los dos primeros son el mismo gesto a dos durezas; los otros cuatro eligen que mitad
 * del rango tonal se lleva la luz. Las escalas estan referidas a la receta antigua
 * (contraste 0,35, saturacion -0,15, estructura 0,5), de modo que el estilo de fabrica
 * con todas a 1 reproduce exactamente el render anterior.
 */
object DramaStyle {
    const val DRAMA_1 = "drama1"
    const val DRAMA_2 = "drama2"
    const val BRIGHT_1 = "bright1"
    const val BRIGHT_2 = "bright2"
    const val DARK_1 = "dark1"
    const val DARK_2 = "dark2"

    /** El de fabrica reproduce el render de la receta anterior a #54. */
    const val DEFAULT = DRAMA_1

    val ids = listOf(DRAMA_1, DRAMA_2, BRIGHT_1, BRIGHT_2, DARK_1, DARK_2)

    /**
     * @param contrast escala del contraste de la receta.
     * @param structure escala de la estructura.
     * @param saturation escala de la bajada de saturacion propia del filtro.
     * @param exposure paradas de exposicion por unidad de fuerza.
     * @param shadows cuanto se levanta (+) o se hunde (-) el negro.
     * @param highlights idem en el blanco.
     * @param radiusScale escala del radio con el que se mide la estructura: corto coge
     *   la textura, largo trabaja sobre masas.
     */
    data class Spec(
        val contrast: Float,
        val structure: Float,
        val saturation: Float,
        val exposure: Float,
        val shadows: Float,
        val highlights: Float,
        val radiusScale: Float
    )

    @Suppress("MagicNumber")
    fun spec(id: String): Spec = when (id) {
        // Drama 2: el mismo gesto llevado lejos. La estructura sube y, para que no se
        // vea plana, los dos extremos se cierran un poco.
        DRAMA_2 -> Spec(
            contrast = 1.35f, structure = 1.70f, saturation = 1.60f,
            exposure = 0f, shadows = -0.20f, highlights = -0.12f, radiusScale = 0.6f
        )
        // Claro 1: el negro se levanta y el blanco se frena, que es como se consigue el
        // aire sin quemar. Baja menos la saturacion porque el lavado ya la come.
        BRIGHT_1 -> Spec(
            contrast = 0.75f, structure = 0.90f, saturation = 0.50f,
            exposure = 0.20f, shadows = 0.40f, highlights = -0.15f, radiusScale = 1f
        )
        // Claro 2: mas lavado todavia, casi sin contraste, con la estructura marcando el
        // dibujo que el contraste ya no da.
        BRIGHT_2 -> Spec(
            contrast = 0.40f, structure = 1.20f, saturation = 0.30f,
            exposure = 0.35f, shadows = 0.60f, highlights = -0.25f, radiusScale = 0.8f
        )
        // Oscuro 1: el negro se hunde y el blanco se mantiene, asi que la foto se cierra
        // sin perder las luces.
        DARK_1 -> Spec(
            contrast = 1.10f, structure = 1.20f, saturation = 1.30f,
            exposure = -0.15f, shadows = -0.45f, highlights = 0.05f, radiusScale = 1f
        )
        // Oscuro 2: casi un claroscuro, con el detalle corto para que lo poco que queda
        // iluminado se vea mordido.
        DARK_2 -> Spec(
            contrast = 1.25f, structure = 1.50f, saturation = 1.70f,
            exposure = -0.30f, shadows = -0.65f, highlights = -0.05f, radiusScale = 0.5f
        )
        // Drama 1: la receta de siempre.
        else -> Spec(
            contrast = 1f, structure = 1f, saturation = 1f,
            exposure = 0f, shadows = 0f, highlights = 0f, radiusScale = 1f
        )
    }

    /** Contraste de la receta original a fuerza plena. */
    const val BASE_CONTRAST = 0.35f

    /** Bajada de saturacion de la receta original a fuerza plena. */
    const val BASE_SATURATION = -0.15f

    /** Estructura de la receta original a fuerza plena. */
    const val BASE_STRUCTURE = 0.5f
}

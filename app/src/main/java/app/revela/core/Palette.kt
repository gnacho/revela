package app.revela.core

/**
 * Paleta de color de Texto y Marcos (#150).
 *
 * Antes habia cuatro colores con nombre (blanco, negro, rojo, amarillo), que llegan para un
 * rotulo sobre una foto neutra y no llegan para nada mas: una palabra roja sobre una pared
 * roja, una amarilla sobre un atardecer. El modelo siempre ha guardado el color como ARGB
 * entero (`Edit.TextOverlay.colorInt`, `Edit.Frame.colorInt`), asi que esto es la pantalla
 * poniendose al dia con lo que ya habia debajo.
 *
 * Cuatro filas de ocho: neutros, colores saturados, colores profundos y pasteles. Los cuatro
 * de antes SIGUEN en la lista con el mismo valor exacto, asi que una edicion guardada con
 * cualquiera de ellos elige la misma muestra al reabrirse y se dibuja igual.
 *
 * Ocho por fila porque la caja de cada muestra mide 40dp con su separacion: 320dp de los
 * 360dp que tiene de ancho una pantalla normal, sin scroll y sin recortar nada.
 */
object Palette {

    /** Muestras en el orden en que se pintan, ARGB opaco. */
    val SWATCHES: List<Long> = listOf(
        // neutros
        0xFFFFFFFFL, 0xFFE0E0E0L, 0xFFBDBDBDL, 0xFF9E9E9EL,
        0xFF757575L, 0xFF424242L, 0xFF212121L, 0xFF000000L,
        // saturados
        0xFFFF0000L, 0xFFFF6D00L, 0xFFFFAB00L, 0xFFFFFF00L,
        0xFF00E676L, 0xFF00B0FFL, 0xFF2962FFL, 0xFF7C4DFFL,
        // profundos
        0xFFB71C1CL, 0xFFE65100L, 0xFF827717L, 0xFF1B5E20L,
        0xFF006064L, 0xFF0D47A1L, 0xFF4A148CL, 0xFF880E4FL,
        // pasteles
        0xFFFF8A80L, 0xFFFFD180L, 0xFFFFFF8DL, 0xFFCCFF90L,
        0xFFA7FFEBL, 0xFF80D8FFL, 0xFF82B1FFL, 0xFFEA80FCL
    )

    /** Muestras por fila. */
    const val COLUMNS = 8

    /**
     * Los cuatro que ofrecia la version anterior. Ninguno puede desaparecer de la paleta:
     * si lo hiciera, una edicion guardada con ese color se quedaria sin muestra marcada.
     */
    val LEGACY: List<Long> = listOf(0xFFFFFFFFL, 0xFF000000L, 0xFFFF0000L, 0xFFFFFF00L)

    /** Texto para lectores de pantalla: "#RRGGBB". */
    fun hex(color: Long): String = "#%06X".format(color and 0xFFFFFFL)
}

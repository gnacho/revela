package app.revela.core

/**
 * Estilos de las tres herramientas que escriben FUERA del pipeline de color (#41):
 * texto, marco y ampliacion de lienzo.
 *
 * Aqui no hay color por pixel: hay dibujo. Por eso los identificadores son lo unico
 * que entra en core, y la tipografia o el pincel con el que se pintan vive en
 * render/, que es quien puede tocar android.graphics.
 */
object TextFont {
    const val SANS = "sans"
    const val SANS_LIGHT = "sans_light"
    const val SANS_BLACK = "sans_black"
    const val CONDENSED = "condensed"
    const val SERIF = "serif"
    const val SERIF_BOLD = "serif_bold"
    const val MONO = "mono"
    const val CURSIVE = "cursive"

    /** La de siempre: con ella el texto se dibuja igual que antes de #41. */
    const val DEFAULT = SANS

    val ids = listOf(SANS, SANS_LIGHT, SANS_BLACK, CONDENSED, SERIF, SERIF_BOLD, MONO, CURSIVE)
}

/**
 * Preajustes de texto: una tipografia, un color y un acabado de una vez.
 *
 * Un preajuste SI es un atajo que rellena valores, al reves que los estilos de HDR o
 * del brillo. Los rellena TODOS, incluida la posicion y el giro: si heredase parte del
 * ajuste anterior, pulsar el mismo boton daria un texto distinto segun lo que se
 * hubiera tocado antes. No se guarda cual se eligio porque los campos que toca ya lo dicen
 * todo: lo que se dibuja depende de la fuente, el color, el trazo y la opacidad, no
 * del nombre del boton que se pulso.
 */
object TextPreset {
    const val PLAIN = "plain"
    const val BOLD_WHITE = "bold_white"
    const val HEADLINE = "headline"
    const val QUOTE = "quote"
    const val TYPEWRITER = "typewriter"
    const val OUTLINE = "outline"
    const val STAMP = "stamp"
    const val SUBTITLE = "subtitle"

    val ids = listOf(PLAIN, BOLD_WHITE, HEADLINE, QUOTE, TYPEWRITER, OUTLINE, STAMP, SUBTITLE)

    /** Devuelve el texto con los campos del preajuste puestos; el contenido no se toca. */
    fun applyTo(e: Edit.TextOverlay, id: String): Edit.TextOverlay = when (id) {
        BOLD_WHITE -> e.copy(
            font = TextFont.SANS_BLACK, colorInt = 0xFFFFFFFFL, sizePct = 0.12f,
            opacity = 1f, outlinePct = 0f, inverted = false, gravity = "center",
            rotationDeg = 0f, posX = -1f, posY = -1f
        )
        HEADLINE -> e.copy(
            font = TextFont.CONDENSED, colorInt = 0xFFFFFFFFL, sizePct = 0.16f,
            opacity = 1f, outlinePct = 0f, inverted = false, gravity = "top",
            rotationDeg = 0f, posX = -1f, posY = -1f
        )
        QUOTE -> e.copy(
            font = TextFont.SERIF, colorInt = 0xFFFFFFFFL, sizePct = 0.09f,
            opacity = 0.92f, outlinePct = 0f, inverted = false, gravity = "center",
            rotationDeg = 0f, posX = -1f, posY = -1f
        )
        TYPEWRITER -> e.copy(
            font = TextFont.MONO, colorInt = 0xFFF2F2F2L, sizePct = 0.07f,
            opacity = 0.9f, outlinePct = 0f, inverted = false, gravity = "bottom",
            rotationDeg = 0f, posX = -1f, posY = -1f
        )
        // Hueco: el relleno casi se va y queda el contorno, que es lo que deja leer
        // un texto sobre una foto movida sin taparla.
        OUTLINE -> e.copy(
            font = TextFont.SANS_BLACK, colorInt = 0xFFFFFFFFL, sizePct = 0.14f,
            opacity = 0.15f, outlinePct = 0.06f, inverted = false, gravity = "center",
            rotationDeg = 0f, posX = -1f, posY = -1f
        )
        // Sello: el texto se recorta sobre un velo, asi que se ve la foto por dentro
        // de las letras.
        STAMP -> e.copy(
            font = TextFont.SANS_BLACK, colorInt = 0xFF000000L, sizePct = 0.18f,
            opacity = 0.55f, outlinePct = 0f, inverted = true, gravity = "center",
            rotationDeg = 0f, posX = -1f, posY = -1f
        )
        SUBTITLE -> e.copy(
            font = TextFont.SANS_LIGHT, colorInt = 0xFFFFFFFFL, sizePct = 0.05f,
            opacity = 1f, outlinePct = 0.015f, inverted = false, gravity = "bottom",
            rotationDeg = 0f, posX = -1f, posY = -1f
        )
        // Llano: los valores de fabrica, que son el render anterior a #41.
        else -> e.copy(
            font = TextFont.DEFAULT, colorInt = 0xFFFFFFFFL, sizePct = 0.08f,
            opacity = 1f, outlinePct = 0f, inverted = false, rotationDeg = 0f,
            gravity = "center", posX = -1f, posY = -1f
        )
    }
}

/**
 * Estilos de marco. Cada uno es una forma distinta de gastar el mismo grosor, no un
 * color distinto: el color y el grosor siguen siendo del usuario.
 */
object FrameStyle {
    const val SOLID = "solid"
    const val INSET = "inset"
    const val DOUBLE = "double"
    const val ROUNDED = "rounded"
    const val CORNERS = "corners"
    const val FILM = "film"
    const val POLAROID = "polaroid"
    const val HAIRLINE = "hairline"

    /** El de siempre: borde recto que ocupa todo el grosor. */
    const val DEFAULT = SOLID

    val ids = listOf(SOLID, INSET, DOUBLE, ROUNDED, CORNERS, FILM, POLAROID, HAIRLINE)
}

/**
 * Con que se rellena el lienzo nuevo al ampliar.
 *
 * Los tres primeros inventan contenido, y cuando el invento sale mal (una banda de cielo
 * embadurnada, una oreja estirada) hasta #76 no habia forma de decirle a la herramienta
 * que dejara de inventar. Blanco y negro no son el plan B de los otros: son el resultado
 * que se busca al cuadrar una foto para un sitio que recorta a cuadrado, donde la banda
 * es lo que se quiere y un reflejo parece un fallo.
 */
object ExpandFill {
    const val EDGE = "edge"
    const val MIRROR = "mirror"
    const val SMART = "smart"
    const val WHITE = "white"
    const val BLACK = "black"

    val ids = listOf(EDGE, MIRROR, SMART, WHITE, BLACK)

    /** Color opaco del relleno plano, o null si este relleno copia de la foto. */
    fun flatColor(id: String): Int? = when (id) {
        WHITE -> 0xFFFFFFFF.toInt()
        BLACK -> 0xFF000000.toInt()
        else -> null
    }
}

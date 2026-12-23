package app.revela

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * Paleta clara estilo Snapseed: fondos gris claro, texto e iconos grises,
 * acento azul en seleccionados. Los overlays que dibujan SOBRE la foto
 * (puntos de control, recorte, mascara) mantienen blanco/negro puros por contraste.
 *
 * La paleta se cambia con [setDark] antes de componer la UI: el tema oscuro solo
 * intercambia los grises (los overlays sobre la foto no dependen de esto).
 */
object Ui {
    var dark: Boolean = false
        private set

    var bg = Color(0xFFE3E3E3)
        private set
    var panel = Color(0xFFF4F4F4)
        private set
    var sheet = Color(0xFFFAFAFA)
        private set
    var card = Color.White
        private set
    var text = Color(0xFF424242)
        private set
    /**
     * El gris de las etiquetas y las fechas. En el tema claro era 8A8A8A, que son 2,69:1
     * sobre [bg] y 3,45:1 sobre [card] MEDIDOS a pixeles, y esto colorea 41 `Text` de 10
     * a 16 sp: texto pequeno, asi que el umbral es el 4,5:1 de WCAG 1.4.3 (#355).
     *
     * 656565 es el gris MAS CLARO que pasa sobre los cuatro fondos del tema claro (4,54:1
     * en el peor, que es [bg]). Mas claro no llega; mas oscuro se acerca a [text] sin
     * necesidad, y la jerarquia entre los dos es la que hace legible un panel.
     */
    var textDim = Color(0xFF656565)
        private set
    /**
     * El gris de los iconos, incluidos los que MARCAN algo: la estrella de favorito apagada,
     * la casilla sin marcar, el hueco sin miniatura. Pasa de 3:1 sobre los cuatro fondos de
     * los dos temas, que es lo que WCAG 1.4.11 pide a un control que hay que ver y tocar.
     */
    var icon = Color(0xFF616161)
        private set

    /**
     * Las rayas: la rejilla detras de la curva, un borde redondeado, un control apagado.
     *
     * NO sirve para marcar nada. Con 1,46:1 sobre [bg] y 1,49:1 sobre el [card] oscuro no
     * llega ni de lejos a 3:1, y durante un tiempo tinto la estrella de favorito apagada
     * (1,80:1 MEDIDO) y la casilla sin marcar (1,53:1): marcas que literalmente no se veian
     * hasta despues de pulsarlas (#354). Lo que marque algo va con [icon].
     *
     * Que sea flojo es a proposito: [UiContrastTest] exige que la rejilla se lea PEOR que la
     * diagonal de identidad que pasa por encima (#217). Subirlo rompe ese test.
     */
    var line = Color(0xFFBDBDBD)
        private set

    /** Azul de los seleccionados y de los iconos activos. Su umbral es el 3:1 de 1.4.11. */
    val accent = Color(0xFF1E88E5)

    /**
     * El mismo azul NO vale para texto: 3,68:1 en el tema claro y 3,59:1 en el oscuro, los
     * dos por debajo de 4,5:1, porque se le pedia al mismo tono aguantar sobre casi blanco
     * y sobre casi negro (#355).
     *
     * Son los dos unicos sitios donde el acento colorea un `Text` (la nota de la sesion, en
     * la rejilla y en la lista). [accent] se queda como esta: tambien es el relleno de los
     * seleccionados y de la estrella encendida, donde 1E88E5 si pasa su 3:1.
     */
    var accentText = Color(0xFF12529E)
        private set

    /**
     * Opacidad de los graficos dibujados con [text] sobre [panel] (histograma).
     *
     * 0,65 no es un numero bonito: es el primero que pasa de 3:1 en el tema claro
     * (3,59:1) sin aclarar de menos el oscuro (6,15:1). Con el 0,55 de antes el claro
     * se quedaba en 2,83:1 aunque se usara el token (#217).
     */
    const val GRAPH_ALPHA = 0.65f

    /**
     * La paleta traducida a los roles de Material, para lo que no pintamos nosotros.
     *
     * Vive aqui y no dentro de `setContent` para que se pueda comprobar en un test JVM que
     * cada rol recibe su token: la unica forma de que falte uno es borrarlo, y entonces
     * Material pone el suyo sin avisar. Asi llegaron los dos lilas de #357.
     *
     * Los roles que Material usa de verdad en esta aplicacion:
     *  - `surfaceContainer`: el fondo de los tres `DropdownMenu`. Sin darselo, #F3EDF7.
     *  - `surfaceContainerHigh`: el de los 19 `AlertDialog`. Sin darselo, #ECE6F0.
     *
     * Los dos van a [sheet], que es la superficie que ya se dibuja sobre el contenido (la
     * rejilla de herramientas). `surfaceContainerLowest`, `Low` y `Highest` se quedan con
     * el valor de Material a proposito: nada de la aplicacion pinta desde ellos, y cambiar
     * un color que no se puede medir en pantalla es cambiarlo a ciegas.
     */
    fun colorScheme(): ColorScheme = if (dark) {
        darkColorScheme(
            primary = accent,
            onPrimary = Color.White,
            secondary = accent,
            surface = card,
            onSurface = text,
            surfaceVariant = panel,
            onSurfaceVariant = textDim,
            surfaceContainer = sheet,
            surfaceContainerHigh = sheet,
            background = bg,
            onBackground = text,
        )
    } else {
        lightColorScheme(
            primary = accent,
            onPrimary = Color.White,
            secondary = accent,
            surface = card,
            onSurface = text,
            surfaceVariant = panel,
            onSurfaceVariant = textDim,
            surfaceContainer = sheet,
            surfaceContainerHigh = sheet,
            background = bg,
            onBackground = text,
        )
    }

    fun setDark(value: Boolean) {
        dark = value
        if (value) {
            bg = Color(0xFF1B1B1B)
            panel = Color(0xFF242424)
            sheet = Color(0xFF2A2A2A)
            card = Color(0xFF303030)
            text = Color(0xFFE8E8E8)
            textDim = Color(0xFF9E9E9E)
            icon = Color(0xFFBDBDBD)
            line = Color(0xFF4A4A4A)
            // Sobre los fondos oscuros el acento tiene que ACLARARSE, no oscurecerse: 42A5F5
            // da 4,99:1 en el peor de los cuatro ([card]), donde 1E88E5 daba 3,59:1.
            accentText = Color(0xFF42A5F5)
        } else {
            bg = Color(0xFFE3E3E3)
            panel = Color(0xFFF4F4F4)
            sheet = Color(0xFFFAFAFA)
            card = Color.White
            text = Color(0xFF424242)
            textDim = Color(0xFF656565)
            icon = Color(0xFF616161)
            line = Color(0xFFBDBDBD)
            accentText = Color(0xFF12529E)
        }
    }
}

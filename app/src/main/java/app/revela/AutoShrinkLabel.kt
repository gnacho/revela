package app.revela

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * Etiqueta que se encoge hasta caber en una linea dentro del ancho disponible.
 *
 * Mide con TextMeasurer y baja de medio en medio punto hasta [minFontSize]. Si ni
 * asi cabe, recorta con elipsis: cortar a mitad de palabra sin marca ("Ajustar im")
 * es lo unico que no se admite.
 */
@Composable
fun AutoShrinkLabel(
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
    maxFontSize: TextUnit = 10.sp,
    minFontSize: TextUnit = 7.sp,
    fontWeight: FontWeight = FontWeight.Normal,
    letterSpacing: TextUnit = 0.sp,
    textAlign: TextAlign = TextAlign.Center,
    textModifier: Modifier = Modifier
) {
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier = modifier) {
        var fontSize = maxFontSize
        while (fontSize.value > minFontSize.value) {
            val width = measurer.measure(
                text = label,
                style = TextStyle(
                    fontSize = fontSize,
                    fontWeight = fontWeight,
                    letterSpacing = letterSpacing
                )
            ).size.width
            if (width <= constraints.maxWidth) break
            fontSize = (fontSize.value - 0.5f).sp
        }
        Text(
            label,
            color = color,
            fontSize = fontSize,
            lineHeight = (fontSize.value + 2f).sp,
            fontWeight = fontWeight,
            letterSpacing = letterSpacing,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            textAlign = textAlign,
            // fillMaxWidth o [textAlign] no hace nada: sin ancho propio el texto se mide a
            // su contenido y la caja lo deja en TopStart, asi que una etiqueta corta en una
            // celda ancha quedaba pegada a la izquierda mientras el icono seguia centrado
            // (#235). Con el ancho de la caja, el centrado es el que dice el parametro.
            modifier = textModifier.fillMaxWidth()
        )
    }
}

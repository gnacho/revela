package app.revela

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp

/**
 * Donde se posa la banda del editor (favoritos, carrusel de estilos, rejilla de
 * herramientas) y como entra y sale.
 *
 * En una ventana estrecha es una franja pegada abajo que ocupa todo el ancho. En una ancha
 * es una columna pegada al lado derecho (#225). Vive fuera de EditorScreen porque esa
 * funcion ya roza el limite de 64 KB de bytecode de un metodo de la JVM.
 */
fun Modifier.bandSlot(box: BoxScope, wide: Boolean, sideW: Dp): Modifier =
    with(box) {
        this@bandSlot
            .align(if (wide) Alignment.BottomEnd else Alignment.BottomCenter)
            .then(if (wide) Modifier.width(sideW) else Modifier)
    }

/**
 * Lo mismo para el panel de la herramienta abierta, que cuelga de la zona entera del editor
 * y no de la caja de la foto.
 *
 * En estrecho se le repiten los margenes que antes le daba esa caja ([bandBelow] es la
 * franja inferior, que sigue ahi debajo) para dejarlo exactamente donde estaba. En ancho se
 * aparta de la barra de navegacion, que en esa forma le queda justo debajo.
 */
fun Modifier.toolPanelSlot(
    box: BoxScope,
    wide: Boolean,
    sideW: Dp,
    bandBelow: Dp,
    // Hueco que ocupa la barra superior, medida, y el sitio donde dejar el scroll. Los dos
    // solo cuentan en ancho (#254): en la columna lateral el panel llega hasta arriba, y
    // sin esto su primera fila quedaba DEBAJO de los botones de la barra, que es otro
    // overlay de la misma caja. Medido a 914x411 dp: en HDR scape los estilos "Fine" y
    // "Strong" salian tapados por los iconos de ayuda y cerrar, y un arrastre horizontal
    // sobre esa fila no la movia porque el gesto se lo quedaba la barra.
    topInset: Dp = 0.dp,
    scroll: ScrollState? = null
): Modifier =
    with(box) {
        this@toolPanelSlot
        .align(if (wide) Alignment.BottomEnd else Alignment.BottomCenter)
        .then(
            if (wide) {
                Modifier
                    .width(sideW)
                    .padding(top = topInset)
                    .navigationBarsPadding()
                    // Con scroll porque el panel no se encoge: en una ventana baja medía
                    // mas que la columna y el sobrante se perdia por abajo SIN AVISO.
                    // Medido a 914x411 dp: ocho herramientas (Curves, Grunge, HDR scape,
                    // Lens blur, Portrait, Retrolux, Tonal contrast, Vintage) se quedaban
                    // sin sus botones "Apply" y "Reset", o sea sin forma de confirmar lo
                    // que estabas haciendo.
                    .then(if (scroll != null) Modifier.verticalScroll(scroll) else Modifier)
            } else {
                Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 14.dp + bandBelow)
            }
        )
    }

/** Entrada de la banda: sube desde abajo, o entra desde el lado si esta en la columna. */
fun bandEnter(wide: Boolean, spec: FiniteAnimationSpec<IntOffset>): EnterTransition =
    if (wide) {
        slideInHorizontally(animationSpec = spec) { it }
    } else {
        slideInVertically(animationSpec = spec) { it }
    }

/** Salida de la banda, por donde entro. */
fun bandExit(wide: Boolean, spec: FiniteAnimationSpec<IntOffset>): ExitTransition =
    if (wide) {
        slideOutHorizontally(animationSpec = spec) { it }
    } else {
        slideOutVertically(animationSpec = spec) { it }
    }

/** La forma que tiene ahora la ventana del editor. */
data class EditorShape(val wide: Boolean, val sideColumnW: Dp)

/**
 * Mide la ventana y decide la forma. Se mira el contenedor y no la Configuration porque es
 * lo que de verdad ocupa la app cuando va en multiventana o en una ventana de escritorio.
 *
 * [photoAspect] es la forma de la foto abierta (ancho / alto del encuadre que se dibuja), o
 * null si todavia no hay ninguna. Entra en la decision porque la foto va CONTENIDA en su
 * caja: con la misma ventana, a una foto vertical le viene bien la columna y a una apaisada
 * puede venirle mejor la pila de siempre (#241).
 */
@Composable
fun editorShape(photoAspect: Float?): EditorShape {
    val size = LocalWindowInfo.current.containerSize
    val density = LocalDensity.current
    val widthDp = with(density) { size.width.toDp() }.value.toInt()
    val heightDp = with(density) { size.height.toDp() }.value.toInt()
    val aspect = photoAspect?.takeIf { it > 0f && it.isFinite() }
        ?: app.revela.core.WideLayout.DEFAULT_ASPECT
    return EditorShape(
        wide = app.revela.core.WideLayout.isWide(widthDp, heightDp, aspect),
        sideColumnW = app.revela.core.WideLayout.sideColumnWidthDp(widthDp).dp
    )
}

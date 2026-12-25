package app.revela

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.max

/** Controles sueltos reutilizables del editor (#17). */
/**
 * Histograma de luminancia (48 tramos) dibujado con el color de texto del tema (#217).
 *
 * Era blanco fijo, que sobre el panel claro daba 1,05:1 medido: la forma estaba en el
 * buffer y no se veia. Con el token y este alfa sale 3,59:1 en claro y 6,15:1 en oscuro.
 */
@Composable
fun HistogramView(bins: IntArray, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val max = (bins.maxOrNull() ?: 1).coerceAtLeast(1)
        val bw = size.width / bins.size
        bins.forEachIndexed { i, v ->
            val bh = (v.toFloat() / max) * size.height
            if (bh > 0f) {
                drawRect(
                    Ui.text.copy(alpha = Ui.GRAPH_ALPHA),
                    topLeft = Offset(i * bw, size.height - bh),
                    size = Size(kotlin.math.max(bw - 1f, 1f), bh)
                )
            }
        }
    }
}

/**
 * El indicador fino que flota sobre la foto: etiqueta, valor y linea con un punto (#324).
 *
 * Estaba escrito dentro de la pantalla del editor y solo lo usaban Ajustar imagen, Selectivo
 * y la vineta. Sale aqui porque ahora lo usa cualquier herramienta con parametros y dos
 * copias del mismo dibujo acabarian separandose; de paso saca bytecode de `EditorScreen`,
 * que ya se ha pasado del limite de 64 KB de un metodo una vez (#225).
 *
 * El punto se coloca con [range] y no con el valor pelado: sin los topes no hay forma de
 * saber si 0.5 esta en la mitad o al final de su recorrido.
 */
@Composable
fun ValueReadout(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 40.dp, vertical = 2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, color = Ui.textDim, fontSize = 11.sp)
            Text(valueText, color = Ui.text, fontSize = 12.sp)
        }
        val span = range.endInclusive - range.start
        val frac = if (span > 0) ((value - range.start) / span).coerceIn(0f, 1f) else 0f
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
        ) {
            val y = size.height / 2
            drawLine(
                Color(0x33FFFFFF), Offset(0f, y), Offset(size.width, y),
                strokeWidth = 3f, cap = StrokeCap.Round
            )
            drawCircle(Color.White, radius = 5f, center = Offset(size.width * frac, y))
        }
    }
}

/**
 * Nombre y valor de un deslizador para el lector de pantalla (#334).
 *
 * El nombre del parametro vive en un [Text] aparte, encima de la barra, y el lector no
 * tiene forma de saber que esa etiqueta es de ESE deslizador y no del siguiente: medido
 * con uiautomator, el panel de Vinneta daba dos `SeekBar` con `content-desc` vacio y el
 * texto `Inner brightness` colgando justo entre los dos. Quien se mueve con TalkBack
 * aterrizaba en una barra anonima y podia cambiarla con las teclas de volumen sin que
 * nadie le dijera que estaba moviendo.
 *
 * El valor va en `stateDescription` y no pegado al nombre: asi el lector dice el numero
 * que dice el panel ("+21°", "-0,4") en vez del porcentaje crudo del rango 0..1, que es
 * lo unico que un deslizador anuncia por su cuenta y que en Girar o en Perspectiva no se
 * parece a lo que lee el que ve la pantalla.
 */
fun Modifier.sliderSemantics(name: String, state: String? = null): Modifier =
    semantics {
        contentDescription = name
        if (state != null) stateDescription = state
    }

/** Deslizador de una zona tonal (-1..1 por defecto) con etiqueta y valor legible. */
@Composable
fun TonalSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float> = -1f..1f,
    onChange: (Float) -> Unit
) {
    val shown = app.revela.core.ParamFormat.decimal(value)
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            Text(label, color = Ui.text, fontSize = 12.sp)
            Spacer(Modifier.weight(1f))
            Text(shown, color = Ui.textDim, fontSize = 12.sp)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.sliderSemantics(label, shown)
        )
    }
}

/**
 * Deslizador con etiqueta y valor en porcentaje, para herramientas de varios parametros.
 *
 * Se separa de [TonalSlider] porque aquel muestra decimales: ahi el valor es un sesgo
 * tonal y aqui es "cuanto", que se lee mejor como porcentaje.
 */
@Composable
fun ParamSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float> = 0f..1f,
    valueText: String? = null,
    onChange: (Float) -> Unit
) {
    // El porcentaje es lo normal, pero hay parametros que no son un "cuanto":
    // el angulo del desenfoque va en grados (#326). Quien lo sepa pasa el texto
    // ya escrito, y lo escribe [app.revela.core.ParamFormat], el mismo que usa el
    // indicador de la foto, para que los dos no puedan decir cosas distintas.
    // Desde #334 ese mismo texto es el que oye el lector de pantalla, por la misma
    // razon: tres sitios diciendo el valor y uno solo escribiendolo.
    val shown = valueText ?: app.revela.core.ParamFormat.percent(range.start, value)
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            Text(label, color = Ui.text, fontSize = 12.sp)
            Spacer(Modifier.weight(1f))
            Text(shown, color = Ui.textDim, fontSize = 12.sp)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.sliderSemantics(label, shown)
        )
    }
}

/**
 * Rejilla de muestras de color para Texto y Marcos (#150).
 *
 * Sustituye a la fila de cuatro nombres (blanco, negro, rojo, amarillo). Los cuatro siguen
 * en [app.revela.core.Palette.SWATCHES] con el mismo valor, asi que una edicion guardada
 * con cualquiera de ellos sigue marcando su muestra y se dibuja igual.
 *
 * Cada muestra lleva un borde fino siempre, porque si no la blanca desaparece sobre el
 * panel claro, y un anillo grueso cuando esta elegida.
 */
@Composable
fun ColorSwatches(
    elegido: Long,
    onSelect: (Long) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        app.revela.core.Palette.SWATCHES.chunked(app.revela.core.Palette.COLUMNS).forEach { fila ->
            Row {
                fila.forEach { argb ->
                    val elegida = elegido == argb
                    Box(
                        modifier = Modifier
                            .padding(3.dp)
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(argb.toInt()))
                            .border(
                                width = if (elegida) 3.dp else 1.dp,
                                color = if (elegida) Ui.text else Ui.textDim,
                                shape = CircleShape
                            )
                            .clickable(
                                onClickLabel = app.revela.core.Palette.hex(argb)
                            ) { onSelect(argb) }
                            .semantics {
                                contentDescription = app.revela.core.Palette.hex(argb)
                                this.selected = elegida
                            }
                    )
                }
            }
        }
    }
}

/**
 * Fila de estilos de una herramienta (#40).
 *
 * Desplazable porque cinco etiquetas traducidas no caben en 1080 px: con Row a secas,
 * en castellano se perdia el ultimo chip por el borde.
 */
@Composable
fun StyleChips(
    ids: List<String>,
    selected: String,
    label: (String) -> Int,
    onSelect: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.Center
    ) {
        ids.forEach { id ->
            @StringRes val res = label(id)
            FilterChip(
                selected = selected == id,
                onClick = { onSelect(id) },
                label = { Text(stringResource(res), fontSize = 12.sp) },
                modifier = Modifier.padding(horizontal = 3.dp)
            )
        }
    }
}

/**
 * Franjas de los bordes donde el gesto de retroceso del sistema no manda (#151).
 *
 * Crop, Perspectiva y Expand ponen sus tiradores en el borde mismo de la foto, que en una
 * pantalla de 1080 px cae dentro de los 20dp que el sistema se reserva para el gesto de
 * atras. Arrastrar el de la izquierda no movia nada: sacaba de la aplicacion. Medido con
 * `dumpsys activity activities`, la actividad en primer plano despues del arrastre ya no
 * era revela.
 *
 * Van seis trozos y no la caja entera a proposito: el sistema solo concede 200dp por lado y
 * descarta el resto, y la foto mide mas que eso. Asi se cubren las esquinas y el centro de
 * cada lado, que es donde estan los tiradores de las tres herramientas, y sobra presupuesto.
 *
 * Las cajas no llevan nada que escuche punteros, asi que los gestos siguen llegando al
 * overlay que tienen debajo.
 */
@Composable
fun BoxScope.EdgeGestureShield(
    anchoBorde: Dp = 28.dp,
    altoTrozo: Dp = 64.dp
) {
    val sitios = listOf(
        Alignment.TopStart, Alignment.CenterStart, Alignment.BottomStart,
        Alignment.TopEnd, Alignment.CenterEnd, Alignment.BottomEnd
    )
    sitios.forEach { sitio ->
        Box(
            modifier = Modifier
                .align(sitio)
                .width(anchoBorde)
                .height(altoTrozo)
                .systemGestureExclusion()
        )
    }
}

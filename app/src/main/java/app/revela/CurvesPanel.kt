package app.revela

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.revela.core.CurvePoint
import app.revela.core.CurvePresets
import app.revela.core.Edit
import app.revela.core.EffectiveAdjustments
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Curvas tonales: panel de canales y editor de puntos arrastrables (#17). */
private var draggingIndex by mutableStateOf(-1)

/**
 * Canal que se esta editando; la luminancia no es un canal pero se edita igual.
 *
 * Cada canal lleva DOS tintes porque el panel cambia de color con el tema (#217): los
 * claros sobre el panel oscuro y unos oscuros equivalentes sobre el claro. Con un solo
 * tinte, el RGB (blanco puro) daba 1,10:1 medido sobre el panel claro y la curva no se
 * veia; los demas aguantaban mal (luminancia 1,31:1). Los pares estan elegidos para
 * pasar de 3:1 en los dos temas: ver `UiContrastTest`.
 */
enum class CurveChannel(
    @StringRes val labelRes: Int,
    val tintDark: Long,
    val tintLight: Long
) {
    RGB(R.string.curve_rgb, 0xFFFFFFFF, 0xFF424242),
    RED(R.string.red, 0xFFFF6B6B, 0xFFC62828),
    GREEN(R.string.green, 0xFF6BD66B, 0xFF2E7D32),
    BLUE(R.string.blue, 0xFF6B9BFF, 0xFF1565C0),
    LUMA(R.string.luminance, 0xFFFFD166, 0xFFB26A00);

    /** El tinte que toca con el tema en curso. */
    fun tint(dark: Boolean): Long = if (dark) tintDark else tintLight
}

@Composable
fun CurvesPanel(
    current: Edit.Curves,
    onChange: (Edit.Curves) -> Unit,
    onCommit: (Edit.Curves) -> Unit,
    onReset: () -> Unit
) {
    var curves by remember { mutableStateOf(current) }
    var channel by remember { mutableStateOf(CurveChannel.RGB) }
    val currentRef = rememberUpdatedState(current)

    LaunchedEffect(currentRef.value) {
        curves = currentRef.value
    }

    val identity = EffectiveAdjustments.defaultCurvePoints()
    // Un canal sin tocar no se guarda como null en el editor: se muestra la identidad
    // para que haya puntos que arrastrar, y solo se vuelve a null al limpiarlo.
    val shown: List<CurvePoint> = when (channel) {
        CurveChannel.RGB -> curves.points
        CurveChannel.RED -> curves.red ?: identity
        CurveChannel.GREEN -> curves.green ?: identity
        CurveChannel.BLUE -> curves.blue ?: identity
        CurveChannel.LUMA -> curves.luma ?: identity
    }

    fun withChannel(points: List<CurvePoint>): Edit.Curves = when (channel) {
        CurveChannel.RGB -> curves.copy(points = points)
        CurveChannel.RED -> curves.copy(red = points)
        CurveChannel.GREEN -> curves.copy(green = points)
        CurveChannel.BLUE -> curves.copy(blue = points)
        CurveChannel.LUMA -> curves.copy(luma = points)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Ui.panel)
            .navigationBarsPadding()
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.Center
        ) {
            CurveChannel.entries.forEach { c ->
                FilterChip(
                    selected = channel == c,
                    onClick = { channel = c },
                    label = { Text(stringResource(c.labelRes), fontSize = 12.sp) },
                    modifier = Modifier.padding(horizontal = 3.dp)
                )
            }
        }
        CurveEditor(
            points = shown,
            tint = Color(channel.tint(Ui.dark)),
            onChange = {
                val next = withChannel(it)
                curves = next
                onChange(next)
            }
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.Center
        ) {
            CurvePresets.ids.forEach { id ->
                val pts = CurvePresets.byId(id)
                FilterChip(
                    selected = shown == pts,
                    onClick = {
                        val next = withChannel(pts)
                        curves = next
                        onChange(next)
                    },
                    label = { Text(stringResource(curvePresetLabel(id)), fontSize = 12.sp) },
                    modifier = Modifier.padding(horizontal = 3.dp)
                )
            }
        }
        Text(stringResource(R.string.curves_hint), color = Ui.textDim, fontSize = 11.sp)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = {
                // Reiniciar limpia SOLO el canal activo: si limpiara todo, corregir una
                // dominante obligaria a rehacer la curva compartida.
                val next = when (channel) {
                    CurveChannel.RGB -> curves.copy(points = identity)
                    CurveChannel.RED -> curves.copy(red = null)
                    CurveChannel.GREEN -> curves.copy(green = null)
                    CurveChannel.BLUE -> curves.copy(blue = null)
                    CurveChannel.LUMA -> curves.copy(luma = null)
                }
                curves = next
                onChange(next)
                if (next == Edit.Curves(points = identity)) onReset()
            }) { Text(stringResource(R.string.reset)) }
            Button(onClick = { onCommit(curves) }) { Text(stringResource(R.string.apply)) }
        }
    }
}

/** Etiqueta de cada ajuste de fabrica; el id es estable y vive en el nucleo. */
@StringRes
fun curvePresetLabel(id: String): Int = when (id) {
    "soft" -> R.string.curve_soft
    "hard" -> R.string.curve_hard
    "brighten" -> R.string.curve_brighten
    "dim" -> R.string.curve_dim
    "fade" -> R.string.curve_fade
    "film" -> R.string.curve_film
    "flat" -> R.string.curve_flat
    else -> R.string.neutral
}

@Composable
// Sin valor por defecto a proposito: un blanco de fabrica aqui es justo el bug de #217.
fun CurveEditor(points: List<CurvePoint>, tint: Color, onChange: (List<CurvePoint>) -> Unit) {
    // El cuadro se encoge en una ventana baja en vez de empujar los botones fuera de la
    // pantalla (#254). La cuenta vive en el nucleo, donde se puede probar; aqui solo se
    // mide la ventana. Se mira la ventana y no la Configuration porque es lo que de verdad
    // ocupa la app en multiventana.
    val winHeightDp = with(LocalDensity.current) {
        LocalWindowInfo.current.containerSize.height.toDp().value.toInt()
    }
    val side = app.revela.core.CurveBox.sideDp(winHeightDp).dp
    val pointsRef = rememberUpdatedState(points)
    val onChangeRef = rememberUpdatedState(onChange)
    val tintRef = rememberUpdatedState(tint)

    Box(
        modifier = Modifier
            .width(side)
            .height(side)
            .background(Ui.panel)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { pos ->
                        val s = size.width.toFloat()
                        val np = CurvePoint(
                            (pos.x / s).coerceIn(0f, 1f),
                            (1f - pos.y / s).coerceIn(0f, 1f)
                        )
                        val pts = pointsRef.value
                        if (pts.none { abs(it.x - np.x) < 0.04f && abs(it.y - np.y) < 0.08f }) {
                            onChangeRef.value((pts + np).sortedBy { p -> p.x })
                        }
                    },
                    onLongPress = { pos ->
                        val s = size.width.toFloat()
                        val np = CurvePoint(
                            (pos.x / s).coerceIn(0f, 1f),
                            (1f - pos.y / s).coerceIn(0f, 1f)
                        )
                        val pts = pointsRef.value
                        val nearest = pts.withIndex().minByOrNull {
                            abs(it.value.x - np.x) + abs(it.value.y - np.y)
                        }
                        if (nearest != null && nearest.index != 0 && nearest.index != pts.lastIndex &&
                            abs(nearest.value.x - np.x) < 0.08f
                        ) {
                            onChangeRef.value(pts.toMutableList().apply { removeAt(nearest.index) })
                        }
                    }
                )
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { pos ->
                        val s = size.width.toFloat()
                        val np = CurvePoint(
                            (pos.x / s).coerceIn(0f, 1f),
                            (1f - pos.y / s).coerceIn(0f, 1f)
                        )
                        draggingIndex = pointsRef.value.withIndex().minByOrNull {
                            abs(it.value.x - np.x) + abs(it.value.y - np.y)
                        }?.index ?: -1
                    },
                    onDrag = { change, amount ->
                        change.consume()
                        val i = draggingIndex
                        val pts = pointsRef.value
                        if (i != -1 && i < pts.size) {
                            val s = size.width.toFloat()
                            val moved = pts.toMutableList()
                            val cur = moved[i]
                            var nx = (cur.x + amount.x / s).coerceIn(0f, 1f)
                            val ny = (cur.y - amount.y / s).coerceIn(0f, 1f)
                            if (i == 0) nx = 0f
                            if (i == pts.lastIndex) nx = 1f
                            if (i > 0) nx = max(nx, moved[i - 1].x + 0.02f)
                            if (i < pts.lastIndex) nx = min(nx, moved[i + 1].x - 0.02f)
                            moved[i] = CurvePoint(nx, ny)
                            onChangeRef.value(moved)
                        }
                    },
                    onDragEnd = { draggingIndex = -1 },
                    onDragCancel = { draggingIndex = -1 }
                )
            }
    ) {
        Canvas(Modifier.matchParentSize()) {
            val s = size.minDimension
            for (f in listOf(0.25f, 0.5f, 0.75f)) {
                drawLine(Ui.line, Offset(s * f, 0f), Offset(s * f, s))
                drawLine(Ui.line, Offset(0f, s * f), Offset(s, s * f))
            }
            // La diagonal de identidad tenia el bug de #217 al reves: era un azul casi
            // negro fijo, 8,74:1 sobre el panel claro y 1,62:1 sobre el oscuro. Con
            // textDim sale 3,14:1 y 5,79:1, y en los dos temas pisa a la rejilla (1,7:1).
            drawLine(Ui.textDim, Offset(0f, s), Offset(s, 0f))
            val lut = app.revela.core.CurveMath.lut(pointsRef.value)
            val path = Path()
            for (i in 0 until 256) {
                val x = i / 255f * s
                val y = (1f - lut[i]) * s
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, tintRef.value, style = Stroke(width = 3f, cap = StrokeCap.Round))
            pointsRef.value.forEach { p ->
                val center = Offset(p.x * s, (1f - p.y) * s)
                drawCircle(tintRef.value, radius = 7f, center = center)
                // El hueco del anillo es el panel, no un negro fijo: en oscuro ese negro
                // ya daba 1,02:1 contra el panel, o sea que hueco es lo que queria ser.
                drawCircle(Ui.panel, radius = 4f, center = center)
            }
        }
    }
}

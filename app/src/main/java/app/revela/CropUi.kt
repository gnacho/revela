package app.revela

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.RotateLeft
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.revela.core.CropHandle
import app.revela.core.CropRatio
import app.revela.core.CropRatioMath
import app.revela.core.GeometryModel
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import androidx.compose.material.icons.outlined.RotateRight

/** Recorte: panel de proporciones y superposicion con tiradores (#17). */
@Composable
fun CropPanel(
    geometry: GeometryModel,
    frameAspect: Float,
    drawMode: Boolean,
    selectedRatio: CropRatio,
    onRatioChange: (CropRatio) -> Unit,
    onDrawModeChange: (Boolean) -> Unit,
    onChange: (GeometryModel) -> Unit,
    /**
     * Un cuarto de vuelta, con el mismo peso que el de la herramienta Rotar: los puntos y
     * las mascaras giran con la foto y el encuadre la sigue (#296). Antes estos dos
     * botones escribian la geometria a mano, sin puntos ni mascaras, y de paso borraban el
     * recorte y el enderezado.
     */
    onRotate: (Int) -> Unit,
    onCommit: () -> Unit,
    onCancel: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Ui.panel)
            .navigationBarsPadding()
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
        ) {
            FilterChip(
                selected = !drawMode,
                onClick = { onDrawModeChange(false) },
                label = { Text(stringResource(R.string.adjust_box), fontSize = 12.sp) }
            )
            FilterChip(
                selected = drawMode,
                onClick = { onDrawModeChange(true) },
                label = { Text(stringResource(R.string.draw_selection), fontSize = 12.sp) }
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
        ) {
            // Libre ya no reinicia el encuadre: solo desbloquea y deja la caja como esta
            // (#446). Cada proporcion fija coloca una caja centrada Y se queda seleccionada:
            // al arrastrar cualquier tirador la proporcion sigue bloqueada.
            listOf(
                CropRatio.FREE,
                CropRatio.ORIGINAL,
                CropRatio.SQUARE,
                CropRatio.THREE_TWO,
                CropRatio.TWO_THREE,
                CropRatio.FOUR_THREE,
                CropRatio.THREE_FOUR,
                CropRatio.SIXTEEN_NINE,
                CropRatio.NINE_SIXTEEN
            ).forEach { preset ->
                FilterChip(
                    selected = selectedRatio == preset,
                    onClick = {
                        onRatioChange(preset)
                        preset.pixelRatio(frameAspect)?.let { ratio ->
                            onChange(centeredRatioRect(geometry, ratio, frameAspect))
                        }
                    },
                    label = {
                        Text(
                            when (preset) {
                                CropRatio.FREE -> stringResource(R.string.free)
                                CropRatio.ORIGINAL -> stringResource(R.string.original)
                                CropRatio.SQUARE -> "1:1"
                                CropRatio.THREE_TWO -> "3:2"
                                CropRatio.TWO_THREE -> "2:3"
                                CropRatio.FOUR_THREE -> "4:3"
                                CropRatio.THREE_FOUR -> "3:4"
                                CropRatio.SIXTEEN_NINE -> "16:9"
                                CropRatio.NINE_SIXTEEN -> "9:16"
                            },
                            fontSize = 12.sp
                        )
                    }
                )
            }
        }
        // FlowRow y no Row: en una columna estrecha los cinco mandos no caben de una
        // tirada y un Row aprieta al ultimo hasta partirle el texto. Medido a 914x411 dp
        // antes de este cambio, "Cancel" se dibujaba como "Can" / "cel" en un boton de
        // 80x106 px (#245). Asi lo que se va a la linea siguiente es el boton entero.
        // Donde ya cabia no cambia nada: en vertical sigue siendo una sola linea.
        androidx.compose.foundation.layout.FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            verticalArrangement = Arrangement.Center,
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { onRotate(-1) }) {
                Icon(Icons.Filled.RotateLeft, stringResource(R.string.rotate_left), tint = Ui.icon)
            }
            IconButton(onClick = { onRotate(1) }) {
                Icon(Icons.Filled.RotateRight, stringResource(R.string.rotate_right), tint = Ui.icon)
            }
            IconButton(onClick = { onChange(GeometryModel()) }) {
                Icon(Icons.Filled.RestartAlt, stringResource(R.string.reset_geometry), tint = Ui.icon)
            }
            Button(onClick = onCommit) { Text(stringResource(R.string.ok)) }
            Spacer(Modifier.width(6.dp))
            OutlinedButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(stringResource(R.string.straighten), color = Ui.text, fontSize = 13.sp)
            Slider(
                value = geometry.straightenDeg,
                onValueChange = { onChange(geometry.copy(straightenDeg = it)) },
                valueRange = -45f..45f,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp)
                    .sliderSemantics(
                        stringResource(R.string.straighten),
                        app.revela.core.ParamFormat.signedDegrees(geometry.straightenDeg)
                    )
            )
            // El unico angulo de la app que no se podia leer (#328): el deslizador iba de -45
            // a 45 sin ensenar nada, asi que no habia forma de saber si la foto estaba torcida
            // dos grados o nueve, ni de volver a un valor conocido sin tirar el encuadre con
            // "Reiniciar geometria".
            Text(
                app.revela.core.ParamFormat.signedDegrees(geometry.straightenDeg),
                color = Ui.textDim,
                fontSize = 13.sp
            )
        }
    }
}

private fun centeredRatioRect(
    g: GeometryModel,
    ratio: Float,
    frameAspect: Float
): GeometryModel {
    val cx = (g.cropLeft + g.cropRight) / 2f
    val cy = (g.cropTop + g.cropBottom) / 2f
    val target = ratio / frameAspect
    var w: Float
    var h: Float
    if (target >= 1f) {
        w = 1f
        h = 1f / target
    } else {
        h = 1f
        w = target
    }
    val left = (cx - w / 2f).coerceIn(0f, 1f - w)
    val top = (cy - h / 2f).coerceIn(0f, 1f - h)
    return g.copy(cropLeft = left, cropTop = top, cropRight = left + w, cropBottom = top + h)
}

private enum class CropMode { NONE, RESIZE, MOVE, DRAW }

@Composable
fun CropOverlay(
    modifier: Modifier = Modifier,
    geometry: GeometryModel,
    frameAspect: Float,
    drawMode: Boolean,
    ratio: CropRatio,
    onGeometry: (GeometryModel) -> Unit
) {
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    val geometryRef = rememberUpdatedState(geometry)
    val onGeometryRef = rememberUpdatedState(onGeometry)
    val drawModeRef = rememberUpdatedState(drawMode)
    val ratioRef = rememberUpdatedState(ratio)
    var handle by remember { mutableStateOf<CropHandle?>(null) }
    var mode by remember { mutableStateOf(CropMode.NONE) }
    var moveOffset by remember { mutableStateOf(Offset.Zero) }
    var drawStart by remember { mutableStateOf(Offset.Zero) }
    val handlePx = with(LocalDensity.current) { 18.dp.toPx() }

    Box(
        modifier = modifier
            .onSizeChanged { viewport = it }
            .pointerInput(frameAspect) {
                if (viewport.width == 0 || viewport.height == 0) return@pointerInput
                detectDragGestures(
                    onDragStart = { pos ->
                        val g = geometryRef.value
                        val w = viewport.width.toFloat()
                        val h = viewport.height.toFloat()
                        if (drawModeRef.value) {
                            mode = CropMode.DRAW
                            drawStart = pos
                            handle = null
                        } else {
                            val h0 = hitHandle(pos, g, w, h, handlePx)
                            when {
                                h0 != null -> {
                                    handle = h0
                                    mode = CropMode.RESIZE
                                }
                                pos.x in g.cropLeft * w..g.cropRight * w &&
                                    pos.y in g.cropTop * h..g.cropBottom * h -> {
                                    mode = CropMode.MOVE
                                    moveOffset = Offset(
                                        pos.x - g.cropLeft * w,
                                        pos.y - g.cropTop * h
                                    )
                                }
                                else -> {
                                    mode = CropMode.DRAW
                                    drawStart = pos
                                }
                            }
                        }
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val g = geometryRef.value
                        val w = viewport.width.toFloat()
                        val h = viewport.height.toFloat()
                        val minSize = 0.08f
                        when (mode) {
                            CropMode.RESIZE -> {
                                val dx = change.position.x / w
                                val dy = change.position.y / h
                                val locked = ratioRef.value.pixelRatio(frameAspect)
                                val h0 = handle
                                val next = if (locked == null || h0 == null) {
                                    var l = g.cropLeft
                                    var t = g.cropTop
                                    var r = g.cropRight
                                    var b = g.cropBottom
                                    when (h0) {
                                        CropHandle.TOP_LEFT -> {
                                            l = dx.coerceIn(0f, r - minSize)
                                            t = dy.coerceIn(0f, b - minSize)
                                        }
                                        CropHandle.TOP_RIGHT -> {
                                            r = dx.coerceIn(l + minSize, 1f)
                                            t = dy.coerceIn(0f, b - minSize)
                                        }
                                        CropHandle.BOTTOM_LEFT -> {
                                            l = dx.coerceIn(0f, r - minSize)
                                            b = dy.coerceIn(t + minSize, 1f)
                                        }
                                        CropHandle.BOTTOM_RIGHT -> {
                                            r = dx.coerceIn(l + minSize, 1f)
                                            b = dy.coerceIn(t + minSize, 1f)
                                        }
                                        CropHandle.LEFT -> l = dx.coerceIn(0f, r - minSize)
                                        CropHandle.RIGHT -> r = dx.coerceIn(l + minSize, 1f)
                                        CropHandle.TOP -> t = dy.coerceIn(0f, b - minSize)
                                        CropHandle.BOTTOM -> b = dy.coerceIn(t + minSize, 1f)
                                        null -> {}
                                    }
                                    g.copy(cropLeft = l, cropTop = t, cropRight = r, cropBottom = b)
                                } else {
                                    CropRatioMath.resizeLocked(g, h0, dx, dy, locked, frameAspect, minSize)
                                }
                                onGeometryRef.value(next)
                            }

                            CropMode.MOVE -> {
                                val cw = g.cropRight - g.cropLeft
                                val ch = g.cropBottom - g.cropTop
                                val l = ((change.position.x - moveOffset.x) / w)
                                    .coerceIn(0f, 1f - cw)
                                val t = ((change.position.y - moveOffset.y) / h)
                                    .coerceIn(0f, 1f - ch)
                                onGeometryRef.value(
                                    g.copy(cropLeft = l, cropTop = t, cropRight = l + cw, cropBottom = t + ch)
                                )
                            }

                            CropMode.DRAW -> {
                                val p = change.position
                                val l = min(drawStart.x, p.x) / w
                                val r = max(drawStart.x, p.x) / w
                                val t = min(drawStart.y, p.y) / h
                                val b = max(drawStart.y, p.y) / h
                                if (r - l > minSize / 2f && b - t > minSize / 2f) {
                                    onGeometryRef.value(
                                        g.copy(
                                            cropLeft = l.coerceIn(0f, 1f),
                                            cropTop = t.coerceIn(0f, 1f),
                                            cropRight = r.coerceIn(0f, 1f),
                                            cropBottom = b.coerceIn(0f, 1f)
                                        )
                                    )
                                }
                            }

                            CropMode.NONE -> {}
                        }
                    },
                    onDragEnd = { mode = CropMode.NONE; handle = null },
                    onDragCancel = { mode = CropMode.NONE; handle = null }
                )
            }
    ) {
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            val g = geometryRef.value
            val l = g.cropLeft * w
            val t = g.cropTop * h
            val r = g.cropRight * w
            val b = g.cropBottom * h
            val dim = Color.Black.copy(alpha = 0.55f)
            drawRect(dim, Offset(0f, 0f), Size(w, t))
            drawRect(dim, Offset(0f, b), Size(w, h - b))
            drawRect(dim, Offset(0f, t), Size(l, b - t))
            drawRect(dim, Offset(r, t), Size(w - r, b - t))
            drawRect(
                Color.White,
                topLeft = Offset(l, t),
                size = Size(r - l, b - t),
                style = Stroke(width = 2f)
            )
            val cw = r - l
            val ch = b - t
            for (f in listOf(1f / 3f, 2f / 3f)) {
                drawLine(
                    Color.White.copy(alpha = 0.4f),
                    Offset(l + cw * f, t), Offset(l + cw * f, b), strokeWidth = 1.5f
                )
                drawLine(
                    Color.White.copy(alpha = 0.4f),
                    Offset(l, t + ch * f), Offset(r, t + ch * f), strokeWidth = 1.5f
                )
            }
            val cornerLen = 42f
            fun corner(hx: Float, hy: Float, sx: Float, sy: Float) {
                drawLine(
                    Color.White, Offset(hx, hy), Offset(hx + sx * cornerLen, hy),
                    strokeWidth = 5f, cap = StrokeCap.Round
                )
                drawLine(
                    Color.White, Offset(hx, hy), Offset(hx, hy + sy * cornerLen),
                    strokeWidth = 5f, cap = StrokeCap.Round
                )
            }
            corner(l, t, 1f, 1f)
            corner(r, t, -1f, 1f)
            corner(l, b, 1f, -1f)
            corner(r, b, -1f, -1f)
        }
    }
}

private fun hitHandle(
    pos: Offset,
    g: GeometryModel,
    w: Float,
    h: Float,
    radius: Float
): CropHandle? {
    val l = g.cropLeft * w
    val t = g.cropTop * h
    val r = g.cropRight * w
    val b = g.cropBottom * h
    fun near(x: Float, y: Float): Boolean = abs(pos.x - x) <= radius && abs(pos.y - y) <= radius
    return when {
        near(l, t) -> CropHandle.TOP_LEFT
        near(r, t) -> CropHandle.TOP_RIGHT
        near(l, b) -> CropHandle.BOTTOM_LEFT
        near(r, b) -> CropHandle.BOTTOM_RIGHT
        abs(pos.x - l) <= radius && pos.y in t..b -> CropHandle.LEFT
        abs(pos.x - r) <= radius && pos.y in t..b -> CropHandle.RIGHT
        abs(pos.y - t) <= radius && pos.x in l..r -> CropHandle.TOP
        abs(pos.y - b) <= radius && pos.x in l..r -> CropHandle.BOTTOM
        else -> null
    }
}

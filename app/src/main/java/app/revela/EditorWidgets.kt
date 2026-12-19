package app.revela

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.max

/** Controles sueltos reutilizables del editor (#17). */
/** Histograma de luminancia (48 tramos) dibujado como barras blancas translucidas. */
@Composable
fun HistogramView(bins: IntArray, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val max = (bins.maxOrNull() ?: 1).coerceAtLeast(1)
        val bw = size.width / bins.size
        bins.forEachIndexed { i, v ->
            val bh = (v.toFloat() / max) * size.height
            if (bh > 0f) {
                drawRect(
                    Color.White.copy(alpha = 0.55f),
                    topLeft = Offset(i * bw, size.height - bh),
                    size = Size(kotlin.math.max(bw - 1f, 1f), bh)
                )
            }
        }
    }
}

/** Deslizador de una zona tonal (-1..1) con etiqueta y valor legible. */
@Composable
fun TonalSlider(label: String, value: Float, onChange: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            Text(label, color = Ui.text, fontSize = 12.sp)
            Spacer(Modifier.weight(1f))
            Text(
                if (value >= 0f) "+${"%.1f".format(value)}" else "%.1f".format(value),
                color = Ui.textDim,
                fontSize = 12.sp
            )
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = -1f..1f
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
    onChange: (Float) -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            Text(label, color = Ui.text, fontSize = 12.sp)
            Spacer(Modifier.weight(1f))
            val pct = (value * 100).toInt()
            Text(
                if (range.start < 0f && pct > 0) "+$pct" else "$pct",
                color = Ui.textDim,
                fontSize = 12.sp
            )
        }
        Slider(value = value, onValueChange = onChange, valueRange = range)
    }
}

/** Colores disponibles para Texto y Marcos (ARGB como Long). */
internal val textColorChips = listOf(
    R.string.white to 0xFFFFFFFFL,
    R.string.black to 0xFF000000L,
    R.string.red to 0xFFFF0000L,
    R.string.yellow to 0xFFFFFF00L
)

/** Panel de intensidad 0..1 generico (HDR, grano, brillo, desenfoque y presets). */
@Composable
fun StrengthPanel(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    onReset: () -> Unit,
    onApply: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Ui.panel)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Text(stringResource(R.string.value_percent, label, (value * 100).toInt()), color = Ui.text, fontSize = 13.sp)
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = 0f..1f
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onReset) { Text(stringResource(R.string.reset)) }
            Button(onClick = onApply) { Text(stringResource(R.string.apply)) }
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

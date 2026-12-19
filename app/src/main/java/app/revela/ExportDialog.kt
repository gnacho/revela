package app.revela

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.revela.render.ExportOptions

/** Dialogo de exportacion: formato, calidad y compartir (#17). */
@Composable
fun ExportDialog(
    defaults: app.revela.core.AppSettings,
    onDismiss: () -> Unit,
    onExport: (ExportOptions, Boolean) -> Unit
) {
    var png by remember { mutableStateOf(defaults.exportPng) }
    var quality by remember { mutableIntStateOf(defaults.exportQuality) }
    var share by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.export_image)) },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !png, onClick = { png = false }, label = { Text(stringResource(R.string.format_jpeg)) })
                    FilterChip(selected = png, onClick = { png = true }, label = { Text(stringResource(R.string.format_png)) })
                }
                if (!png) {
                    Text(stringResource(R.string.quality, quality), fontSize = 13.sp)
                    Slider(
                        value = quality.toFloat(),
                        onValueChange = { quality = it.toInt() },
                        valueRange = 60f..100f
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = share, onCheckedChange = { share = it })
                    Text(stringResource(R.string.share_after_export), fontSize = 13.sp)
                }
                Text(
                    stringResource(R.string.export_save_hint),
                    fontSize = 12.sp,
                    color = Ui.textDim
                )
            }
        },
        confirmButton = {
            Button(onClick = { onExport(ExportOptions(png = png, quality = quality), share) }) {
                Text(stringResource(R.string.export))
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

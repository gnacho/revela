package app.revela

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.revela.render.ExportOptions

/** Etiqueta de un tope de exportacion: "Original" o los pixeles del lado mayor (#160). */
@Composable
fun exportSizeLabel(maxSide: Int): String =
    if (maxSide == app.revela.core.ExportSize.ORIGINAL) stringResource(R.string.size_original)
    else stringResource(R.string.size_px, maxSide)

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
    var maxSide by remember {
        mutableIntStateOf(app.revela.core.ExportSize.sanitise(defaults.exportMaxSide))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.export_image)) },
        text = {
            // El cuerpo va con scroll porque el dialogo no se encoge: en una ventana
            // baja se quedaba cortado sin aviso y sin gesto para llegar abajo. Medido
            // en pantalla partida (411x457 dp): "Share after export" salia partida por
            // la mitad de las letras y la linea de donde se guarda no salia. En
            // apaisado (914x411 dp) desaparecia ademas el tope "1080 px" entero, que
            // es una opcion, no un adorno (#251). Los botones quedan FUERA de esta
            // columna, en sus propias ranuras, asi que siguen a la vista a cualquier
            // alto.
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !png, onClick = { png = false }, label = { Text(stringResource(R.string.format_jpeg)) })
                    FilterChip(selected = png, onClick = { png = true }, label = { Text(stringResource(R.string.format_png)) })
                }
                if (!png) {
                    Text(stringResource(R.string.quality, quality), fontSize = 13.sp)
                    Slider(
                        value = quality.toFloat(),
                        onValueChange = { quality = it.toInt() },
                        valueRange = 60f..100f,
                        modifier = Modifier.sliderSemantics(
                            stringResource(R.string.param_quality), quality.toString()
                        )
                    )
                }
                Text(stringResource(R.string.export_size), fontSize = 13.sp)
                // FlowRow y no Row: los cuatro chips no caben de una tirada en un movil
                // normal y el ultimo se salia del dialogo sin que se viera (medido: "1080 px"
                // quedaba fuera de la pantalla de 1080 px de ancho).
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    app.revela.core.ExportSize.OPTIONS.forEach { opcion ->
                        FilterChip(
                            selected = maxSide == opcion,
                            onClick = { maxSide = opcion },
                            label = { Text(exportSizeLabel(opcion)) }
                        )
                    }
                }
                // La fila entera enciende la casilla (#332). Antes solo respondia el cuadrito,
                // que es mas pequeno de lo que un dedo tiene derecho a tocar, con la etiqueta
                // al lado haciendo de senuelo. Los chips del tamano de arriba ya se tocan
                // enteros, asi que dentro del mismo dialogo habia dos reglas distintas.
                //
                // La casilla deja de escuchar el toque (`onCheckedChange = null`). No es por
                // el doble conteo: medido en el emulador, el hijo consume el gesto y la fila
                // no lo recibe, asi que un toque encima alterna una sola vez igualmente. Es
                // porque si lo escuchara quedarian DOS nodos enfocables uno dentro de otro
                // (la fila de 714 px y el cuadrito de 126), y TalkBack leeria la casilla y el
                // texto como dos cosas en vez de un ajuste con su estado. Eso lo da
                // `Role.Checkbox` sobre la fila.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(
                            value = share,
                            onValueChange = { share = it },
                            role = androidx.compose.ui.semantics.Role.Checkbox
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = share, onCheckedChange = null)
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
            Button(onClick = { onExport(ExportOptions(png = png, quality = quality, maxSide = maxSide), share) }) {
                Text(stringResource(R.string.export))
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

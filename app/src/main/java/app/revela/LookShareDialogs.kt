package app.revela

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.revela.core.CustomStyle
import app.revela.core.LookCodec
import app.revela.core.OneShot
import app.revela.core.Qr

/**
 * Comparte un estilo: su texto, su QR y el boton de compartir del sistema (#68).
 *
 * El QR esta para pasarlo de un movil a otro teniendolos delante, que es cuando compartir
 * por la red es mas lio que ensenar una pantalla. Si el estilo es tan largo que no cabe en
 * un codigo legible, no se dibuja uno imposible: se dice y queda el texto.
 */
@Composable
fun ShareLookDialog(
    style: CustomStyle,
    onShareText: (String) -> Unit,
    onCopy: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val text = remember(style.id, style.editsJson) { LookCodec.encode(style) }
    val code = remember(text) { Qr.encode(text) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.share_style)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(stringResource(R.string.share_style_message, style.name))
                Spacer(Modifier.height(12.dp))
                if (code != null) {
                    QrImage(code)
                } else {
                    Text(
                        stringResource(R.string.look_too_long_for_qr),
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center
                    )
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.look_code)) },
                    textStyle = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { onCopy(text) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.copy_code)) }
            }
        },
        confirmButton = {
            Button(onClick = { onShareText(text) }) { Text(stringResource(R.string.share)) }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        }
    )
}

/**
 * Importa un estilo desde su texto (#68).
 *
 * El campo viene relleno con lo que haya en el portapapeles si parece un estilo: lo normal
 * es llegar aqui justo despues de copiar uno de un chat. Lo que no se lee se explica con
 * su motivo en vez de con un "error" a secas, y no entra media pila nunca.
 */
@Composable
fun ImportLookDialog(
    initial: String = "",
    nameTaken: (String) -> Boolean,
    onImport: (CustomStyle) -> Unit,
    onDismiss: () -> Unit,
    /** Abre el selector de fotos para leer un QR; null deja el dialogo como estaba. */
    onScan: (() -> Unit)? = null,
    /** La ultima lectura de una imagen, pendiente de recoger. */
    scanned: OneShot<String>? = null
) {
    var text by remember { mutableStateOf(initial) }
    // Lo leido entra en el campo en vez de importarse solo: lo que diga el codigo se ve
    // antes de aceptarlo, igual que cuando se pega a mano. Se recoge de su OneShot, que
    // lo suelta una sola vez: leer otra vez el mismo codigo vuelve a llegar aqui, y un
    // codigo ya recogido no reaparece al volver a abrir el dialogo (#207).
    LaunchedEffect(scanned) {
        scanned?.take()?.takeIf { it.isNotBlank() }?.let { text = it }
    }
    val result = remember(text) {
        if (text.isBlank()) null else LookCodec.decode(text)
    }
    val style = (result as? LookCodec.Result.Ok)?.style
    val problem = (result as? LookCodec.Result.Failed)?.problem
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.import_style)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.import_style_message))
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(stringResource(R.string.look_code)) },
                    isError = problem != null,
                    textStyle = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth()
                )
                if (onScan != null) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = onScan, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.look_scan_image))
                    }
                }
                Spacer(Modifier.height(8.dp))
                when {
                    problem != null -> Text(
                        stringResource(
                            when (problem) {
                                LookCodec.Problem.NOT_A_LOOK -> R.string.look_not_a_look
                                LookCodec.Problem.WRONG_VERSION -> R.string.look_wrong_version
                                LookCodec.Problem.CORRUPT -> R.string.look_corrupt
                                LookCodec.Problem.BAD_STACK -> R.string.look_bad_stack
                            }
                        ),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )

                    style != null -> Column {
                        Text(
                            stringResource(R.string.look_read_ok, style.name),
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (nameTaken(style.name)) {
                            // Dos estilos con el mismo nombre no se distinguen en la fila.
                            Text(
                                stringResource(R.string.look_name_taken),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { style?.let(onImport) },
                enabled = style != null && !nameTaken(style.name)
            ) { Text(stringResource(R.string.import_action)) }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

package app.revela

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.sp
import app.revela.core.LayerList
import app.revela.core.LayerRow

/**
 * Editor de capas: una fila por edicion aplicada, en el orden real de la pila.
 * Ojo = ocultar/mostrar sin perder los valores; toque en la fila = reabrir esa herramienta;
 * pincel = pintar donde se aplica esa capa; aspa = eliminar la capa.
 * Como Snapseed: "Ver modificaciones".
 */
@Composable
fun LayersSheet(
    rows: List<LayerRow>,
    canUndo: Boolean,
    canRedo: Boolean,
    canRevert: Boolean,
    canCopy: Boolean,
    canPaste: Boolean,
    onToggle: (LayerRow) -> Unit,
    onEdit: (LayerRow) -> Unit,
    onInsertAfter: (LayerRow) -> Unit,
    onMask: (LayerRow) -> Unit,
    onDelete: (LayerRow) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onRevert: () -> Unit,
    onCopy: () -> Unit,
    onPaste: (replace: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var showPaste by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        // Ancho casi completo (#485): con el ancho de dialogo de la plataforma, en un movil de
        // 1080 px los cuatro botones de 48dp dejaban tan poco a la etiqueta que "Grunge" o
        // "Tune image" se partian a media palabra. Los botones no se encogen: 48dp es el
        // minimo tactil.
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        title = { Text(stringResource(R.string.layers_title)) },
        text = {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TextButton(onClick = onUndo, enabled = canUndo) {
                        Text(stringResource(R.string.layers_undo))
                    }
                    TextButton(onClick = onRedo, enabled = canRedo) {
                        Text(stringResource(R.string.layers_redo))
                    }
                    TextButton(onClick = onRevert, enabled = canRevert) {
                        Text(stringResource(R.string.layers_revert), color = if (canRevert) Color(0xFFD32F2F) else Ui.textDim)
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TextButton(onClick = onCopy, enabled = canCopy) {
                        Text(stringResource(R.string.layers_copy))
                    }
                    if (canPaste) {
                        TextButton(onClick = { showPaste = true }) {
                            Text(stringResource(R.string.layers_paste))
                        }
                    }
                }
            if (rows.isEmpty()) {
                Text(stringResource(R.string.layers_empty), color = Ui.textDim)
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    itemsIndexed(rows) { index, row ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                // Lo de detras del punto de insercion, en gris (#474).
                                .alpha(if (row.pending) 0.4f else 1f)
                                .background(Ui.card, RoundedCornerShape(10.dp))
                                .clickable { onEdit(row) }
                                .padding(start = 12.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // El numeral se lee igual en cualquier idioma, pero TalkBack
                            // anunciaria un "1" suelto: la semantica dice de que es ese 1.
                            val position = stringResource(R.string.layer_number, index + 1)
                            Text(
                                text = "${index + 1}",
                                color = Ui.textDim,
                                fontSize = 12.sp,
                                modifier = Modifier
                                    .padding(end = 10.dp)
                                    .semantics { contentDescription = position }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = row.label,
                                    color = if (row.hidden) Ui.textDim else Ui.text,
                                    fontWeight = if (row.hidden) FontWeight.Normal else FontWeight.Medium,
                                    fontSize = 15.sp
                                )
                                // El parametro debajo y no al lado: al lado partia la fila en
                                // tres lineas contra los botones (#368).
                                if (row.detail.isNotEmpty()) {
                                    Text(text = row.detail, color = Ui.textDim, fontSize = 12.sp)
                                }
                            }
                            if (row.layerId != LayerList.GEOMETRY_ROW) {
                                IconButton(onClick = { onInsertAfter(row) }) {
                                    // En la fila del punto de insercion el boton lo cancela.
                                    Icon(
                                        if (row.insertionPoint) Icons.Outlined.Close else Icons.Outlined.Add,
                                        contentDescription = stringResource(
                                            if (row.insertionPoint) R.string.layer_insert_cancel
                                            else R.string.layer_insert_after
                                        ),
                                        tint = if (row.insertionPoint) Ui.accent else Ui.icon
                                    )
                                }
                            }
                            if (row.maskable) {
                                IconButton(onClick = { onMask(row) }) {
                                    Icon(
                                        Icons.Outlined.Brush,
                                        contentDescription = stringResource(
                                            if (row.masked) R.string.layer_mask_edit else R.string.layer_mask
                                        ),
                                        // Resaltado cuando la capa ya lleva mascara: de un vistazo
                                        // se ve cual esta acotada y cual se aplica entera.
                                        tint = if (row.masked) Ui.accent else Ui.icon
                                    )
                                }
                            }
                            if (row.hideable) {
                                IconButton(onClick = { onToggle(row) }) {
                                    Icon(
                                        imageVector = if (row.hidden) Icons.Outlined.VisibilityOff
                                        else Icons.Outlined.Visibility,
                                        contentDescription = stringResource(
                                            if (row.hidden) R.string.layer_show else R.string.layer_hide
                                        ),
                                        tint = Ui.icon
                                    )
                                }
                            }
                            IconButton(onClick = { onDelete(row) }) {
                                Icon(
                                    Icons.Outlined.Delete,
                                    contentDescription = stringResource(R.string.layer_delete),
                                    tint = Ui.icon
                                )
                            }
                        }
                    }
                }
            }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.done)) }
        }
    )

    if (showPaste) {
        PasteStackDialog(
            onInsert = { showPaste = false; onPaste(false) },
            onReplace = { showPaste = false; onPaste(true) },
            onDismiss = { showPaste = false }
        )
    }
}

/** Eleccion entre Insertar y Reemplazar al pegar una pila copiada (#409). */
@Composable
private fun PasteStackDialog(
    onInsert: () -> Unit,
    onReplace: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.layers_paste)) },
        text = { Text(stringResource(R.string.paste_message)) },
        confirmButton = {
            Row {
                TextButton(onClick = onInsert) { Text(stringResource(R.string.paste_insert)) }
                TextButton(onClick = onReplace) { Text(stringResource(R.string.paste_replace)) }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

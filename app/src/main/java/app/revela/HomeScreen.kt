package app.revela

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ViewList
import androidx.compose.material.icons.outlined.ViewModule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.revela.core.SessionEntry
import app.revela.render.SessionIndexStore
import app.revela.update.UpdateUiState
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

val SORT_OPTIONS = listOf(
    "recent" to R.string.sort_recent,
    "oldest" to R.string.sort_oldest,
    "name_az" to R.string.sort_name_az,
    "name_za" to R.string.sort_name_za
)

fun sortedEntries(
    entries: List<SessionEntry>,
    sortMode: String,
    locale: java.util.Locale = java.util.Locale.getDefault()
): List<SessionEntry> = when (sortMode) {
    "oldest" -> entries.sortedBy { it.lastOpenedAt }
    // Por lo que se lee en la tarjeta: desde #221 el nombre puede estar vacio y la
    // etiqueta ser la fecha, y ordenar por el campo crudo juntaria todas esas al principio.
    "name_az" -> entries.sortedWith(byCardName(locale))
    "name_za" -> entries.sortedWith(byCardName(locale).reversed())
    else -> entries.sortedByDescending { it.lastOpenedAt }
}

/**
 * Orden "por nombre" de lo que se lee en la tarjeta (#372).
 *
 * Una tarjeta sin nombre ensena su fecha, y comparar ese TEXTO ponia "12:26" antes que
 * "9:05" y el 1 de enero antes que diciembre. Las de fecha van delante, que es donde ya
 * caian (las cifras van antes que las letras), pero ordenadas por el instante. Las demas,
 * alfabetico sin mayusculas, como antes.
 */
private fun byCardName(locale: java.util.Locale): Comparator<SessionEntry> =
    compareBy<SessionEntry> { !it.isDateLabelled() }
        .thenBy { if (it.isDateLabelled()) it.labelDateAt else 0L }
        .thenBy { app.revela.core.SessionLabel.of(it, locale).lowercase() }

/** La tarjeta se llama por su fecha: la misma condicion que usa [app.revela.core.SessionLabel.of]. */
private fun SessionEntry.isDateLabelled(): Boolean = displayName.isBlank() && labelDateAt > 0

/** HOME: biblioteca de sesiones de edicion persistidas; tap reabre, + abre foto nueva. */
@Composable
fun HomeScreen(
    refreshTick: Int,
    appSettings: app.revela.core.AppSettings,
    onSettingsChange: (app.revela.core.AppSettings) -> Unit,
    onOpenPhoto: (Uri) -> Unit,
    onOpenSession: (SessionEntry) -> Unit,
    updateState: UpdateUiState,
    /** False en el sabor fdroid: la app no se actualiza sola y el menu no tiene nada que ofrecer. */
    updatesEnabled: Boolean,
    onCheckUpdates: () -> Unit,
    onShowUpdate: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    // Igual que en el editor: los textos vienen de LocalResources para seguir al idioma vivo.
    val resources = LocalResources.current
    // Idioma EFECTIVO de la pantalla, no el del telefono: el ajuste de idioma de la app
    // manda, y las fechas de las tarjetas tienen que seguirlo (#221).
    val locale = LocalConfiguration.current.locales[0]
    // Ancho de la ventana, para las columnas de la rejilla (#236) y el ancho de fila de la
    // lista (#239). Se mide el contenedor y no la Configuration porque es lo que de verdad
    // ocupa la app en multiventana.
    val windowWidthDp = with(LocalDensity.current) {
        LocalWindowInfo.current.containerSize.width.toDp()
    }.value
    val gridWidthDp = windowWidthDp.toInt()
    val scope = rememberCoroutineScope()
    var entries by remember { mutableStateOf<List<SessionEntry>>(emptyList()) }
    var thumbs by remember { mutableStateOf<Map<String, ImageBitmap>>(emptyMap()) }
    var lookIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var filter by remember { mutableStateOf("all") }
    var confirmDelete by remember { mutableStateOf<SessionEntry?>(null) }
    var sortMenuOpen by remember { mutableStateOf(false) }
    var updateMenuOpen by remember { mutableStateOf(false) }

    fun reload() {
        SessionIndexStore.migrateLegacy(context.filesDir)
        val list = sortedEntries(SessionIndexStore.list(context.filesDir), appSettings.sortMode, locale)
        entries = list
        scope.launch(Dispatchers.Default) {
            val map = mutableMapOf<String, ImageBitmap>()
            for (e in list) {
                if (e.thumbPath.isEmpty()) continue
                val f = File(context.filesDir, e.thumbPath)
                if (!f.exists()) continue
                runCatching {
                    BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap()?.let { map[e.id] = it }
                }
            }
            thumbs = map
            lookIds = list.filter { SessionIndexStore.hasLook(context.filesDir, it.id) }
                .map { it.id }.toSet()
        }
    }

    // Tocar "Con nota" relee el indice: una nota puede haberse guardado en otra pantalla
    LaunchedEffect(refreshTick, appSettings.sortMode, filter) { reload() }

    val pickerLauncher = rememberLauncherForActivityResult(
        OpenImageDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            // GetContent no concede permiso persistente: el de escritura se pide solo al borrar
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            onOpenPhoto(uri)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Ui.bg)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                stringResource(R.string.app_name),
                color = Ui.text,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.weight(1f))
            // Ordenacion
            Box {
                IconButton(onClick = { sortMenuOpen = true }) {
                    Icon(Icons.Outlined.Sort, stringResource(R.string.sort_photos), tint = Ui.icon)
                }
                DropdownMenu(expanded = sortMenuOpen, onDismissRequest = { sortMenuOpen = false }) {
                    SORT_OPTIONS.forEach { (id, label) ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    stringResource(label),
                                    color = if (appSettings.sortMode == id) Ui.accent else Ui.text,
                                    fontWeight = if (appSettings.sortMode == id) FontWeight.SemiBold else FontWeight.Normal
                                )
                            },
                            onClick = {
                                sortMenuOpen = false
                                onSettingsChange(appSettings.copy(sortMode = id))
                            }
                        )
                    }
                }
            }
            // Vista rejilla / lista
            IconButton(onClick = {
                onSettingsChange(
                    appSettings.copy(viewMode = if (appSettings.viewMode == "grid") "list" else "grid")
                )
            }) {
                Icon(
                    if (appSettings.viewMode == "grid") Icons.Outlined.ViewList else Icons.Outlined.ViewModule,
                    stringResource(R.string.toggle_view),
                    tint = Ui.icon
                )
            }
            IconButton(onClick = {
                pickerLauncher.launch("image/*")
            }) {
                Icon(Icons.Filled.AddPhotoAlternate, stringResource(R.string.open_photo), tint = Ui.icon)
            }
            Box {
                IconButton(onClick = { updateMenuOpen = true }) {
                    Icon(Icons.Outlined.MoreVert, stringResource(R.string.menu), tint = Ui.icon)
                }
                DropdownMenu(expanded = updateMenuOpen, onDismissRequest = { updateMenuOpen = false }) {
                    // Los ajustes tambien se abren desde aqui, no solo desde el editor. Es donde
                    // esta la copia de seguridad, y restaurar una es justo lo que haces nada mas
                    // instalar, cuando todavia no has abierto ninguna foto.
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.settings), color = Ui.text, fontSize = 14.sp) },
                        onClick = {
                            updateMenuOpen = false
                            onOpenSettings()
                        },
                        leadingIcon = { Icon(Icons.Outlined.Settings, null, tint = Ui.icon) }
                    )
                    // "Buscar actualizaciones": pregunta a GitHub si no hay nada conocido y
                    // reabre el aviso cuando ya se sabe que hay una versión nueva. El sabor
                    // fdroid no se actualiza solo, asi que alli esta fila no existe.
                    if (updatesEnabled) DropdownMenuItem(
                        text = {
                            Column {
                                Text(
                                    stringResource(R.string.update_check),
                                    color = Ui.text,
                                    fontSize = 14.sp
                                )
                                val release = updateState.update?.latest
                                val ready = updateState.ready
                                val subtitle = when {
                                    updateState.checking -> stringResource(R.string.update_checking)
                                    ready != null -> stringResource(R.string.update_ready, ready)
                                    release != null -> stringResource(R.string.update_available_row, release.version)
                                    else -> null
                                }
                                if (subtitle != null) {
                                    Text(
                                        subtitle,
                                        color = Ui.textDim,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        },
                        enabled = !updateState.checking,
                        onClick = {
                            updateMenuOpen = false
                            if (updateState.update != null) onShowUpdate() else onCheckUpdates()
                        },
                        leadingIcon = {
                            Icon(Icons.Outlined.FileDownload, null, tint = Ui.icon)
                        }
                    )
                }
            }
        }

        val visible = when (filter) {
            "looks" -> entries.filter { it.id in lookIds }
            "notes" -> entries.filter { it.note.isNotBlank() }
            else -> entries
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = filter == "all",
                onClick = { filter = "all" },
                label = { Text(stringResource(R.string.filter_all), fontSize = 12.sp) }
            )
            FilterChip(
                selected = filter == "looks",
                onClick = { filter = "looks" },
                label = { Text(stringResource(R.string.filter_looks), fontSize = 12.sp) }
            )
            FilterChip(
                selected = filter == "notes",
                onClick = { filter = "notes" },
                label = { Text(stringResource(R.string.filter_notes), fontSize = 12.sp) }
            )
        }

        if (visible.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    stringResource(if (entries.isEmpty()) R.string.empty_library else R.string.filter_empty),
                    color = Ui.textDim,
                    fontSize = 15.sp,
                    lineHeight = 22.sp
                )
            }
        } else if (appSettings.viewMode == "list") {
            // La fila se acota y la lista centra lo que sobra (#239): a lo ancho de una
            // ventana de tableta, el boton de borrar acababa a dos mil pixeles del nombre.
            // Un telefono no llega al tope y se queda igual que estaba.
            val rowWidth = app.revela.core.LibraryList.rowWidthDp(windowWidthDp).dp
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                items(visible, key = { it.id }) { entry ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .width(rowWidth)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Ui.card)
                            .clickable { onOpenSession(entry) }
                            .padding(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Ui.panel)
                        ) {
                            val thumb = thumbs[entry.id]
                            if (thumb != null) {
                                Image(
                                    bitmap = thumb,
                                    contentDescription = app.revela.core.SessionLabel.of(entry, locale),
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Icon(
                                    Icons.Filled.Image,
                                    contentDescription = stringResource(R.string.no_preview),
                                    tint = Ui.icon,
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .size(28.dp)
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                app.revela.core.SessionLabel.of(entry, locale),
                                color = Ui.text,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                relativeTime(resources, entry.lastOpenedAt),
                                color = Ui.textDim,
                                fontSize = 12.sp
                            )
                            if (entry.note.isNotBlank()) {
                                Text(
                                    entry.note,
                                    color = Ui.accentText,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(onClick = { confirmDelete = entry }) {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = stringResource(R.string.delete_session),
                                tint = Ui.textDim,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        } else {
            LazyVerticalGrid(
                // Las columnas salen del ancho de la ventana (#236): tres fijas daban
                // tarjetas de un tercio de pantalla en una tableta. Se mide el contenedor
                // y no la Configuration porque es lo que de verdad ocupa la app en
                // multiventana. Un telefono se queda en las tres de siempre.
                columns = GridCells.Fixed(app.revela.core.LibraryGrid.columns(gridWidthDp)),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(visible, key = { it.id }) { entry ->
                    Column {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Ui.card)
                                .clickable { onOpenSession(entry) }
                        ) {
                            val thumb = thumbs[entry.id]
                            if (thumb != null) {
                                Image(
                                    bitmap = thumb,
                                    contentDescription = app.revela.core.SessionLabel.of(entry, locale),
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                Icon(
                                    Icons.Filled.Image,
                                    contentDescription = stringResource(R.string.no_preview),
                                    tint = Ui.icon,
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .size(36.dp)
                                )
                            }
                            // El circulo negro se queda en 30 dp, que es lo que se ve, pero el
                            // boton vuelve a los 48 dp que Android pide para algo que se toca:
                            // el `.size(30.dp)` se los quitaba, porque es el modifier el que
                            // manda sobre el minimo de IconButton (#359). El dibujo va dentro,
                            // asi que crece el blanco y no la mancha.
                            IconButton(
                                onClick = { confirmDelete = entry },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .size(48.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .background(Color(0x66000000), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = stringResource(R.string.delete_session),
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            app.revela.core.SessionLabel.of(entry, locale),
                            color = Ui.text,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                        Text(
                            relativeTime(resources, entry.lastOpenedAt),
                            color = Ui.textDim,
                            fontSize = 10.sp,
                            maxLines = 1
                        )
                        if (entry.note.isNotBlank()) {
                            Text(
                                entry.note,
                                color = Ui.accentText,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }

    confirmDelete?.let { entry ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text(stringResource(R.string.delete_edit), color = Ui.text) },
            text = {
                Text(
                    stringResource(R.string.delete_session_message, app.revela.core.SessionLabel.of(entry, locale)),
                    color = Ui.textDim
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    SessionIndexStore.delete(context.filesDir, entry.id)
                    confirmDelete = null
                    reload()
                }) { Text(stringResource(R.string.delete), color = Color(0xFFD32F2F)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text(stringResource(R.string.cancel), color = Ui.text) }
            }
        )
    }
}

internal fun relativeTime(resources: android.content.res.Resources, thenMs: Long): String {
    val diff = System.currentTimeMillis() - thenMs
    if (diff < 60_000) return resources.getString(R.string.relative_now)
    if (diff < 3_600_000) return resources.getString(R.string.relative_minutes, diff / 60_000)
    if (diff < 86_400_000) return resources.getString(R.string.relative_hours, diff / 3_600_000)
    if (diff < 7L * 86_400_000) return resources.getString(R.string.relative_days, diff / 86_400_000)
    val days = diff / 86_400_000
    return resources.getString(R.string.relative_days, days)
}

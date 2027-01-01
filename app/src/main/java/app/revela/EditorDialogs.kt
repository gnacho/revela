package app.revela

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material3.Icon
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.Role
import androidx.exifinterface.media.ExifInterface
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.revela.core.AppSettings
import app.revela.core.BackupArchive
import app.revela.core.SettingsStore
import app.revela.core.CustomStyle
import app.revela.core.CustomStylesCodec

/**
 * Dialogos del editor que no dependen del estado de la pila de ediciones: preferencias,
 * confirmaciones y gestion de estilos guardados.
 *
 * Separados de MainActivity porque se comunican solo por parametros y callbacks (#17).
 */

/** Preferencias de la app: formato y calidad por defecto, tema, idioma y copia de seguridad. */
@Composable
fun SettingsDialog(
    settings: AppSettings,
    onSave: (AppSettings, systemDark: Boolean) -> Unit,
    onDismiss: () -> Unit,
    onImported: () -> Unit = {},
) {
    var cfgPng by remember { mutableStateOf(settings.exportPng) }
    var cfgQuality by remember { mutableIntStateOf(settings.exportQuality) }
    var cfgMaxSide by remember {
        mutableIntStateOf(app.revela.core.ExportSize.sanitise(settings.exportMaxSide))
    }
    var cfgLang by remember { mutableStateOf(settings.language) }
    var cfgTheme by remember { mutableStateOf(settings.theme) }
    val systemDark = isSystemInDarkTheme()

    val context = LocalContext.current
    val res = LocalResources.current
    val scope = rememberCoroutineScope()
    var backupMessage by remember { mutableStateOf("") }
    var imported by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    val exportBackup = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            backupMessage = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri).use { out ->
                        requireNotNull(out) { "no output stream" }
                        BackupArchive.export(
                            dir = context.filesDir,
                            out = out,
                            appVersion = BuildConfig.VERSION_NAME,
                        )
                    }
                }.fold(
                    {
                        res.getString(
                            R.string.backup_exported,
                            res.getQuantityString(R.plurals.backup_n_sessions, it.sessions, it.sessions),
                            res.getQuantityString(R.plurals.backup_n_looks, it.looks, it.looks),
                        )
                    },
                    { res.getString(R.string.backup_export_failed) },
                )
            }
            busy = false
        }
    }

    val importBackup = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri).use { input ->
                        requireNotNull(input) { "no input stream" }
                        BackupArchive.import(context.filesDir, input)
                    }
                }.getOrNull()
            }
            backupMessage = when (outcome) {
                is BackupArchive.ImportResult.Imported -> {
                    // Sesiones de la copia que no cabian (#503): se dice siempre, tambien cuando
                    // no ha entrado nada, porque "no hay nada nuevo" seria mentira.
                    val fuera = if (outcome.leftOutSessions > 0) res.getQuantityString(
                        R.plurals.backup_sessions_left_out,
                        outcome.leftOutSessions,
                        outcome.leftOutSessions,
                        BackupArchive.SESSION_LIMIT,
                    ) else null
                    val base = if (outcome.added.isEmpty) {
                        if (fuera != null) null else res.getString(R.string.backup_import_nothing_new)
                    } else {
                        imported = true
                        // La copia trae sus propios ajustes y acaban de pisar el fichero. Si los
                        // campos de arriba siguieran mostrando los de antes, darle a Guardar
                        // desharia parte de lo que el usuario acaba de restaurar.
                        val restored = SettingsStore.load(context.filesDir)
                        cfgPng = restored.exportPng
                        cfgQuality = restored.exportQuality
                        cfgLang = restored.language
                        cfgTheme = restored.theme
                        // El aviso nombra lo que ha vuelto y nada mas (#342). Quien decide
                        // que ha vuelto es `Contents.parts`, en core, que si tiene test;
                        // aqui solo se traduce cada pieza y se enlazan.
                        val piezas = outcome.added.parts.map { pieza ->
                            when (pieza) {
                                BackupArchive.Part.SESSIONS -> res.getQuantityString(
                                    R.plurals.backup_n_sessions,
                                    outcome.added.sessions,
                                    outcome.added.sessions,
                                )
                                BackupArchive.Part.LOOKS -> res.getQuantityString(
                                    R.plurals.backup_n_looks,
                                    outcome.added.looks,
                                    outcome.added.looks,
                                )
                                BackupArchive.Part.SETTINGS ->
                                    res.getString(R.string.backup_part_settings)
                                BackupArchive.Part.FAVOURITES ->
                                    res.getString(R.string.backup_part_favourites)
                                BackupArchive.Part.HIDDEN_LAYERS ->
                                    res.getString(R.string.backup_part_hidden_layers)
                            }
                        }
                        // `ListFormatter` pone la "y" (o la "and") donde toca en cada idioma,
                        // que es justo lo que no se puede escribir a mano en una cadena.
                        val lista = android.icu.text.ListFormatter
                            .getInstance(res.configuration.locales[0])
                            .format(piezas)
                        res.getString(R.string.backup_imported, lista)
                    }
                    listOfNotNull(base, fuera).joinToString(" ")
                }
                is BackupArchive.ImportResult.TooNew -> res.getString(R.string.backup_too_new)
                BackupArchive.ImportResult.TooBig -> res.getString(R.string.backup_too_big)
                BackupArchive.ImportResult.NotABackup, null ->
                    res.getString(R.string.backup_not_a_backup)
            }
            busy = false
        }
    }

    AlertDialog(
        onDismissRequest = { if (imported) onImported() else onDismiss() },
        title = { Text(stringResource(R.string.settings)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.default_export), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !cfgPng, onClick = { cfgPng = false }, label = { Text(stringResource(R.string.format_jpeg)) })
                    FilterChip(selected = cfgPng, onClick = { cfgPng = true }, label = { Text(stringResource(R.string.format_png)) })
                }
                if (!cfgPng) {
                    Text(stringResource(R.string.quality, cfgQuality), fontSize = 13.sp)
                    Slider(
                        value = cfgQuality.toFloat(),
                        onValueChange = { cfgQuality = it.toInt() },
                        valueRange = 60f..100f,
                        modifier = Modifier.sliderSemantics(
                            stringResource(R.string.param_quality), cfgQuality.toString()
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
                            selected = cfgMaxSide == opcion,
                            onClick = { cfgMaxSide = opcion },
                            label = { Text(exportSizeLabel(opcion)) }
                        )
                    }
                }
                Text(
                    stringResource(R.string.export_saved_hint),
                    fontSize = 12.sp,
                    color = Ui.textDim
                )
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.theme), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = cfgTheme == "system",
                        onClick = { cfgTheme = "system" },
                        label = { Text(stringResource(R.string.system)) }
                    )
                    FilterChip(
                        selected = cfgTheme == "light",
                        onClick = { cfgTheme = "light" },
                        label = { Text(stringResource(R.string.theme_light)) }
                    )
                    FilterChip(
                        selected = cfgTheme == "dark",
                        onClick = { cfgTheme = "dark" },
                        label = { Text(stringResource(R.string.theme_dark)) }
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.language), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                // Dieciseis idiomas no caben en una fila (#499): van en varias lineas, cada uno
                // con su nombre en su idioma.
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = cfgLang == "system",
                        onClick = { cfgLang = "system" },
                        label = { Text(stringResource(R.string.system)) }
                    )
                    app.revela.core.AppLanguages.all.forEach { (tag, name) ->
                        FilterChip(
                            selected = cfgLang == tag,
                            onClick = { cfgLang = tag },
                            label = { Text(name) }
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.backup), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text(stringResource(R.string.backup_hint), fontSize = 12.sp, color = Ui.textDim)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        enabled = !busy,
                        onClick = { exportBackup.launch(defaultBackupName()) },
                    ) { Text(stringResource(R.string.backup_export)) }
                    OutlinedButton(
                        enabled = !busy,
                        onClick = { importBackup.launch(BACKUP_MIME_TYPES) },
                    ) { Text(stringResource(R.string.backup_import)) }
                }
                if (backupMessage.isNotEmpty()) {
                    Text(backupMessage, fontSize = 12.sp)
                }
                if (imported) {
                    Text(
                        stringResource(R.string.backup_import_restart),
                        fontSize = 12.sp,
                        color = Ui.textDim,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !busy,
                onClick = {
                    onSave(
                        settings.copy(
                            exportPng = cfgPng, exportQuality = cfgQuality,
                            exportMaxSide = cfgMaxSide,
                            language = cfgLang, theme = cfgTheme
                        ),
                        systemDark
                    )
                    if (imported) onImported()
                },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            OutlinedButton(
                enabled = !busy,
                onClick = { if (imported) onImported() else onDismiss() },
            ) { Text(stringResource(R.string.cancel)) }
        }
    )
}

/**
 * Lo que se ofrece al elegir fichero. "application/zip" basta en la mayoria de proveedores, pero
 * bastantes gestores de archivos marcan los zip como octet-stream, y entonces el fichero que el
 * usuario acaba de exportar le saldria en gris.
 */
private val BACKUP_MIME_TYPES = arrayOf("application/zip", "application/octet-stream")

/** Nombre sugerido: con la fecha delante se ordenan solos en la carpeta de destino. */
private fun defaultBackupName(today: LocalDate = LocalDate.now()): String =
    "revela-${today.format(DateTimeFormatter.ofPattern("yyyy-MM-dd"))}.zip"

/** Confirmacion de descartar todas las ediciones. */
@Composable
fun RevertAllDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.revert_all)) },
        text = { Text(stringResource(R.string.revert_all_message)) },
        confirmButton = {
            Button(onClick = onConfirm) { Text(stringResource(R.string.revert)) }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

/** Confirmacion de borrar la foto original del dispositivo. */
@Composable
fun DeleteOriginalDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.delete_original)) },
        text = { Text(stringResource(R.string.delete_original_message)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.delete), color = Color(0xFFD32F2F))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

/** Version, licencia y direccion del proyecto. */
@Composable
fun AboutDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.app_name)) },
        text = {
            Column {
                Text(stringResource(R.string.about_description), fontSize = 14.sp)
                Spacer(Modifier.height(10.dp))
                Text(stringResource(R.string.version_label, BuildConfig.VERSION_NAME), fontSize = 13.sp, color = Ui.textDim)
                Text(stringResource(R.string.license_label), fontSize = 13.sp, color = Ui.textDim)
                Text(stringResource(R.string.project_url), fontSize = 13.sp, color = Ui.textDim)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        }
    )
}

/** Confirmacion de borrar un estilo guardado. */
@Composable
fun DeleteStyleDialog(style: CustomStyle, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.delete_style)) },
        text = { Text(stringResource(R.string.delete_style_message, style.name)) },
        confirmButton = {
            Button(onClick = onConfirm) { Text(stringResource(R.string.delete)) }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

/**
 * Renombrar y reordenar un estilo guardado.
 *
 * El nombre en edicion vive aqui, ligado al id del estilo: reabrir el dialogo con otro
 * estilo lo reinicia en vez de arrastrar el del anterior.
 */
@Composable
fun ManageStyleDialog(
    style: CustomStyle,
    styles: List<CustomStyle>,
    onMove: (Int) -> Unit,
    onRename: (String) -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember(style.id) { mutableStateOf(style.name) }
    val idx = styles.indexOfFirst { it.id == style.id }
    val taken = CustomStylesCodec.nameTaken(styles, name, style.id)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.manage_style)) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.style_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onMove(-1) },
                        enabled = idx > 0
                    ) { Text(stringResource(R.string.move_left)) }
                    OutlinedButton(
                        onClick = { onMove(1) },
                        enabled = idx in 0 until styles.lastIndex
                    ) { Text(stringResource(R.string.move_right)) }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onShare,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.share_style)) }
            }
        },
        confirmButton = {
            Button(
                onClick = { onRename(name) },
                enabled = name.isNotBlank() && !taken
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

/** Guardar la pila actual como estilo propio, pidiendo un nombre. */
@Composable
fun StyleNameDialog(
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
    // Si la foto lleva curado, pincel, selectivo o pose, que no se guardan en un estilo
    // (#192). Se dice ANTES de guardar y solo cuando hay algo que decir: el estilo sale sin
    // esas capas, y enterarse al aplicarlo a otra foto es tarde.
    positionBound: Boolean = false
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.save_style)) },
        text = {
            Column {
                Text(stringResource(R.string.save_style_message))
                if (positionBound) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.save_style_position_bound),
                        fontSize = 13.sp,
                        color = Ui.textDim
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.name)) },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name.trim()) },
                enabled = name.isNotBlank()
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

/**
 * Dimensiones y EXIF basico de la foto original.
 *
 * La lectura es de disco, asi que va en IO y se ensena "Leyendo..." mientras tanto.
 */
@Composable
fun ImageDetailsDialog(uri: Uri?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    var details by remember { mutableStateOf(resources.getString(R.string.reading)) }
    LaunchedEffect(uri) {
        details = if (uri == null) {
            resources.getString(R.string.no_image_open)
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    val resolver = context.contentResolver
                    val sb = StringBuilder()
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                    if (bounds.outWidth > 0) {
                        sb.append(resources.getString(R.string.dimensions, bounds.outWidth, bounds.outHeight))
                    }
                    resolver.openInputStream(uri)?.use { input ->
                        val exif = ExifInterface(input)
                        fun linea(label: String, valor: String?) {
                            if (!valor.isNullOrBlank()) sb.append("$label: $valor\n")
                        }
                        fun crudo(t: String): String? = exif.getAttribute(t)
                        // Los racionales de EXIF ("85/1") y los segundos decimales (0.004)
                        // se ensenan como los dice una camara (#167).
                        linea(
                            resources.getString(R.string.exif_capture_date),
                            app.revela.core.ExifFormat.date(crudo(ExifInterface.TAG_DATETIME_ORIGINAL))
                        )
                        linea(resources.getString(R.string.exif_camera), crudo(ExifInterface.TAG_MAKE))
                        linea(resources.getString(R.string.exif_model), crudo(ExifInterface.TAG_MODEL))
                        linea(
                            resources.getString(R.string.exif_aperture),
                            app.revela.core.ExifFormat.aperture(crudo(ExifInterface.TAG_F_NUMBER))
                        )
                        linea(
                            resources.getString(R.string.exif_exposure),
                            app.revela.core.ExifFormat.exposure(crudo(ExifInterface.TAG_EXPOSURE_TIME))
                        )
                        linea(
                            resources.getString(R.string.exif_iso),
                            crudo(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)
                        )
                        linea(
                            resources.getString(R.string.exif_focal),
                            app.revela.core.ExifFormat.focal(crudo(ExifInterface.TAG_FOCAL_LENGTH))
                        )
                        // Coordenadas en grados y nada mas: la geocodificacion inversa pide
                        // red, y el sabor de F-Droid no la tiene.
                        //
                        // Esta linea no sale con las fotos que llegan por MediaStore, y es a
                        // proposito: desde Android 10 el proveedor REDACTA los tags de GPS
                        // salvo que la app declare ACCESS_MEDIA_LOCATION y pida el original
                        // con `MediaStore.setRequireOriginal`. Revela no declara ni un
                        // permiso, y no va a pedir uno de ubicacion para rellenar un renglon
                        // de un dialogo informativo. Con un URI sin redactar (un fichero
                        // abierto por SAF que no pase por MediaStore) si aparece.
                        val coords = FloatArray(2)
                        if (exif.getLatLong(coords)) {
                            linea(
                                resources.getString(R.string.exif_location),
                                app.revela.core.ExifFormat.latLong(
                                    coords[0].toDouble(),
                                    coords[1].toDouble()
                                )
                            )
                        }
                    }
                    // Nombre y peso salen del proveedor, no del EXIF.
                    resolver.query(uri, null, null, null, null)?.use { c ->
                        if (c.moveToFirst()) {
                            val iName = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                            if (iName >= 0 && !c.isNull(iName)) {
                                // El selector de fotos devuelve el id de la fila con la
                                // extension pegada ("1083.png"), que no es el nombre de
                                // nada. Antes que inventarse uno, no se ensena linea (#210).
                                app.revela.core.SessionIndexCodec
                                    .realFileName(c.getString(iName), uri.toString())
                                    ?.let { sb.append(resources.getString(R.string.exif_file) + ": " + it + "\n") }
                            }
                            val iSize = c.getColumnIndex(android.provider.OpenableColumns.SIZE)
                            if (iSize >= 0 && !c.isNull(iSize)) {
                                app.revela.core.ExifFormat.fileSize(c.getLong(iSize))?.let {
                                    sb.append(resources.getString(R.string.exif_size) + ": " + it + "\n")
                                }
                            }
                        }
                    }
                    if (sb.isEmpty()) resources.getString(R.string.no_metadata) else sb.toString().trim()
                }.getOrDefault(resources.getString(R.string.metadata_error))
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.image_details)) },
        text = { Text(details) },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        }
    )
}

/** Elegir que herramientas salen en la barra de favoritos. */
@Composable
fun FavoritesEditorDialog(
    favorites: List<String>,
    onToggle: (String) -> Unit,
    onDismiss: () -> Unit,
    showDevelop: Boolean = true
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.toolbar)) },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 4.dp)
            ) {
                Text(
                    stringResource(R.string.favorites_editor_hint),
                    fontSize = 13.sp,
                    color = Ui.textDim
                )
                Spacer(Modifier.height(8.dp))
                toolCatalog(showDevelop).forEach { (tool, icon, label) ->
                    val labelText = stringResource(label)
                    val fav = tool.id in favorites
                    // `toggleable` con `Role.Checkbox`, no `clickable` (#343): el cuadrito de la
                    // derecha es un icono pintado, asi que sin el rol la fila era un boton con el
                    // nombre de una herramienta y nada que dijera si esa herramienta esta en la
                    // barra. Medido: 20 filas a la vista, cero marcables. Los dos iconos pasan a
                    // ser decorativos; el estado lo lleva ya la propia fila.
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(
                                value = fav,
                                onValueChange = { onToggle(tool.id) },
                                role = Role.Checkbox
                            )
                            .padding(vertical = 6.dp)
                    ) {
                        Icon(
                            icon, contentDescription = null,
                            tint = if (fav) Ui.accent else Ui.icon,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            labelText,
                            fontSize = 14.sp,
                            color = if (fav) Ui.text else Ui.textDim,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            if (fav) Icons.Filled.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                            contentDescription = null,
                            tint = if (fav) Ui.accent else Ui.icon,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.done)) }
        }
    )
}

/** Nota libre asociada a la foto. */
@Composable
fun NoteDialog(initial: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.note_title)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text(stringResource(R.string.note_hint)) },
                modifier = Modifier.fillMaxWidth(),
                minLines = 3
            )
        },
        confirmButton = {
            Button(onClick = { onSave(text.trim()) }) { Text(stringResource(R.string.note_save)) }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    )
}

/** Consejo de uso de la herramienta activa. */
@Composable
fun TipDialog(tip: String, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.tool_tip)) },
        text = { Text(tip) },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.done)) }
        }
    )
}

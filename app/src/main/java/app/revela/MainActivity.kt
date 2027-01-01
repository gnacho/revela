package app.revela

import android.content.Intent
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.viewModels
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.RotateLeft
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Vignette
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.Details
import androidx.compose.material.icons.filled.Grain
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.TextButton
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.revela.core.ControlPoint
import app.revela.core.CropRatio
import app.revela.core.Edit
import app.revela.core.EditStack
import app.revela.core.GeometryModel
import app.revela.core.Look
import app.revela.core.Tool
import app.revela.core.PortraitMath
import app.revela.render.BaseImage
import app.revela.core.EffectiveAdjustments
import app.revela.core.ToolCompare
import app.revela.core.ParamSwipe
import app.revela.core.ToolParams
import app.revela.core.DngRaw
import app.revela.core.DevelopBaseSelector
import app.revela.core.SessionAutoDevelop
import app.revela.core.DevelopBaseChoice
import app.revela.core.HiddenLayers
import app.revela.core.LayerList
import app.revela.core.StackClipboard
import app.revela.render.ExportProcessor
import app.revela.render.DevelopBase
import app.revela.render.RawPreview
import app.revela.core.withFace
import app.revela.render.FaceFinder
import app.revela.render.PreviewRender
import app.revela.render.SessionIndexStore
import app.revela.render.SessionStore
import app.revela.core.AutoLevels
import app.revela.core.CustomStyle
import app.revela.core.CustomStylesCodec
import app.revela.core.WelcomeStore
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.revela.update.InstallPermissionDialog
import app.revela.update.UpdateDialog
import app.revela.update.UpdateMessage
import app.revela.update.UpdateViewModel
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.filled.Brush
import androidx.activity.enableEdgeToEdge
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.Details
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material.icons.outlined.Vignette
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.ui.graphics.asAndroidBitmap
import java.io.ByteArrayOutputStream

/**
 * Nombre de fichero que publica el proveedor de contenido, o null si no lo da.
 *
 * Hace falta porque un URI de MediaStore termina en el id numerico de la fila: sin esta
 * consulta la biblioteca acaba llena de entradas tituladas "267".
 */
/**
 * Cuando se hizo la foto, en milisegundos, o null si el proveedor no lo dice.
 *
 * El selector de fotos no da el nombre del fichero, pero si esta columna, asi que es lo
 * unico con lo que se puede etiquetar una foto abierta por ahi sin pedir permisos.
 */
fun queryDateTaken(context: Context, uri: Uri): Long? = runCatching {
    context.contentResolver.query(
        uri,
        arrayOf(android.provider.MediaStore.MediaColumns.DATE_TAKEN),
        null, null, null
    )?.use { c ->
        if (c.moveToFirst() && !c.isNull(0)) c.getLong(0).takeIf { it > 0 } else null
    }
}.getOrNull()

fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(
        uri,
        arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
        null, null, null
    )?.use { c ->
        if (c.moveToFirst() && !c.isNull(0)) c.getString(0) else null
    }
}.getOrNull()

/**
 * La fila de MediaStore que hay detras de un URI del selector de fotos, o null (#212).
 *
 * El URI del selector solo sirve para leer, pero su ultimo segmento es el id de la fila
 * cuando la foto la sirve el proveedor local, y esa fila si se puede mandar al dialogo de
 * borrado del sistema.
 *
 * Aqui no se comprueba que la fila sea la misma foto, y no es un descuido: sin
 * `READ_MEDIA_IMAGES` la consulta devuelve cero filas (medido en API 37: 58 columnas,
 * 0 filas, sin excepcion), y revela no declara ni un permiso. Quien comprueba es el
 * sistema, que ensena nombre y miniatura de lo que va a borrar y espera un toque: en la
 * medicion, `revela_1797878405844.png`, que era justo la foto abierta.
 */
fun mediaStoreRowFor(uri: Uri): Uri? {
    val id = app.revela.core.PickerUri.mediaStoreId(uri.toString()) ?: return null
    return android.content.ContentUris.withAppendedId(
        android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
        id
    )
}

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        val lang = runCatching {
            app.revela.core.SettingsStore.load(newBase.filesDir).language
        }.getOrDefault("system")
        super.attachBaseContext(app.revela.core.LocaleHelper.apply(newBase, lang))
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        // El contexto real de la activity no es el que devuelve attachBaseContext, asi que se
        // re-aplica aqui para que getString (toasts y textos fuera de Compose) use el idioma elegido.
        val lang = app.revela.core.SettingsStore.load(filesDir).language
        if (lang != "system") app.revela.core.LocaleHelper.apply(this, lang)
    }

    /** URI que nos manda otra app ("Editar con", "Compartir"); null en arranque normal. */
    private val incomingUri = mutableStateOf<Uri?>(null)

    /** Estilo que nos comparte otra app como texto (#68); null si no llega ninguno. */
    private val incomingLook = mutableStateOf<String?>(null)

    /**
     * Actualizador in-app: comprueba releases de GitHub y ofrece instalar la versión nueva.
     * En el sabor fdroid no hay actualizador y `enabled` es false: no se pregunta nada al
     * arrancar y el menú que solo servía para eso no se dibuja.
     */
    private val updateViewModel: UpdateViewModel by viewModels {
        val updater = (application as RevelaApp).updater
        UpdateViewModel.factory(
            updater.repository,
            updater.installer,
            BuildConfig.VERSION_NAME,
        )
    }

    private val updatesEnabled: Boolean
        get() = (application as RevelaApp).updater.enabled

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        imageUriFrom(intent)?.let { incomingUri.value = it }
        lookFrom(intent)?.let { incomingLook.value = it }
    }

    /** Extrae la imagen del intent segun la accion, o null si no trae ninguna. */
    private fun imageUriFrom(intent: android.content.Intent?): Uri? {
        if (intent == null) return null
        return when (app.revela.core.IncomingImage.sourceOf(intent.action, intent.type)) {
            app.revela.core.ImageSource.DATA -> intent.data
            app.revela.core.ImageSource.STREAM -> @Suppress("DEPRECATION")
            (intent.getParcelableExtra(android.content.Intent.EXTRA_STREAM) as? Uri)
            app.revela.core.ImageSource.NONE -> null
        }
    }

    /** Extrae el estilo compartido del intent, o null si no trae ninguno. */
    private fun lookFrom(intent: android.content.Intent?): String? =
        app.revela.core.IncomingLook.textOf(
            intent?.action,
            intent?.type,
            intent?.getStringExtra(android.content.Intent.EXTRA_TEXT)
        )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // El fondo de la ventana se pinta antes que Compose. El tema es DayNight, pero si
        // el usuario forzo claro u oscuro en los ajustes manda su preferencia.
        val prefTheme = runCatching {
            app.revela.core.SettingsStore.load(filesDir).theme
        }.getOrDefault(app.revela.core.ThemeMode.SYSTEM)
        val systemDark = (resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        val startDark = app.revela.core.ThemeMode.isDark(prefTheme, systemDark)
        window.setBackgroundDrawable(
            android.graphics.drawable.ColorDrawable(if (startDark) 0xFF1B1B1B.toInt() else 0xFFE3E3E3.toInt())
        )
        incomingUri.value = imageUriFrom(intent)
        incomingLook.value = lookFrom(intent)
        enableEdgeToEdge(
            statusBarStyle = androidx.activity.SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = androidx.activity.SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT
            )
        )
        setContent {
            // El tema se aplica ANTES de componer: la paleta Ui es global y reactiva al recomponer
            val initialTheme = remember { app.revela.core.SettingsStore.load(filesDir).theme }
            val systemInDark = androidx.compose.foundation.isSystemInDarkTheme()
            Ui.setDark(app.revela.core.ThemeMode.isDark(initialTheme, systemInDark))
            MaterialTheme(
                colorScheme = Ui.colorScheme()
            ) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val context = LocalContext.current
                    val incoming by incomingUri
                    var screen by remember { mutableStateOf(if (incoming != null) "editor" else "home") }
                    var startUri by remember { mutableStateOf(incoming) }
                    var startSessionId by remember { mutableStateOf<String?>(null) }
                    // Si llega otra imagen con la app ya abierta (onNewIntent), se cambia de foto.
                    LaunchedEffect(incoming) {
                        incoming?.let {
                            if (it != startUri) {
                                startUri = it
                                startSessionId = null
                            }
                            screen = "editor"
                        }
                    }
                    var homeTick by remember { mutableIntStateOf(0) }
                    // Un estilo importado desde fuera tiene que aparecer en la fila de
                    // estilos aunque el editor ya este abierto, asi que se avisa con esto.
                    var stylesTick by remember { mutableIntStateOf(0) }
                    val sharedLook by incomingLook
                    var appSettings by remember {
                        mutableStateOf(app.revela.core.SettingsStore.load(context.filesDir))
                    }
                    var showWelcome by remember {
                        mutableStateOf(!WelcomeStore.isSeen(context.filesDir))
                    }
                    // Los ajustes de la biblioteca: los mismos del editor, abiertos desde HOME.
                    var showHomeSettings by remember { mutableStateOf(false) }

                    val updateState by updateViewModel.state.collectAsStateWithLifecycle()

                    // Anuncia una versión nueva al arrancar (a lo sumo una vez al día).
                    LaunchedEffect(Unit) { if (updatesEnabled) updateViewModel.checkOnStart() }
                    // El resultado de "Buscar actualizaciones" se comunica con un toast.
                    LaunchedEffect(updateState.message) {
                        val message = updateState.message ?: return@LaunchedEffect
                        val text = when (message) {
                            UpdateMessage.UpToDate -> getString(R.string.update_up_to_date)
                            is UpdateMessage.RateLimited -> getString(R.string.update_rate_limited)
                            UpdateMessage.CheckFailed -> getString(R.string.update_check_failed)
                            UpdateMessage.DownloadFailed -> getString(R.string.update_download_failed)
                        }
                        Toast.makeText(this@MainActivity, text, Toast.LENGTH_LONG).show()
                        updateViewModel.messageShown()
                    }

                    Box {
                        when (screen) {
                            "home" -> HomeScreen(
                                refreshTick = homeTick,
                                appSettings = appSettings,
                                onSettingsChange = {
                                    appSettings = it
                                    app.revela.core.SettingsStore.save(context.filesDir, it)
                                },
                                onOpenPhoto = { uri ->
                                    startUri = uri
                                    startSessionId = null
                                    screen = "editor"
                                },
                                onOpenSession = { entry ->
                                    startUri = entry.uri.toUri()
                                    startSessionId = entry.id
                                    screen = "editor"
                                },
                                updateState = updateState,
                                updatesEnabled = updatesEnabled,
                                onCheckUpdates = updateViewModel::checkNow,
                                onShowUpdate = updateViewModel::showAnnouncement,
                                onOpenSettings = { showHomeSettings = true }
                            )
                            else -> key(startUri) {
                            EditorScreen(
                                initialUri = startUri,
                                initialSessionId = startSessionId,
                                stylesTick = stylesTick,
                                onHome = {
                                    homeTick++
                                    screen = "home"
                                },
                                onChanged = { homeTick++ },
                                onRelinked = { uri ->
                                    homeTick++
                                    startSessionId =
                                        app.revela.render.SessionIndexStore.idFor(uri.toString())
                                    startUri = uri
                                }
                            )
                            }
                        }
                        if (showHomeSettings) {
                            SettingsDialog(
                                settings = appSettings,
                                onSave = { updated, systemDark ->
                                    val langChanged = updated.language != appSettings.language
                                    val themeChanged = updated.theme != appSettings.theme
                                    appSettings = updated
                                    app.revela.core.SettingsStore.save(context.filesDir, appSettings)
                                    Ui.setDark(app.revela.core.ThemeMode.isDark(updated.theme, systemDark))
                                    showHomeSettings = false
                                    if (langChanged || themeChanged) recreate()
                                },
                                onDismiss = { showHomeSettings = false },
                                // Restaurar una copia reescribe el indice, los estilos y los
                                // ajustes a la vez: recrear es mas honesto que ir refrescando
                                // estado suelto y confiar en no olvidarse de ninguno.
                                onImported = {
                                    showHomeSettings = false
                                    recreate()
                                },
                            )
                        }
                        // Estilo compartido por otra app: se pregunta antes de meterlo, y
                        // se pregunta encima de la pantalla que haya, que puede ser la de
                        // inicio si la app estaba cerrada.
                        sharedLook?.let { texto ->
                            val stored = app.revela.render.CustomStylesStore.load(context)
                            val res = androidx.compose.ui.platform.LocalResources.current
                            // Sin el lector de imagenes: aqui el codigo ya viene puesto,
                            // lo ha mandado otra app.
                            ImportLookDialog(
                                initial = texto,
                                nameTaken = { name ->
                                    app.revela.core.CustomStylesCodec.nameTaken(stored, name, null)
                                },
                                onImport = { cs ->
                                    app.revela.render.CustomStylesStore.save(context, stored + cs)
                                    stylesTick++
                                    incomingLook.value = null
                                    Toast.makeText(
                                        context,
                                        res.getString(R.string.look_imported, cs.name),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                onDismiss = { incomingLook.value = null }
                            )
                        }
                        if (showWelcome) {
                            WelcomeWizard(
                                updatesEnabled = updatesEnabled,
                                onFinish = {
                                    WelcomeStore.markSeen(context.filesDir)
                                    showWelcome = false
                                }
                            )
                        }
                        // El actualizador solo se muestra sobre la pantalla principal en reposo:
                        // nunca sobre el editor con una foto abierta ni sobre un diálogo. #35
                        if (screen == "home" && !showWelcome) {
                            if (updateState.update != null && !updateState.announced) {
                                UpdateDialog(
                                    state = updateState,
                                    onDownload = updateViewModel::download,
                                    onInstall = updateViewModel::install,
                                    onOpenRelease = { url ->
                                        runCatching {
                                            startActivity(
                                                android.content.Intent(
                                                    android.content.Intent.ACTION_VIEW,
                                                    url.toUri()
                                                ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                            )
                                        }
                                    },
                                    onLater = updateViewModel::dismissAnnouncement,
                                    onSkip = updateViewModel::skip,
                                    onCancelDownload = updateViewModel::cancelDownload
                                )
                            }
                            if (updateState.needsInstallPermission) {
                                InstallPermissionDialog(
                                    onAllow = updateViewModel::openInstallSettings,
                                    onDismiss = updateViewModel::installPermissionHandled
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EditorScreen(
    initialUri: Uri? = null,
    initialSessionId: String? = null,
    stylesTick: Int = 0,
    onHome: () -> Unit = {},
    onChanged: () -> Unit = {},
    /** La sesion abierta se ha mudado a otra foto: el editor hay que rehacerlo sobre ella. */
    onRelinked: (Uri) -> Unit = {}
) {
    val context = LocalContext.current
    // Las cadenas se piden a LocalResources, no a context.getString: el Context de Compose
    // no se recompone al cambiar la configuracion y devolveria textos del idioma anterior.
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()

    var sourceUri by remember { mutableStateOf<Uri?>(null) }
    var base by remember { mutableStateOf<BaseImage?>(null) }
    // Estado del revelado del raw (#429): si el fichero es un DNG revelable, el cache de
    // media resolucion y si este fichero no tenia previa usable y se abrio por el revelado.
    var rawInfo by remember { mutableStateOf<DngRaw.Info?>(null) }
    var developBase by remember { mutableStateOf<DevelopBase?>(null) }
    // Parametro elegido en Revelar: lo comparten los chips del panel y el gesto (#429).
    val developParam = remember { mutableIntStateOf(0) }
    var developReady by remember { mutableStateOf(false) }
    var developFailed by remember { mutableStateOf(false) }
    var previewlessRaw by remember { mutableStateOf(false) }
    var originalBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    // Grados que la previa YA lleva horneados (cuartos de vuelta + enderezado). El visor gira
    // solo lo que falta: mientras se arrastra el enderezado el render va por detras, y sin
    // esta resta el giro se aplicaria dos veces (#140).
    var previewBakedDeg by remember { mutableFloatStateOf(0f) }
    // Cuartos de vuelta que la previa YA lleva horneados. Separados de los grados porque
    // son los que dicen si la caja de la foto va traspuesta (#143).
    var previewBakedTurns by remember { mutableIntStateOf(0) }
    // El encuadre con el que se horneo la previa que hay en pantalla. El histograma mide ese
    // bitmap, asi que necesita saber a que lienzo corresponde: mientras el render va por
    // detras, el recorte de ahora apunta a otro sitio (#297).
    var previewGeometry by remember { mutableStateOf<app.revela.core.GeometryModel?>(null) }
    var stack by remember { mutableStateOf(EditStack()) }
    var stackVersion by remember { mutableIntStateOf(0) }
    // El encuadre lo guarda la PILA, que es la unica que sabe deshacer (#205). Esto es solo
    // la copia que mira Compose para repintar, y es de solo lectura a proposito: asi el
    // compilador caza cualquier intento de cambiar el recorte por detras del historial.
    val geometryState = remember { mutableStateOf(GeometryModel()) }
    val geometry by geometryState
    var activeTool by remember { mutableStateOf<EditorTool?>(null) }
    // Pila tal como estaba al abrir la herramienta, y si se esta pulsando el ojo de la barra
    // de herramienta para verla (#370). Ver ToolCompare.
    var toolOpenStack by remember { mutableStateOf<EditStack?>(null) }
    var comparingTool by remember { mutableStateOf(false) }
    var workingAdj by remember { mutableStateOf<app.revela.core.ColorMath.Adjustments?>(null) }
    var showOriginal by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(Float.NaN) }
    var renderJob by remember { mutableStateOf<Job?>(null) }
    var workingGeometry by remember { mutableStateOf<GeometryModel?>(null) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showImageDetails by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    var appSettings by remember { mutableStateOf(app.revela.core.SettingsStore.load(context.filesDir)) }
    var showFavEditor by remember { mutableStateOf(false) }
    var cropDrawMode by remember { mutableStateOf(false) }
    // Proporcion bloqueada mientras la herramienta Recortar esta abierta (#446). Vive aqui y
    // no en GeometryModel a proposito: es estado de UI de la visita, no del encuadre guardado,
    // asi una sesion anterior se lee exactamente igual que siempre.
    var cropRatio by remember { mutableStateOf(CropRatio.FREE) }
    var viewScale by remember { mutableFloatStateOf(1f) }
    var viewOffset by remember { mutableStateOf(Offset.Zero) }

    // Navegacion estilo Snapseed
    var bottomTab by remember { mutableStateOf(BottomTab.NONE) }
    var tuneParam by remember { mutableStateOf(TuneParam.EXPOSURE) }
    // Parametros tocados en ESTA visita a Ajustar imagen (#226). La herramienta confirma
    // en el tick como las demas, asi que hasta entonces los valores viven aqui y en
    // workingAdj: el preview los pinta, la pila no los ha visto y la X los tira.
    var tuneTouched by remember { mutableStateOf(emptySet<String>()) }
    var paramMenuVisible by remember { mutableStateOf(false) }
    // Que parametro esta cogido el gesto de la foto y cuanto vale, para el indicador (#324).
    // Lo llena el propio gesto, que es quien sabe cual esta elegido, y se vacia solo al
    // cerrar la herramienta.
    var swipeReadout by remember { mutableStateOf<ParamReadout?>(null) }
    var showMenu by remember { mutableStateOf(false) }
    var showNote by remember { mutableStateOf(false) }
    var noteText by remember { mutableStateOf("") }
    var showDeleteOriginal by remember { mutableStateOf(false) }
    // La sesion sigue en la biblioteca despues de borrar el original, y al reabrirla hay
    // que poder decir la verdad en vez de echarle la culpa a un permiso perdido (#233).
    fun rememberOriginalDeleted() {
        val u = sourceUri?.toString() ?: return
        scope.launch(Dispatchers.IO) {
            SessionIndexStore.markOriginalDeleted(context.filesDir, u)
        }
    }
    val deleteRequestLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            rememberOriginalDeleted()
            Toast.makeText(context, resources.getString(R.string.delete_original_done), Toast.LENGTH_SHORT).show()
        }
    }

    fun deleteOriginalPhoto() {
        val origen = sourceUri ?: return
        val esPicker = app.revela.core.PickerUri.isPicker(origen.toString())
        // Un URI del selector no se puede borrar: solo trae lectura y MediaStore no lo acepta.
        // Lo que si se puede borrar es la fila que hay detras, pedida por el id que el propio
        // URI lleva al final. De las fotos que no dan ese id (las de nube) no se puede borrar
        // nada desde aqui, y eso es lo que dice el aviso (#212).
        val u = if (esPicker) mediaStoreRowFor(origen) ?: origen else origen
        val resuelto = u != origen
        // Con GetContent no llega permiso de escritura, asi que el camino fiable es el dialogo
        // del sistema (createDeleteRequest), que funciona tambien con URIs de documentos.
        if (!esPicker || resuelto) {
            // createDeleteRequest es de API 30; en 29 se cae al intento directo de abajo.
            val launch = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R && runCatching {
                val pi = android.provider.MediaStore.createDeleteRequest(context.contentResolver, listOf(u))
                deleteRequestLauncher.launch(
                    androidx.activity.result.IntentSenderRequest.Builder(pi.intentSender).build()
                )
                true
            }.getOrDefault(false)
            if (launch) return
        }
        // Intento directo (solo funciona si el proveedor ya nos dio escritura)
        val deleted = runCatching {
            if (android.provider.DocumentsContract.isDocumentUri(context, u)) {
                android.provider.DocumentsContract.deleteDocument(context.contentResolver, u)
            } else {
                context.contentResolver.delete(u, null, null) > 0
            }
        }.getOrDefault(false)
        if (deleted) {
            rememberOriginalDeleted()
            Toast.makeText(context, resources.getString(R.string.delete_original_done), Toast.LENGTH_SHORT).show()
            return
        }
        if (esPicker && !resuelto) {
            Toast.makeText(context, resources.getString(R.string.delete_original_elsewhere), Toast.LENGTH_LONG).show()
        } else {
            Toast.makeText(context, resources.getString(R.string.delete_original_error), Toast.LENGTH_SHORT).show()
        }
    }
    var showRevertConfirm by remember { mutableStateOf(false) }
    var showLayers by remember { mutableStateOf(false) }
    var showTip by remember { mutableStateOf<String?>(null) }
    var hiddenLayers by remember { mutableStateOf<Set<String>>(emptySet()) }
    var copiedStack by remember { mutableStateOf(StackClipboard.load(context.filesDir)) }
    var lookThumbs by remember { mutableStateOf<Map<String, ImageBitmap>>(emptyMap()) }

    // Estilos personalizados
    var customStyles by remember {
        mutableStateOf(app.revela.render.CustomStylesStore.load(context))
    }
    var customThumbs by remember { mutableStateOf<Map<String, ImageBitmap>>(emptyMap()) }
    var showStyleNameDialog by remember { mutableStateOf(false) }
    var deleteStyle by remember { mutableStateOf<CustomStyle?>(null) }
    var manageStyle by remember { mutableStateOf<CustomStyle?>(null) }
    var shareStyle by remember { mutableStateOf<CustomStyle?>(null) }
    // Cuentagotas del balance de blancos (#73): mientras esta puesto, tocar la foto mide
    // la dominante en ese punto en vez de no hacer nada.
    var wbPicking by remember { mutableStateOf(false) }
    var wbProblem by remember { mutableStateOf<app.revela.core.WhiteBalanceMath.Problem?>(null) }
    var showImportLook by remember { mutableStateOf(false) }
    // Alguien importo un estilo desde fuera mientras esto estaba abierto.
    LaunchedEffect(stylesTick) {
        if (stylesTick > 0) customStyles = app.revela.render.CustomStylesStore.load(context)
    }
    var selectedCustomId by remember { mutableStateOf<String?>(null) }

    // Barra de favoritos (ids de herramienta, persistidos)
    var favorites by remember { mutableStateOf(app.revela.core.FavoritesStore.load(context.filesDir)) }
    fun toggleFavorite(id: String) {
        favorites = if (id in favorites) favorites - id else favorites + id
        app.revela.core.FavoritesStore.save(context.filesDir, favorites)
    }

    // Selectivo
    var selParam by remember { mutableStateOf(SelParam.BRIGHTNESS) }
    var activePoint by remember { mutableIntStateOf(-1) }
    var workingPoint by remember { mutableStateOf<ControlPoint?>(null) }
    // Menu de un punto de Selectivo y lo copiado en el (#388).
    var pointMenu by remember { mutableStateOf<app.revela.core.SelectivePointMenu.Target?>(null) }
    var pointClipboard by remember { mutableStateOf<ControlPoint?>(null) }
    // Radio en curso mientras los dos dedos estan abajo. NaN = no hay pellizco; el
    // anillo se dibuja igual para la marca activa, esto solo lo adelanta antes de que
    // el cambio llegue a la pila (#263).
    var pinchRadius by remember { mutableFloatStateOf(Float.NaN) }
    // Superposicion roja del area que toca el punto mientras se redimensiona su alcance
    // (#424). Tinte calculado sobre la previa y fuera del hilo principal; null = no hay
    // pellizco en curso, no se pinta nada.
    var selectiveOverlay by remember { mutableStateOf<ImageBitmap?>(null) }
    // Ocultar puntos de Selectivo mientras se mantiene pulsado el boton del panel
    // (#450). Solo apaga el dibujo de marcas: el estado de los puntos no cambia.
    var hideSelectivePoints by remember { mutableStateOf(false) }

    // Vineta: el edit entero en curso, no solo la intensidad, porque ahora lleva
    // brillo interior y centro y los tres se previsualizan juntos.
    var workingVignette by remember { mutableStateOf<Edit.Vignette?>(null) }

    // Si el punto sobre la foto de Vineta y de Desenfoque esta seleccionado (azul) o
    // deseleccionado (gris) (#447). Con el punto seleccionado el pellizco moldea el
    // efecto; deseleccionado, amplia el visor. Selectivo usa `activePoint` para lo mismo.
    // Nacen seleccionados para que el pellizco siga moldeando nada mas abrir la
    // herramienta, igual que antes del cambio.
    var vignetteSelected by remember { mutableStateOf(true) }
    var lensBlurSelected by remember { mutableStateOf(true) }

    // Sanar
    var brushSize by remember { mutableFloatStateOf(0.05f) }
    // Radio del trazo pendiente, congelado en su primer punto: el deslizador es el tamano en
    // pantalla y ampliar lo hace mas fino, como en Snapseed (#386). Si se calculase al
    // aplicar, una ampliacion entre medias cambiaria lo que ya se ha pintado.
    var pendingRadius by remember { mutableFloatStateOf(0.05f) }
    val strokeX = remember { mutableStateListOf<Float>() }
    // Donde empieza cada pasada pendiente a partir de la segunda: cada una es su propio
    // trazo y no se une con la anterior (#391).
    val strokeBreaks = remember { mutableStateListOf<Int>() }
    val strokeY = remember { mutableStateListOf<Float>() }
    // Historial de la visita a Sanacion: cada trazo se sana al levantar el dedo y los botones
    // de deshacer/rehacer de dentro de la herramienta se mueven por el de uno en uno (#421).
    // Es solo el estado de la visita: la pila no se toca hasta Aplicar.
    var healSession by remember { mutableStateOf(app.revela.core.HealSession()) }
    // Lo mismo para Pincel (#466): cada pasada entra al levantar el dedo, sin boton de
    // aplicar, y la pila no se toca hasta el tick.
    var brushSession by remember { mutableStateOf(app.revela.core.BrushSession()) }

    // AUTO (mejorar foto) + histograma
    var histBins by remember { mutableStateOf(IntArray(48)) }
    var showAutoSnack by remember { mutableStateOf(false) }
    var autoSnapshot by remember { mutableStateOf<app.revela.core.EditState?>(null) }

    // Herramientas nuevas: estado de trabajo generico (un solo edit) + intensidad de preset
    var workingEdit by remember { mutableStateOf<Edit?>(null) }
    // Borrado EN CURSO de una herramienta: el preview ya la ensena quitada, pero la
    // pila no se toca hasta Aplicar. Es la pareja de workingEdit para el caso
    // contrario, quitar en vez de poner, y existe porque "Color" en Blanco y negro
    // es justo eso: quitar la conversion (#81).
    var workingRemoval by remember { mutableStateOf<String?>(null) }
    // Retrato (#66): donde cae la cara. Se busca UNA vez por foto, no en cada render: el
    // detector cuesta y, sobre todo, puede dar un resultado distinto sobre la vista previa
    // y sobre la foto entera, con lo que lo exportado tendria el foco en otro sitio.
    var detectedFace by remember { mutableStateOf<PortraitMath.Face?>(null) }
    // TODAS las caras que encontro el detector. La busqueda se hace una vez por foto, pero
    // cual de ellas es LA cara depende del encuadre y cambia con cada recorte (#300).
    var detectedFaces by remember { mutableStateOf<List<PortraitMath.Face>?>(null) }

    // Perspectiva / Expandir / Pincel / Pose: estado de trabajo
    var perspMode by remember { mutableStateOf("free") }
    var perspCorners by remember { mutableStateOf(app.revela.core.PerspectiveCorners.IDENTITY) }
    var perspYaw by remember { mutableFloatStateOf(0f) }
    var perspPitch by remember { mutableFloatStateOf(0f) }
    var perspRoll by remember { mutableFloatStateOf(0f) }
    var expandEdges by remember { mutableStateOf(app.revela.core.ExpandEdges()) }
    var expandFill by remember { mutableStateOf(app.revela.core.ExpandFill.EDGE) }
    // Relleno de los huecos de la perspectiva (#76): vacio = borde replicado, que es lo
    // unico que hacia antes.
    var perspFill by remember { mutableStateOf("") }
    var brushParam by remember { mutableStateOf(app.revela.core.BrushMath.EXPOSURE) }
    var brushAmount by remember { mutableFloatStateOf(0.5f) }
    // Ensenar por encima de la foto lo que ya se ha pintado con este parametro (#271).
    // Apagado por defecto: la foto manda, el tinte es para consultarlo.
    var brushMaskShown by remember { mutableStateOf(false) }

    // Mascara en curso: capa que se esta enmascarando y trazos aun sin confirmar.
    var maskTarget by remember { mutableStateOf<String?>(null) }
    var maskInverted by remember { mutableStateOf(false) }
    var maskStrokes by remember { mutableStateOf<List<app.revela.core.HealStroke>>(emptyList()) }
    // Opacidad de cada trazo de mascara y la que tiene el pincel ahora (#408).
    var maskOpacities by remember { mutableStateOf<List<Float>>(emptyList()) }
    var maskOpacity by remember { mutableFloatStateOf(1f) }
    // Ver lo ya pintado en la mascara, igual que el pincel (#451). Apagado por defecto:
    // el resultado se ve limpio mientras se pinta. El tinte es para consultarlo.
    var maskShown by remember { mutableStateOf(false) }
    var hpLeft by remember { mutableStateOf<ControlPoint?>(null) }
    var hpRight by remember { mutableStateOf<ControlPoint?>(null) }
    var hpMouth by remember { mutableStateOf<ControlPoint?>(null) }
    var hpYawDeg by remember { mutableFloatStateOf(0f) }
    var hpPitchDeg by remember { mutableFloatStateOf(0f) }
    // Los tres retoques de la cara (#264). De -1 a 1, el 0 es no tocar.
    var hpPupil by remember { mutableFloatStateOf(0f) }
    var hpSmile by remember { mutableFloatStateOf(0f) }
    var hpFocal by remember { mutableFloatStateOf(0f) }
    var hpStep by remember { mutableIntStateOf(0) }

    /** Publica el estado de trabajo de Pose como edit en vivo. */
    fun pushHeadPose() {
        workingEdit = Edit.HeadPose(
            hpLeft, hpRight, hpMouth, hpYawDeg, hpPitchDeg, hpPupil, hpSmile, hpFocal
        )
    }

    /**
     * Coloca los tres puntos de Pose de cabeza donde dice el detector (#162).
     *
     * Las dimensiones que se pasan son las de la foto de partida: de ellas solo se usa la
     * PROPORCION, porque los puntos salen y entran en fracciones de cada eje.
     *
     * Los puntos viven en fracciones del LIENZO, que es donde los lee el pase. La cara, en
     * cambio, viene medida sobre la foto sin girar, asi que hay que llevarla al lienzo
     * mostrado antes de sembrar: los cuartos de vuelta (#178) y el enderezado, que ademas
     * recorta (#185). Sin lo primero, con la foto girada un cuarto los puntos caian a un
     * tercio de ancho de los ojos; sin lo segundo, a 10 grados de enderezado caian a 3,24
     * separaciones de ojos.
     *
     * El recorte no entra aqui, y ahora es lo correcto: desde #292 el dedo tambien guarda
     * en fracciones del lienzo, asi que la semilla y los puntos a mano hablan por fin el
     * mismo idioma. Antes no: con un recorte, el detector sembraba en un sistema y el dedo
     * corregia en otro.
     */
    fun sembrarCara(face: app.revela.core.PortraitMath.Face) {
        val b = base ?: return
        val p = app.revela.core.HeadPoseSeed.fromFaceOnCanvas(
            face, b.width, b.height, geometry.quarterTurns, geometry.straightenDeg,
            geometry.mirrorX
        ) ?: return
        hpLeft = p.leftEye
        hpRight = p.rightEye
        hpMouth = p.mouth
        hpStep = 3
        pushHeadPose()
    }

    // Las herramientas que no ceden el pellizco (Selectivo, Vineta, Texto, Doble
    // exposicion, y las tres que ensenan el lienzo entero) vuelven a la foto ajustada al
    // abrirse: entrar en ellas con la foto ampliada dejaba al usuario mirando un trozo sin
    // ninguna forma de alejarse, porque el gesto que alejaria significa ahi otra cosa (#307).
    // Con el punto deseleccionado (#447) Selectivo, Vineta y Desenfoque SI ceden el
    // pellizco, asi que no se resetean: entrar asi es entrar mirando de cerca a proposito.
    LaunchedEffect(activeTool) {
        val sel = when (activeTool) {
            EditorTool.SELECTIVE -> activePoint >= 0
            EditorTool.VIGNETTE -> vignetteSelected
            EditorTool.LENS_BLUR -> lensBlurSelected
            else -> false
        }
        if (!app.revela.core.ZoomNavigator.allowsViewportPinch(activeTool?.id, sel)) {
            viewScale = 1f
            viewOffset = Offset.Zero
        }
    }

    // El paso (#409) dura lo que dura la visita a la herramienta: al salir se cierra y, si
    // uso el slot de insercion, lo limpia.
    LaunchedEffect(activeTool) {
        if (activeTool == null) stack.endStep()
    }

    // Inicializa el estado de trabajo al entrar en cada herramienta geometrica
    LaunchedEffect(activeTool) {
        /**
         * Deja puesto el efecto de apertura de un filtro (#156, #157).
         *
         * Solo si no hay ya una capa suya en la pila: una edicion guardada se reabre tal y
         * como se dejo, aunque fuera a cero. Y tiene que escribir en `workingEdit`, no solo
         * calcularse en el panel, porque la vista previa se compone de la pila mas ESE
         * edit: si no, el panel diria "Intensidad 50" sobre una foto sin tocar.
         */
        fun abrirCon(inicial: Edit) {
            if (stack.stepLayers().none { it.toolId == inicial.toolId }) workingEdit = inicial
        }
        when (activeTool) {
            EditorTool.PORTRAIT -> abrirCon(app.revela.core.OpeningLook.portrait())
            EditorTool.NOIR -> abrirCon(app.revela.core.OpeningLook.noir())
            EditorTool.HDR -> abrirCon(app.revela.core.OpeningLook.hdr())
            EditorTool.GLOW -> abrirCon(app.revela.core.OpeningLook.glow())
            EditorTool.GRAIN -> abrirCon(app.revela.core.OpeningLook.grain())
            EditorTool.GRAINY_FILM -> abrirCon(app.revela.core.OpeningLook.grainyFilm())
            EditorTool.DRAMA -> abrirCon(app.revela.core.OpeningLook.drama())
            EditorTool.VINTAGE -> abrirCon(app.revela.core.OpeningLook.vintage())
            EditorTool.RETROLUX -> abrirCon(app.revela.core.OpeningLook.retrolux())
            EditorTool.GRUNGE -> abrirCon(app.revela.core.OpeningLook.grunge())
            EditorTool.LENS_BLUR -> abrirCon(app.revela.core.OpeningLook.lensBlur())
            // Marcos abria con el panel diciendo "Grosor: 2 %" encima de una foto sin marco
            // (#314): el marco solo aparecia al tocar algo, y `Aplicar` sin tocar nada
            // pintaba el blanco del 2 % que nunca se habia visto. Mismo caso que #156.
            EditorTool.FRAME -> abrirCon(app.revela.core.OpeningLook.frame())

            // La vineta lleva su propio estado de trabajo, que es el que mira la vista previa.
            EditorTool.VIGNETTE -> {
                if (stack.stepLayers().none { it.toolId == app.revela.core.Tool.VIGNETTE }) {
                    workingVignette = app.revela.core.OpeningLook.vignette()
                }
            }

            EditorTool.PERSPECTIVE -> {
                val existing = stack.stepLayers().filterIsInstance<Edit.Perspective>().lastOrNull()
                perspMode = existing?.mode ?: "free"
                perspCorners = existing?.corners ?: app.revela.core.PerspectiveCorners.IDENTITY
                perspFill = existing?.fill ?: ""
                workingEdit = existing ?: Edit.Perspective(perspCorners, perspMode, perspFill, fillVersion = app.revela.core.SmartFill.VERSION)
            }
            EditorTool.EXPAND -> {
                val existing = stack.stepLayers().filterIsInstance<Edit.Expand>().lastOrNull()
                expandEdges = existing?.edges ?: app.revela.core.ExpandEdges()
                expandFill = existing?.fillMode ?: app.revela.core.ExpandFill.EDGE
                workingEdit = existing ?: Edit.Expand(expandEdges, fill = expandFill, fillVersion = app.revela.core.SmartFill.VERSION)
            }
            EditorTool.HEAD_POSE -> {
                val existing = stack.stepLayers().filterIsInstance<Edit.HeadPose>().lastOrNull()
                hpLeft = existing?.leftEye
                hpRight = existing?.rightEye
                hpMouth = existing?.mouth
                hpYawDeg = existing?.yawDeg ?: 0f
                hpPitchDeg = existing?.pitchDeg ?: 0f
                hpPupil = existing?.pupilSize ?: 0f
                hpSmile = existing?.smile ?: 0f
                hpFocal = existing?.focalLength ?: 0f
                // Con los tres puntos ya puestos, el paso es el ultimo: si no, el panel
                // pedia marcar el ojo izquierdo encima de una foto que ya estaba deformada,
                // y el primer toque, el de quien iba a ARRASTRAR un punto, lo reasignaba
                // (#163). El flujo de tres pasos se queda intacto para una capa sin puntos.
                hpStep = if (hpLeft != null && hpRight != null && hpMouth != null) 3 else 0
                workingEdit = existing
                // Sin capa previa, los puntos los pone el detector si ya hay cara de una
                // visita anterior a Retrato; si no, los pone el LaunchedEffect de la
                // busqueda cuando termine (#162).
                if (existing == null) detectedFace?.let { sembrarCara(it) }
            }
            EditorTool.BRUSH -> {
                brushSession = app.revela.core.BrushSession()
                strokeX.clear(); strokeBreaks.clear()
                strokeY.clear()
            }
            EditorTool.HEAL -> {
                // Se siembra con la capa de sanado que ya hubiera (reabrir desde la lista
                // retoma sus trazos), para poder deshacerlos y rehacerlos tambien (#421).
                healSession = app.revela.core.HealSession(stack.healStrokes())
                strokeX.clear(); strokeBreaks.clear()
                strokeY.clear()
            }
            EditorTool.MASK -> {
                // Se reabre la mascara que ya tuviera la capa, para retocarla en vez de
                // empezar de cero.
                val existing = maskTarget?.let { stack.maskFor(it) }
                maskStrokes = existing?.strokes.orEmpty()
                maskOpacities = existing?.let { m -> m.strokes.indices.map { m.opacityOf(it) } }.orEmpty()
                maskOpacity = 1f
                maskInverted = existing?.inverted ?: false
                strokeX.clear(); strokeBreaks.clear()
                strokeY.clear()
            }
            else -> {}
        }
    }

    // Doble exposicion: las 2as imagenes ya decodificadas, por uri de capa (#416). Quien
    // manda es la URI que guarda cada capa (#126); esto es solo lo que se tiene cargado de
    // ellas ahora mismo, acotado a tamano de previa. El nulo guarda el fallo de apertura,
    // para no reintentar en cada repintado, y se suelta en cuanto su capa deja de existir.
    var overlayImages by remember { mutableStateOf<Map<String, BaseImage?>>(emptyMap()) }

    // Las segundas fotos de los estilos del carrusel (#198). Aparte de la de arriba a
    // proposito: aquella es la capa que se esta editando y manda sobre el lienzo; estas son
    // las de otros estilos y solo sirven para pintar su tira. Se decodifican a 220 px, que es
    // donde se van a mezclar, no a los 1440 de la previa. Sin aviso si alguna no se puede
    // abrir: el carrusel no es el sitio donde decirlo, de eso se encarga el editor cuando la
    // capa entra en la pila (#126).
    val styleOverlays = remember {
        app.revela.render.StyleOverlays { uri ->
            withContext(Dispatchers.IO) {
                runCatching {
                    PreviewRender.decode(
                        context.contentResolver, uri.toUri(), app.revela.render.ThumbRender.MAX_SIDE
                    )
                }.getOrNull()
            }
        }
    }

    /**
     * La capa de doble exposicion sobre la que se esta trabajando.
     *
     * La que se esta tocando, si hay alguna; si no, la que ya hay en la pila; y si tampoco,
     * una nueva. Un solo sitio porque antes de #126 esta cascada estaba escrita en el panel
     * de la herramienta, y el selector de la 2a foto necesita la misma.
     */
    fun currentDoubleExpo(): Edit.DoubleExpo =
        (workingEdit as? Edit.DoubleExpo)
            ?: stack.stepLayers().filterIsInstance<Edit.DoubleExpo>().lastOrNull()
            ?: Edit.DoubleExpo()

    /**
     * Las 2as fotos cargadas de verdad, listas para el render. Las que no se pudieron abrir
     * viven como nulo en [overlayImages] para no reintentarlas, y aqui se descartan: una capa
     * sin foto no mezcla nada, que es lo mismo que pintaba antes de #126.
     */
    fun loadedOverlays(): Map<String, BaseImage> =
        overlayImages.mapNotNull { (uri, img) -> img?.let { uri to it } }.toMap()

    val cropWorking = if (activeTool == EditorTool.CROP) (workingGeometry ?: geometry) else null

    /**
     * La capa que esta tocando la herramienta [t] ahora mismo, con la MISMA regla que usa su
     * panel: lo que haya en curso, si no lo que ya hubiera en la pila, y si no lo que la
     * herramienta ensena al abrirse.
     *
     * El gesto de parametros (#318) tiene que escribir sobre exactamente la misma capa que
     * los deslizadores, o uno de los dos escribiria en una copia y lo movido por el dedo se
     * perderia al tocar el panel.
     */
    fun capaEnCurso(t: EditorTool?): Edit? {
        if (t == null) return null
        return workingEdit?.takeIf { it.toolId == t.id }
            ?: stack.stepLayers().firstOrNull { it.toolId == t.id }
            ?: app.revela.core.OpeningLook.forTool(t.id)
            // Las que no abren ensenando nada no estan en OpeningLook, asi que su punto de
            // partida es la capa vacia, que es lo que el panel ensena a cero.
            ?: when (t) {
                EditorTool.BNW -> Edit.Bnw()
                EditorTool.DETAILS -> Edit.Details()
                EditorTool.DEVELOP -> Edit.Develop()
                else -> null
            }
    }

    /** Herramienta de color que esta tocando el gesto ahora mismo. */
    fun activeColourToolId(): String = when (val t = activeTool) {
        EditorTool.TUNE -> tuneParam.toolId
        EditorTool.TONE -> Tool.TONAL
        null -> ""
        else -> t.id
    }

    /**
     * Herramientas de color con valor en curso (#226).
     *
     * Normalmente es una, la activa. En Ajustar imagen son todas las que se hayan tocado
     * desde que se abrio el panel, porque ahi la confirmacion es el tick y no el dedo
     * levantado: el parametro que se arrastra ahora va el ULTIMO para que gane si el
     * usuario vuelve sobre uno que ya habia movido.
     */
    fun activeColourToolIds(): List<String> {
        val activo = activeColourToolId()
        if (activeTool != EditorTool.TUNE) return listOf(activo)
        return (tuneTouched - activo).toList() + activo
    }

    /**
     * Entrar en una herramienta desde la rejilla, los favoritos o la hoja de capas.
     *
     * Limpia lo que estuviera en curso: desde #226 Ajustar imagen guarda sus parametros
     * sin confirmar, y esos no pueden viajar a la herramienta siguiente.
     */
    /**
     * Salir de la herramienta activa DESCARTANDO lo que estuviera en curso.
     *
     * Es lo que hace la X de la barra, y desde #227 tambien el boton atras: si cerrar con
     * un gesto significase confirmar, el mismo paso tendria dos significados segun por
     * donde se diera.
     */
    fun closeTool() {
        activeTool = null
        workingAdj = null
        workingGeometry = null
        workingPoint = null
        activePoint = -1
        vignetteSelected = true
        lensBlurSelected = true
        dragValue = Float.NaN
        workingVignette = null
        strokeX.clear(); strokeBreaks.clear()
        strokeY.clear()
        workingEdit = null
        workingRemoval = null
        // Ajustar imagen tira lo de la visita entera, que es lo que este boton
        // promete y lo que antes no cumplia: el valor ya estaba en la pila (#226).
        tuneTouched = emptySet()
        // La mascara en curso se descarta; la que ya estaba guardada no se toca.
        maskTarget = null
        maskStrokes = emptyList()
        maskOpacities = emptyList()
        // La visita a Sanacion se descarta entera, como promete la X (#421).
        healSession = app.revela.core.HealSession()
        // Y la de Pincel igual (#466).
        brushSession = app.revela.core.BrushSession()
    }

    fun openTool(t: EditorTool, anchors: Set<String> = emptySet()) {
        tuneTouched = emptySet()
        workingAdj = null
        stack.beginStep(openStepAnchors(stack, t, anchors))
        toolOpenStack = EditStack(stack.edits, stack.layerMasks, stack.layerIds)
        comparingTool = false
        activeTool = t
        // Cada visita a Vineta o Desenfoque empieza con el punto seleccionado (#447).
        vignetteSelected = true
        lensBlurSelected = true
        bottomTab = BottomTab.NONE
        // Cada visita a Recortar arranca sin proporcion bloqueada, como antes (#446).
        if (t == EditorTool.CROP) cropRatio = CropRatio.FREE
    }

    // Atras: cierra lo de dentro antes que lo de fuera (#227). Antes no habia manejo
    // ninguno, asi que el gesto terminaba la actividad desde cualquier sitio y se llevaba
    // por delante lo que hubiera en curso en la herramienta abierta. Los dialogos no
    // entran aqui: cada uno es una ventana con su propio atras y se cierran solos.
    BackHandler {
        when (
            app.revela.core.EditorBack.next(
                toolOpen = activeTool != null,
                panelOpen = bottomTab != BottomTab.NONE
            )
        ) {
            app.revela.core.BackAction.CLOSE_TOOL -> closeTool()
            app.revela.core.BackAction.CLOSE_PANEL -> bottomTab = BottomTab.NONE
            app.revela.core.BackAction.GO_HOME -> onHome()
        }
    }

    fun effective(): app.revela.core.ColorMath.Adjustments =
        EffectiveAdjustments.withWorking(
            EffectiveAdjustments.fromEdits(stack.stepLayers()),
            activeColourToolIds(),
            workingAdj
        )

    var thumbJob by remember { mutableStateOf<Job?>(null) }
    // Borde inferior de la barra superior (px de ventana). La barra es un OVERLAY
    // dentro de la misma caja que la foto, no un hermano por encima, asi que el borde
    // del Box no dice donde empieza el espacio libre de verdad: hay que medirla
    // (#78, #79). Vive aqui arriba porque la barra y la foto cuelgan de ramas
    // distintas del arbol.
    var topBarBottomWinPx by remember { mutableFloatStateOf(Float.NaN) }
    // Borde superior de la caja que contiene TODO el editor (px de ventana). Hace falta
    // para restar: topBarBottomWinPx viene en coordenadas de ventana y el panel de la
    // herramienta se coloca dentro de esa caja, asi que el hueco que ocupa la barra es la
    // diferencia. Se mide y no se da por cero porque en multiventana la ventana no empieza
    // donde empieza la pantalla (#254).
    var editorRootTopWinPx by remember { mutableFloatStateOf(Float.NaN) }
    // Resto de la barra superior, en px de ventana. Hace falta entera, no solo el borde
    // de abajo, para saber que trozo de ella cae sobre la foto (#250).
    var topBarTopWinPx by remember { mutableFloatStateOf(Float.NaN) }
    var topBarLeftWinPx by remember { mutableFloatStateOf(Float.NaN) }
    var topBarRightWinPx by remember { mutableFloatStateOf(Float.NaN) }
    // Donde cae la foto DIBUJADA en la ventana (#250). Se publica desde dentro del
    // encuadre porque la barra cuelga de otra rama del arbol y no ve aquellas medidas, y
    // la sombra tiene que pintarse solo sobre la foto: a los lados la barra ya esta sobre
    // el fondo de la app, que es el contraste que la app eligio.
    var photoWinLeftPx by remember { mutableFloatStateOf(Float.NaN) }
    var photoWinTopPx by remember { mutableFloatStateOf(Float.NaN) }
    var photoWinRightPx by remember { mutableFloatStateOf(Float.NaN) }
    var photoWinBottomPx by remember { mutableFloatStateOf(Float.NaN) }
    val scrimTailPx = with(LocalDensity.current) {
        app.revela.core.TopBarScrim.TAIL_DP.dp.toPx()
    }

    /**
     * La capa Develop que se esta viendo: la del paso en curso si la herramienta esta
     * abierta, si no la comprometida que no este oculta (#429). Con Revelar abierto y sin
     * tocar nada todavia ya se ve el revelado (la capa que hubiera o el neutro), como en
     * Snapseed, para que Aplicar no cambie la foto (#435).
     */
    fun developForBase(): Edit.Develop? =
        app.revela.core.DevelopBaseSelector.visibleDevelop(
            working = workingEdit as? Edit.Develop,
            committed = stack.edits.indices.firstOrNull { i ->
                stack.edits[i] is Edit.Develop && stack.layerIds[i] !in hiddenLayers
            }?.let { stack.edits[it] as Edit.Develop },
            toolOpen = activeTool == EditorTool.DEVELOP
        )

    /**
     * La base de la foto segun la regla de Revelar: la de siempre, el revelado neutro o el
     * de la capa Develop. Igual para preview, miniaturas y exportacion (#429).
     */
    fun currentBase(): BaseImage? = when (
        DevelopBaseSelector.choose(developForBase() != null, previewlessRaw)
    ) {
        DevelopBaseChoice.TODAY -> base
        DevelopBaseChoice.NEUTRAL -> developBase?.base(null)
        DevelopBaseChoice.DEVELOPED -> developBase?.base(developForBase())
    }

    /** Miniatura de la sesion actual para la biblioteca HOME (PNG en filesDir/thumbs). */
    suspend fun flushThumb() {
        val u = sourceUri ?: return
        val b = currentBase() ?: return
        runCatching {
            val bmp = withContext(Dispatchers.Default) {
                app.revela.render.ThumbRender.forEdits(
                    b, stack, hiddenLayers, loadedOverlays(), geometry, 256
                )
            }
            val stream = ByteArrayOutputStream()
            bmp.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, stream)
            SessionIndexStore.saveThumb(
                context.filesDir,
                SessionIndexStore.idFor(u.toString()),
                stream.toByteArray()
            )
        }
    }

    fun persistSession() {
        val u = sourceUri ?: return
        // Un fallo guardando la sesion no debe impedir el indice (ni la nota)
        runCatching { SessionStore.save(context, u, stack, geometry) }
        SessionIndexStore.upsert(
            context.filesDir, u.toString(), stack, geometry,
            resolvedName = queryDisplayName(context, u),
            takenAt = queryDateTaken(context, u)
        )
        thumbJob?.cancel()
        thumbJob = scope.launch {
            delay(400)
            flushThumb()
        }
    }

    /**
     * Ajuste de trabajo para un parametro de Ajustar (WB conserva el campo no tocado).
     *
     * Parte de lo que ya hubiera en curso, no de la pila (#226): desde que la herramienta
     * confirma en el tick, los parametros anteriores de la visita viven SOLO aqui, y
     * leer la pila los devolvia a cero en cuanto se tocaba el siguiente.
     */
    fun workingFor(tp: TuneParam, v: Float): app.revela.core.ColorMath.Adjustments =
        EffectiveAdjustments.withParam(
            workingAdj ?: EffectiveAdjustments.fromEdits(stack.stepLayers()),
            tp.toolId,
            tp.wbParam,
            v
        )

    /**
     * La ventana del recorte y el camino de vuelta a la foto, que es lo que los dos AUTO de
     * un toque necesitan para medir lo que se VE y no la foto entera (#290).
     */
    fun loQueSeVe(b: app.revela.render.BaseImage): Pair<app.revela.core.FrameWindow, app.revela.core.SourcePoint.Mapper>? {
        val m = app.revela.core.SourcePoint.mapper(
            geometry.quarterTurns, geometry.straightenDeg, stack.edits, b.width, b.height,
            geometry.mirrorX
        ) ?: return null
        return Pair(app.revela.core.FrameWindow.of(geometry, m.canvasW, m.canvasH), m)
    }

    /** AUTO de un toque: auto-niveles sobre lo que se ve; sustituye los ajustes tonales. */
    fun runAuto() {
        val b = base ?: return
        val ve = loQueSeVe(b)
        scope.launch {
            val r = withContext(Dispatchers.Default) {
                AutoLevels.compute(b, ve?.first, ve?.second)
            }
            autoSnapshot = stack.toState()
            stack.removeTool(Tool.EXPOSURE)
            stack.removeTool(Tool.CONTRAST)
            stack.removeTool(Tool.SATURATION)
            stack.removeTool(Tool.WHITE_BALANCE)
            if (r.exposureStops != 0f) stack.apply(Edit.Exposure(r.exposureStops))
            if (r.contrast != 0f) stack.apply(Edit.Contrast(r.contrast))
            if (r.saturation != 0f) stack.apply(Edit.Saturation(r.saturation))
            stackVersion++
            persistSession()
            showAutoSnack = true
        }
    }

    /** Deshace el AUTO completo (vuelve al instante previo a la varita). */
    fun undoAuto() {
        autoSnapshot?.let { stack.reset(it.edits, ids = it.ids) }
        autoSnapshot = null
        stackVersion++
        persistSession()
        showAutoSnack = false
    }

    /**
     * Mascaras a usar en el render: las guardadas, mas la que se esta pintando ahora
     * mismo, para que el preview ensene el recorte segun se dibuja.
     */
    fun pendingMask(): app.revela.core.LayerMask {
        val enCurso = strokeX.isNotEmpty()
        val strokes = if (!enCurso) maskStrokes
        else maskStrokes + app.revela.core.HealStroke(pendingRadius, strokeX.toList(), strokeY.toList())
        val ops = if (!enCurso) maskOpacities else maskOpacities + maskOpacity
        return app.revela.core.LayerMask.of(strokes, maskInverted, ops)
    }


    /**
     * Confirma la visita a Pincel: todas las pasadas visibles en UN paso de deshacer (#466).
     * Si el dedo aun estaba pintando, esa pasada entra tambien.
     */
    fun commitBrush() {
        if (strokeX.isNotEmpty()) {
            brushSession = brushSession.add(
                app.revela.core.BrushSession.Pass(
                    brushParam,
                    app.revela.core.HealStroke(pendingRadius, strokeX.toList(), strokeY.toList()),
                    brushAmount
                )
            )
            strokeX.clear(); strokeBreaks.clear()
            strokeY.clear()
        }
        val copia = stack.copy()
        brushSession.applyTo(copia)
        if (stack.commit(copia)) {
            stackVersion++
            persistSession()
        }
        brushSession = app.revela.core.BrushSession()
    }

    /**
     * La pila que se esta viendo, lista para el render: la guardada mas lo que el panel
     * tiene en curso, con las capas ocultas fuera. Es una COPIA construida con las mismas
     * llamadas que el tick ([Confirm.applyTo], [EditStack.applyAll], [EditStack.setMask]),
     * asi que el preview y la confirmacion colocan la capa en curso en el mismo sitio (#164,
     * #409).
     */
    fun renderStack(): EditStack {
        val copy = app.revela.core.PendingEdits.resolve(
            stack,
            workingRemoval,
            if (activeTool == EditorTool.VIGNETTE) workingVignette else workingEdit
        )
        if (activeTool == EditorTool.SELECTIVE && workingPoint != null) {
            if (activePoint in copy.selectivePoints().indices) {
                copy.updateSelectivePoint(activePoint, workingPoint!!)
            }
        }
        workingAdj?.let { adj ->
            copy.applyAll(EffectiveAdjustments.workingEditsFor(activeColourToolIds(), adj))
        }
        val target = maskTarget
        if (activeTool == EditorTool.MASK && target != null) {
            copy.setMask(target, pendingMask())
        }
        // Sanacion: la previa ensena cada trazo curado al levantar el dedo, con su deshacer y
        // rehacer ya aplicados (#421). Es la misma llamada que hara Aplicar, sobre una copia.
        if (activeTool == EditorTool.HEAL) {
            copy.setHeal(healSession.visible)
        }
        // Pincel: las pasadas aun sin aplicar, con la misma cuenta que el boton, para que el
        // efecto se vea segun se pinta (#455) y no solo al pulsar Aplicar.
        if (activeTool == EditorTool.BRUSH) brushSession.applyTo(copy)
        if (activeTool == EditorTool.BRUSH && strokeX.isNotEmpty()) {
            app.revela.core.PendingStrokes.brushLayer(
                copy.targetOf(Edit.Brush(param = brushParam).toolId) as? Edit.Brush,
                brushParam, strokeX, strokeY, strokeBreaks, pendingRadius, brushAmount
            )?.let { capa ->
                if (app.revela.core.BrushStrokes.isEmpty(capa)) copy.removeTool(capa.toolId) else copy.apply(capa)
            }
        }
        // Insertando en mitad de la pila, la previa se corta en el punto de insercion (#474).
        // El slot de la copia ya ha avanzado a la capa nueva si la herramienta abierta la ha
        // creado, asi que esa se ve y las de detras no.
        return LayerList.visibleStack(copy, hiddenLayers + LayerList.afterSlot(copy.layerIds, copy.insertAfter))
    }

    /**
     * Camino del encuadre final al lienzo de un texto que se pinta en su sitio (#464). Nulo
     * si el texto va encima de todo, que es justo el encuadre final y no necesita cuenta.
     * La capa se busca en la pila de render, que coloca la que esta en curso donde la
     * dejara el tick.
     */
    fun textDragMapper(text: Edit.TextOverlay): app.revela.core.OverlayDrag.Mapper? {
        if (!text.positional) return null
        val b = base ?: return null
        val edits = renderStack().edits
        val i = edits.indexOfLast { it == text }
        if (i < 0) return null
        val m = app.revela.core.SourcePoint.mapper(
            geometry.quarterTurns, geometry.straightenDeg, edits.subList(0, i), b.width, b.height,
            geometry.mirrorX
        ) ?: return null
        return app.revela.core.OverlayDrag.mapper(
            edits.drop(i + 1), m.canvasW, m.canvasH,
            app.revela.core.OverlayDrag.Crop(
                geometry.cropLeft, geometry.cropTop, geometry.cropWidthNorm, geometry.cropHeightNorm
            )
        )
    }

    /** Etiqueta legible de una capa (nombre de la herramienta que la genero). */
    fun layerLabel(edit: Edit): String {
        val res = toolLabelRes(edit.toolId)
        return if (res != 0) resources.getString(res) else edit.toolId
    }

    /** Parametro de la capa, para el subtitulo de su fila; vacio si no lo necesita (#368). */
    fun layerDetail(edit: Edit): String {
        val res = layerParamLabelRes(edit.toolId)
        return if (res != 0) resources.getString(res) else ""
    }

    /** Herramienta que reabre una capa; la decide [toolForLayer], que se prueba en JVM (#366). */
    fun openToolForLayer(toolId: String): EditorTool? = toolForLayer(toolId)

    /** Id de sesion de la foto abierta (clave de las capas ocultas). */
    fun currentSessionId(): String? = sourceUri?.let { SessionIndexStore.idFor(it.toString()) }

    fun persistHidden() {
        val id = currentSessionId() ?: return
        HiddenLayers.save(context.filesDir, id, hiddenLayers)
    }

    /**
     * Quitar TODAS las ediciones de la foto.
     *
     * Una sola, porque estaba escrita dos veces y las dos copias se separaron: a la del
     * menu le faltaba limpiar las capas ocultas (#118) y ademas reemplazaba el objeto en
     * vez de vaciarlo, con lo que el revert no se podia deshacer (#120).
     */
    fun revertAll() {
        stack.reset(emptyList(), GeometryModel())
        geometryState.value = stack.geometry
        hiddenLayers = emptySet()
        stackVersion++
        persistSession()
        persistHidden()
    }

    /** Filtro B/N comprometido en la pila (o null si no hay). */
    fun currentBnwFilter(): String? = stack.stepLayers().filterIsInstance<Edit.Bnw>().lastOrNull()?.filter

    /** Gira el marco en cuartos de vuelta (90 grados por pulsacion). */
    fun rotateBy(quarters: Int) {
        // Los puntos ya colocados giran con la foto: estan escritos en fracciones del
        // lienzo que se ve, y ese lienzo acaba de cambiar (#182). Va antes de tocar la
        // geometria para que nadie pueda leer la pila a medio girar.
        // Y el recorte con ellos (#188): sus cuatro bordes tambien son fracciones del lienzo
        // que se ve. Si los puntos giran y el encuadre no, un punto puesto dentro del
        // encuadre puede acabar fuera, que es peor que no girar ninguno de los dos. Los dos
        // giros van dentro de turnPoints, en un unico paso de deshacer (#205).
        stack.turnPoints(quarters)
        // Y el recuadro que se este arrastrando en Recortar, si hay alguno: es una copia
        // aparte de la geometria, asi que el giro de la pila no lo alcanza. Dejandolo
        // quieto, el recorte a medio elegir deja de senalar el mismo trozo de foto (#296).
        workingGeometry = workingGeometry?.turned(quarters)
        geometryState.value = stack.geometry
        viewScale = 1f
        viewOffset = Offset.Zero
        stackVersion++
        persistSession()
    }

    /**
     * Voltea la foto (#302).
     *
     * Hermano de [rotateBy] y con los mismos cuidados: los puntos colocados y el recorte se
     * reflejan dentro de [EditStack.mirror], en un solo paso de deshacer, y el recuadro que
     * se este arrastrando en Recortar se refleja aparte porque es una copia de la geometria
     * que la pila no alcanza (#296).
     */
    fun mirrorPhoto() {
        stack.mirror()
        workingGeometry = workingGeometry?.mirrored()
        geometryState.value = stack.geometry
        viewScale = 1f
        viewOffset = Offset.Zero
        stackVersion++
        persistSession()
    }

    /**
     * Encuadre recien confirmado por la herramienta de recorte.
     *
     * Pasa por la pila para que deshacer lo vea (#205), y esta escrito UNA vez porque antes
     * estaba duplicado en los dos botones de Hecho que confirman el recorte, y dos copias de
     * lo mismo acaban separandose: es el accidente de #118 y #120 otra vez.
     */
    fun commitGeometry(next: GeometryModel) {
        if (!stack.setGeometry(next)) return
        geometryState.value = stack.geometry
        stackVersion++
        persistSession()
    }

    /** Compromete los tres valores del contraste tonal como un unico edit. */
    fun commitTonal() {
        val cur = effective()
        stack.apply(Edit.TonalContrast(cur.tonalShadows, cur.tonalMidtones, cur.tonalHighlights))
        stackVersion++
        workingAdj = null
        persistSession()
    }

    /** Compromete el edit en curso de las herramientas espaciales/de composicion. */
    fun commitWorkingEdit(edit: Edit) {
        stack.apply(edit)
        stackVersion++
        workingEdit = null
        workingRemoval = null
        persistSession()
    }

    /** Confirma el borrado en curso: lo que el preview ya ensenaba pasa a la pila. */
    fun commitWorkingRemoval(toolId: String) {
        stack.removeTool(toolId)
        stackVersion++
        workingEdit = null
        workingRemoval = null
        persistSession()
    }

    /** Restablece una herramienta espacial (quita su edit de la pila). */
    fun resetTool(toolId: String) {
        stack.removeTool(toolId)
        stackVersion++
        workingRemoval = null
        // Reiniciar devuelve la herramienta a como estaba al abrirla, no a un estado que el
        // panel no sabe representar (#156): los filtros abren con el efecto puesto, asi que
        // dejar `workingEdit` en nulo haria que el panel dijese "Intensidad 50" encima de
        // una foto sin tocar. Quien quiera la foto limpia baja el deslizador a cero.
        val apertura = app.revela.core.OpeningLook.forTool(toolId)
        if (apertura is Edit.Vignette) {
            workingVignette = apertura
            workingEdit = null
        } else {
            workingEdit = apertura
        }
        persistSession()
    }

    // Lo ultimo que se leyo de una imagen con un QR; el dialogo de importar lo recoge y lo
    // pone en su campo (#170). Va envuelto en un OneShot porque leer es un suceso: el
    // dialogo lo recoge una vez y ahi se acaba, y asi dos lecturas del mismo codigo siguen
    // siendo dos sucesos distintos (#207).
    var scannedLook by remember { mutableStateOf<app.revela.core.OneShot<String>?>(null) }
    val qrPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        // El selector de fotos no pide permiso ninguno y la imagen no se guarda: se abre,
        // se busca el codigo y se suelta, asi que tampoco hace falta permiso persistente.
        if (uri != null) {
            scope.launch {
                val texto = withContext(Dispatchers.Default) {
                    app.revela.render.QrFromUri.read(context, uri)
                }
                if (texto == null) {
                    Toast.makeText(context, R.string.look_scan_none, Toast.LENGTH_SHORT).show()
                } else {
                    // Instancia nueva por lectura aunque el codigo sea el mismo, o volver a
                    // elegir la misma imagen no rellenaria el campo (#207).
                    scannedLook = app.revela.core.OneShot(texto)
                }
            }
        }
    }

    val pickerLauncher = rememberLauncherForActivityResult(
        OpenImageDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            // GetContent no concede permiso persistente: el de escritura se pide solo al borrar
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            scope.launch {
                val t0 = android.os.SystemClock.elapsedRealtime()
                val loaded = PreviewRender.decode(context.contentResolver, uri)
                android.util.Log.i(
                    "revela",
                    "perf decode=${android.os.SystemClock.elapsedRealtime() - t0}ms ok=${loaded != null} ${loaded?.width}x${loaded?.height}"
                )
                val info = withContext(Dispatchers.IO) {
                    PreviewRender.rawInfo(context.contentResolver, uri)
                }
                // Ni imagen abrible ni DNG revelable: se conserva el estado actual.
                if (loaded == null && info == null) return@launch
                rawInfo = info
                previewlessRaw = loaded == null
                developBase = if (info != null) {
                    DevelopBase(info) { RawPreview.source(context.contentResolver, uri) }
                } else null
                developReady = false
                developFailed = false
                base = loaded
                originalBitmap = loaded?.toBitmap()
                sourceUri = uri
                activeTool = null
                tuneTouched = emptySet()
                workingAdj = null
                workingGeometry = null
                workingPoint = null
                activePoint = -1
                strokeX.clear(); strokeBreaks.clear()
                strokeY.clear()
                workingEdit = null
                workingRemoval = null
                overlayImages = emptyMap()
                // Cambiar de foto sin pasar por la biblioteca es cambiar de foto igual: la
                // sesion de la nueva se busca por su URI, y sus capas ocultas con ella, que
                // si no se quedarian aplicandose las de la foto que acabamos de dejar.
                // La misma foto por el selector y por el boton de editar de otra app son
                // dos URI distintas: si la sesion que hay es esta misma foto, se muda a la
                // URI de ahora en vez de salir una segunda tarjeta (#111).
                SessionIndexStore.adopt(context.filesDir, uri.toString())
                val restored = SessionIndexStore.loadFor(context.filesDir, null, uri.toString())
                    ?: SessionStore.load(context, uri)
                stack = (restored?.first ?: EditStack()).also {
                    it.adoptGeometry(restored?.second ?: GeometryModel())
                }
                geometryState.value = restored?.second ?: GeometryModel()
                hiddenLayers = HiddenLayers.load(
                    context.filesDir, SessionIndexStore.idFor(uri.toString())
                )
                stackVersion++
                // Un raw sin sesion, o con una sesion vacia, abre Revelar el solo (#429).
                if (info != null && SessionAutoDevelop.opens(restored?.first?.edits, restored?.second)) {
                    openTool(EditorTool.DEVELOP)
                }
            }
        }
    }

    // Sesion guardada cuya foto ya no se alcanza: id de la sesion a la espera de que el
    // usuario vuelva a senalar donde esta la foto.
    var relinkSession by remember { mutableStateOf<String?>(null) }
    // Si lo que falta es una foto que el usuario mando borrar desde aqui (#233).
    var relinkDeleted by remember { mutableStateOf(false) }
    // La foto elegida ya tenia su propia sesion: no se ha tocado nada y se pide otra (#377).
    var relinkTaken by remember { mutableStateOf(false) }

    val relinkPicker = rememberLauncherForActivityResult(OpenImageDocument()) { picked: Uri? ->
        val sessionId = relinkSession
        if (picked == null || sessionId == null) {
            relinkSession = null
            onHome()
            return@rememberLauncherForActivityResult
        }
        // Esta vez si se pide permiso persistente, que es justo lo que faltaba.
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                picked, Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        scope.launch {
            val owner = withContext(Dispatchers.IO) {
                SessionIndexStore.sessionOf(context.filesDir, picked.toString())
            }
            if (owner != null && owner != sessionId) {
                relinkTaken = true
                return@launch
            }
            relinkTaken = false
            val name = withContext(Dispatchers.IO) {
                queryDisplayName(context, picked)
            }
            withContext(Dispatchers.IO) {
                SessionIndexStore.relocate(
                    context.filesDir, sessionId, picked.toString(), resolvedName = name,
                    takenAt = queryDateTaken(context, picked)
                )
            }
            relinkSession = null
            onChanged()
            onRelinked(picked)
        }
    }

    // Selector de la 2a imagen para doble exposicion. Solo anota CUAL es en la capa; de
    // cargarla se encarga un unico sitio mas abajo, que es tambien el que la recupera al
    // reabrir la sesion (#126). Con dos cargadores, uno de los dos se olvidaria de algo.
    val overlayPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            // Sin permiso persistente la foto se vuelve ilegible al reiniciar, que es
            // justo el dia siguiente de guardar la sesion.
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            workingEdit = currentDoubleExpo().copy(uri = uri.toString())
        }
    }

    // Carga inicial al venir de la HOME (foto nueva o sesion guardada)
    var initialLoadDone by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (initialLoadDone) return@LaunchedEffect
        initialLoadDone = true
        val target = initialUri ?: return@LaunchedEffect
        val loaded = PreviewRender.decode(context.contentResolver, target)
        val info = withContext(Dispatchers.IO) {
            PreviewRender.rawInfo(context.contentResolver, target)
        }
        if (loaded == null && info == null) {
            android.util.Log.w("revela", "no se pudo abrir $target")
            // Una sesion guardada cuya foto ya no se alcanza no es un callejon sin salida: las
            // ediciones siguen aqui, solo falta volver a senalar donde esta la foto. Pasa al
            // restaurar una copia, porque Android no deja exportar los permisos de una URI.
            val sessionId = initialSessionId
            if (sessionId != null &&
                withContext(Dispatchers.IO) {
                    PreviewRender.isUnreachable(context.contentResolver, target)
                }
            ) {
                relinkDeleted = withContext(Dispatchers.IO) {
                    SessionIndexStore.originalWasDeleted(context.filesDir, sessionId)
                }
                relinkTaken = false
                relinkSession = sessionId
                return@LaunchedEffect
            }
            Toast.makeText(
                context,
                resources.getString(
                    PreviewRender.cannotOpenMessage(context.contentResolver, target)
                ),
                Toast.LENGTH_LONG
            ).show()
            onHome()
            return@LaunchedEffect
        }
        rawInfo = info
        previewlessRaw = loaded == null
        developBase = if (info != null) {
            DevelopBase(info) { RawPreview.source(context.contentResolver, target) }
        } else null
        developReady = false
        developFailed = false
        base = loaded
        originalBitmap = loaded?.toBitmap()
        sourceUri = target
        // Puede ser una foto que ya tiene sesion con otra forma de URI: se muda a esta en
        // vez de abrir una segunda (#111). Si viene de la biblioteca su id ya es el de la
        // URI y aqui no pasa nada.
        withContext(Dispatchers.IO) {
            SessionIndexStore.adopt(
                context.filesDir, target.toString(),
                resolvedName = queryDisplayName(context, target),
                takenAt = queryDateTaken(context, target)
            )
        }
        // Por id si venimos de la biblioteca, y si no por la URI, que es lo unico que trae
        // el selector, el boton de editar de otra app o una actividad recreada. SessionStore
        // solo guarda la ULTIMA foto editada, asi que queda de ultimo recurso para las
        // sesiones escritas antes de que existiera el indice.
        val restored = SessionIndexStore.loadFor(
            context.filesDir, initialSessionId, target.toString()
        ) ?: SessionStore.load(context, target)
        // Despues de adoptar, no antes: si la sesion se acaba de mudar aqui, sus capas
        // ocultas se han mudado con ella y hay que leerlas del id nuevo.
        hiddenLayers = HiddenLayers.load(
            context.filesDir, SessionIndexStore.idFor(target.toString())
        )
        stack = (restored?.first ?: EditStack()).also {
            it.adoptGeometry(restored?.second ?: GeometryModel())
        }
        geometryState.value = restored?.second ?: GeometryModel()
        stackVersion++
        // Un raw sin sesion, o con una sesion vacia, abre Revelar el solo (#429).
        if (info != null && SessionAutoDevelop.opens(restored?.first?.edits, restored?.second)) {
            openTool(EditorTool.DEVELOP)
        }
    }

    // Prepara el cache de revelado una vez por foto, cuando hay un DNG revelable. Si el
    // revelado falla a mitad se sigue con la base de siempre y se avisa (#429).
    LaunchedEffect(developBase) {
        val db = developBase ?: return@LaunchedEffect
        db.prepare()
        developReady = db.ready
        if (db.failed) developFailed = true
    }

    LaunchedEffect(developFailed) {
        if (developFailed) {
            Toast.makeText(
                context, resources.getString(R.string.develop_failed), Toast.LENGTH_LONG
            ).show()
            developFailed = false
        }
    }

    // La cara se busca al abrir Retrato o Pose de cabeza, o al aplicar un look que lleve
    // capa de Retrato; no al abrir la foto, que es trabajo que la mayoria de las sesiones no
    // necesita. Pose de cabeza entro en #162, donde la herramienta exigia marcar los dos
    // ojos y la boca a mano teniendo el detector ya en la app; el look, en #172.
    // Medido en el emulador: 23 ms sobre un base de previa de 750x500 y 33 ms sobre uno de
    // 960x1245, porque el propio detector reduce a 640 px de lado antes de mirar.
    LaunchedEffect(base, activeTool, stackVersion) {
        val quiereCara = activeTool == EditorTool.PORTRAIT ||
            activeTool == EditorTool.HEAD_POSE ||
            // Un look con capa de Retrato tambien la necesita, y ahi no hay herramienta
            // abierta: la regla vive en el nucleo para poder fijarla con un test (#172).
            app.revela.core.LookExpansion.needsFace(stack.edits)
        if (!quiereCara || base == null || detectedFaces != null) {
            return@LaunchedEffect
        }
        val b = base ?: return@LaunchedEffect
        val todas = withContext(Dispatchers.Default) {
            val bmp = b.toBitmap()
            try {
                FaceFinder.findAll(bmp)
            } finally {
                bmp.recycle()
            }
        }
        detectedFaces = todas
        val found = app.revela.core.FaceChoice.best(todas, b.width, b.height, geometry)
        // Si el usuario ya habia tocado un deslizador antes de que terminase la busqueda,
        // ese edit lleva la cara de apano: se le mete la de verdad en cuanto se sabe.
        (workingEdit as? Edit.Portrait)?.let { if (!it.faceFound) workingEdit = it.withFace(found) }
        // La busqueda tarda, asi que el panel de Pose de cabeza ya esta abierto cuando
        // termina: se siembra aqui, y solo si el usuario no ha marcado nada todavia (#162).
        if (activeTool == EditorTool.HEAD_POSE && hpLeft == null && hpRight == null && hpMouth == null) {
            sembrarCara(found)
        }
    }

    // Clave del render geometrico. El enderezado va SIEMPRE: desde #140 la previa lo hornea,
    // asi que cambia los pixeles aunque la pila este vacia. El recorte solo cuando hay en la
    // pila alguna capa a la que le importe donde acaba la foto (#137): sin ellas, arrastrar el
    // recorte no cambia un solo pixel del render y rehacerlo en cada frame seria tirar trabajo.
    // Cuartos de vuelta que hay que renderizar: dentro de Crop, los que el usuario acaba de
    // pulsar aunque todavia no haya confirmado. El visor no puede simularlos girando el
    // bitmap, porque el Expand se aplica DESPUES del giro: girando la imagen entera el
    // relleno viajaba con la foto, y al confirmar saltaba al lado que le toca en el lienzo
    // ya girado, cambiando de paso la forma del lienzo (#146).
    val renderTurns = (cropWorking ?: geometry).quarterTurns
    val windowKey = geometry.straightenDeg.toString() + "|t$renderTurns" +
        if (stack.edits.any { app.revela.core.FramePipeline.isWindowSensitive(it) }) {
            val g = geometry
            "|${g.cropLeft},${g.cropTop},${g.cropWidthNorm},${g.cropHeightNorm}"
        } else {
            ""
        }

    // `detectedFace` esta entre las claves porque la busqueda tarda y termina DESPUES del
    // primer render: sin ella, un look con capa de Retrato se quedaba pintado con el ovalo
    // de apano hasta que el usuario tocase cualquier otra cosa (#172).
    LaunchedEffect(base, stackVersion, workingAdj, workingPoint, workingVignette, activeTool, showOriginal, tuneParam, workingEdit, workingRemoval, overlayImages, maskTarget, maskInverted, maskStrokes, healSession, brushSession, windowKey, detectedFace, comparingTool, developBase, developReady, previewlessRaw, strokeX.isEmpty(), brushParam, brushAmount) {
        val b = currentBase() ?: return@LaunchedEffect
        renderJob?.cancel()
        // Con el ojo de la herramienta pulsado, la pila de antes de abrirla (#370). Exige
        // herramienta abierta: el flag podria quedarse en true si la barra desaparece con
        // el dedo encima, y fuera de una herramienta el ojo es el otro, el del original.
        val comparandoHerramienta = comparingTool && ToolCompare.offered(activeTool?.id)
        val snapshotStack = ToolCompare.stack(renderStack(), toolOpenStack, comparandoHerramienta, hiddenLayers)
        val quarter = renderTurns
        val snapshotGeometry = geometry.copy(quarterTurns = quarter)
        val mezclas = loadedOverlays()
        renderJob = scope.launch(Dispatchers.Default) {
            val bmp = PreviewRender.render(
                b, snapshotStack, quarter, showOriginal, snapshotGeometry,
                mezclas, detectedFace
            )
            preview = bmp
            previewBakedDeg = snapshotGeometry.totalRotationDeg
            previewBakedTurns = quarter
            previewGeometry = snapshotGeometry
        }
    }

    // Previa en vivo del trazo en curso (#455), en Pincel y en la mascara de capa. El render
    // de arriba cancela el anterior a cada cambio: con un punto nuevo por evento de arrastre
    // no acabaria ninguno hasta levantar el dedo. Aqui se encadenan: mientras uno pinta se
    // juntan los puntos que lleguen, y al acabar se lanza otro con el trazo mas reciente.
    // Al vaciarse el trazo (aplicar, descartar, levantar en la mascara) manda el de arriba,
    // que tiene strokeX.isEmpty() entre sus claves.
    LaunchedEffect(activeTool) {
        if (!app.revela.core.LiveStroke.previews(activeTool?.id)) return@LaunchedEffect
        snapshotFlow { strokeX.size }
            .filter { it > 0 }
            .conflate()
            .collect {
                val b = currentBase() ?: return@collect
                val snapshotStack = renderStack()
                val quarter = renderTurns
                val snapshotGeometry = geometry.copy(quarterTurns = quarter)
                val mezclas = loadedOverlays()
                val bmp = withContext(Dispatchers.Default) {
                    PreviewRender.render(
                        b, snapshotStack, quarter, showOriginal, snapshotGeometry,
                        mezclas, detectedFace
                    )
                }
                // Si el trazo ya se aplico o descarto mientras pintaba, este render es viejo.
                if (strokeX.isNotEmpty()) {
                    preview = bmp
                    previewBakedDeg = snapshotGeometry.totalRotationDeg
                    previewBakedTurns = quarter
                    previewGeometry = snapshotGeometry
                }
            }
    }

    // Superposicion roja del alcance selectivo (#424): se recalcula cuando cambia el radio
    // en curso del pellizco o la previa sobre la que se mide. Corre fuera del hilo principal,
    // como el render y el histograma, y se vacia al levantar los dedos.
    val resizingPoint = if (!pinchRadius.isNaN()) {
        stack.selectivePoints().getOrNull(activePoint)?.copy(radius = pinchRadius)
    } else {
        null
    }
    LaunchedEffect(resizingPoint, preview) {
        val pt = resizingPoint
        if (pt == null) {
            selectiveOverlay = null
            return@LaunchedEffect
        }
        val bmp = preview ?: return@LaunchedEffect
        val overlay = withContext(Dispatchers.Default) {
            val w = bmp.width
            val h = bmp.height
            val px = IntArray(w * h)
            bmp.getPixels(px, 0, w, 0, 0, w, h)
            val pesos = app.revela.core.SelectiveOverlay.weights(px, w, h, pt)
            android.graphics.Bitmap.createBitmap(
                app.revela.core.SelectiveOverlay.tint(pesos), w, h,
                android.graphics.Bitmap.Config.ARGB_8888
            ).asImageBitmap()
        }
        selectiveOverlay = overlay
    }

    // Miniaturas del carrusel de estilos (se regeneran al cambiar foto o pila, y tambien al
    // cargarse las 2as fotos: hasta entonces la tira estaria pintando otra foto distinta)
    LaunchedEffect(base, stackVersion, overlayImages, geometry, developBase, developReady, previewlessRaw) {
        val b = currentBase() ?: return@LaunchedEffect
        val edits = renderStack()
        val g = geometry
        val mezcla = loadedOverlays()
        launch(Dispatchers.Default) {
            lookThumbs = app.revela.render.ThumbRender.looks(b, edits, mezcla, g)
        }
    }

    // La cara elegida depende del encuadre: recortar a una persona de un grupo tiene que
    // cambiarla, y para eso no hace falta volver a buscar, solo volver a elegir (#300).
    LaunchedEffect(detectedFaces, geometry, base) {
        val todas = detectedFaces ?: return@LaunchedEffect
        val b = base ?: return@LaunchedEffect
        val elegida = app.revela.core.FaceChoice.best(todas, b.width, b.height, geometry)
        if (elegida != detectedFace) {
            detectedFace = elegida
        }
    }

    // Histograma del preview actual (48 tramos de luminancia), de lo que se VE: el bitmap de
    // la previa es el lienzo entero, porque el recorte lo aplica el visor y no el render, asi
    // que hay que acotarlo a la ventana o se cuenta lo que el recorte ya tiro (#297).
    // `geometry` esta entre las claves porque confirmar un encuadre no cambia el bitmap
    // cuando ningun edit es sensible a la ventana: sin ella el histograma se quedaria
    // midiendo el encuadre anterior sobre el mismo bitmap.
    LaunchedEffect(preview, previewGeometry, geometry, showOriginal) {
        val bmp = preview ?: return@LaunchedEffect
        val baked = previewGeometry ?: return@LaunchedEffect
        // Comparar es lo original, sin recortar: es lo que el boton de comparar enseña.
        val g = if (showOriginal) null
        else app.revela.core.Histogram.measured(geometry, baked)
        launch(Dispatchers.Default) {
            val w = bmp.width
            val h = bmp.height
            val px = IntArray(w * h)
            bmp.getPixels(px, 0, w, 0, 0, w, h)
            histBins = app.revela.core.Histogram.of(
                px, w, h, g?.let { app.revela.core.FrameWindow.of(it, w, h) }
            )
        }
    }

    // Una capa oculta es siempre una capa que existe: ocultar no borra el edit, solo deja
    // de pintarlo. Todo lo que quede fuera de la pila sobra, y dejarlo tiene consecuencias
    // porque la clave es la herramienta y no esa capa concreta: deshacer, revertir o
    // aplicar un estilo reemplazan la pila, y la siguiente capa de esa herramienta naceria
    // oculta (#118). Mantener la invariante aqui, en vez de en cada sitio que toca la pila,
    // es lo que hace que no haya una proxima puerta; y de paso repara lo ya escrito en
    // disco por las versiones que tenian el fallo.
    LaunchedEffect(stackVersion) {
        val pruned = LayerList.prunedHidden(stack.layerIds, hiddenLayers)
        if (pruned != hiddenLayers) {
            hiddenLayers = pruned
            persistHidden()
        }
    }

    // Las 2as fotos de la doble exposicion las manda cada capa, y de cargarlas se encarga
    // SOLO este sitio: el selector, reabrir la sesion al dia siguiente y deshacer la capa
    // pasan todos por aqui (#126, #416). La capa guarda la URI; esto es lo que hay cargado
    // de cada una, y se suelta en cuanto su capa deja de existir para no crecer sin tope.
    LaunchedEffect(stackVersion, workingEdit) {
        // Todas las capas de doble exposicion vivas, con la que se esta tocando encima. Va por
        // la pila entera y no por el render: una capa oculta sigue existiendo, y soltar su
        // foto para recargarla al volver a mostrarla no aporta nada (#416).
        val edits = stack.edits + listOfNotNull(workingEdit as? Edit.DoubleExpo)
        val needed = Edit.DoubleExpo.neededUris(edits).toSet()
        // Se sueltan las fotos de capas que ya no estan.
        val stale = Edit.DoubleExpo.staleUris(overlayImages, edits)
        if (stale.isNotEmpty()) overlayImages = overlayImages - stale
        // Y se cargan las que faltan.
        for (uri in needed) {
            if (overlayImages.containsKey(uri)) continue
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    PreviewRender.decode(context.contentResolver, uri.toUri())
                }.getOrNull()
            }
            if (loaded != null) {
                overlayImages = overlayImages + (uri to loaded)
            } else {
                // La 2a foto ya no esta. Se dice y se recuerda el fallo para no reintentar en
                // cada repintado, en vez de dejar una capa que no pinta nada y que el editor
                // sigue ofreciendo enmascarar: eso era el fallo (#126).
                overlayImages = overlayImages + (uri to null)
                Toast.makeText(
                    context, resources.getString(R.string.second_photo_missing), Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    // Autoapagado del snackbar de AUTO
    LaunchedEffect(showAutoSnack) {
        if (showAutoSnack) {
            delay(4000)
            showAutoSnack = false
        }
    }

    // Miniaturas de los estilos personalizados
    LaunchedEffect(base, stackVersion, customStyles, geometry, developBase, developReady, previewlessRaw) {
        val b = currentBase() ?: return@LaunchedEffect
        val g = geometry
        launch(Dispatchers.Default) {
            val map = mutableMapOf<String, ImageBitmap>()
            for (cs in customStyles) {
                val st = runCatching { EditStack.fromJson(cs.editsJson) }.getOrNull() ?: continue
                // Ninguna capa oculta: esto ensena como es ESE estilo, no el estado del
                // editor, asi que lo que el usuario tenga oculto ahora no pinta nada aqui.
                // La segunda foto SI: hay estilos cuyo unico efecto es esa mezcla, y sin ella
                // la miniatura ensenaba la foto casi sin tocar y al tocarla cambiaba. La
                // tarjeta de la biblioteca ya la pintaba, asi que el carrusel contaba otra
                // cosa que el resto de la app (#198).
                map[cs.id] = app.revela.render.ThumbRender.forEdits(
                    b, st, emptySet(), styleOverlays.forEdits(st.edits), g
                )
            }
            customThumbs = map
        }
    }

    Box(
        // Solo se mide: de aqui sale el origen al que referir la barra superior, que es un
        // overlay de esta misma caja (#254). No cambia el layout.
        modifier = Modifier.onGloballyPositioned { editorRootTopWinPx = it.boundsInWindow().top }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Ui.bg)
                .statusBarsPadding()
        ) {
        val toolsPanelOpen = activeTool == null && bottomTab == BottomTab.TOOLS && base != null
        // Ventana ancha (tableta, plegable abierto, ventana de escritorio): la franja de
        // abajo se va a una columna lateral y la foto se queda con el resto del alto
        // (#225). Todo lo que cambia de sitio esta marcado con "wide" mas abajo.
        // La forma de la foto entra en la decision (#241): la foto va contenida en su caja,
        // asi que quitarle ancho (columna) o alto (franja) no le cuesta lo mismo segun como
        // sea de alta. Se mide lo que se DIBUJA: la previa trae los cuartos de vuelta
        // horneados y el recorte sale de la geometria confirmada, que no cambia mientras se
        // arrastra dentro de Crop (ahi se ensena la foto entera con el marco encima), asi
        // que la pantalla no se reorganiza a mitad de gesto.
        val (wide, sideColumnW) = editorShape(
            app.revela.core.WideLayout.drawnAspect(
                preview?.width ?: base?.width ?: 0,
                preview?.height ?: base?.height ?: 0,
                geometry.cropWidthNorm,
                geometry.cropHeightNorm
            )
        )
        // Geometria real medida en runtime, en coordenadas del Box padre (el de
        // weight(1f)) que contiene la caja de la foto y el cajon de Herramientas.
        var editorBoxBottomWinPx by remember { mutableFloatStateOf(Float.NaN) }
        var editorBoxTopWinPx by remember { mutableFloatStateOf(Float.NaN) }
        // Los lados de esa misma caja: con ellos y el ancho de la columna lateral sale el
        // centro horizontal del encuadre, que es donde se centra la foto (#250).
        var editorBoxLeftWinPx by remember { mutableFloatStateOf(Float.NaN) }
        var editorBoxRightWinPx by remember { mutableFloatStateOf(Float.NaN) }
        // Alto DIBUJADO de la foto (px): tamano de la imagen con su escala cover y
        // el zoom del usuario. Se publica desde el layout de la foto.
        var photoDrawnHpx by remember { mutableFloatStateOf(Float.NaN) }
        // Lo mismo en ancho. Solo lo usa la sombra de la barra (#250): para saber donde
        // acaba la foto por los lados y no manchar el fondo de la app.
        var photoDrawnWpx by remember { mutableFloatStateOf(Float.NaN) }
        // Alto de LAYOUT del cajon: es lo que mide su contenido (sin estirarlo), y con
        // el se calcula cuanto tiene que subir la foto.
        var panelHWinPx by remember { mutableFloatStateOf(Float.NaN) }
        // Alto de la rejilla ENTERA, sin scroll (intrinseco): con el se decide si la foto
        // tiene que encoger para que el cajon salga completo (#494).
        var panelNaturalHpx by remember { mutableFloatStateOf(Float.NaN) }
        // Borde SUPERIOR del panel de la herramienta activa, en coordenadas de
        // ventana. Se guarda la posicion y no el alto porque ese panel no cuelga del
        // mismo contenedor que la foto: restar su alto del fondo de la caja daba un
        // borde 300 px por debajo del real (medido: alto 1113 con el panel empezando
        // en 976, no en 1287).
        var toolPanelTopWinPx by remember { mutableFloatStateOf(Float.NaN) }
        // Alto visible de la caja de recorte (px): es lo que de verdad se ve de la
        // foto, que con un encuadre aplicado es MENOS que la foto dibujada.
        var viewportBoxHpx by remember { mutableFloatStateOf(Float.NaN) }
        /** Ancho visible de la caja de recorte (px), para la sombra de la barra (#250). */
        var viewportBoxWpx by remember { mutableFloatStateOf(Float.NaN) }
        // Separacion real (px de pantalla) entre el borde inferior de la foto y el
        // cajon de Herramientas.
        val fotoCajonMargenPx = 10f
        val layoutDensity = LocalDensity.current
        // Con el cajon abierto la foto SUBE hasta el tope superior de la zona sin
        // cambiar de tamano, y el panel se queda con TODO el hueco de debajo (puede
        // mostrar mas de 4 filas). Todo se calcula con ARITMETICA (centro del
        // encuadre +/- alto dibujado) y no con boundsInWindow de la foto: esas
        // cotas vienen RECORTADAS por los clipToBounds, y usarlas aqui realimenta
        // el desplazamiento (la foto se iba fuera de la pantalla).
        // Centro del encuadre: la caja de la foto esta centrada en el area LIBRE (la
        // zona menos la franja inferior de 104dp), no en el area completa; por eso se
        // resta media franja al centro de la zona. NO se mide con boundsInWindow: esa
        // caja lleva aplicado el propio desplazamiento del cajon y realimentaria el
        // calculo (convergia a la mitad del desplazamiento).
        // En ancho no hay franja inferior que descontar: lo que ceda la foto lo cede de
        // ancho, a la columna lateral, y vertical se queda con la zona entera.
        val franjaHpx = if (wide) 0f else {
            with(layoutDensity) { app.revela.core.LooksStrip.BAND_DP.dp.toPx() }
        }
        // Centro del visor con la foto EN REPOSO: ni la ampliacion ni el arrastre del
        // usuario cuentan aqui. Sumar `viewOffset.y` realimentaba el ajuste (arrastrar
        // movia el hueco libre, que movia la foto, que movia el hueco): medido con la foto
        // ampliada en Sanacion, 200 px de arrastre desplazaban el recuadro del navegador
        // 218, mas de lo que mide el propio navegador (#307).
        val viewportCenterYpx =
            (editorBoxTopWinPx + editorBoxBottomWinPx - franjaHpx) / 2f
        // Alto que la foto OCUPA en pantalla: el de layout por la ampliacion del usuario.
        // El ajuste a la banda libre, en cambio, se hace con el de layout a secas, porque
        // si contara la ampliacion se realimentaria: ampliar encogeria la foto, lo que
        // dejaria mas hueco, lo que la volveria a ampliar (#307).
        val photoDrawnHscaledPx = photoDrawnHpx * viewScale
        val photoTopPx = viewportCenterYpx - photoDrawnHscaledPx / 2f
        val photoBottomPx = viewportCenterYpx + photoDrawnHscaledPx / 2f
        val geomReady = !photoDrawnHpx.isNaN() &&
            !editorBoxTopWinPx.isNaN() && !editorBoxBottomWinPx.isNaN()
        // El cajon mide lo que mide su contenido, sin estirarlo hasta abajo (eso dejaba
        // un hueco muerto bajo la ultima fila). La foto sube SOLO lo justo para quedar
        // fotoCajonMargenPx por encima del cajon, sin irse al techo. Su alto maximo es
        // el hueco que quedaria con la foto pegada arriba; si el contenido no cabe ahi,
        // la rejilla mantiene su scroll interno.
        val toolsPanelMaxH = if (wide) {
            // En la columna lateral la rejilla no le quita sitio a la foto: puede usar
            // todo el alto que tenga la columna y quedarse con su scroll interno.
            if (!geomReady) Dp.Infinity
            else with(layoutDensity) { (editorBoxBottomWinPx - editorBoxTopWinPx).toDp() }
        } else if (!geomReady) {
            266.dp // valor de referencia mientras no hay medida
        } else {
            // Si la rejilla entera no cabe debajo de la foto subida (plegable abierto, casi
            // cuadrado), el cajon sale completo y la foto encoge mas abajo (#494).
            with(layoutDensity) {
                app.revela.core.ToolsDrawerFit.panelMaxH(
                    editorBoxBottomWinPx - editorBoxTopWinPx,
                    photoDrawnHscaledPx,
                    panelNaturalHpx,
                    fotoCajonMargenPx
                ).toDp()
            }
        }
        // La foto ni subida al tope cabe encima del cajon: se encoge a la banda libre con el
        // mismo encaje que los paneles de herramienta, en vez de trasladarse (#494).
        val drawerFitActive = toolsPanelOpen && !wide && geomReady &&
            app.revela.core.ToolsDrawerFit.photoNeedsFit(
                editorBoxBottomWinPx - editorBoxTopWinPx,
                photoDrawnHscaledPx,
                panelHWinPx,
                fotoCajonMargenPx
            )
        // La foto solo tiene que apartarse del cajon cuando el cajon le viene por debajo.
        val toolsShiftPx = if (wide || drawerFitActive) 0f else if (!geomReady || panelHWinPx.isNaN()) {
            0f
        } else {
            val panelTopPx = editorBoxBottomWinPx - panelHWinPx
            (photoBottomPx - (panelTopPx - fotoCajonMargenPx))
                .coerceIn(0f, (photoTopPx - editorBoxTopWinPx).coerceAtLeast(0f))
        }
        // Desplazamiento animado. Se aplica a la CAJA DEL ENCUADRE (no a la foto de
        // dentro): la ventana de recorte viaja con la foto, asi subirla no la corta.
        val toolsShiftDp by animateDpAsState(
            targetValue = if (toolsPanelOpen) with(layoutDensity) { toolsShiftPx.toDp() } else 0.dp,
            animationSpec = tween(280, easing = FastOutSlowInEasing),
            label = "toolsShift"
        )
        val toolsShiftPxC = with(layoutDensity) { toolsShiftDp.toPx() }

        // Ajuste de la foto al hueco que deja el panel de la herramienta activa (#46).
        //
        // El panel se dibuja como overlay pegado abajo y la foto se quedaba a su
        // tamano: con los paneles altos (blanco y negro, desenfoque de lente) tapaba
        // la mitad inferior, asi que la vista previa dejaba de mostrar media foto. Lo
        // que se hace es ENCOGERLA hasta que entre entera en la banda libre y
        // recentrarla en ella. No se toca el tamano de la caja ni el del panel: la
        // escala va en la misma capa que el zoom, asi los toques sobre la foto siguen
        // llegando en coordenadas sin transformar y la correspondencia con el pixel de
        // la imagen no cambia.
        val photoVisibleHpx = when {
            photoDrawnHpx.isNaN() -> Float.NaN
            viewportBoxHpx.isNaN() -> photoDrawnHpx
            // Con encuadre, la foto dibujada es mas alta que su ventana de recorte:
            // lo que hay que encajar es la ventana, que es lo que se ve.
            else -> minOf(photoDrawnHpx, viewportBoxHpx)
        }
        // La banda libre va de debajo de la barra superior al techo del panel. Antes
        // empezaba donde la foto ya estaba, que es bastante mas abajo porque la foto
        // viene centrada en la caja menos la franja de 104dp: con un panel alto se
        // descartaba media pantalla de sitio ANTES de calcular el encaje y la vista
        // previa quedaba en miniatura con una banda muerta encima (#79).
        //
        // La razon de no usar el borde del Box sigue siendo valida: la barra superior
        // es un overlay dentro de esta misma caja, asi que la foto se le meteria
        // debajo. Por eso se mide la barra en vez de suponer donde acaba.
        val photoTopBeforeFitPx = viewportCenterYpx - photoVisibleHpx / 2f
        val fitBandTopPx = if (topBarBottomWinPx.isNaN()) {
            photoTopBeforeFitPx
        } else {
            minOf(photoTopBeforeFitPx, topBarBottomWinPx + fotoCajonMargenPx)
        }
        val fitBandBottomPx = toolPanelTopWinPx - fotoCajonMargenPx
        // Con el cajon de Herramientas la banda va del techo de la zona (la barra superior
        // no se pinta con el cajon abierto) al borde superior del cajon (#494).
        val drawerBandTopPx = editorBoxTopWinPx
        val drawerBandBottomPx = editorBoxBottomWinPx - panelHWinPx - fotoCajonMargenPx
        val toolFitActive = (activeTool != null && geomReady &&
            !toolPanelTopWinPx.isNaN() && !photoVisibleHpx.isNaN() &&
            fitBandBottomPx > fitBandTopPx) ||
            (drawerFitActive && !photoVisibleHpx.isNaN() && drawerBandBottomPx > drawerBandTopPx)
        val bandTopPx = if (drawerFitActive) drawerBandTopPx else fitBandTopPx
        val bandBottomPx = if (drawerFitActive) drawerBandBottomPx else fitBandBottomPx
        val toolFitScaleTarget = if (!toolFitActive) {
            1f
        } else {
            app.revela.core.ViewportMath.fitScale(photoVisibleHpx, bandBottomPx - bandTopPx)
        }
        // La capa escala respecto al centro, asi que escalar sola deja la foto
        // centrada donde estaba. Lo que se quiere es centrarla en la banda libre: asi
        // el aire sobrante queda repartido arriba y abajo en vez de acumulado encima.
        val toolFitShiftTarget = if (!toolFitActive) {
            0f
        } else {
            app.revela.core.ViewportMath.fitShiftCentered(
                viewportCenterYpx, bandTopPx, bandBottomPx
            )
        }
        val toolFitScale by animateFloatAsState(
            targetValue = toolFitScaleTarget,
            animationSpec = tween(220, easing = FastOutSlowInEasing),
            label = "toolFitScale"
        )
        val toolFitShiftPx by animateFloatAsState(
            targetValue = toolFitShiftTarget,
            animationSpec = tween(220, easing = FastOutSlowInEasing),
            label = "toolFitShift"
        )

        // Donde queda la foto DIBUJADA, en coordenadas de ventana, para que la barra de
        // arriba sepa que trozo de ella tiene foto debajo (#250). Se calcula aqui, con
        // las mismas piezas que usa el layout, en vez de medirse: `boundsInWindow` del
        // nodo de la foto viene recortado por los `clipToBounds` de arriba y ademas lleva
        // ya aplicada la capa, que es justo lo que realimenta el calculo (gotchas (a) y
        // (f) de la bitacora). La escala y el desplazamiento de encaje van aqui a mano
        // porque viven en la capa, no en el layout.
        val sideColumnWpx = with(layoutDensity) { (if (wide) sideColumnW else 0.dp).toPx() }
        val photoVisibleWpx = when {
            photoDrawnWpx.isNaN() -> Float.NaN
            viewportBoxWpx.isNaN() -> photoDrawnWpx
            else -> minOf(photoDrawnWpx, viewportBoxWpx)
        }
        // En ancho el encuadre le cede sitio a la columna lateral, asi que su centro ya
        // no es el centro de la caja. Los 16dp de margen son iguales a los dos lados y se
        // cancelan.
        val photoCenterXpx =
            (editorBoxLeftWinPx + editorBoxRightWinPx - sideColumnWpx) / 2f + viewOffset.x
        val photoCenterYpx = viewportCenterYpx - toolsShiftPxC - toolFitShiftPx
        val photoHalfWpx = photoVisibleWpx * toolFitScale / 2f
        val photoHalfHpx = photoVisibleHpx * toolFitScale / 2f
        SideEffect {
            photoWinLeftPx = photoCenterXpx - photoHalfWpx
            photoWinRightPx = photoCenterXpx + photoHalfWpx
            photoWinTopPx = photoCenterYpx - photoHalfHpx
            photoWinBottomPx = photoCenterYpx + photoHalfHpx
        }

        // Traslacion suave SOLO con el cajon de Herramientas: la foto SUBE sin
        // cambiar de tamano hasta quedar ~10px (reales) por encima del borde
        // superior del cajon. Con Estilos o la barra de favoritos no se mueve
        // (target 0). El calculo de la traslacion esta junto a la imagen.
        Box(modifier = Modifier
            .weight(1f)
            .onGloballyPositioned {
                val b = it.boundsInWindow()
                editorBoxBottomWinPx = b.bottom
                editorBoxTopWinPx = b.top
                editorBoxLeftWinPx = b.left
                editorBoxRightWinPx = b.right
            }
        ) {
        // El encuadre se contiene en el area LIBRE: la franja inferior (favoritos,
        // carrusel de Estilos o el cajon de Herramientas) es un overlay solido de
        // 104dp pegado abajo y TAPARIA la foto si esta ocupara todo el alto. En
        // apaisado la foto contenida llenaba el alto y la franja le recortaba la
        // mitad inferior. Con el padding inferior la foto siempre queda entera
        // encima de la franja, con su tamaño intacto (el cajon sigue subiendo
        // hasta 10px bajo la foto con el desplazamiento ya existente).
        BoxWithConstraints(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .fillMaxHeight()
                .padding(
                    start = 16.dp,
                    top = 14.dp,
                    // En ancho la banda esta al lado, no debajo: lo que hay que
                    // reservarle es ancho, y el alto entero vuelve a ser de la foto.
                    end = 16.dp + if (wide) sideColumnW else 0.dp,
                    bottom = 14.dp + if (!wide && base != null) {
                        app.revela.core.LooksStrip.BAND_DP.dp
                    } else {
                        0.dp
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            val density = LocalDensity.current
            val viewportWpx = constraints.maxWidth.toFloat()
            val viewportHpx = constraints.maxHeight.toFloat()

            val b = base
            val bmp = if (showOriginal) originalBitmap else preview
            if (b == null || bmp == null) {
                Button(onClick = {
                    pickerLauncher.launch("image/*")
                }) { Text(stringResource(R.string.open_photo)) }
            } else {
                val inCrop = activeTool == EditorTool.CROP
                // Recortar, Perspectiva y Expandir trabajan sobre el lienzo entero y por
                // eso lo ensenan entero: el recorte queda suspendido mientras estan
                // abiertas, dibujado como recuadro en vez de aplicado al visor (#294).
                val wholeCanvas = app.revela.core.ViewportMath.showsWholeCanvas(activeTool?.id)
                // En Girar el enderezado con el dedo (#396) va en la misma copia de trabajo
                // que Recortar, y el visor la gira en vivo antes de comprometerla.
                val g = cropWorking
                    ?: (if (activeTool == EditorTool.ROTATE) workingGeometry else null)
                    ?: geometry

                // Cuartos de vuelta y forma del lienzo: los dos se miden contra el bitmap
                // que hay en pantalla, no contra la foto base. Expand agranda el lienzo
                // (#143) y el bitmap ya lo trae; la base no sabe nada de eso.
                val bakedTurns = if (showOriginal) 0 else previewBakedTurns
                val pendingTurns = app.revela.core.ViewportMath.pendingTurns(g.quarterTurns, bakedTurns)
                val frameAspect =
                    app.revela.core.ViewportMath.canvasAspect(bmp.width, bmp.height, pendingTurns)

                val viewportAspect = app.revela.core.ViewportMath.viewportAspect(
                    frameAspect, g.cropWidthNorm, g.cropHeightNorm, wholeCanvas
                )

                var w = viewportWpx
                var h = w / viewportAspect
                if (h > viewportHpx) {
                    h = viewportHpx
                    w = h * viewportAspect
                }

                // Sistema de coordenadas de los OVERLAYS (puntos selectivos, pinceles,
                // centro de la vineta y del desenfoque): todos son matchParentSize de la
                // caja de la foto, que mide w x h. Dividir por el area disponible, que es
                // mas alta, encogia la coordenada vertical: medido, un toque al 11,8% de
                // la foto se guardaba como 9,1%, casi 30 px de imagen mas arriba (#46).
                val photoBoxW = w
                val photoBoxH = h

                val frameW = app.revela.core.ViewportMath.frameSide(w, g.cropWidthNorm, wholeCanvas)
                val frameH = app.revela.core.ViewportMath.frameSide(h, g.cropHeightNorm, wholeCanvas)
                // Lo que le queda por girar al bitmap que hay en pantalla. La previa trae los
                // cuartos de vuelta y el enderezado YA horneados (#140), asi que normalmente
                // es 0 y la foto se dibuja recta; mientras se arrastra el enderezado es la
                // diferencia con el ultimo render, que es lo que hace que el gesto se vea
                // fluido sin esperar a que el render acabe. La original no lleva nada
                // horneado, asi que ahi sigue siendo el giro entero.
                val bakedDeg = if (showOriginal) 0f else previewBakedDeg
                val pendingDeg = g.totalRotationDeg - bakedDeg
                val cover = coverScale(pendingDeg, frameAspect)
                // La caja del encuadre desborda el visor y `requiredSize` la centra; esto
                // es lo que falta desde ese centrado hasta el recorte pedido (#129).
                val offsetXpx = app.revela.core.ViewportMath.cropOffset(
                    frameW, g.cropLeft, g.cropWidthNorm, wholeCanvas
                )
                val offsetYpx = app.revela.core.ViewportMath.cropOffset(
                    frameH, g.cropTop, g.cropHeightNorm, wholeCanvas
                )
                val offsetXdp = with(density) { offsetXpx.toDp() }
                val offsetYdp = with(density) { offsetYpx.toDp() }
                val frameWdp = with(density) { frameW.toDp() }
                val frameHdp = with(density) { frameH.toDp() }
                val boxWdp = with(density) { w.toDp() }
                val boxHdp = with(density) { h.toDp() }
                // La caja de la imagen se mide en el aspecto del bitmap que hay dentro: la
                // previa ya viene girada (su aspecto es el del encuadre), la original no, y
                // para esa hay que pedir la caja traspuesta y dejar que el giro la encaje.
                // Es el mismo criterio que `pendingDeg`, con los cuartos en vez de grados:
                // la original no lleva ninguno horneado, y dentro de Crop puede haber uno
                // sin confirmar que el render todavia no ha visto.
                val oddTurnsImg = pendingTurns % 2 == 1
                val imgWdp = if (oddTurnsImg) frameHdp else frameWdp
                val imgHdp = if (oddTurnsImg) frameWdp else frameHdp

                val toolNow = activeTool
                // Si el punto sobre la foto de la herramienta activa esta seleccionado
                // (azul) o deseleccionado (gris) (#447). Solo lo usan las tres herramientas
                // con punto; para el resto no cambia el reparto del pellizco.
                val dotSelected = when (toolNow) {
                    EditorTool.SELECTIVE -> activePoint >= 0
                    EditorTool.VIGNETTE -> vignetteSelected
                    EditorTool.LENS_BLUR -> lensBlurSelected
                    else -> false
                }
                // Manten pulsado para ver la original (#423): solo en la pantalla
                // principal, sin herramienta abierta. El detector del visor puede seguir
                // vivo al abrir una herramienta (sus claves no cambian), asi que la
                // condicion se lee por referencia, que siempre trae el valor de ahora.
                // Manten pulsado: sin herramienta, la original (#423); dentro de una, la
                // imagen de antes de abrirla, el mismo estado que el ojo de la barra (#441).
                val holdEnabled = rememberUpdatedState(
                    toolNow == null || ToolCompare.holdOffered(toolNow.id)
                )
                val holdInTool = rememberUpdatedState(toolNow != null)
                val setHold: (Boolean) -> Unit = { on ->
                    if (holdInTool.value) comparingTool = on else showOriginal = on
                }
                Box(
                    modifier = Modifier
                        .requiredSize(boxWdp, boxHdp)
                        // ORDEN IMPORTANTE: la capa va ANTES del recorte. Si el
                        // graphicsLayer queda por dentro de clipToBounds, la ventana de
                        // recorte se queda quieta y la foto sube RECORTADA (solo se veia
                        // una franja). Con la capa fuera, recorte y contenido viajan
                        // juntos: la foto se ve entera al desplazarse.
                        .graphicsLayer {
                            scaleX = viewScale * toolFitScale
                            scaleY = viewScale * toolFitScale
                            translationX = viewOffset.x
                            translationY = viewOffset.y - toolsShiftPxC - toolFitShiftPx
                        }
                        .onGloballyPositioned { coords ->
                            // Alto de layout de la ventana de recorte, SIN la escala de
                            // ajuste y SIN la ampliacion del usuario: si se midiera ya
                            // escalado, encoger la foto agrandaria el hueco y el calculo
                            // se realimentaria. Quien necesite el tamano en pantalla lo
                            // multiplica por `viewScale` donde haga falta (#307).
                            viewportBoxHpx = coords.size.height.toFloat()
                            viewportBoxWpx = coords.size.width.toFloat()
                        }
                        .clipToBounds()
                        .then(
                            // Ampliar, arrastrar y doble toque, tambien con una herramienta
                            // abierta mientras esa herramienta no tenga ya dueno para los
                            // dos dedos (#307).
                            //
                            // Va en el PADRE y escuchando el pase Initial, que es el unico
                            // que recorre de fuera hacia dentro. Los otros dos caminos
                            // estan medidos y no valen: en el pase Main el padre mira
                            // DESPUES que sus overlays, asi que el arrastre de la
                            // herramienta se quedaba el gesto entero y el pellizco no
                            // ampliaba nada; y un overlay hermano por encima deja CIEGO al
                            // de la herramienta, porque en Compose un `pointerInput` no
                            // comparte el reparto del toque con sus hermanos (medido: un
                            // trazo de Sanacion dejaba de guardarse, la pila se quedaba
                            // vacia donde antes salia `heal`).
                            //
                            // Con un solo dedo mira y NO consume, de modo que el gesto de
                            // cada herramienta sigue su camino intacto; en cuanto aparece
                            // el segundo, consume y el trazo a medias se cancela solo.
                            if (app.revela.core.ZoomNavigator.allowsViewportPinch(toolNow?.id, dotSelected)) {
                                Modifier.pointerInput(b, g, frameW, frameH, w, h) {
                                    // Hora y sitio del toque anterior, para contar el doble
                                    // toque a mano: `detectTapGestures` se queda el `down`
                                    // nada mas verlo y dejaria sin tocar a la herramienta.
                                    var tapAnteriorMs = 0L
                                    var tapAnteriorPos = Offset.Zero
                                    awaitEachGesture {
                                        val down = awaitFirstDown(
                                            requireUnconsumed = false,
                                            pass = PointerEventPass.Initial
                                        )
                                        var dosDedos = false
                                        var arrastrado = false
                                        var mantuvo = false
                                        var finMs = down.uptimeMillis
                                        // Manten pulsado para ver la original (#423): la
                                        // misma bandera que el ojo, pero desde la propia
                                        // foto. El dedo se cuenta a mano igual que el doble
                                        // toque, y la maquina de estados vive en core para
                                        // poder probarla sola.
                                        var hold = app.revela.core.HoldOriginal.State()
                                        var ahoraMs = down.uptimeMillis
                                        if (holdEnabled.value) {
                                            hold = app.revela.core.HoldOriginal.down(ahoraMs)
                                        }
                                        while (true) {
                                            // Mientras se espera el timeout y el dedo no se
                                            // mueve, `awaitPointerEvent` se quedaria callado
                                            // para siempre: el timeout lo despierta con el
                                            // tiempo que queda.
                                            val ev = if (hold.phase == app.revela.core.HoldOriginal.Phase.WAITING) {
                                                val queda = viewConfiguration.longPressTimeoutMillis -
                                                    (ahoraMs - hold.downAtMs)
                                                if (queda <= 0) {
                                                    hold = app.revela.core.HoldOriginal.tick(
                                                        hold, ahoraMs,
                                                        viewConfiguration.longPressTimeoutMillis
                                                    )
                                                    if (hold.showing) {
                                                        if (holdEnabled.value) {
                                                            mantuvo = true
                                                            setHold(true)
                                                        } else {
                                                            hold = app.revela.core.HoldOriginal.abort(hold)
                                                        }
                                                    }
                                                    continue
                                                }
                                                withTimeoutOrNull(queda) {
                                                    awaitPointerEvent(PointerEventPass.Initial)
                                                }
                                            } else {
                                                awaitPointerEvent(PointerEventPass.Initial)
                                            }
                                            if (ev == null) {
                                                hold = app.revela.core.HoldOriginal.tick(
                                                    hold,
                                                    hold.downAtMs + viewConfiguration.longPressTimeoutMillis,
                                                    viewConfiguration.longPressTimeoutMillis
                                                )
                                                if (hold.showing) {
                                                    if (holdEnabled.value) {
                                                        mantuvo = true
                                                        setHold(true)
                                                    } else {
                                                        hold = app.revela.core.HoldOriginal.abort(hold)
                                                    }
                                                }
                                                continue
                                            }
                                            ahoraMs = ev.changes.maxOf { it.uptimeMillis }
                                            val abajo = ev.changes.filter { it.pressed }
                                            if (abajo.size < 2) {
                                                if (abajo.isEmpty()) {
                                                    finMs = ev.changes.maxOf { it.uptimeMillis }
                                                    break
                                                }
                                                if ((abajo[0].position - down.position)
                                                        .getDistance() > viewConfiguration.touchSlop
                                                ) {
                                                    arrastrado = true
                                                    if (hold.showing) setHold(false)
                                                    hold = app.revela.core.HoldOriginal.abort(hold)
                                                    // Sin herramienta delante, el dedo no
                                                    // tiene otro cometido: arrastra la foto.
                                                    if (app.revela.core.ZoomNavigator
                                                            .allowsOneFingerPan(toolNow?.id, viewScale)
                                                    ) {
                                                        val pan1 = ev.calculatePan()
                                                        viewOffset = Offset(
                                                            x = app.revela.core.ZoomNavigator.clampTranslation(
                                                                frameW, w, offsetXpx, viewOffset.x,
                                                                app.revela.core.ZoomNavigator
                                                                    .panToScreen(pan1.x, viewScale),
                                                                viewScale
                                                            ),
                                                            y = app.revela.core.ZoomNavigator.clampTranslation(
                                                                frameH, h, offsetYpx, viewOffset.y,
                                                                app.revela.core.ZoomNavigator
                                                                    .panToScreen(pan1.y, viewScale),
                                                                viewScale
                                                            )
                                                        )
                                                        ev.changes.forEach { it.consume() }
                                                    }
                                                }
                                                continue
                                            }
                                            dosDedos = true
                                            if (hold.showing) setHold(false)
                                            hold = app.revela.core.HoldOriginal.abort(hold)
                                            val nueva = app.revela.core.ZoomNavigator
                                                .scaled(viewScale, ev.calculateZoom())
                                            val pan = ev.calculatePan()
                                            viewScale = nueva
                                            // El mismo desplazamiento del recorte que usa el
                                            // layout: con otro, la foto se sale del visor
                                            // por un lado y no por el otro.
                                            viewOffset = Offset(
                                                x = app.revela.core.ZoomNavigator.clampTranslation(
                                                    frameW, w, offsetXpx, viewOffset.x,
                                                    app.revela.core.ZoomNavigator
                                                        .panToScreen(pan.x, nueva),
                                                    nueva
                                                ),
                                                y = app.revela.core.ZoomNavigator.clampTranslation(
                                                    frameH, h, offsetYpx, viewOffset.y,
                                                    app.revela.core.ZoomNavigator
                                                        .panToScreen(pan.y, nueva),
                                                    nueva
                                                )
                                            )
                                            ev.changes.forEach { it.consume() }
                                        }
                                        // Al levantar el dedo el manten termina: la
                                        // original se suelta si estaba puesta.
                                        if (hold.showing) setHold(false)

                                        // El doble toque se decide con el gesto ya visto
                                        // entero, para no haber consumido nada por el
                                        // camino (#306).
                                        if (!dosDedos && !arrastrado && !mantuvo) {
                                            val doble = app.revela.core.ZoomNavigator.isDoubleTap(
                                                gapMs = down.uptimeMillis - tapAnteriorMs,
                                                distancePx = (down.position - tapAnteriorPos)
                                                    .getDistance(),
                                                timeoutMs = viewConfiguration.doubleTapTimeoutMillis,
                                                slopPx = viewConfiguration.touchSlop * 2f
                                            )
                                            if (tapAnteriorMs > 0L && doble) {
                                                tapAnteriorMs = 0L
                                                val target = app.revela.core.ZoomNavigator
                                                    .doubleTapScale(viewScale)
                                                viewScale = target
                                                viewOffset =
                                                    if (target <= app.revela.core.ZoomNavigator.MIN_SCALE) {
                                                        Offset.Zero
                                                    } else {
                                                        // Lo que el dedo senalaba se queda
                                                        // bajo el dedo; por el centro se
                                                        // iria de la pantalla justo lo que
                                                        // se queria mirar.
                                                        Offset(
                                                            x = app.revela.core.ZoomNavigator.clampTranslation(
                                                                frameW, w, offsetXpx, 0f,
                                                                app.revela.core.ZoomNavigator
                                                                    .focusTranslation(down.position.x, w, target),
                                                                target
                                                            ),
                                                            y = app.revela.core.ZoomNavigator.clampTranslation(
                                                                frameH, h, offsetYpx, 0f,
                                                                app.revela.core.ZoomNavigator
                                                                    .focusTranslation(down.position.y, h, target),
                                                                target
                                                            )
                                                        )
                                                    }
                                            } else {
                                                tapAnteriorMs = finMs
                                                tapAnteriorPos = down.position
                                            }
                                        } else {
                                            tapAnteriorMs = 0L
                                        }
                                    }
                                }
                            } else {
                                Modifier
                            }
                        )
                ) {
                    Box(
                        modifier = Modifier
                            .requiredSize(frameWdp, frameHdp)
                            .absoluteOffset(offsetXdp, offsetYdp),
                        contentAlignment = Alignment.Center
                    ) {
                        // La foto NO se escala con el cajon: el desplazamiento se aplica
                        // a la caja del encuadre (ver graphicsLayer de arriba).
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = stringResource(R.string.editing_photo),
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier
                                .requiredSize(imgWdp, imgHdp)
                                .onGloballyPositioned { coords ->
                                    // Alto de layout de la foto por su escala cover, sin la
                                    // ampliacion del usuario (ver `photoDrawnHscaledPx`).
                                    photoDrawnHpx = coords.size.height * cover
                                    photoDrawnWpx = coords.size.width * cover
                                }
                                .graphicsLayer {
                                    rotationZ = pendingDeg
                                    scaleX = cover
                                    scaleY = cover
                                }
                        )
                    }

                    // Las tres herramientas que ponen tiradores contra el borde de la foto
                    // le piden al sistema que no se quede con el gesto de atras (#151).
                    if (toolNow == EditorTool.CROP || toolNow == EditorTool.PERSPECTIVE ||
                        toolNow == EditorTool.EXPAND
                    ) {
                        EdgeGestureShield()
                    }

                    // Gestos por herramienta
                    when (toolNow) {
                        EditorTool.SELECTIVE -> {
                            val ptsNow = stack.selectivePoints()
                            val ptsNowRef = rememberUpdatedState(ptsNow)
                            // 🔥 Ni `activePoint` ni `selParam` pueden ser CLAVE del
                            // `pointerInput` del arrastre: el propio gesto cambia
                            // `activePoint` en su `onDragStart`, y cambiar una clave
                            // RECREA el detector, o sea cancela el gesto que lo ha
                            // cambiado. Por eso el primer arrastre sobre una marca que no
                            // estaba seleccionada no movia nada y el segundo si (#262).
                            // Se leen por referencia, que siempre trae el valor de ahora.
                            val activePointRef = rememberUpdatedState(activePoint)
                            val selParamRef = rememberUpdatedState(selParam)
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .pointerInput(g, ptsNow.size) {
                                        detectTapGestures(
                                            onTap = { pos ->
                                                val (fx, fy) = app.revela.core.ViewportMath.normalized(

                                                    pos.x, pos.y, photoBoxW, photoBoxH,

                                                    g.cropLeft, g.cropTop, g.cropWidthNorm, g.cropHeightNorm

                                                )
                                                val pts = ptsNowRef.value
                                                val near = pts.indexOfFirst {
                                                    abs(it.x - fx) < 0.04f && abs(it.y - fy) < 0.06f
                                                }
                                                // El toque decide segun la regla de Snapseed
                                                // (#447): tocar un punto lo selecciona, tocar
                                                // un hueco con uno seleccionado lo deselecciona
                                                // y tocar un hueco sin nada seleccionado anade.
                                                val r = app.revela.core.DotSelection.selective(
                                                    selected = activePointRef.value >= 0,
                                                    hit = near >= 0,
                                                    canAdd = pts.size < app.revela.core.SelectivePointMenu.MAX_POINTS
                                                )
                                                when (r.action) {
                                                    app.revela.core.DotSelection.Action.Select ->
                                                        activePoint = near

                                                    app.revela.core.DotSelection.Action.Deselect ->
                                                        activePoint = -1

                                                    app.revela.core.DotSelection.Action.Add -> {
                                                        stack.applySelectivePoint(ControlPoint(fx, fy))
                                                        activePoint = stack.selectivePoints().lastIndex
                                                        stackVersion++
                                                        persistSession()
                                                    }

                                                    else -> {}
                                                }
                                            },
                                            onLongPress = { pos ->
                                                val (fx, fy) = app.revela.core.ViewportMath.normalized(

                                                    pos.x, pos.y, photoBoxW, photoBoxH,

                                                    g.cropLeft, g.cropTop, g.cropWidthNorm, g.cropHeightNorm

                                                )
                                                val pts = ptsNowRef.value
                                                val near = pts.indexOfFirst {
                                                    abs(it.x - fx) < 0.05f && abs(it.y - fy) < 0.07f
                                                }
                                                // Antes borraba el punto sin mas; ahora abre el
                                                // menu de Snapseed (#388). En un hueco solo se
                                                // abre si hay algo que pegar.
                                                if (near >= 0 || app.revela.core.SelectivePointMenu
                                                        .canPaste(pointClipboard, pts.size)
                                                ) {
                                                    pointMenu = app.revela.core.SelectivePointMenu.Target(
                                                        near, fx, fy, pos.x, pos.y
                                                    )
                                                }
                                            }
                                        )
                                    }
                                    .pointerInput(g, photoBoxW, photoBoxH) {
                                        val span = 2f
                                        var start = 0f
                                        var moveMode = false
                                        detectDragGestures(
                                            onDragStart = { pos ->
                                                val (fx, fy) = app.revela.core.ViewportMath.normalized(

                                                    pos.x, pos.y, photoBoxW, photoBoxH,

                                                    g.cropLeft, g.cropTop, g.cropWidthNorm, g.cropHeightNorm

                                                )
                                                val pts = ptsNowRef.value
                                                val near = pts.indexOfFirst {
                                                    abs(it.x - fx) < 0.05f && abs(it.y - fy) < 0.08f
                                                }
                                                moveMode = near >= 0
                                                if (moveMode) {
                                                    activePoint = near
                                                    // Se parte de la marca tocada AHORA.
                                                    // Sin esto, `onDrag` se encontraba un
                                                    // `workingPoint` nulo y se salia en el
                                                    // primer fotograma: el gesto no movia
                                                    // nada (#262). Y si algun dia no fuera
                                                    // nulo, la marca saltaria a la posicion
                                                    // de otro gesto.
                                                    workingPoint = pts[near]
                                                } else if (activePointRef.value in pts.indices) {
                                                    val p = pts[activePointRef.value]
                                                    start = when (selParamRef.value) {
                                                        SelParam.BRIGHTNESS -> p.brightness
                                                        SelParam.CONTRAST -> p.contrast
                                                        SelParam.SATURATION -> p.saturation
                                                        SelParam.STRUCTURE -> p.structure
                                                    }
                                                    workingPoint = p
                                                }
                                            },
                                            onDrag = { change, amount ->
                                                change.consume()
                                                if (moveMode) {
                                                    val p = workingPoint ?: return@detectDragGestures
                                                    workingPoint = app.revela.core.SelectiveDrag.moved(
                                                        p, amount.x, amount.y,
                                                        photoBoxW, photoBoxH,
                                                        g.cropWidthNorm, g.cropHeightNorm
                                                    )
                                                } else if (activePointRef.value in stack.selectivePoints().indices) {
                                                    if (dragValue.isNaN()) dragValue = start
                                                    dragValue = (dragValue + amount.x / viewportWpx * span)
                                                        .coerceIn(-1f, 1f)
                                                    val p = stack.selectivePoints()[activePointRef.value]
                                                    workingPoint = when (selParamRef.value) {
                                                        SelParam.BRIGHTNESS -> p.copy(brightness = dragValue)
                                                        SelParam.CONTRAST -> p.copy(contrast = dragValue)
                                                        SelParam.SATURATION -> p.copy(saturation = dragValue)
                                                        SelParam.STRUCTURE -> p.copy(structure = dragValue)
                                                    }
                                                }
                                            },
                                            onDragEnd = {
                                                val wp = workingPoint
                                                if (wp != null && activePointRef.value >= 0) {
                                                    stack.updateSelectivePoint(activePointRef.value, wp)
                                                    stackVersion++
                                                    persistSession()
                                                }
                                                workingPoint = null
                                                dragValue = Float.NaN
                                            },
                                            onDragCancel = {
                                                workingPoint = null
                                                dragValue = Float.NaN
                                            }
                                        )
                                    }
                                    // Pellizco para el alcance de la marca (#263). Va el
                                    // ULTIMO de la cadena a proposito: en el pase Main los
                                    // eventos suben de dentro hacia fuera, asi que el
                                    // eslabon final los ve ANTES que el arrastre y puede
                                    // quedarselos cuando hay dos dedos.
                                    //
                                    // No vale `detectTransformGestures`: ese tambien
                                    // atiende el arrastre de un dedo y se tragaria el
                                    // mover la marca y el ajustar el parametro. Este bucle
                                    // mira sin consumir hasta que aparece el segundo dedo;
                                    // si nunca aparece, no toca el evento y el arrastre
                                    // sigue su camino.
                                    .pointerInput(g, photoBoxW, photoBoxH) {
                                        awaitEachGesture {
                                            awaitFirstDown(requireUnconsumed = false)
                                            var idx = -1
                                            var radius = 0f
                                            while (true) {
                                                val ev = awaitPointerEvent()
                                                val abajo = ev.changes.filter { it.pressed }
                                                if (abajo.size < 2) {
                                                    if (abajo.isEmpty()) break else continue
                                                }
                                                if (idx < 0) {
                                                    // Sin marca seleccionada el pellizco no
                                                    // redimensiona nada: es del visor, que ya
                                                    // lo consume en el pase Initial (#447).
                                                    if (activePointRef.value < 0) break
                                                    val pts = ptsNowRef.value
                                                    val centro = abajo.fold(Offset.Zero) { a, c ->
                                                        a + c.position
                                                    } / abajo.size.toFloat()
                                                    val (fx, fy) = app.revela.core.ViewportMath.normalized(
                                                        centro.x, centro.y, photoBoxW, photoBoxH,
                                                        g.cropLeft, g.cropTop,
                                                        g.cropWidthNorm, g.cropHeightNorm
                                                    )
                                                    idx = app.revela.core.SelectiveRadius.target(
                                                        pts, activePointRef.value, fx, fy
                                                    )
                                                    if (idx < 0) continue
                                                    activePoint = idx
                                                    radius = pts[idx].radius
                                                }
                                                val zoom = ev.calculateZoom()
                                                radius = app.revela.core.SelectiveRadius.scaled(radius, zoom)
                                                pinchRadius = radius
                                                ev.changes.forEach { it.consume() }
                                            }
                                            // El dedo se levanta: lo pellizcado se guarda.
                                            // Si no hubo segundo dedo, `idx` sigue a -1 y
                                            // aqui no ha pasado nada.
                                            val pts = ptsNowRef.value
                                            if (idx in pts.indices && radius != pts[idx].radius) {
                                                stack.updateSelectivePoint(
                                                    idx, pts[idx].copy(radius = radius)
                                                )
                                                stackVersion++
                                                persistSession()
                                            }
                                            pinchRadius = Float.NaN
                                        }
                                    }
                            )

                            Canvas(modifier = Modifier.matchParentSize()) {
                                // Tinte rojo del area que el punto de verdad va a tocar,
                                // dibujado DEBAJO de las marcas para no taparlas (#424).
                                // Mientras se mantiene pulsado "ocultar puntos" del panel no
                                // se dibuja tinte, puntos ni anillo: se ve el resultado
                                // limpio (#450).
                                fun drawPt(cx: Float, cy: Float, active: Boolean) {
                                    // Azul si esta seleccionada, gris si no (#447), como
                                    // el punto de Snapseed.
                                    drawCircle(
                                        if (active) Color(0xFF7AA2FF) else Color.Gray,
                                        radius = if (active) 16f else 10f,
                                        center = Offset(cx, cy)
                                    )
                                    drawCircle(
                                        Color.Black.copy(alpha = 0.6f),
                                        radius = if (active) 7f else 4f,
                                        center = Offset(cx, cy)
                                    )
                                }
                                if (!hideSelectivePoints) {
                                    selectiveOverlay?.let {
                                        val sx = (g.cropLeft * it.width).toInt().coerceIn(0, it.width - 1)
                                        val sy = (g.cropTop * it.height).toInt().coerceIn(0, it.height - 1)
                                        drawImage(
                                            image = it,
                                            srcOffset = androidx.compose.ui.unit.IntOffset(sx, sy),
                                            srcSize = androidx.compose.ui.unit.IntSize(
                                                (g.cropWidthNorm * it.width).toInt().coerceIn(1, it.width - sx),
                                                (g.cropHeightNorm * it.height).toInt().coerceIn(1, it.height - sy)
                                            ),
                                            dstOffset = androidx.compose.ui.unit.IntOffset.Zero,
                                            dstSize = androidx.compose.ui.unit.IntSize(
                                                size.width.toInt(), size.height.toInt()
                                            )
                                        )
                                    }
                                    // El anillo de la marca activa: hasta ahora el alcance era
                                    // invisible y habia que adivinarlo por el resultado (#263).
                                    // Solo el de la activa, que es una circunferencia en
                                    // pantalla; ocho a la vez serian una maraña.
                                    ptsNow.getOrNull(activePoint)?.let { p ->
                                        val r = app.revela.core.SelectiveRadius.ringPx(
                                            if (pinchRadius.isNaN()) p.radius else pinchRadius,
                                            size.width, size.height,
                                            g.cropWidthNorm, g.cropHeightNorm
                                        )
                                        if (r > 0f) {
                                            val cx = ((p.x - g.cropLeft) / g.cropWidthNorm) * size.width
                                            val cy = ((p.y - g.cropTop) / g.cropHeightNorm) * size.height
                                            // Dos trazos, claro sobre oscuro: el anillo cae
                                            // tanto sobre cielos como sobre sombras y con uno
                                            // solo desaparece en la mitad de las fotos.
                                            drawCircle(
                                                Color.Black.copy(alpha = 0.45f), radius = r,
                                                center = Offset(cx, cy), style = Stroke(width = 4f)
                                            )
                                            drawCircle(
                                                Color(0xFF7AA2FF).copy(alpha = 0.9f), radius = r,
                                                center = Offset(cx, cy), style = Stroke(width = 2f)
                                            )
                                        }
                                    }
                                    ptsNow.forEachIndexed { idx, p ->
                                        val cx = ((p.x - g.cropLeft) / g.cropWidthNorm) * size.width
                                        val cy = ((p.y - g.cropTop) / g.cropHeightNorm) * size.height
                                        drawPt(cx, cy, idx == activePoint)
                                    }
                                    val wpNow = workingPoint
                                    if (wpNow != null) {
                                        val cx = ((wpNow.x - g.cropLeft) / g.cropWidthNorm) * size.width
                                        val cy = ((wpNow.y - g.cropTop) / g.cropHeightNorm) * size.height
                                        drawPt(cx, cy, true)
                                    }
                                }
                            }
                            pointMenu?.let { target ->
                                val pts = ptsNow
                                val idx = target.index.takeIf { it in pts.indices }
                                // Lo que se copia es lo que se ve: si el punto tiene un ajuste
                                // a medias, ese y no el guardado.
                                val shown = idx?.let { i ->
                                    workingPoint.takeIf { activePoint == i } ?: pts[i]
                                }
                                fun done() {
                                    pointMenu = null
                                    stackVersion++
                                    persistSession()
                                }
                                fun remove(i: Int) {
                                    stack.removeSelectivePoint(i)
                                    activePoint = -1
                                    workingPoint = null
                                }
                                Box(
                                    Modifier.offset {
                                        androidx.compose.ui.unit.IntOffset(
                                            target.px.toInt(), target.py.toInt()
                                        )
                                    }
                                ) {
                                    DropdownMenu(expanded = true, onDismissRequest = { pointMenu = null }) {
                                        if (idx != null && shown != null) {
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.point_cut)) },
                                                onClick = { pointClipboard = shown; remove(idx); done() }
                                            )
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.point_copy)) },
                                                onClick = { pointClipboard = shown; pointMenu = null }
                                            )
                                        }
                                        val clip = pointClipboard
                                        if (clip != null &&
                                            app.revela.core.SelectivePointMenu.canPaste(clip, pts.size)
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.point_paste)) },
                                                onClick = {
                                                    stack.applySelectivePoint(
                                                        app.revela.core.SelectivePointMenu
                                                            .pasted(clip, target.x, target.y)
                                                    )
                                                    activePoint = stack.selectivePoints().lastIndex
                                                    workingPoint = null
                                                    done()
                                                }
                                            )
                                        }
                                        if (idx != null && shown != null) {
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.delete)) },
                                                onClick = { remove(idx); done() }
                                            )
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.point_reset)) },
                                                onClick = {
                                                    stack.updateSelectivePoint(
                                                        idx, app.revela.core.SelectivePointMenu.reset(shown)
                                                    )
                                                    if (activePoint == idx) workingPoint = null
                                                    done()
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        EditorTool.HEAL -> {
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    // Un toque tambien cura, como en Snapseed: "brush or tap
                                    // unwanted spots" (#390). Es una pasada de un solo punto, y
                                    // se sana en cuanto se levanta el dedo (#421).
                                    .pointerInput(Unit) {
                                        detectTapGestures(onTap = { pos ->
                                            pendingRadius = app.revela.core.ZoomNavigator.strokeRadius(brushSize, viewScale)
                                            val c = app.revela.core.FrameTouch.toCanvas(
                                                pos.x / photoBoxW, pos.y / photoBoxH, g
                                            )
                                            healSession = healSession.add(
                                                app.revela.core.HealStroke(
                                                    pendingRadius, listOf(c.first), listOf(c.second)
                                                )
                                            )
                                        })
                                    }
                                    .pointerInput(Unit) {
                                        detectDragGestures(
                                            onDragStart = { pos ->
                                                pendingRadius = app.revela.core.ZoomNavigator.strokeRadius(brushSize, viewScale)
                                                val c = app.revela.core.FrameTouch.toCanvas(
                                                    pos.x / photoBoxW, pos.y / photoBoxH, g
                                                )
                                                strokeX.add(c.first)
                                                strokeY.add(c.second)
                                            },
                                            onDrag = { change, _ ->
                                                change.consume()
                                                val c = app.revela.core.FrameTouch.toCanvas(
                                                    change.position.x / photoBoxW,
                                                    change.position.y / photoBoxH,
                                                    g
                                                )
                                                strokeX.add(c.first)
                                                strokeY.add(c.second)
                                            },
                                            // Al levantar el dedo el trazo se sana ya, no al
                                            // pulsar un boton (#421).
                                            onDragEnd = {
                                                if (strokeX.isNotEmpty()) {
                                                    healSession = healSession.add(
                                                        app.revela.core.HealStroke(
                                                            pendingRadius,
                                                            strokeX.toList(),
                                                            strokeY.toList()
                                                        )
                                                    )
                                                    strokeX.clear()
                                                    strokeY.clear()
                                                }
                                            }
                                        )
                                    }
                            )
                            Canvas(modifier = Modifier.matchParentSize()) {
                                val r = pendingRadius * size.minDimension
                                // El trazo se guarda en fracciones del LIENZO y esta caja es el
                                // encuadre: hay que traerlo de vuelta para pintarlo bajo el dedo
                                // (#292).
                                for (i in strokeX.indices) {
                                    val f = app.revela.core.FrameTouch.toFrame(strokeX[i], strokeY[i], g)
                                    drawCircle(
                                        Color.White.copy(alpha = 0.45f),
                                        radius = r,
                                        center = Offset(f.first * size.width, f.second * size.height)
                                    )
                                }
                            }
                        }

                        EditorTool.PERSPECTIVE -> {
                            val cur = (workingEdit as? Edit.Perspective)?.corners ?: perspCorners
                            // Los dedos de Perspectiva (#448) entran por el MISMO detector que el
                            // resto de herramientas: el tirador mas cercano se arrastra como
                            // siempre, fuera de el Inclinar inclina y Girar gira, y los dos
                            // dedos escalan el plano o lo rotan segun el modo. Igual que los
                            // deslizadores, nada se confirma al soltar: la capa se queda en
                            // curso hasta el tick, asi que todo el gesto es un solo paso.
                            var perspArrastre by remember { mutableStateOf<app.revela.core.PerspectiveGesture.Drag?>(null) }
                            val pg = app.revela.core.PerspectiveGesture
                            fun escribeGiro() {
                                workingEdit = Edit.Perspective(
                                    app.revela.core.PerspectiveMath.rotatedPlane(perspYaw, perspPitch, perspRoll),
                                    pg.MODE_ROTATE, perspFill, fillVersion = app.revela.core.SmartFill.VERSION
                                )
                            }
                            ParamSwipeOverlay(
                                toolId = Tool.PERSPECTIVE,
                                params = emptyList<ToolParams.Bound<Edit.Perspective>>(),
                                viewportWpx = viewportWpx,
                                onParam = {},
                                handle = ParamHandle(
                                    grab = { pos ->
                                        val u = pos.x / photoBoxW
                                        val v = pos.y / photoBoxH
                                        val idx = perspNearestHandle(perspMode, cur, u, v)
                                        perspArrastre = when {
                                            idx >= 0 -> {
                                                val (hu, hv) = perspHandles(perspMode, cur)[idx]
                                                app.revela.core.PerspectiveGesture.Drag(cur, idx, hu, hv)
                                            }
                                            pg.dragTilts(perspMode) || pg.dragTurns(perspMode) -> app.revela.core.PerspectiveGesture.Drag(cur, -1)
                                            else -> null
                                        }
                                        perspArrastre != null
                                    },
                                    drag = { amount ->
                                        val d = perspArrastre?.moved(amount.x, amount.y)
                                        perspArrastre = d
                                        when {
                                            d == null -> {}
                                            d.handle >= 0 -> {
                                                val (u, v) = d.handleTarget(photoBoxW, photoBoxH)
                                                perspCorners = perspMoveHandle(perspMode, d.start, d.handle, u, v)
                                                workingEdit = Edit.Perspective(perspCorners, perspMode, perspFill, fillVersion = app.revela.core.SmartFill.VERSION)
                                            }
                                            pg.dragTurns(perspMode) -> {
                                                perspYaw = pg.yawAfterDrag(perspYaw, amount.x, photoBoxW)
                                                perspPitch = pg.pitchAfterDrag(perspPitch, amount.y, photoBoxH)
                                                escribeGiro()
                                            }
                                            else -> {
                                                perspCorners = d.tilted(photoBoxW, photoBoxH)
                                                workingEdit = Edit.Perspective(perspCorners, perspMode, perspFill, fillVersion = app.revela.core.SmartFill.VERSION)
                                            }
                                        }
                                    }
                                ),
                                transform = ParamTransform { _, zoom, rotation ->
                                    if (pg.twistRolls(perspMode)) {
                                        perspRoll = pg.rollAfterTwist(perspRoll, rotation)
                                        escribeGiro()
                                    } else if (pg.pinchScales(perspMode)) {
                                        val now = (workingEdit as? Edit.Perspective)?.corners ?: perspCorners
                                        perspCorners = pg.scaled(now, zoom)
                                        workingEdit = Edit.Perspective(perspCorners, perspMode, perspFill, fillVersion = app.revela.core.SmartFill.VERSION)
                                    }
                                }
                            )
                            Canvas(modifier = Modifier.matchParentSize()) {
                                // Las esquinas son fracciones del LIENZO y la caja ensena
                                // el lienzo entero mientras la herramienta esta abierta
                                // (#294): antes se descontaba el recorte y los tiradores
                                // salian de la pantalla.
                                fun pt(nx: Float, ny: Float): Offset {
                                    val (px, py) = app.revela.core.ViewportMath.canvasPoint(
                                        nx, ny, size.width, size.height,
                                        g.cropLeft, g.cropTop, g.cropWidthNorm, g.cropHeightNorm,
                                        wholeCanvas
                                    )
                                    return Offset(px, py)
                                }
                                val pTL = pt(cur.tlX, cur.tlY); val pTR = pt(cur.trX, cur.trY)
                                val pBR = pt(cur.brX, cur.brY); val pBL = pt(cur.blX, cur.blY)
                                val path = androidx.compose.ui.graphics.Path().apply {
                                    moveTo(pTL.x, pTL.y); lineTo(pTR.x, pTR.y)
                                    lineTo(pBR.x, pBR.y); lineTo(pBL.x, pBL.y); close()
                                }
                                drawPath(
                                    path, Color.White.copy(alpha = 0.7f),
                                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx())
                                )
                                perspHandles(perspMode, cur).forEach { (hx, hy) ->
                                    val c = pt(hx, hy)
                                    drawCircle(Color(0xFF2196F3), radius = 11.dp.toPx(), center = c)
                                    drawCircle(
                                        Color.White, radius = 11.dp.toPx(), center = c,
                                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx())
                                    )
                                }
                            }
                        }

                        EditorTool.EXPAND -> {
                            val ec = expandEdges.clamped()
                            val cw = 1f / (1f + ec.left + ec.right)
                            val ch = 1f / (1f + ec.top + ec.bottom)
                            val ox = ec.left * cw
                            val oy = ec.top * ch
                            var dragSide by remember { mutableIntStateOf(-1) }
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .pointerInput(Unit) {
                                        detectDragGestures(
                                            onDragStart = { pos ->
                                                val u = pos.x / size.width
                                                val v = pos.y / size.height
                                                dragSide = when {
                                                    abs(u - ox) < 0.06f -> 3
                                                    abs(u - (ox + cw)) < 0.06f -> 1
                                                    abs(v - oy) < 0.06f -> 0
                                                    abs(v - (oy + ch)) < 0.06f -> 2
                                                    else -> -1
                                                }
                                            },
                                            onDrag = { change, amount ->
                                                change.consume()
                                                val du = amount.x / size.width
                                                val dv = amount.y / size.height
                                                expandEdges = when (dragSide) {
                                                    0 -> expandEdges.copy(top = (expandEdges.top - dv).coerceIn(0f, 0.45f))
                                                    1 -> expandEdges.copy(right = (expandEdges.right + du).coerceIn(0f, 0.45f))
                                                    2 -> expandEdges.copy(bottom = (expandEdges.bottom + dv).coerceIn(0f, 0.45f))
                                                    3 -> expandEdges.copy(left = (expandEdges.left - du).coerceIn(0f, 0.45f))
                                                    else -> expandEdges
                                                }
                                                workingEdit = Edit.Expand(expandEdges, fill = expandFill, fillVersion = app.revela.core.SmartFill.VERSION)
                                            },
                                            onDragEnd = { dragSide = -1 }
                                        )
                                    }
                            )
                            Canvas(modifier = Modifier.matchParentSize()) {
                                // Fracciones del lienzo ya crecido, y la caja lo ensena
                                // entero (#294).
                                val (l, t) = app.revela.core.ViewportMath.canvasPoint(
                                    ox, oy, size.width, size.height,
                                    g.cropLeft, g.cropTop, g.cropWidthNorm, g.cropHeightNorm,
                                    wholeCanvas
                                )
                                val (r, b) = app.revela.core.ViewportMath.canvasPoint(
                                    ox + cw, oy + ch, size.width, size.height,
                                    g.cropLeft, g.cropTop, g.cropWidthNorm, g.cropHeightNorm,
                                    wholeCanvas
                                )
                                drawRect(
                                    Color.White.copy(alpha = 0.7f),
                                    topLeft = Offset(l, t),
                                    size = androidx.compose.ui.geometry.Size(r - l, b - t),
                                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx())
                                )
                                arrayOf(
                                    Offset((l + r) / 2f, t), Offset(r, (t + b) / 2f),
                                    Offset((l + r) / 2f, b), Offset(l, (t + b) / 2f)
                                ).forEach { c ->
                                    drawCircle(Color(0xFF2196F3), radius = 10.dp.toPx(), center = c)
                                }
                            }
                        }

                        EditorTool.BRUSH -> {
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .pointerInput(Unit) {
                                        detectDragGestures(
                                            onDragStart = { pos ->
                                                // Cada pasada lleva su radio: se aplica sola al
                                                // levantar el dedo (#466).
                                                pendingRadius = app.revela.core.ZoomNavigator.strokeRadius(brushSize, viewScale)
                                                val c = app.revela.core.FrameTouch.toCanvas(
                                                    pos.x / photoBoxW, pos.y / photoBoxH, g
                                                )
                                                strokeX.add(c.first)
                                                strokeY.add(c.second)
                                            },
                                            onDrag = { change, _ ->
                                                change.consume()
                                                val c = app.revela.core.FrameTouch.toCanvas(
                                                    change.position.x / photoBoxW,
                                                    change.position.y / photoBoxH,
                                                    g
                                                )
                                                strokeX.add(c.first)
                                                strokeY.add(c.second)
                                            },
                                            // Al levantar el dedo la pasada entra ya, como en
                                            // Snapseed: no hay boton de aplicar (#466).
                                            onDragEnd = {
                                                if (strokeX.isNotEmpty()) {
                                                    brushSession = brushSession.add(
                                                        app.revela.core.BrushSession.Pass(
                                                            brushParam,
                                                            app.revela.core.HealStroke(
                                                                pendingRadius, strokeX.toList(), strokeY.toList()
                                                            ),
                                                            brushAmount
                                                        )
                                                    )
                                                    strokeX.clear(); strokeBreaks.clear()
                                                    strokeY.clear()
                                                }
                                            }
                                        )
                                    }
                            )
                            // Tinte de lo YA pintado con este parametro. Se recalcula solo
                            // cuando cambia la pila, el parametro o el propio interruptor:
                            // mover el dedo no lo toca.
                            // El tinte se calcula sobre el LIENZO entero, que es donde viven
                            // las pinceladas, y luego se dibuja solo el trozo del encuadre
                            // (#292). Antes se calculaba del tamano de la caja y se estiraba,
                            // que con un recorte ensenaba el lienzo entero dentro del encuadre.
                            val tinte: ImageBitmap? = remember(
                                brushMaskShown, brushParam, stackVersion, brushSession, frameW, frameH, g
                            ) {
                                if (!brushMaskShown || frameW < 1f || frameH < 1f) {
                                    null
                                } else {
                                    // Con las pasadas de la visita, que ya se ven aunque
                                    // la pila no las tenga hasta el tick (#466).
                                    val conVisita = stack.copy().also { brushSession.applyTo(it) }
                                    val capa = conVisita.edits
                                        .filterIsInstance<Edit.Brush>()
                                        .lastOrNull { it.param == brushParam }
                                    val (tw, th) = app.revela.core.BrushMaskPreview.size(
                                        frameW.toInt(), frameH.toInt()
                                    )
                                    val px = app.revela.core.BrushMaskPreview.argb(
                                        capa, frameW.toInt(), frameH.toInt(),
                                        app.revela.core.BrushMaskPreview.TINT, g
                                    )
                                    if (px.isEmpty() || px.all { it == 0 }) {
                                        null
                                    } else {
                                        android.graphics.Bitmap.createBitmap(
                                            px, tw, th, android.graphics.Bitmap.Config.ARGB_8888
                                        ).asImageBitmap()
                                    }
                                }
                            }
                            Canvas(modifier = Modifier.matchParentSize()) {
                                tinte?.let {
                                    // Del tinte del lienzo, el trozo que sobrevive al recorte.
                                    val sx = (g.cropLeft * it.width).toInt().coerceIn(0, it.width - 1)
                                    val sy = (g.cropTop * it.height).toInt().coerceIn(0, it.height - 1)
                                    drawImage(
                                        image = it,
                                        srcOffset = androidx.compose.ui.unit.IntOffset(sx, sy),
                                        srcSize = androidx.compose.ui.unit.IntSize(
                                            (g.cropWidthNorm * it.width).toInt().coerceIn(1, it.width - sx),
                                            (g.cropHeightNorm * it.height).toInt().coerceIn(1, it.height - sy)
                                        ),
                                        dstOffset = androidx.compose.ui.unit.IntOffset.Zero,
                                        dstSize = androidx.compose.ui.unit.IntSize(
                                            size.width.toInt(), size.height.toInt()
                                        )
                                    )
                                }
                                val r = pendingRadius * size.minDimension
                                for (i in strokeX.indices) {
                                    val f = app.revela.core.FrameTouch.toFrame(strokeX[i], strokeY[i], g)
                                    drawCircle(
                                        Color(0xFF2196F3).copy(alpha = 0.45f),
                                        radius = r,
                                        center = Offset(f.first * size.width, f.second * size.height)
                                    )
                                }
                            }
                        }

                        EditorTool.MASK -> {
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .pointerInput(Unit) {
                                        detectDragGestures(
                                            onDragStart = { pos ->
                                                if (strokeX.isEmpty()) {
                                                    pendingRadius = app.revela.core.ZoomNavigator.strokeRadius(brushSize, viewScale)
                                                } else {
                                                    strokeBreaks.add(strokeX.size)
                                                }
                                                val c = app.revela.core.FrameTouch.toCanvas(
                                                    pos.x / photoBoxW, pos.y / photoBoxH, g
                                                )
                                                strokeX.add(c.first)
                                                strokeY.add(c.second)
                                            },
                                            onDrag = { change, _ ->
                                                change.consume()
                                                val c = app.revela.core.FrameTouch.toCanvas(
                                                    change.position.x / photoBoxW,
                                                    change.position.y / photoBoxH,
                                                    g
                                                )
                                                strokeX.add(c.first)
                                                strokeY.add(c.second)
                                            },
                                            // Al levantar el dedo el trazo se consolida: asi se
                                            // pueden pintar varias pasadas antes de confirmar.
                                            onDragEnd = {
                                                if (strokeX.isNotEmpty()) {
                                                    maskStrokes = maskStrokes + app.revela.core.HealStroke(
                                                        radiusNorm = pendingRadius,
                                                        xs = strokeX.toList(),
                                                        ys = strokeY.toList()
                                                    )
                                                    maskOpacities = maskOpacities + maskOpacity
                                                    strokeX.clear(); strokeBreaks.clear()
                                                    strokeY.clear()
                                                }
                                            }
                                        )
                                    }
                            )
                            Canvas(modifier = Modifier.matchParentSize()) {
                                val r = pendingRadius * size.minDimension
                                // Verde para no confundirlo con el azul del pincel: aqui no se
                                // esta aplicando un efecto, se esta delimitando una capa.
                                val tint = Color(0xFF4CAF50).copy(alpha = 0.35f)
                                // Los trazos se guardan en fracciones del LIENZO y esta caja es
                                // el encuadre, asi que hay que traerlos de vuelta (#292).
                                fun enLaCaja(x: Float, y: Float): Offset {
                                    val f = app.revela.core.FrameTouch.toFrame(x, y, g)
                                    return Offset(f.first * size.width, f.second * size.height)
                                }
                                // La goma se ve en rojo y el resto en verde, mas tenue cuanto
                                // menos opaco es el trazo (#408).
                                fun tono(op: Float) = if (op <= 0f) Color(0xFFF44336).copy(alpha = 0.25f)
                                else tint.copy(alpha = 0.35f * (0.4f + 0.6f * op))
                                // Tinte de lo YA pintado en la mascara, como el pincel (#451).
                                // Oculto por defecto: el resultado se ve limpio. El interruptor
                                // del panel lo ensena cuando se quiere consultar.
                                if (maskShown) {
                                    for ((n, st) in maskStrokes.withIndex()) {
                                        val rs = st.radiusNorm * size.minDimension
                                        val c = tono(maskOpacities.getOrElse(n) { 1f })
                                        for (i in st.xs.indices) {
                                            drawCircle(c, radius = rs, center = enLaCaja(st.xs[i], st.ys[i]))
                                        }
                                    }
                                }
                                // El trazo en curso se ve SIEMPRE: es la unica senal de donde
                                // se pinta ahora, ya que el efecto solo aparece al confirmar (#451).
                                val cEnCurso = tono(maskOpacity)
                                for (i in strokeX.indices) {
                                    drawCircle(cEnCurso, radius = r, center = enLaCaja(strokeX[i], strokeY[i]))
                                }
                            }
                        }

                        EditorTool.HEAD_POSE -> {
                            var dragIdx by remember { mutableIntStateOf(-1) }
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .pointerInput(Unit) {
                                        detectTapGestures { pos ->
                                            // Los tres puntos viven en fracciones del LIENZO,
                                            // que es donde los lee el pase y de donde los saca
                                            // la semilla del detector de caras; esta caja es el
                                            // encuadre (#292).
                                            val u = pos.x / size.width
                                            val v = pos.y / size.height
                                            val p = app.revela.core.FrameTouch.toCanvas(u, v, g)
                                            when {
                                                hpLeft == null || hpStep == 0 -> { hpLeft = ControlPoint(p.first, p.second); hpStep = 1 }
                                                hpRight == null || hpStep == 1 -> { hpRight = ControlPoint(p.first, p.second); hpStep = 2 }
                                                hpMouth == null || hpStep == 2 -> { hpMouth = ControlPoint(p.first, p.second); hpStep = 3 }
                                                else -> dragIdx = app.revela.core.FrameTouch.firstWithin(
                                                    u, v, listOfNotNull(hpLeft, hpRight, hpMouth), g
                                                )
                                            }
                                            pushHeadPose()
                                        }
                                    }
                                    .pointerInput(Unit) {
                                        detectDragGestures(
                                            onDragStart = { pos ->
                                                dragIdx = app.revela.core.FrameTouch.firstWithin(
                                                    pos.x / size.width, pos.y / size.height,
                                                    listOfNotNull(hpLeft, hpRight, hpMouth), g
                                                )
                                            },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                if (dragIdx >= 0) {
                                                    // El dedo se acota a la caja ANTES de pasar
                                                    // al lienzo: lo que no se ve no se puede
                                                    // arrastrar.
                                                    val p = app.revela.core.FrameTouch.toCanvas(
                                                        (change.position.x / size.width).coerceIn(0f, 1f),
                                                        (change.position.y / size.height).coerceIn(0f, 1f),
                                                        g
                                                    )
                                                    when (dragIdx) {
                                                        0 -> hpLeft = ControlPoint(p.first, p.second)
                                                        1 -> hpRight = ControlPoint(p.first, p.second)
                                                        2 -> hpMouth = ControlPoint(p.first, p.second)
                                                    }
                                                    pushHeadPose()
                                                } else if (hpLeft != null && hpRight != null && hpMouth != null) {
                                                    // Fuera de los tres puntos el arrastre gira
                                                    // la cabeza (#330): antes se perdia, y esta
                                                    // es la herramienta con mas mandos de todas.
                                                    //
                                                    // Solo con los tres puestos: mientras se
                                                    // estan colocando, girar no deformaria nada
                                                    // (sin los tres el warp es la identidad) y
                                                    // dejaria un giro escondido en la capa.
                                                    hpYawDeg = app.revela.core.HeadPoseDrag.nextYaw(
                                                        hpYawDeg, dragAmount.x, viewportWpx
                                                    )
                                                    hpPitchDeg = app.revela.core.HeadPoseDrag.nextPitch(
                                                        hpPitchDeg, dragAmount.y, viewportWpx
                                                    )
                                                    pushHeadPose()
                                                }
                                            },
                                            onDragEnd = { dragIdx = -1 }
                                        )
                                    }
                            )
                            Canvas(modifier = Modifier.matchParentSize()) {
                                listOfNotNull(hpLeft, hpRight, hpMouth).forEach { p ->
                                    val f = app.revela.core.FrameTouch.toFrame(p.x, p.y, g)
                                    val c = Offset(f.first * size.width, f.second * size.height)
                                    drawCircle(Color(0xFF2196F3), radius = 12.dp.toPx(), center = c)
                                    drawCircle(
                                        Color.White, radius = 12.dp.toPx(), center = c,
                                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx())
                                    )
                                }
                            }
                        }

                        // Doble exposicion: el dedo la mueve, el pellizco la agranda y el
                        // giro la inclina (#317). Antes solo escuchaba el arrastre, asi que
                        // un pellizco aqui no hacia NADA: ni tocaba la capa ni ampliaba la
                        // vista, porque `allowsViewportPinch` ya excluye esta herramienta a
                        // proposito. El tamano y la inclinacion solo se alcanzaban por los
                        // dos deslizadores del panel, que siguen ahi y siguen mandando los
                        // topes.
                        EditorTool.DOUBLE_EXPO -> {
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .pointerInput(Unit) {
                                        detectTransformGestures { _, pan, zoom, rotation ->
                                            val cur = (workingEdit as? Edit.DoubleExpo)
                                                ?: stack.stepLayers().filterIsInstance<Edit.DoubleExpo>().lastOrNull()
                                                ?: Edit.DoubleExpo()
                                            val g = app.revela.core.OverlayGesture
                                            val t = app.revela.core.OverlayGesture.DoubleExpo
                                            workingEdit = cur.copy(
                                                offsetX = g.moved(
                                                    cur.offsetX, pan.x, size.width.toFloat(),
                                                    t.OFFSET_LIMIT
                                                ),
                                                offsetY = g.moved(
                                                    cur.offsetY, pan.y, size.height.toFloat(),
                                                    t.OFFSET_LIMIT
                                                ),
                                                scale = g.scaled(
                                                    cur.scale, zoom, t.SCALE_MIN, t.SCALE_MAX
                                                ),
                                                rotationDeg = g.turnedClamped(
                                                    cur.rotationDeg, rotation,
                                                    t.ROTATION_MIN, t.ROTATION_MAX
                                                )
                                            )
                                        }
                                    }
                            )
                        }

                        // Vineta: el toque mueve el centro, que es como se sigue a un
                        // sujeto que no esta en mitad del encuadre.
                        // Texto: arrastrar lo mueve y pellizcar lo agranda (#75). Colocar
                        // un texto es una tarea de manipulacion directa: se ve donde tiene
                        // que ir y se pone ahi. Las coordenadas son del MARCO ya recortado,
                        // que es justo lo que ensena la caja de la foto, porque el texto se
                        // compone despues de la geometria.
                        EditorTool.TEXT -> {
                            val curT = (workingEdit as? Edit.TextOverlay)
                                ?: stack.stepLayers().filterIsInstance<Edit.TextOverlay>().lastOrNull()
                                ?: app.revela.core.OpeningLook.text()
                            if (curT.content.isNotEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .pointerInput(curT.content, photoBoxW, photoBoxH) {
                                            detectTransformGestures { centroid, pan, zoom, rotation ->
                                                val b = (workingEdit as? Edit.TextOverlay)
                                                    ?: stack.edits
                                                        .filterIsInstance<Edit.TextOverlay>()
                                                        .lastOrNull()
                                                    ?: return@detectTransformGestures
                                                // El primer arrastre parte de donde lo deja la
                                                // gravedad, no del centro: si no, al tocar un
                                                // subtitulo saltaria al medio de la foto antes
                                                // de empezar a moverse.
                                                val sx = if (b.placed) b.posX else 0.5f
                                                val sy = if (b.placed) {
                                                    b.posY
                                                } else {
                                                    when (b.gravity) {
                                                        "top" -> 0.12f
                                                        "bottom" -> 0.88f
                                                        else -> 0.5f
                                                    }
                                                }
                                                val g = app.revela.core.OverlayGesture
                                                val t = app.revela.core.OverlayGesture.Text
                                                // Un texto en su sitio de la pila con un Ampliar
                                                // o una Perspectiva detras vive en otro lienzo:
                                                // el dedo se lleva a el para que no se descuadre
                                                // (#464). Encima de todo, la cuenta de siempre.
                                                val mapa = textDragMapper(b)
                                                val pos = if (mapa != null && photoBoxW > 0f && photoBoxH > 0f) {
                                                    mapa.moved(
                                                        Pair(sx, sy),
                                                        Pair((centroid.x - pan.x) / photoBoxW, (centroid.y - pan.y) / photoBoxH),
                                                        Pair(centroid.x / photoBoxW, centroid.y / photoBoxH),
                                                        t.MARGIN
                                                    )
                                                } else {
                                                    // Se deja siempre dentro del marco: fuera no
                                                    // habria forma de volver a agarrarlo.
                                                    Pair(
                                                        g.movedInFrame(sx, pan.x, photoBoxW, t.MARGIN),
                                                        g.movedInFrame(sy, pan.y, photoBoxH, t.MARGIN)
                                                    )
                                                }
                                                workingEdit = b.copy(
                                                    posX = pos.first,
                                                    posY = pos.second,
                                                    sizePct = g.scaled(
                                                        b.sizePct, zoom, t.SIZE_MIN, t.SIZE_MAX
                                                    ),
                                                    // Girar con dos dedos, que es el tercer dato
                                                    // que este mismo detector ya entregaba y se
                                                    // tiraba (#316). Da la vuelta entera porque
                                                    // el deslizador del panel cubre el circulo
                                                    // completo, de -180 a 180.
                                                    rotationDeg = g.turnedWrapping(b.rotationDeg, rotation)
                                                )
                                            }
                                        }
                                )
                            }
                        }

                        // Cuentagotas: el usuario senala algo que sabe que es neutro y la
                        // correccion sale de ese pixel, que es una medida y no una
                        // estimacion. Solo esta activo con el modo puesto, para no robarle
                        // el toque a nada mas.
                        EditorTool.WB -> {
                            if (wbPicking) {
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .pointerInput(g, base) {
                                            detectTapGestures { pos ->
                                                val b = base ?: return@detectTapGestures
                                                val (fx, fy) = app.revela.core.ViewportMath.normalized(

                                                    pos.x, pos.y, photoBoxW, photoBoxH,

                                                    g.cropLeft, g.cropTop, g.cropWidthNorm, g.cropHeightNorm

                                                )
                                                // El dedo habla del lienzo que se ve, que trae
                                                // los cuartos de vuelta, el enderezado y el
                                                // relleno de Expand ya horneados, y el color
                                                // sin tocar solo esta en la foto de partida:
                                                // hay que desandar los tres (#285).
                                                val src = app.revela.core.SourcePoint.of(
                                                    fx, fy, g.quarterTurns, g.straightenDeg,
                                                    stack.edits, b.width, b.height, g.mirrorX
                                                )
                                                if (src == null) {
                                                    wbProblem =
                                                        app.revela.core.WhiteBalanceMath.Problem.NOT_PHOTO
                                                    return@detectTapGestures
                                                }
                                                when (
                                                    val r = app.revela.core.WhiteBalanceMath.pick(
                                                        b, src.first, src.second
                                                    )
                                                ) {
                                                    is app.revela.core.WhiteBalanceMath.Pick.Ok -> {
                                                        workingAdj = effective().copy(
                                                            temperature = r.neutral.temperature,
                                                            tint = r.neutral.tint
                                                        )
                                                        wbProblem = null
                                                        wbPicking = false
                                                    }

                                                    is app.revela.core.WhiteBalanceMath.Pick.Failed ->
                                                        wbProblem = r.problem
                                                }
                                            }
                                        }
                                )
                            }
                            // Mientras el cuentagotas esta armado el dedo es suyo: un
                            // arrastre ahi es una mano que busca el pixel neutro, no alguien
                            // moviendo la temperatura.
                            if (!wbPicking) {
                                ParamSwipeOverlay(
                                    toolId = Tool.WHITE_BALANCE,
                                    params = ToolParams.ofWhiteBalance(effective()),
                                    viewportWpx = viewportWpx,
                                    onParam = { workingAdj = it },
                                    onReadout = { swipeReadout = it }
                                )
                            }
                        }

                        EditorTool.VIGNETTE -> {
                            val curV = workingVignette
                                ?: stack.stepLayers().filterIsInstance<Edit.Vignette>().firstOrNull()
                                ?: app.revela.core.OpeningLook.vignette()
                            // Radio del tirador: lo bastante ancho para el dedo, sin llegar
                            // a robar el deslizamiento de parametros de media pantalla.
                            val agarrePx = with(density) { 40.dp.toPx() }
                            // Azul si el punto esta seleccionado, gris si no (#447).
                            val dotColor = if (vignetteSelected) Color(0xFF7AA2FF) else Color.Gray
                            Canvas(modifier = Modifier.matchParentSize()) {
                                val cx = ((curV.centerX - g.cropLeft) / g.cropWidthNorm) * size.width
                                val cy = ((curV.centerY - g.cropTop) / g.cropHeightNorm) * size.height
                                // El anillo del tamano, que es lo que el pellizco mueve: sin
                                // el, el centro se agranda y en pantalla no se ve nada hasta
                                // que uno de los dos brillos esta subido.
                                val anillo = app.revela.core.VignetteSize.ringPx(
                                    curV.size, cx, cy, size.width, size.height
                                )
                                if (anillo > 0f) {
                                    drawCircle(
                                        dotColor.copy(alpha = 0.65f),
                                        radius = anillo,
                                        center = Offset(cx, cy),
                                        style = Stroke(2f)
                                    )
                                }
                                drawCircle(dotColor, radius = 22f, center = Offset(cx, cy), style = Stroke(3f))
                                drawCircle(dotColor, radius = 5f, center = Offset(cx, cy))
                            }
                            // El tamano de la vineta sigue siendo del pellizco y el centro del
                            // toque; lo que el gesto anade es el brillo de fuera y el de
                            // dentro, que hasta ahora solo estaban en el panel (#318).
                            //
                            // El toque del centro se pasa AQUI y no en un detector aparte:
                            // medido en el emulador, con los dos apilados el toque dejaba de
                            // llegar (sin esta capa, tocar en (250,650) daba centerX 0.2088;
                            // con ella, la pila salia sin centro).
                            ParamSwipeOverlay(
                                toolId = Tool.VIGNETTE,
                                params = ToolParams.ofVignette(curV),
                                viewportWpx = viewportWpx,
                                onParam = { workingVignette = it },
                                // Pellizco para el tamano del centro (#303), ahora dentro del
                                // mismo detector que el resto del dedo (#318). Solo con el
                                // punto seleccionado; deseleccionado, el pellizco es del visor
                                // (#447).
                                pinch = if (vignetteSelected) {
                                    ParamPinch(
                                        start = { curV.size },
                                        scale = { t, z -> app.revela.core.VignetteSize.scaled(t, z) },
                                        write = { workingVignette = curV.copy(size = it) }
                                    )
                                } else {
                                    null
                                },
                                // Un dedo que empieza sobre el centro lo arrastra, como en
                                // Snapseed (#447); antes el centro solo se movia con un toque.
                                handle = ParamHandle(
                                    grab = { pos ->
                                        val hit = app.revela.core.LensBlurGesture.grabsCenter(
                                            pos.x, pos.y,
                                            curV.centerX, curV.centerY,
                                            photoBoxW, photoBoxH,
                                            g.cropLeft, g.cropTop,
                                            g.cropWidthNorm, g.cropHeightNorm,
                                            agarrePx
                                        )
                                        if (hit) vignetteSelected = true
                                        hit
                                    },
                                    drag = { amount ->
                                        val cur = workingVignette
                                            ?: stack.stepLayers().filterIsInstance<Edit.Vignette>().firstOrNull()
                                            ?: app.revela.core.OpeningLook.vignette()
                                        workingVignette = cur.copy(
                                            centerX = app.revela.core.LensBlurGesture.movedCenter(
                                                cur.centerX, amount.x, photoBoxW, g.cropWidthNorm
                                            ),
                                            centerY = app.revela.core.LensBlurGesture.movedCenter(
                                                cur.centerY, amount.y, photoBoxH, g.cropHeightNorm
                                            )
                                        )
                                    }
                                ),
                                onTap = { pos ->
                                    // Tocar el centro selecciona, tocar fuera deselecciona o
                                    // mueve el centro y selecciona, segun la regla de Snapseed
                                    // (#447).
                                    val hit = app.revela.core.LensBlurGesture.grabsCenter(
                                        pos.x, pos.y,
                                        curV.centerX, curV.centerY,
                                        photoBoxW, photoBoxH,
                                        g.cropLeft, g.cropTop,
                                        g.cropWidthNorm, g.cropHeightNorm,
                                        agarrePx
                                    )
                                    val r = app.revela.core.DotSelection.center(vignetteSelected, hit)
                                    vignetteSelected = r.selected
                                },
                                onReadout = { swipeReadout = it }
                            )
                        }

                        // Desenfoque de lente: el toque y el arrastre sobre el centro mueven
                        // la zona nitida, el pellizco de dos dedos la agranda y el giro la
                        // inclina (#422). El deslizamiento de parametros de un dedo sigue
                        // igual que antes, salvo que empiece sobre el tirador del centro.
                        EditorTool.LENS_BLUR -> {
                            val curL = (workingEdit as? Edit.LensBlur)
                                ?: stack.stepLayers().filterIsInstance<Edit.LensBlur>().firstOrNull()
                                ?: app.revela.core.OpeningLook.lensBlur()
                            // Radio del tirador: lo bastante ancho para el dedo, sin llegar
                            // a robar el deslizamiento de parametros de media pantalla.
                            val agarrePx = with(density) { 40.dp.toPx() }
                            // Azul si el punto esta seleccionado, gris si no (#447).
                            val dotColor = if (lensBlurSelected) Color(0xFF7AA2FF) else Color.Gray
                            Canvas(modifier = Modifier.matchParentSize()) {
                                val cx = ((curL.centerX - g.cropLeft) / g.cropWidthNorm) * size.width
                                val cy = ((curL.centerY - g.cropTop) / g.cropHeightNorm) * size.height
                                drawCircle(dotColor, radius = 22f, center = Offset(cx, cy), style = Stroke(3f))
                                drawCircle(dotColor, radius = 5f, center = Offset(cx, cy))
                            }
                            ParamSwipeOverlay(
                                toolId = Tool.LENS_BLUR,
                                params = ToolParams.of(curL),
                                viewportWpx = viewportWpx,
                                onParam = { workingEdit = it },
                                onTap = { pos ->
                                    // Tocar el centro selecciona, tocar fuera deselecciona o
                                    // mueve el centro y selecciona, segun la regla de Snapseed
                                    // (#447).
                                    val hit = app.revela.core.LensBlurGesture.grabsCenter(
                                        pos.x, pos.y,
                                        curL.centerX, curL.centerY,
                                        photoBoxW, photoBoxH,
                                        g.cropLeft, g.cropTop,
                                        g.cropWidthNorm, g.cropHeightNorm,
                                        agarrePx
                                    )
                                    val r = app.revela.core.DotSelection.center(lensBlurSelected, hit)
                                    lensBlurSelected = r.selected
                                },
                                // Un dedo que empieza sobre el centro lo arrastra; fuera de
                                // ahi, el deslizamiento de parametros de siempre.
                                handle = ParamHandle(
                                    grab = { pos ->
                                        val hit = app.revela.core.LensBlurGesture.grabsCenter(
                                            pos.x, pos.y,
                                            curL.centerX, curL.centerY,
                                            photoBoxW, photoBoxH,
                                            g.cropLeft, g.cropTop,
                                            g.cropWidthNorm, g.cropHeightNorm,
                                            agarrePx
                                        )
                                        if (hit) lensBlurSelected = true
                                        hit
                                    },
                                    drag = { amount ->
                                        val cur = (workingEdit as? Edit.LensBlur)
                                            ?: stack.stepLayers().filterIsInstance<Edit.LensBlur>().firstOrNull()
                                            ?: app.revela.core.OpeningLook.lensBlur()
                                        workingEdit = app.revela.core.LensBlurGesture.apply(
                                            cur, amount.x, amount.y, 1f, 0f,
                                            photoBoxW, photoBoxH,
                                            g.cropWidthNorm, g.cropHeightNorm
                                        )
                                    }
                                ),
                                // Dos dedos: pellizco agranda la zona nitida y el giro la
                                // inclina (solo en la forma con orientacion). Solo con el punto
                                // seleccionado; deseleccionado, el pellizco es del visor (#447).
                                transform = if (lensBlurSelected) {
                                    ParamTransform { pan, zoom, rotation ->
                                        val cur = (workingEdit as? Edit.LensBlur)
                                            ?: stack.stepLayers().filterIsInstance<Edit.LensBlur>().firstOrNull()
                                            ?: app.revela.core.OpeningLook.lensBlur()
                                        workingEdit = app.revela.core.LensBlurGesture.apply(
                                            cur, pan.x, pan.y, zoom, rotation,
                                            photoBoxW, photoBoxH,
                                            g.cropWidthNorm, g.cropHeightNorm
                                        )
                                    }
                                } else {
                                    null
                                },
                                onReadout = { swipeReadout = it }
                            )
                        }

                        // Vintage: el centro de SU vineta, que no tiene por que coincidir
                        // con el centro del encuadre.
                        EditorTool.VINTAGE -> {
                            val curV = (workingEdit as? Edit.Vintage)
                                ?: stack.stepLayers().filterIsInstance<Edit.Vintage>().firstOrNull()
                                ?: app.revela.core.OpeningLook.vintage()
                            if (curV.vignette > 0f && curV.strength > 0f) {
                                Canvas(modifier = Modifier.matchParentSize()) {
                                    val cx = ((curV.centerX - g.cropLeft) / g.cropWidthNorm) * size.width
                                    val cy = ((curV.centerY - g.cropTop) / g.cropHeightNorm) * size.height
                                    drawCircle(Color.White, radius = 22f, center = Offset(cx, cy), style = Stroke(3f))
                                    drawCircle(Color.White, radius = 5f, center = Offset(cx, cy))
                                }
                            }
                            ParamSwipeOverlay(
                                toolId = Tool.VINTAGE,
                                params = ToolParams.of(curV),
                                viewportWpx = viewportWpx,
                                onParam = { workingEdit = it },
                                onTap = { pos ->
                                    val (fx, fy) = app.revela.core.ViewportMath.normalized(
                                        pos.x, pos.y, photoBoxW, photoBoxH,
                                        g.cropLeft, g.cropTop, g.cropWidthNorm, g.cropHeightNorm
                                    )
                                    workingEdit = curV.copy(
                                        centerX = fx.coerceIn(0f, 1f),
                                        centerY = fy.coerceIn(0f, 1f)
                                    )
                                },
                                onReadout = { swipeReadout = it }
                            )
                        }

                        // Girar (#396): arrastrar en horizontal endereza, como en Snapseed. Es el
                        // mismo straightenDeg que el deslizador de Recortar y entra en la pila
                        // al soltar, en un unico paso de deshacer.
                        EditorTool.ROTATE -> {
                            val anchoVisor = rememberUpdatedState(viewportWpx)
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .pointerInput(Unit) {
                                        var inicio = 0f
                                        var dx = 0f
                                        fun soltar() {
                                            workingGeometry?.let { commitGeometry(it) }
                                            workingGeometry = null
                                        }
                                        detectHorizontalDragGestures(
                                            onDragStart = {
                                                inicio = geometry.straightenDeg
                                                dx = 0f
                                                workingGeometry = geometry
                                            },
                                            onDragEnd = { soltar() },
                                            onDragCancel = { soltar() }
                                        ) { change, d ->
                                            change.consume()
                                            dx += d
                                            workingGeometry = (workingGeometry ?: geometry).copy(
                                                straightenDeg = app.revela.core.StraightenSwipe.angle(
                                                    inicio, dx, anchoVisor.value
                                                )
                                            )
                                        }
                                    }
                            )
                        }

                        EditorTool.CROP -> {
                            if (inCrop && cropWorking != null) {
                                CropOverlay(
                                    modifier = Modifier.matchParentSize(),
                                    geometry = cropWorking,
                                    frameAspect = frameAspect,
                                    drawMode = cropDrawMode,
                                    ratio = cropRatio,
                                    onGeometry = { workingGeometry = it }
                                )
                            }
                        }

                        // Ajustar (estilo Snapseed): arrastre vertical = elegir parametro,
                        // arrastre horizontal = ajustar el valor del parametro activo.
                        EditorTool.TUNE -> {
                            val haptics = LocalHapticFeedback.current
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .pointerInput(Unit) {
                                        var totalX = 0f
                                        var totalY = 0f
                                        var mode = 0 // 0 sin decidir, 1 vertical (param), 2 horizontal (valor)
                                        var startValue = 0f
                                        var paramAtStart = TuneParam.EXPOSURE
                                        detectDragGestures(
                                            onDragStart = {
                                                totalX = 0f
                                                totalY = 0f
                                                mode = 0
                                                paramAtStart = tuneParam
                                                startValue = EffectiveAdjustments.valueOf(
                                                    effective(), tuneParam.toolId, tuneParam.wbParam
                                                )
                                            },
                                            onDrag = { change, amount ->
                                                change.consume()
                                                totalX += amount.x
                                                totalY += amount.y
                                                if (mode == 0) {
                                                    // Las cuentas viven en `core` desde #318,
                                                    // porque son las mismas que usan ahora las
                                                    // otras quince herramientas: si aqui se
                                                    // tocara el umbral o el paso, el gesto
                                                    // dejaria de sentirse igual segun donde se
                                                    // hiciera.
                                                    mode = when (ParamSwipe.decide(totalX, totalY)) {
                                                        ParamSwipe.Mode.UNDECIDED -> 0
                                                        ParamSwipe.Mode.PARAM -> 1
                                                        ParamSwipe.Mode.VALUE -> 2
                                                    }
                                                    if (mode == 1) paramMenuVisible = true
                                                }
                                                when (mode) {
                                                    1 -> {
                                                        val entries = TuneParam.entries
                                                        val idx = ParamSwipe.paramIndex(
                                                            startIndex = paramAtStart.ordinal,
                                                            totalYpx = totalY,
                                                            count = entries.size
                                                        )
                                                        if (entries[idx] != tuneParam) {
                                                            tuneParam = entries[idx]
                                                            dragValue = Float.NaN
                                                            haptics.performHapticFeedback(
                                                                HapticFeedbackType.TextHandleMove
                                                            )
                                                        }
                                                    }
                                                    2 -> {
                                                        val tp = tuneParam
                                                        val range = EffectiveAdjustments.rangeFor(tp.toolId)
                                                        if (dragValue.isNaN()) dragValue = startValue
                                                        dragValue = ParamSwipe.nextValue(
                                                            current = dragValue,
                                                            dxPx = amount.x,
                                                            viewportWpx = viewportWpx,
                                                            min = range.start,
                                                            max = range.endInclusive
                                                        )
                                                        workingAdj = workingFor(tp, dragValue)
                                                    }
                                                }
                                            },
                                            onDragEnd = {
                                                paramMenuVisible = false
                                                // El dedo levantado NO es confirmar (#226):
                                                // el valor se queda en curso hasta el tick,
                                                // que es lo que hacen las otras herramientas
                                                // y lo que la X promete poder deshacer.
                                                if (mode == 2 && !dragValue.isNaN()) {
                                                    tuneTouched = tuneTouched + tuneParam.toolId
                                                    dragValue = Float.NaN
                                                }
                                                mode = 0
                                            },
                                            onDragCancel = {
                                                paramMenuVisible = false
                                                // Cancelar es cancelar ESTE gesto, no la
                                                // visita entera (#226): el parametro vuelve
                                                // al valor que tenia al empezar y lo que ya
                                                // estuviera tocado se queda como estaba.
                                                workingAdj =
                                                    if (mode == 2) workingFor(paramAtStart, startValue)
                                                    else if (tuneTouched.isEmpty()) null
                                                    else workingAdj
                                                dragValue = Float.NaN
                                                mode = 0
                                            }
                                        )
                                    }
                            )
                            if (paramMenuVisible) {
                                Column(
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .background(Color(0xCC101014), RoundedCornerShape(8.dp))
                                        .padding(horizontal = 16.dp, vertical = 8.dp)
                                ) {
                                    TuneParam.entries.forEach { p ->
                                        Text(
                                            stringResource(p.labelRes),
                                            color = if (p == tuneParam) Color.White else Color.Gray,
                                            fontSize = if (p == tuneParam) 16.sp else 13.sp,
                                            modifier = Modifier.padding(vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // El gesto de parametros, para todo lo demas (#318).
                        //
                        // Antes vivia solo en Ajustar imagen, asi que quien lo aprendia ahi
                        // lo encontraba muerto en las otras quince herramientas con
                        // parametros. Las ramas de arriba son las que ya tienen el dedo
                        // ocupado en otra cosa (puntos, trazos, esquinas, el texto), y esas
                        // se quedan como estaban: ahi el gesto seria un choque, no una
                        // mejora.
                        EditorTool.TONE -> ParamSwipeOverlay(
                            toolId = Tool.TONAL,
                            params = ToolParams.ofTone(effective()),
                            viewportWpx = viewportWpx,
                            onParam = { workingAdj = it },
                            onReadout = { swipeReadout = it }
                        )

                        EditorTool.DEVELOP -> {
                            val capa = capaEnCurso(toolNow)
                            if (capa is Edit.Develop) {
                                ParamSwipeOverlay(
                                    toolId = Tool.DEVELOP,
                                    params = ToolParams.of(capa),
                                    viewportWpx = viewportWpx,
                                    onParam = { workingEdit = it },
                                    onReadout = { swipeReadout = it },
                                    selection = developParam
                                )
                            }
                        }

                        else -> {
                            val capa = capaEnCurso(toolNow)
                            if (capa != null) {
                                ParamSwipeOverlay(
                                    toolId = capa.toolId,
                                    params = ToolParams.of(capa),
                                    viewportWpx = viewportWpx,
                                    onParam = { workingEdit = it },
                                    onReadout = { swipeReadout = it }
                                )
                            }
                        }
                    }
                }

                // Navegador (#306): a 6x la pantalla ensena un trozo de pixeles sin
                // ningun punto de referencia dentro, y sin esto no habia forma de saber
                // que trozo era sin alejarse y perder el sitio.
                //
                // Cuelga del AREA y no de la caja de la foto a proposito: la caja la
                // escala el zoom, asi que un hijo suyo se ampliaria con ella. Por eso hay
                // que llevarlo a mano hasta la esquina ([cornerOffset]).
                if (app.revela.core.ZoomNavigator.showsNavigator(viewScale)) {
                    val k = app.revela.core.ZoomNavigator.NAV_FRACTION
                    val navWpx = w * k
                    val navHpx = h * k
                    val navMarginPx = w * app.revela.core.ZoomNavigator.NAV_MARGIN_FRACTION
                    val (navDx, navDy) = app.revela.core.ZoomNavigator.cornerOffset(
                        w, h, toolFitScale, navWpx, navHpx, navMarginPx,
                        toolsShiftPxC + toolFitShiftPx
                    )
                    val (visX, visW) = app.revela.core.ZoomNavigator.visibleSpan(
                        w, viewOffset.x, viewScale
                    )
                    val (visY, visH) = app.revela.core.ZoomNavigator.visibleSpan(
                        h, viewOffset.y, viewScale
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .absoluteOffset(
                                x = with(density) { navDx.toDp() },
                                y = with(density) { navDy.toDp() }
                            )
                            .requiredSize(
                                with(density) { navWpx.toDp() },
                                with(density) { navHpx.toDp() }
                            )
                            .clipToBounds(),
                        contentAlignment = Alignment.Center
                    ) {
                        // La misma construccion que el visor, a escala k: caja del
                        // encuadre corrida por el recorte y recortada por el borde. Hecha
                        // de otra manera ensenaria el lienzo entero, que no es lo que el
                        // visor tiene delante cuando hay un recorte puesto.
                        Box(
                            modifier = Modifier
                                .requiredSize(frameWdp * k, frameHdp * k)
                                .absoluteOffset(offsetXdp * k, offsetYdp * k),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier
                                    .requiredSize(imgWdp * k, imgHdp * k)
                                    .graphicsLayer {
                                        rotationZ = pendingDeg
                                        scaleX = cover
                                        scaleY = cover
                                    }
                            )
                        }
                        Canvas(modifier = Modifier.matchParentSize()) {
                            drawRect(
                                color = Color.Black.copy(alpha = 0.45f),
                                topLeft = Offset.Zero,
                                size = this.size,
                                style = Stroke(width = 3.dp.toPx())
                            )
                            drawRect(
                                color = Color.White,
                                topLeft = Offset(visX * this.size.width, visY * this.size.height),
                                size = Size(visW * this.size.width, visH * this.size.height),
                                style = Stroke(width = 2.dp.toPx())
                            )
                        }
                    }
                }

                // Histograma de lo que se ve, en la pantalla principal (#412). Ajustar
                // imagen tiene el suyo en el panel; tocar este lo esconde, como en Snapseed.
                if (app.revela.core.HistogramOverlay.visible(appSettings.showHistogram, activeTool?.id)) {
                    val hideLabel = stringResource(R.string.histogram_hide)
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(8.dp)
                            .size(width = 132.dp, height = 56.dp)
                            .background(Ui.panel.copy(alpha = 0.75f), RoundedCornerShape(8.dp))
                            .clickable(onClickLabel = hideLabel) {
                                appSettings = appSettings.copy(showHistogram = false)
                                app.revela.core.SettingsStore.save(context.filesDir, appSettings)
                            }
                            .padding(6.dp)
                    ) {
                        HistogramView(bins = histBins, modifier = Modifier.fillMaxSize())
                    }
                }
            }

                // El panel ya NO solapa la foto: la foto sube como franja superior y la
                // rejilla ocupa el espacio inferior real (patron Snapseed).
            // Indicador fino flotando sobre la foto (nunca la encoje).
            //
            // Va bajo la barra superior, que es otro overlay de esta misma caja: a
            // TopCenter pelado caia en la MISMA fila que la barra y la etiqueta del
            // parametro se escribia encima de "ABRIR" y el valor encima de la X (#78).
            // El hueco se mide, no se supone: la barra cambia de alto con la fuente
            // del sistema y con la barra de estado.
            val indicatorTopPx = (topBarBottomWinPx - editorBoxTopWinPx)
            val indicatorTop = if (indicatorTopPx.isNaN() || indicatorTopPx <= 0f) {
                0.dp
            } else {
                with(LocalDensity.current) { indicatorTopPx.toDp() }
            }
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(top = indicatorTop)
            ) {
            // Indicador de valor fino estilo Snapseed (etiqueta + valor + linea con punto)
            //
            // Hasta #324 lo tenian tres herramientas; ahora lo tiene cualquiera que lleve el
            // gesto de parametros, porque el indicador es la unica forma de saber que esta
            // moviendo el dedo sin apartar la vista de la foto.
            //
            // Ajustar imagen y Selectivo siguen por su camino porque su parametro elegido no
            // vive en el gesto generico: aquella tiene su propio detector con [TuneParam] y
            // esta elige por punto, no por capa.
            val toolForValue = activeTool
            val gesto = swipeReadout
            val enderezando = workingGeometry?.takeIf { toolForValue == EditorTool.ROTATE }
            if (enderezando != null) {
                // Girar (#396): el angulo con el mismo formato que el deslizador de Recortar.
                ValueReadout(
                    label = stringResource(R.string.straighten),
                    valueText = app.revela.core.ParamFormat.signedDegrees(enderezando.straightenDeg),
                    value = enderezando.straightenDeg,
                    range = -app.revela.core.StraightenSwipe.MAX_DEG..app.revela.core.StraightenSwipe.MAX_DEG
                )
            } else if (toolForValue == EditorTool.TUNE || toolForValue == EditorTool.SELECTIVE) {
                val range: ClosedFloatingPointRange<Float>
                val label: String
                val shown: Float
                if (toolForValue == EditorTool.TUNE) {
                    label = stringResource(tuneParam.labelRes)
                    range = EffectiveAdjustments.rangeFor(tuneParam.toolId)
                    shown = if (dragValue.isNaN()) {
                        EffectiveAdjustments.valueOf(effective(), tuneParam.toolId, tuneParam.wbParam)
                    } else dragValue
                } else {
                    label = stringResource(selParam.labelRes)
                    range = -1f..1f
                    val pts = stack.selectivePoints()
                    val wp = workingPoint
                    val p = if (wp != null && activePoint in pts.indices) wp
                    else pts.getOrNull(activePoint)
                    shown = if (dragValue.isNaN()) {
                        when (selParam) {
                            SelParam.BRIGHTNESS -> p?.brightness ?: 0f
                            SelParam.CONTRAST -> p?.contrast ?: 0f
                            SelParam.SATURATION -> p?.saturation ?: 0f
                            SelParam.STRUCTURE -> p?.structure ?: 0f
                        }
                    } else dragValue
                }
                val valueText = if (toolForValue == EditorTool.TUNE) {
                    EffectiveAdjustments.formatValue(
                        tuneParam.toolId, tuneParam.wbParam, shown
                    )
                } else {
                    app.revela.core.ParamFormat.percent(range.start, shown)
                }
                ValueReadout(label, valueText, shown, range)
            } else if (gesto != null) {
                // El numero lo escribe [ParamFormat] con el formato del deslizador de ESE
                // parametro, no con uno propio: el indicador y el panel ensenan el mismo
                // valor y tienen que decirlo igual.
                ValueReadout(
                    label = stringResource(paramLabelRes(gesto.toolId, gesto.paramId)),
                    valueText = app.revela.core.ParamFormat.text(
                        gesto.toolId, gesto.paramId, gesto.min, gesto.value
                    ),
                    value = gesto.value,
                    range = gesto.min..gesto.max
                )
            }
            // Ventana de imagen (siempre visible); paneles abiertos van en espacio real bajo la franja
            }
        }
            // Paneles de herramienta como overlay inferior. El bloque va en una lambda
            // composable para que compile como metodo aparte: metido en el cuerpo de
            // EditorScreen se pasa del limite de 64 KB de bytecode de un metodo (#225).
            // El hueco de la barra sale de restar dos medidas, no de un alto a ojo: la
            // barra crece con el tamano de fuente del sistema y con la barra de estado
            // (#78). Mientras no haya medida todavia, cero: es lo que habia antes.
            val panelTopInsetPx = topBarBottomWinPx - editorRootTopWinPx
            val panelTopInset = if (panelTopInsetPx.isNaN() || panelTopInsetPx <= 0f) {
                0.dp
            } else {
                with(LocalDensity.current) { panelTopInsetPx.toDp() }
            }
            val panelScroll = rememberScrollState()
            // Cada herramienta empieza por arriba. Sin esto el desplazamiento se heredaba
            // de la anterior: tras bajar en HDR scape hasta "Apply", Curves se abria ya
            // desplazada y sin su fila de canales a la vista (medido al probar #254).
            LaunchedEffect(activeTool) { panelScroll.scrollTo(0) }
            val panelSlot = Modifier.toolPanelSlot(
                this,
                wide,
                sideColumnW,
                if (base != null) app.revela.core.LooksStrip.BAND_DP.dp else 0.dp,
                panelTopInset,
                panelScroll
            )
            val toolPanels: @Composable () -> Unit = {
                if (activeTool != null) {
                    Column(
                        // Cuelga de la zona entera, no de la caja de la foto: en ancho tiene
                        // que poder irse a la columna lateral, que esta fuera de esa caja.
                        modifier = panelSlot
                            // Donde empieza el panel es donde deja de caber la foto (#46).
                            // Al lado no le quita alto a nada: NaN apaga ese encaje, que es lo
                            // que mira toolFitActive.
                            .onGloballyPositioned {
                                toolPanelTopWinPx =
                                    if (wide) Float.NaN else it.boundsInWindow().top
                            }
                    ) {
                        when (activeTool) {
                                    EditorTool.CURVES -> CurvesPanel(
                                        current = stack.stepLayers().filterIsInstance<Edit.Curves>().lastOrNull()
                                            ?: Edit.Curves(EffectiveAdjustments.defaultCurvePoints()),
                                        onChange = { c ->
                                            workingAdj = app.revela.core.ColorMath.Adjustments(
                                                curve = c.points,
                                                curveR = c.red,
                                                curveG = c.green,
                                                curveB = c.blue,
                                                curveLuma = c.luma
                                            )
                                        },
                                        onCommit = { c ->
                                            stack.apply(c)
                                            stackVersion++
                                            workingAdj = null
                                            persistSession()
                                        },
                                        onReset = {
                                            stack.removeTool(Tool.CURVES)
                                            stackVersion++
                                            workingAdj = null
                                            persistSession()
                                        }
                                    )

                                    EditorTool.SELECTIVE -> Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(Ui.panel)
                                            .padding(8.dp)
                                    ) {
                                        // Con scroll y una sola linea: los cuatro chips piden mas
                                        // ancho del que hay en 1080 px, y sin esto el ultimo se
                                        // medía contra lo que sobraba y partía "Structure" en dos
                                        // renglones (#148).
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            SelParam.entries.forEach { p ->
                                                FilterChip(
                                                    selected = selParam == p,
                                                    onClick = {
                                                        selParam = p
                                                        dragValue = Float.NaN
                                                    },
                                                    label = {
                                                        Text(
                                                            stringResource(p.labelRes),
                                                            fontSize = 12.sp,
                                                            maxLines = 1
                                                        )
                                                    },
                                                    modifier = Modifier.padding(horizontal = 4.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            stringResource(R.string.selective_hint),
                                            color = Ui.textDim,
                                            fontSize = 11.sp,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        // Ocultar los puntos mientras se mantiene pulsado:
                                        // mismo patron que el ojo de comparar (#145). El
                                        // Canvas de la foto lee este estado para dejar de
                                        // dibujar tinte, puntos y anillo (#450).
                                        val hideInteraction = remember { MutableInteractionSource() }
                                        val hidingPoints by hideInteraction.collectIsPressedAsState()
                                        LaunchedEffect(hidingPoints) { hideSelectivePoints = hidingPoints }
                                        IconButton(
                                            onClick = {},
                                            interactionSource = hideInteraction,
                                            modifier = Modifier.align(Alignment.CenterHorizontally)
                                        ) {
                                            Icon(
                                                Icons.Outlined.VisibilityOff,
                                                stringResource(R.string.selective_hide_points),
                                                tint = Ui.icon
                                            )
                                        }
                                    }

                                    EditorTool.VIGNETTE -> Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(Ui.panel)
                                            .padding(horizontal = 16.dp, vertical = 8.dp)
                                    ) {
                                        val currentV = workingVignette
                                            ?: stack.stepLayers().filterIsInstance<Edit.Vignette>().firstOrNull()
                                            ?: app.revela.core.OpeningLook.vignette()
                                        // Brillo exterior = -strength, en los dos sentidos (#405).
                                        ParamSlider(
                                            stringResource(R.string.outer_brightness),
                                            -currentV.strength,
                                            range = -1f..1f
                                        ) { workingVignette = currentV.copy(strength = -it) }
                                        ParamSlider(
                                            stringResource(R.string.inner_brightness),
                                            currentV.inner,
                                            range = -1f..1f
                                        ) { workingVignette = currentV.copy(inner = it) }
                                        Text(
                                            stringResource(R.string.vignette_center_hint),
                                            color = Ui.textDim,
                                            fontSize = 11.sp
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                            OutlinedButton(onClick = {
                                                stack.removeTool(Tool.VIGNETTE)
                                                stackVersion++
                                                // Igual que el resto: vuelve a como abrio (#156).
                                                workingVignette = app.revela.core.OpeningLook.vignette()
                                                persistSession()
                                            }) { Text(stringResource(R.string.remove)) }
                                            Button(onClick = {
                                                stack.apply(currentV)
                                                stackVersion++
                                                workingVignette = null
                                                persistSession()
                                                activeTool = null
                                            }) { Text(stringResource(R.string.apply)) }
                                        }
                                    }

                                    EditorTool.HEAL -> Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(Ui.panel)
                                            .padding(horizontal = 16.dp, vertical = 8.dp)
                                    ) {
                                        Text(
                                            stringResource(R.string.brush_size_percent, (brushSize * 100).toInt()),
                                            color = Ui.text,
                                            fontSize = 13.sp
                                        )
                                        Slider(
                                            value = brushSize,
                                            onValueChange = { brushSize = it },
                                            valueRange = 0.02f..0.12f,
                                            modifier = Modifier.sliderSemantics(
                                                stringResource(R.string.param_brush),
                                                app.revela.core.ParamFormat.percentValue((brushSize * 100).toInt())
                                            )
                                        )
                                        // Deshacer y rehacer de dentro de la herramienta: se
                                        // mueven por los trazos curados de uno en uno (#421).
                                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                            IconButton(
                                                onClick = { healSession = healSession.undo() },
                                                enabled = healSession.canUndo
                                            ) { Icon(Icons.AutoMirrored.Outlined.Undo, stringResource(R.string.undo), tint = Ui.icon) }
                                            IconButton(
                                                onClick = { healSession = healSession.redo() },
                                                enabled = healSession.canRedo
                                            ) { Icon(Icons.AutoMirrored.Outlined.Redo, stringResource(R.string.redo), tint = Ui.icon) }
                                        }
                                    }

                                    EditorTool.PERSPECTIVE -> Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(Ui.panel)
                                            .padding(horizontal = 16.dp, vertical = 8.dp)
                                    ) {
                                        Text(
                                            stringResource(R.string.perspective_hint),
                                            color = Ui.text,
                                            fontSize = 13.sp
                                        )
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState())
                                                .padding(vertical = 6.dp)
                                        ) {
                                            listOf(
                                                "free" to R.string.free, "scale" to R.string.scale,
                                                "tilt" to R.string.tilt, "rotate" to R.string.rotate
                                            ).forEach { (id, label) ->
                                                FilterChip(
                                                    selected = perspMode == id,
                                                    onClick = {
                                                        perspMode = id
                                                        if (id == "rotate") {
                                                            workingEdit = Edit.Perspective(
                                                                app.revela.core.PerspectiveMath.rotatedPlane(
                                                                    perspYaw, perspPitch, perspRoll
                                                                ), id, perspFill, fillVersion = app.revela.core.SmartFill.VERSION
                                                            )
                                                        } else {
                                                            val keep = (workingEdit as? Edit.Perspective)
                                                                ?.takeIf { it.mode != "rotate" }?.corners
                                                            perspCorners = keep ?: app.revela.core.PerspectiveCorners.IDENTITY
                                                            workingEdit = Edit.Perspective(perspCorners, id, perspFill, fillVersion = app.revela.core.SmartFill.VERSION)
                                                        }
                                                    },
                                                    label = { Text(stringResource(label), maxLines = 1) }
                                                )
                                            }
                                        }
                                        // Que hay donde la foto ya no llega. Replicar el borde
                                        // tapa el hueco pero lo embadurna; en plano se ve exacto
                                        // lo que hay que recortar.
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState())
                                                .padding(bottom = 6.dp)
                                        ) {
                                            listOf(
                                                "" to R.string.edge_fill,
                                                app.revela.core.ExpandFill.SMART to R.string.smart_fill,
                                                app.revela.core.ExpandFill.WHITE to R.string.white_fill,
                                                app.revela.core.ExpandFill.BLACK to R.string.black_fill
                                            ).forEach { (id, label) ->
                                                FilterChip(
                                                    selected = perspFill == id,
                                                    onClick = {
                                                        perspFill = id
                                                        workingEdit = (workingEdit as? Edit.Perspective)
                                                            ?.copy(fill = id, fillVersion = app.revela.core.SmartFill.VERSION)
                                                            ?: Edit.Perspective(perspCorners, perspMode, id, fillVersion = app.revela.core.SmartFill.VERSION)
                                                    },
                                                    label = { Text(stringResource(label), fontSize = 12.sp, maxLines = 1) }
                                                )
                                            }
                                        }
                                        if (perspFill == app.revela.core.ExpandFill.SMART) {
                                            Text(
                                                stringResource(R.string.smart_fill_hint),
                                                color = Ui.textDim,
                                                fontSize = 12.sp
                                            )
                                        }
                                        if (perspMode == "rotate") {
                                            Text(
                                                stringResource(R.string.horizontal_degrees, app.revela.core.ParamFormat.signedDegrees(perspYaw)),
                                                color = Ui.text, fontSize = 12.sp
                                            )
                                            Slider(
                                                value = perspYaw,
                                                onValueChange = {
                                                    perspYaw = it
                                                    workingEdit = Edit.Perspective(
                                                        app.revela.core.PerspectiveMath.rotatedPlane(
                                                            perspYaw, perspPitch, perspRoll
                                                        ), "rotate", perspFill, fillVersion = app.revela.core.SmartFill.VERSION
                                                    )
                                                },
                                                valueRange = -app.revela.core.PerspectiveGesture.YAW_MAX_DEG..app.revela.core.PerspectiveGesture.YAW_MAX_DEG,
                                                modifier = Modifier.sliderSemantics(
                                                    stringResource(R.string.param_horizontal),
                                                    app.revela.core.ParamFormat.signedDegrees(perspYaw)
                                                )
                                            )
                                            Text(
                                                stringResource(R.string.vertical_degrees, app.revela.core.ParamFormat.signedDegrees(perspPitch)),
                                                color = Ui.text, fontSize = 12.sp
                                            )
                                            Slider(
                                                value = perspPitch,
                                                onValueChange = {
                                                    perspPitch = it
                                                    workingEdit = Edit.Perspective(
                                                        app.revela.core.PerspectiveMath.rotatedPlane(
                                                            perspYaw, perspPitch, perspRoll
                                                        ), "rotate", perspFill, fillVersion = app.revela.core.SmartFill.VERSION
                                                    )
                                                },
                                                valueRange = -app.revela.core.PerspectiveGesture.PITCH_MAX_DEG..app.revela.core.PerspectiveGesture.PITCH_MAX_DEG,
                                                modifier = Modifier.sliderSemantics(
                                                    stringResource(R.string.param_vertical),
                                                    app.revela.core.ParamFormat.signedDegrees(perspPitch)
                                                )
                                            )
                                            Text(
                                                stringResource(R.string.rotation_degrees, app.revela.core.ParamFormat.signedDegrees(perspRoll)),
                                                color = Ui.text, fontSize = 12.sp
                                            )
                                            Slider(
                                                value = perspRoll,
                                                onValueChange = {
                                                    perspRoll = it
                                                    workingEdit = Edit.Perspective(
                                                        app.revela.core.PerspectiveMath.rotatedPlane(
                                                            perspYaw, perspPitch, perspRoll
                                                        ), "rotate", perspFill, fillVersion = app.revela.core.SmartFill.VERSION
                                                    )
                                                },
                                                valueRange = -app.revela.core.PerspectiveGesture.ROLL_MAX_DEG..app.revela.core.PerspectiveGesture.ROLL_MAX_DEG,
                                                modifier = Modifier.sliderSemantics(
                                                    stringResource(R.string.param_rotation),
                                                    app.revela.core.ParamFormat.signedDegrees(perspRoll)
                                                )
                                            )
                                        }
                                        OutlinedButton(onClick = {
                                            perspCorners = app.revela.core.PerspectiveCorners.IDENTITY
                                            perspYaw = 0f; perspPitch = 0f; perspRoll = 0f
                                            workingEdit = Edit.Perspective(perspCorners, perspMode, perspFill, fillVersion = app.revela.core.SmartFill.VERSION)
                                        }) { Text(stringResource(R.string.reset)) }
                                    }

                                    EditorTool.EXPAND -> Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(Ui.panel)
                                            .padding(horizontal = 16.dp, vertical = 8.dp)
                                    ) {
                                        Text(
                                            stringResource(R.string.expand_hint),
                                            color = Ui.text,
                                            fontSize = 13.sp
                                        )
                                        StyleChips(
                                            ids = app.revela.core.ExpandFill.ids,
                                            selected = expandFill,
                                            label = { expandFillLabel(it) },
                                            onSelect = {
                                                expandFill = it
                                                workingEdit = Edit.Expand(expandEdges, fill = it, fillVersion = app.revela.core.SmartFill.VERSION)
                                            }
                                        )
                                        if (expandFill == app.revela.core.ExpandFill.SMART) {
                                            Text(
                                                stringResource(R.string.smart_fill_hint),
                                                color = Ui.textDim,
                                                fontSize = 12.sp
                                            )
                                        }
                                        OutlinedButton(onClick = {
                                            expandEdges = app.revela.core.ExpandEdges()
                                            workingEdit = Edit.Expand(expandEdges, fill = expandFill, fillVersion = app.revela.core.SmartFill.VERSION)
                                        }) { Text(stringResource(R.string.reset)) }
                                    }

                                    EditorTool.MASK -> Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(Ui.panel)
                                            .padding(horizontal = 16.dp, vertical = 8.dp)
                                    ) {
                                        val layerName = maskTarget
                                            ?.let { id -> stack.edits.getOrNull(stack.layerIds.indexOf(id)) }
                                            ?.let { layerLabel(it) }
                                            .orEmpty()
                                        Text(
                                            stringResource(R.string.mask_editing, layerName),
                                            color = Ui.text,
                                            fontSize = 13.sp
                                        )
                                        Text(
                                            stringResource(
                                                if (maskInverted) R.string.mask_hint_inverted else R.string.mask_hint
                                            ),
                                            color = Ui.textDim,
                                            fontSize = 12.sp
                                        )
                                        Slider(
                                            value = brushSize,
                                            onValueChange = { brushSize = it },
                                            valueRange = 0.02f..0.30f,
                                            modifier = Modifier.sliderSemantics(
                                                stringResource(R.string.param_brush),
                                                app.revela.core.ParamFormat.percentValue((brushSize * 100).toInt())
                                            )
                                        )
                                        // Opacidad del pincel de Pilas en cinco pasos; 0 es la
                                        // goma, como en Snapseed (#408).
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState())
                                        ) {
                                            app.revela.core.LayerMask.OPACITY_STEPS.forEach { op ->
                                                FilterChip(
                                                    selected = maskOpacity == op,
                                                    onClick = { maskOpacity = op },
                                                    label = {
                                                        Text(
                                                            if (op == 0f) stringResource(R.string.mask_eraser)
                                                            else "${(op * 100).toInt()}",
                                                            maxLines = 1
                                                        )
                                                    }
                                                )
                                            }
                                        }
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState())
                                        ) {
                                            FilterChip(
                                                selected = maskInverted,
                                                onClick = { maskInverted = !maskInverted },
                                                label = { Text(stringResource(R.string.mask_invert), maxLines = 1) }
                                            )
                                            // Ver lo ya pintado (#451). Interruptor de vista:
                                            // no toca la pila ni la foto.
                                            FilterChip(
                                                selected = maskShown,
                                                onClick = { maskShown = !maskShown },
                                                label = {
                                                    Text(
                                                        stringResource(R.string.brush_show_mask),
                                                        maxLines = 1
                                                    )
                                                }
                                            )
                                            OutlinedButton(
                                                onClick = {
                                                    maskStrokes = emptyList()
                                                    maskOpacities = emptyList()
                                                    strokeX.clear(); strokeBreaks.clear()
                                                    strokeY.clear()
                                                },
                                                enabled = maskStrokes.isNotEmpty() || strokeX.isNotEmpty()
                                            ) { Text(stringResource(R.string.mask_clear)) }
                                        }
                                    }

                                    EditorTool.BRUSH -> Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(Ui.panel)
                                            .padding(horizontal = 16.dp, vertical = 8.dp)
                                    ) {
                                        Text(
                                            if (brushAmount == 0f) {
                                                stringResource(R.string.brush_eraser_combo, (brushSize * 100).toInt())
                                            } else {
                                                stringResource(R.string.brush_intensity_combo, (brushSize * 100).toInt(), (brushAmount * 100).toInt())
                                            },
                                            color = Ui.text,
                                            fontSize = 13.sp
                                        )
                                        Slider(
                                            value = brushSize,
                                            onValueChange = { brushSize = it },
                                            valueRange = 0.02f..0.12f,
                                            modifier = Modifier.sliderSemantics(
                                                stringResource(R.string.param_brush),
                                                app.revela.core.ParamFormat.percentValue((brushSize * 100).toInt())
                                            )
                                        )
                                        // Intensidad del pincel por pasos, con la goma nombrada
                                        // en el 0. Flechas abajo y arriba como en Snapseed (#428).
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            IconButton(
                                                onClick = { brushAmount = app.revela.core.BrushMath.stepIntensity(brushAmount, -1) },
                                                enabled = brushAmount > app.revela.core.BrushMath.INTENSITY_STEPS.first()
                                            ) {
                                                Icon(
                                                    Icons.Filled.KeyboardArrowDown,
                                                    stringResource(R.string.brush_intensity_down),
                                                    tint = Ui.icon
                                                )
                                            }
                                            Text(
                                                if (brushAmount == 0f) stringResource(R.string.brush_eraser)
                                                else app.revela.core.ParamFormat.percent(-1f, brushAmount),
                                                maxLines = 1,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.widthIn(min = 96.dp)
                                            )
                                            IconButton(
                                                onClick = { brushAmount = app.revela.core.BrushMath.stepIntensity(brushAmount, 1) },
                                                enabled = brushAmount < app.revela.core.BrushMath.INTENSITY_STEPS.last()
                                            ) {
                                                Icon(
                                                    Icons.Filled.KeyboardArrowUp,
                                                    stringResource(R.string.brush_intensity_up),
                                                    tint = Ui.icon
                                                )
                                            }
                                        }
                                        // Cuatro parametros no caben en 1080 px: "Dodge & burn"
                                        // quedaba cortado contra el borde y era inalcanzable (#153).
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState())
                                                .padding(vertical = 4.dp)
                                        ) {
                                            app.revela.core.BrushMath.PARAMS.forEach { (id, label) ->
                                                FilterChip(
                                                    selected = brushParam == id,
                                                    onClick = { brushParam = id },
                                                    label = { Text(stringResource(label), maxLines = 1) }
                                                )
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                            // Sin "Aplicar pincelada" ni "Descartar": cada
                                            // pasada entra al levantar el dedo, estas flechas
                                            // se mueven por ellas y la X tira la visita (#466).
                                            IconButton(
                                                onClick = { brushSession = brushSession.undo() },
                                                enabled = brushSession.canUndo
                                            ) { Icon(Icons.AutoMirrored.Outlined.Undo, stringResource(R.string.undo), tint = Ui.icon) }
                                            IconButton(
                                                onClick = { brushSession = brushSession.redo() },
                                                enabled = brushSession.canRedo
                                            ) { Icon(Icons.AutoMirrored.Outlined.Redo, stringResource(R.string.redo), tint = Ui.icon) }
                                            // Ver lo ya pintado (#271). Es un interruptor de
                                            // vista: no toca la pila ni la foto.
                                            FilterChip(
                                                selected = brushMaskShown,
                                                onClick = { brushMaskShown = !brushMaskShown },
                                                label = {
                                                    Text(
                                                        stringResource(R.string.brush_show_mask),
                                                        maxLines = 1
                                                    )
                                                }
                                            )
                                        }
                                    }

                                    EditorTool.HEAD_POSE -> Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(Ui.panel)
                                            .padding(horizontal = 16.dp, vertical = 8.dp)
                                    ) {
                                        Text(
                                            when (hpStep) {
                                                0 -> stringResource(R.string.head_pose_step1)
                                                1 -> stringResource(R.string.head_pose_step2)
                                                2 -> stringResource(R.string.head_pose_step3)
                                                else -> stringResource(R.string.head_pose_adjust)
                                            },
                                            color = Ui.text,
                                            fontSize = 13.sp
                                        )
                                        Text(
                                            stringResource(R.string.horizontal_rotation_degrees, app.revela.core.ParamFormat.signedDegrees(hpYawDeg)),
                                            color = Ui.text, fontSize = 12.sp
                                        )
                                        Slider(
                                            value = hpYawDeg,
                                            onValueChange = { hpYawDeg = it; pushHeadPose() },
                                            // El tope lo dice el nucleo, que es tambien donde
                                            // para el gesto (#330): dos topes distintos dejarian
                                            // el deslizador al final con la cabeza girando.
                                            valueRange =
                                                -app.revela.core.HeadPoseDrag.MAX_DEG..app.revela.core.HeadPoseDrag.MAX_DEG,
                                            modifier = Modifier.sliderSemantics(
                                                stringResource(R.string.param_horizontal_rotation),
                                                app.revela.core.ParamFormat.signedDegrees(hpYawDeg)
                                            )
                                        )
                                        Text(
                                            stringResource(R.string.vertical_rotation_degrees, app.revela.core.ParamFormat.signedDegrees(hpPitchDeg)),
                                            color = Ui.text, fontSize = 12.sp
                                        )
                                        Slider(
                                            value = hpPitchDeg,
                                            onValueChange = { hpPitchDeg = it; pushHeadPose() },
                                            valueRange =
                                                -app.revela.core.HeadPoseDrag.MAX_DEG..app.revela.core.HeadPoseDrag.MAX_DEG,
                                            modifier = Modifier.sliderSemantics(
                                                stringResource(R.string.param_vertical_rotation),
                                                app.revela.core.ParamFormat.signedDegrees(hpPitchDeg)
                                            )
                                        )
                                        // Los otros tres mandos de la herramienta (#264).
                                        // Van de -1 a 1 en el modelo y se ensenan de -100 a
                                        // 100. Lo escribe `ParamSlider` y no una cadena de
                                        // aqui (#349): escrito a mano el numero salia sin
                                        // signo ("Tamano de pupila 35"), y el signo es la
                                        // mitad del dato, porque dice si la pupila crece o
                                        // mengua. Son los mismos deslizadores que Blanco y
                                        // negro, asi que el mismo componente.
                                        ParamSlider(
                                            stringResource(R.string.param_pupil_size),
                                            hpPupil,
                                            range = -1f..1f
                                        ) { hpPupil = it; pushHeadPose() }
                                        ParamSlider(
                                            stringResource(R.string.param_smile),
                                            hpSmile,
                                            range = -1f..1f
                                        ) { hpSmile = it; pushHeadPose() }
                                        ParamSlider(
                                            stringResource(R.string.param_focal_length),
                                            hpFocal,
                                            range = -1f..1f
                                        ) { hpFocal = it; pushHeadPose() }
                                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                            OutlinedButton(onClick = {
                                                hpLeft = null; hpRight = null; hpMouth = null
                                                hpStep = 0
                                                workingEdit = null
                                            }) { Text(stringResource(R.string.reset_points)) }
                                        }
                                    }

                                    EditorTool.CROP -> {
                                        val g0 = cropWorking ?: geometry
                                        // El mismo lienzo que dibuja el visor: con un Expand
                                        // aplicado, la foto base ya no tiene la forma del
                                        // lienzo, y las proporciones fijas (1:1, 4:3) salian
                                        // cortadas contra una caja equivocada (#143).
                                        val frameAspect0 = preview?.let {
                                            app.revela.core.ViewportMath.canvasAspect(
                                                it.width, it.height,
                                                app.revela.core.ViewportMath.pendingTurns(
                                                    g0.quarterTurns, previewBakedTurns
                                                )
                                            )
                                        } ?: base?.let {
                                            app.revela.core.ViewportMath.canvasAspect(
                                                it.width, it.height, g0.quarterTurns
                                            )
                                        } ?: 1f
                                        // Abrir Recortar NO toca el encuadre: la caja arranca
                                        // en el fotograma entero. Hasta #310 se metia a
                                        // `0.1 .. 0.9` "para que se vieran los tiradores", y
                                        // el precio era que abrir la herramienta y aceptar sin
                                        // tocar nada se comia el 19% de la foto (medido: PNG
                                        // exportado de 960x640 sobre un original de 1200x800).
                                        // Los tiradores se cogen igual, porque `hitHandle` mira
                                        // el radio tambien hacia DENTRO de la foto.
                                        CropPanel(
                                            geometry = cropWorking ?: geometry,
                                            frameAspect = frameAspect0,
                                            drawMode = cropDrawMode,
                                            selectedRatio = cropRatio,
                                            onRatioChange = { cropRatio = it },
                                            onDrawModeChange = { cropDrawMode = it },
                                            onChange = { workingGeometry = it },
                                            // El mismo giro que la herramienta Rotar, ni uno
                                            // escrito a mano aqui: giran tambien los puntos y
                                            // las mascaras, y en un unico paso de deshacer
                                            // (#296).
                                            onRotate = { rotateBy(it) },
                                            onCommit = {
                                                workingGeometry?.let { commitGeometry(it) }
                                                workingGeometry = null
                                                activeTool = null
                                            },
                                            onCancel = {
                                                workingGeometry = null
                                                activeTool = null
                                            }
                                        )
                                    }

                                    EditorTool.TUNE -> Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(Ui.panel)
                                            .padding(vertical = 8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            IconButton(onClick = { runAuto() }, modifier = Modifier.size(44.dp)) {
                                                Icon(
                                                    Icons.Filled.AutoFixHigh,
                                                    contentDescription = stringResource(R.string.auto),
                                                    tint = Ui.icon
                                                )
                                            }
                                            Spacer(Modifier.width(10.dp))
                                            HistogramView(
                                                bins = histBins,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(40.dp)
                                            )
                                        }
                                        AnimatedVisibility(showAutoSnack) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(stringResource(R.string.auto_adjusted), color = Ui.text, fontSize = 13.sp)
                                                Spacer(Modifier.weight(1f))
                                                TextButton(onClick = { undoAuto() }) { Text(stringResource(R.string.undo)) }
                                            }
                                        }
                                        // Los ocho parametros de [TuneParam] no caben de una vez:
                                        // la fila se desplaza sola hasta el elegido, que ademas
                                        // se puede cambiar con el gesto vertical sobre la foto.
                                        // (Eran cinco cuando se escribio esto en #29; ambiente,
                                        // altas luces y sombras llegaron en #42.)
                                        val tuneRowState = rememberLazyListState()
                                        LaunchedEffect(tuneParam) {
                                            tuneRowState.animateScrollToItem(
                                                TuneParam.entries.indexOf(tuneParam).coerceAtLeast(0)
                                            )
                                        }
                                        LazyRow(
                                            state = tuneRowState,
                                            modifier = Modifier.fillMaxWidth(),
                                            contentPadding = PaddingValues(horizontal = 12.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            items(TuneParam.entries.toList()) { p ->
                                                FilterChip(
                                                    selected = tuneParam == p,
                                                    onClick = {
                                                        tuneParam = p
                                                        dragValue = Float.NaN
                                                    },
                                                    label = { Text(stringResource(p.labelRes), fontSize = 12.sp) }
                                                )
                                            }
                                        }
                                        Text(
                                            stringResource(R.string.tune_gesture_hint),
                                            color = Ui.textDim,
                                            fontSize = 11.sp,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }

                                    EditorTool.ROTATE -> Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(Ui.panel)
                                            .padding(vertical = 10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            // Los iconos de estos dos botones van sin descripcion a
                                            // proposito: el texto de al lado ya dice que hacen, y
                                            // describirlos haria que TalkBack lo leyera dos veces.
                                            OutlinedButton(onClick = { rotateBy(-1) }) {
                                                Icon(Icons.Filled.RotateLeft, contentDescription = null, tint = Ui.icon)
                                                Spacer(Modifier.width(6.dp))
                                                Text(stringResource(R.string.rotate_90_left), color = Ui.text)
                                            }
                                            Spacer(Modifier.width(12.dp))
                                            OutlinedButton(onClick = { rotateBy(1) }) {
                                                Icon(Icons.Filled.RotateRight, contentDescription = null, tint = Ui.icon)
                                                Spacer(Modifier.width(6.dp))
                                                Text(stringResource(R.string.rotate_90_right), color = Ui.text)
                                            }
                                            Spacer(Modifier.width(12.dp))
                                            OutlinedButton(onClick = { mirrorPhoto() }) {
                                                Icon(Icons.Filled.Flip, contentDescription = null, tint = Ui.icon)
                                                Spacer(Modifier.width(6.dp))
                                                Text(stringResource(R.string.mirror), color = Ui.text)
                                            }
                                        }
                                        Text(
                                            stringResource(R.string.rotate_hint),
                                            color = Ui.textDim,
                                            fontSize = 11.sp,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 6.dp)
                                        )
                                    }

                                    EditorTool.BNW -> {
                                        val current = currentBnwFilter()
                                        // El edit en curso manda sobre el de la pila: los tres
                                        // deslizadores se previsualizan antes de confirmarse.
                                        val curB = (workingEdit as? Edit.Bnw)
                                            ?: stack.stepLayers().filterIsInstance<Edit.Bnw>().lastOrNull()
                                            ?: Edit.Bnw()
                                        // Filtro que se ve AHORA en pantalla, que es el que
                                        // tiene que salir marcado: el del edit en curso si lo
                                        // hay, ninguno si se esta quitando la conversion, y el
                                        // de la pila en reposo.
                                        val shownFilter = when {
                                            workingRemoval == Tool.BNW -> null
                                            workingEdit is Edit.Bnw -> curB.filter
                                            else -> current
                                        }
                                        val bnwPending =
                                            workingEdit is Edit.Bnw || workingRemoval == Tool.BNW
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(Ui.panel)
                                                .padding(vertical = 8.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.Center
                                            ) {
                                                listOf(
                                                    "neutral" to R.string.neutral,
                                                    "red" to R.string.red,
                                                    "orange" to R.string.orange,
                                                    "yellow" to R.string.yellow,
                                                    "green" to R.string.green,
                                                    "blue" to R.string.blue
                                                ).forEach { (id, label) ->
                                                    FilterChip(
                                                        selected = shownFilter == id,
                                                        onClick = {
                                                            // El filtro se PREVISUALIZA, como los tres
                                                            // deslizadores de abajo: confirmarlo al
                                                            // tocarlo dejaba la foto en blanco y negro
                                                            // aunque luego cerraras la herramienta
                                                            // (#81). Arrastra lo que ya hubiera en los
                                                            // deslizadores en vez de descartarlo.
                                                            workingEdit = curB.copy(filter = id)
                                                            workingRemoval = null
                                                        },
                                                        label = { Text(stringResource(label), fontSize = 12.sp) },
                                                        modifier = Modifier.padding(horizontal = 4.dp)
                                                    )
                                                }
                                                FilterChip(
                                                    selected = shownFilter == null,
                                                    onClick = {
                                                        // Volver a color es un borrado, y tambien
                                                        // espera a Aplicar: si no, cerrar la
                                                        // herramienta se tragaba el blanco y negro
                                                        // que ya estuviera guardado (#81).
                                                        workingEdit = null
                                                        // Sin nada guardado no hay nada que quitar:
                                                        // marcarlo sacaria un Aplicar que no aplica.
                                                        workingRemoval =
                                                            if (current != null) Tool.BNW else null
                                                    },
                                                    label = { Text(stringResource(R.string.color), fontSize = 12.sp) },
                                                    modifier = Modifier.padding(horizontal = 4.dp)
                                                )
                                            }
                                            // El revelado va en su propia fila: el cristal con
                                            // el que se tomo y como se revelo son dos preguntas,
                                            // y se elige una de cada. No se guarda cual se pulso
                                            // porque los tres deslizadores ya lo dicen todo.
                                            StyleChips(
                                                ids = app.revela.core.BnwStyle.ids,
                                                selected = "",
                                                label = { bnwStyleLabel(it) },
                                                onSelect = {
                                                    workingEdit = app.revela.core.BnwStyle.applyTo(curB, it)
                                                }
                                            )
                                            Column(Modifier.padding(horizontal = 16.dp)) {
                                                ParamSlider(
                                                    stringResource(R.string.brightness),
                                                    curB.brightness,
                                                    range = -1f..1f
                                                ) { workingEdit = curB.copy(brightness = it) }
                                                ParamSlider(
                                                    stringResource(R.string.contrast),
                                                    curB.contrast,
                                                    range = -1f..1f
                                                ) { workingEdit = curB.copy(contrast = it) }
                                                ParamSlider(stringResource(R.string.grain), curB.grain) {
                                                    workingEdit = curB.copy(grain = it)
                                                }
                                                if (bnwPending) {
                                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                                        OutlinedButton(onClick = {
                                                            workingEdit = null
                                                            workingRemoval = null
                                                        }) {
                                                            Text(stringResource(R.string.reset))
                                                        }
                                                        Button(onClick = {
                                                            if (workingRemoval == Tool.BNW) {
                                                                commitWorkingRemoval(Tool.BNW)
                                                            } else {
                                                                commitWorkingEdit(curB)
                                                            }
                                                        }) { Text(stringResource(R.string.apply)) }
                                                    }
                                                }
                                            }
                                            Text(
                                                stringResource(R.string.bnw_hint),
                                                color = Ui.textDim,
                                                fontSize = 11.sp,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                    }

                                    EditorTool.TONE -> Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(Ui.panel)
                                            .padding(horizontal = 16.dp, vertical = 8.dp)
                                    ) {
                                        TonalSlider(stringResource(R.string.shadows), effective().tonalShadows) { v ->
                                            workingAdj = effective().copy(tonalShadows = v)
                                        }
                                        TonalSlider(stringResource(R.string.midtones), effective().tonalMidtones) { v ->
                                            workingAdj = effective().copy(tonalMidtones = v)
                                        }
                                        TonalSlider(stringResource(R.string.highlights), effective().tonalHighlights) { v ->
                                            workingAdj = effective().copy(tonalHighlights = v)
                                        }
                                        ParamSlider(
                                            stringResource(R.string.shadow_protect),
                                            effective().tonalShadowProtect
                                        ) { v -> workingAdj = effective().copy(tonalShadowProtect = v) }
                                        ParamSlider(
                                            stringResource(R.string.highlight_protect),
                                            effective().tonalHighlightProtect
                                        ) { v -> workingAdj = effective().copy(tonalHighlightProtect = v) }
                                        Text(
                                            stringResource(R.string.tonal_protect_hint),
                                            color = Ui.textDim,
                                            fontSize = 11.sp
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            TextButton(onClick = {
                                                stack.removeTool(Tool.TONAL)
                                                stackVersion++
                                                workingAdj = null
                                                persistSession()
                                            }) { Text(stringResource(R.string.reset), color = Ui.textDim) }
                                            Spacer(Modifier.width(16.dp))
                                            Button(onClick = {
                                                commitTonal()
                                                activeTool = null
                                            }) { Text(stringResource(R.string.apply)) }
                                        }
                                    }

                                    EditorTool.WB -> Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(Ui.panel)
                                            .padding(horizontal = 16.dp, vertical = 8.dp)
                                    ) {
                                        TonalSlider(stringResource(R.string.temperature), effective().temperature) { v ->
                                            workingAdj = effective().copy(temperature = v)
                                        }
                                        TonalSlider(stringResource(R.string.tint), effective().tint) { v ->
                                            workingAdj = effective().copy(tint = v)
                                        }
                                        // Automatico y cuentagotas dejan PUESTOS la temperatura y
                                        // el tinte, no una correccion aparte: siguen siendo los
                                        // mismos deslizadores de arriba y se pueden retocar.
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            OutlinedButton(
                                                onClick = {
                                                    base?.let { b ->
                                                        val ve = loQueSeVe(b)
                                                        val n = app.revela.core.WhiteBalanceMath
                                                            .auto(b, ve?.first, ve?.second)
                                                        workingAdj = effective().copy(
                                                            temperature = n.temperature,
                                                            tint = n.tint
                                                        )
                                                        wbProblem = null
                                                        wbPicking = false
                                                    }
                                                },
                                                enabled = base != null
                                            ) { Text(stringResource(R.string.auto)) }
                                            Spacer(Modifier.width(12.dp))
                                            FilterChip(
                                                selected = wbPicking,
                                                onClick = {
                                                    wbPicking = !wbPicking
                                                    wbProblem = null
                                                },
                                                label = { Text(stringResource(R.string.wb_pick), fontSize = 12.sp) }
                                            )
                                        }
                                        Text(
                                            when {
                                                wbProblem == app.revela.core.WhiteBalanceMath.Problem.CLIPPED ->
                                                    stringResource(R.string.wb_clipped)

                                                wbProblem == app.revela.core.WhiteBalanceMath.Problem.TOO_DARK ->
                                                    stringResource(R.string.wb_too_dark)

                                                wbProblem == app.revela.core.WhiteBalanceMath.Problem.NOT_PHOTO ->
                                                    stringResource(R.string.wb_not_photo)

                                                wbPicking -> stringResource(R.string.wb_pick_hint)
                                                else -> stringResource(R.string.wb_hint)
                                            },
                                            color = Ui.textDim,
                                            fontSize = 11.sp,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 4.dp)
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            TextButton(onClick = {
                                                stack.removeTool(Tool.WHITE_BALANCE)
                                                stackVersion++
                                                workingAdj = null
                                                persistSession()
                                            }) { Text(stringResource(R.string.reset), color = Ui.textDim) }
                                            Spacer(Modifier.width(16.dp))
                                            Button(onClick = {
                                                val cur = effective()
                                                stack.apply(
                                                    Edit.WhiteBalance(temperature = cur.temperature, tint = cur.tint)
                                                )
                                                stackVersion++
                                                workingAdj = null
                                                persistSession()
                                            }) { Text(stringResource(R.string.apply)) }
                                        }
                                    }

                                    EditorTool.DEVELOP -> {
                                        val developLabels = listOf(
                                            R.string.exposure, R.string.shadows, R.string.highlights,
                                            R.string.contrast, R.string.structure, R.string.temperature,
                                            R.string.tint
                                        )
                                        val cur = (workingEdit as? Edit.Develop)
                                            ?: stack.stepLayers().filterIsInstance<Edit.Develop>().firstOrNull()
                                            ?: Edit.Develop()
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(Ui.panel)
                                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                        ) {
                                            LazyRow(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                items(developLabels.size) { idx ->
                                                    FilterChip(
                                                        selected = developParam.intValue == idx,
                                                        onClick = { developParam.intValue = idx },
                                                        label = { Text(stringResource(developLabels[idx]), fontSize = 12.sp) }
                                                    )
                                                }
                                            }
                                            // Un solo deslizador, el del parametro elegido: los siete
                                            // a la vez tapaban la foto (medido en el emulador).
                                            val elegido = developParam.intValue.coerceIn(0, developLabels.size - 1)
                                            val valor = when (elegido) {
                                                0 -> cur.exposure
                                                1 -> cur.shadows
                                                2 -> cur.highlights
                                                3 -> cur.contrast
                                                4 -> cur.structure
                                                5 -> cur.temperature
                                                else -> cur.tint
                                            }
                                            TonalSlider(
                                                stringResource(developLabels[elegido]),
                                                valor,
                                                if (elegido == 0) -2f..2f else -1f..1f
                                            ) { v ->
                                                workingEdit = when (elegido) {
                                                    0 -> cur.copy(exposure = v)
                                                    1 -> cur.copy(shadows = v)
                                                    2 -> cur.copy(highlights = v)
                                                    3 -> cur.copy(contrast = v)
                                                    4 -> cur.copy(structure = v)
                                                    5 -> cur.copy(temperature = v)
                                                    else -> cur.copy(tint = v)
                                                }
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                                OutlinedButton(onClick = { resetTool(Tool.DEVELOP) }) { Text(stringResource(R.string.reset)) }
                                                Button(onClick = {
                                                    commitWorkingEdit(workingEdit as? Edit.Develop ?: cur)
                                                    activeTool = null
                                                }) { Text(stringResource(R.string.apply)) }
                                            }
                                        }
                                    }

                                    EditorTool.DETAILS -> {
                                        val cur = (workingEdit as? Edit.Details)
                                            ?: stack.stepLayers().filterIsInstance<Edit.Details>().firstOrNull()
                                            ?: Edit.Details()
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(Ui.panel)
                                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                        ) {
                                            TonalSlider(stringResource(R.string.structure), cur.structure) { v ->
                                                workingEdit = cur.copy(structure = v)
                                            }
                                            TonalSlider(stringResource(R.string.sharpening), cur.sharpening) { v ->
                                                workingEdit = cur.copy(sharpening = v)
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                                OutlinedButton(onClick = { resetTool(Tool.DETAILS) }) { Text(stringResource(R.string.reset)) }
                                                Button(onClick = {
                                                    commitWorkingEdit(workingEdit as? Edit.Details ?: cur)
                                                    activeTool = null
                                                }) { Text(stringResource(R.string.apply)) }
                                            }
                                        }
                                    }

                                    EditorTool.HDR -> {
                                        val cur = (workingEdit as? Edit.Hdr)
                                            ?: stack.stepLayers().filterIsInstance<Edit.Hdr>().firstOrNull()
                                            ?: app.revela.core.OpeningLook.hdr()
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(Ui.panel)
                                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                        ) {
                                            StyleChips(
                                                ids = app.revela.core.HdrStyle.ids,
                                                selected = cur.style,
                                                label = { hdrStyleLabel(it) }
                                            ) { workingEdit = cur.copy(style = it) }
                                            ParamSlider(stringResource(R.string.intensity), cur.strength) {
                                                workingEdit = cur.copy(strength = it)
                                            }
                                            ParamSlider(
                                                stringResource(R.string.brightness),
                                                cur.brightness,
                                                range = -1f..1f
                                            ) { workingEdit = cur.copy(brightness = it) }
                                            ParamSlider(
                                                stringResource(R.string.saturation),
                                                cur.saturation,
                                                range = -1f..1f
                                            ) { workingEdit = cur.copy(saturation = it) }
                                            ParamSlider(stringResource(R.string.smoothing), cur.smoothing) {
                                                workingEdit = cur.copy(smoothing = it)
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                                OutlinedButton(onClick = { resetTool(Tool.HDR) }) {
                                                    Text(stringResource(R.string.reset))
                                                }
                                                Button(onClick = {
                                                    commitWorkingEdit(cur)
                                                    activeTool = null
                                                }) { Text(stringResource(R.string.apply)) }
                                            }
                                        }
                                    }

                                    EditorTool.GRAIN -> {
                                        val cur = (workingEdit as? Edit.Grain)
                                            ?: stack.stepLayers().filterIsInstance<Edit.Grain>().firstOrNull()
                                            ?: app.revela.core.OpeningLook.grain()
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(Ui.panel)
                                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                        ) {
                                            ParamSlider(stringResource(R.string.intensity), cur.strength) {
                                                workingEdit = cur.copy(strength = it)
                                            }
                                            ParamSlider(stringResource(R.string.grain_size), cur.size) {
                                                workingEdit = cur.copy(size = it)
                                            }
                                            // La fila entera, no solo el interruptor (#332):
                                            // el texto estaba al otro extremo de la fila y no
                                            // hacia nada, que es el peor sitio para un senuelo.
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .toggleable(
                                                        value = cur.colour,
                                                        onValueChange = { workingEdit = cur.copy(colour = it) },
                                                        role = androidx.compose.ui.semantics.Role.Switch
                                                    ),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    stringResource(R.string.coloured_grain),
                                                    color = Ui.text,
                                                    fontSize = 12.sp
                                                )
                                                Spacer(Modifier.weight(1f))
                                                Switch(checked = cur.colour, onCheckedChange = null)
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                                OutlinedButton(onClick = { resetTool(Tool.GRAIN) }) {
                                                    Text(stringResource(R.string.reset))
                                                }
                                                Button(onClick = {
                                                    commitWorkingEdit(cur)
                                                    activeTool = null
                                                }) { Text(stringResource(R.string.apply)) }
                                            }
                                        }
                                    }

                                    EditorTool.GLOW -> {
                                        val cur = (workingEdit as? Edit.Glow)
                                            ?: stack.stepLayers().filterIsInstance<Edit.Glow>().firstOrNull()
                                            ?: app.revela.core.OpeningLook.glow()
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(Ui.panel)
                                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                        ) {
                                            StyleChips(
                                                ids = app.revela.core.GlowStyle.ids,
                                                selected = cur.style,
                                                label = { glowStyleLabel(it) }
                                            ) { workingEdit = cur.copy(style = it) }
                                            ParamSlider(stringResource(R.string.intensity), cur.strength) {
                                                workingEdit = cur.copy(strength = it)
                                            }
                                            ParamSlider(
                                                stringResource(R.string.saturation),
                                                cur.saturation,
                                                range = -1f..1f
                                            ) { workingEdit = cur.copy(saturation = it) }
                                            ParamSlider(
                                                stringResource(R.string.warmth),
                                                cur.warmth,
                                                range = -1f..1f
                                            ) { workingEdit = cur.copy(warmth = it) }
                                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                                OutlinedButton(onClick = { resetTool(Tool.GLOW) }) {
                                                    Text(stringResource(R.string.reset))
                                                }
                                                Button(onClick = {
                                                    commitWorkingEdit(cur)
                                                    activeTool = null
                                                }) { Text(stringResource(R.string.apply)) }
                                            }
                                        }
                                    }

                                    EditorTool.LENS_BLUR -> {
                                        val cur = (workingEdit as? Edit.LensBlur)
                                            ?: stack.stepLayers().filterIsInstance<Edit.LensBlur>().firstOrNull()
                                            ?: app.revela.core.OpeningLook.lensBlur()
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(Ui.panel)
                                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                        ) {
                                            StyleChips(
                                                ids = app.revela.core.BlurShape.ids,
                                                selected = cur.shape,
                                                label = { blurShapeLabel(it) }
                                            ) { workingEdit = cur.copy(shape = it) }
                                            ParamSlider(stringResource(R.string.intensity), cur.strength) {
                                                workingEdit = cur.copy(strength = it)
                                            }
                                            ParamSlider(stringResource(R.string.blur_radius), cur.radius) {
                                                workingEdit = cur.copy(radius = it)
                                            }
                                            ParamSlider(stringResource(R.string.blur_transition), cur.transition) {
                                                workingEdit = cur.copy(transition = it)
                                            }
                                            // El angulo solo manda si la forma tiene orientacion: en un
                                            // circulo girar no hace absolutamente nada.
                                            if (cur.shape != app.revela.core.BlurShape.CIRCULAR) {
                                                ParamSlider(
                                                    stringResource(R.string.blur_angle),
                                                    cur.angleDeg / 180f,
                                                    valueText = app.revela.core.ParamFormat.text(
                                                        Tool.LENS_BLUR,
                                                        app.revela.core.ToolParams.ANGLE,
                                                        0f,
                                                        cur.angleDeg / 180f
                                                    )
                                                ) { workingEdit = cur.copy(angleDeg = it * 180f) }
                                            }
                                            ParamSlider(stringResource(R.string.blur_vignette), cur.vignette) {
                                                workingEdit = cur.copy(vignette = it)
                                            }
                                            // Forma de los brillos, como en Snapseed (#393).
                                            StyleChips(
                                                ids = app.revela.core.HighlightShape.ids,
                                                selected = cur.highlightShape,
                                                label = { highlightShapeLabel(it) }
                                            ) { workingEdit = cur.copy(highlightShape = it) }
                                            Text(
                                                stringResource(R.string.blur_center_hint),
                                                color = Ui.textDim,
                                                fontSize = 11.sp
                                            )
                                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                                OutlinedButton(onClick = { resetTool(Tool.LENS_BLUR) }) {
                                                    Text(stringResource(R.string.reset))
                                                }
                                                Button(onClick = {
                                                    commitWorkingEdit(cur)
                                                    activeTool = null
                                                }) { Text(stringResource(R.string.apply)) }
                                            }
                                        }
                                    }

                                    EditorTool.DRAMA -> DramaPanel(
                                        cur = (workingEdit as? Edit.Drama)
                                            ?: stack.stepLayers().filterIsInstance<Edit.Drama>().firstOrNull()
                                            ?: app.revela.core.OpeningLook.drama(),
                                        onEdit = { workingEdit = it },
                                        onReset = { resetTool(Tool.DRAMA) },
                                        onApply = {
                                            commitWorkingEdit(
                                                (workingEdit as? Edit.Drama)
                                                    ?: stack.stepLayers().filterIsInstance<Edit.Drama>().firstOrNull()
                                                    ?: app.revela.core.OpeningLook.drama()
                                            )
                                            activeTool = null
                                        }
                                    )

                                    EditorTool.VINTAGE -> VintagePanel(
                                        cur = (workingEdit as? Edit.Vintage)
                                            ?: stack.stepLayers().filterIsInstance<Edit.Vintage>().firstOrNull()
                                            ?: app.revela.core.OpeningLook.vintage(),
                                        onEdit = { workingEdit = it },
                                        onReset = { resetTool(Tool.VINTAGE) },
                                        onApply = {
                                            commitWorkingEdit(
                                                (workingEdit as? Edit.Vintage)
                                                    ?: stack.stepLayers().filterIsInstance<Edit.Vintage>().firstOrNull()
                                                    ?: app.revela.core.OpeningLook.vintage()
                                            )
                                            activeTool = null
                                        }
                                    )

                                    EditorTool.GRAINY_FILM -> GrainyFilmPanel(
                                        capa = (workingEdit as? Edit.GrainyFilm)
                                            ?: stack.stepLayers().filterIsInstance<Edit.GrainyFilm>().firstOrNull()
                                            ?: app.revela.core.OpeningLook.grainyFilm(),
                                        onEdit = { workingEdit = it },
                                        onReset = { resetTool(Tool.GRAINY_FILM) },
                                        onApply = {
                                            commitWorkingEdit(
                                                (workingEdit as? Edit.GrainyFilm)
                                                    ?: stack.stepLayers().filterIsInstance<Edit.GrainyFilm>().firstOrNull()
                                                    ?: app.revela.core.OpeningLook.grainyFilm()
                                            )
                                            activeTool = null
                                        }
                                    )

                                    EditorTool.RETROLUX -> RetroluxPanel(
                                        cur = (workingEdit as? Edit.Retrolux)
                                            ?: stack.stepLayers().filterIsInstance<Edit.Retrolux>().firstOrNull()
                                            ?: app.revela.core.OpeningLook.retrolux(),
                                        onEdit = { workingEdit = it },
                                        onReset = { resetTool(Tool.RETROLUX) },
                                        onApply = {
                                            commitWorkingEdit(
                                                (workingEdit as? Edit.Retrolux)
                                                    ?: stack.stepLayers().filterIsInstance<Edit.Retrolux>().firstOrNull()
                                                    ?: app.revela.core.OpeningLook.retrolux()
                                            )
                                            activeTool = null
                                        }
                                    )

                                    EditorTool.GRUNGE -> GrungePanel(
                                        cur = (workingEdit as? Edit.Grunge)
                                            ?: stack.stepLayers().filterIsInstance<Edit.Grunge>().firstOrNull()
                                            ?: app.revela.core.OpeningLook.grunge(),
                                        onEdit = { workingEdit = it },
                                        onReset = { resetTool(Tool.GRUNGE) },
                                        onApply = {
                                            commitWorkingEdit(
                                                (workingEdit as? Edit.Grunge)
                                                    ?: stack.stepLayers().filterIsInstance<Edit.Grunge>().firstOrNull()
                                                    ?: app.revela.core.OpeningLook.grunge()
                                            )
                                            activeTool = null
                                        }
                                    )

                                    EditorTool.NOIR -> NoirPanel(
                                        cur = (workingEdit as? Edit.Noir)
                                            ?: stack.stepLayers().filterIsInstance<Edit.Noir>().firstOrNull()
                                            ?: app.revela.core.OpeningLook.noir(),
                                        onEdit = { workingEdit = it },
                                        onReset = { resetTool(Tool.NOIR) },
                                        onApply = {
                                            commitWorkingEdit(
                                                (workingEdit as? Edit.Noir)
                                                    ?: stack.stepLayers().filterIsInstance<Edit.Noir>().firstOrNull()
                                                    ?: app.revela.core.OpeningLook.noir()
                                            )
                                            activeTool = null
                                        }
                                    )

                                    EditorTool.PORTRAIT -> {
                                        val cur = (workingEdit as? Edit.Portrait)
                                            ?: stack.stepLayers().filterIsInstance<Edit.Portrait>().firstOrNull()
                                            ?: app.revela.core.OpeningLook.portrait().withFace(detectedFace)
                                        PortraitPanel(
                                            cur = cur,
                                            onEdit = { workingEdit = it },
                                            onReset = { resetTool(Tool.PORTRAIT) },
                                            onApply = {
                                                commitWorkingEdit(cur)
                                                activeTool = null
                                            }
                                        )
                                    }

                                    EditorTool.DOUBLE_EXPO -> {
                                        val cur = currentDoubleExpo()
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(Ui.panel)
                                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.Center
                                            ) {
                                                listOf(
                                                    "normal" to R.string.blend_normal,
                                                    "add" to R.string.blend_add,
                                                    "overlay" to R.string.blend_overlay,
                                                    "subtract" to R.string.blend_subtract,
                                                    "screen" to R.string.blend_screen,
                                                    "multiply" to R.string.blend_multiply,
                                                    "lighten" to R.string.blend_lighten,
                                                    "darken" to R.string.blend_darken
                                                ).forEach { (id, label) ->
                                                    FilterChip(
                                                        selected = cur.blend == id,
                                                        onClick = { workingEdit = cur.copy(blend = id) },
                                                        label = { Text(stringResource(label), fontSize = 12.sp) },
                                                        modifier = Modifier.padding(horizontal = 4.dp)
                                                    )
                                                }
                                            }
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                OutlinedButton(onClick = {
                                                    overlayPickerLauncher.launch(
                                                        PickVisualMediaRequest(
                                                            ActivityResultContracts.PickVisualMedia.ImageOnly
                                                        )
                                                    )
                                                }) { Text(stringResource(R.string.second_photo)) }
                                                Spacer(Modifier.width(8.dp))
                                                Text(
                                                    if (cur.uri != null && overlayImages[cur.uri] != null) stringResource(R.string.loaded) else stringResource(R.string.no_image),
                                                    color = Ui.textDim,
                                                    fontSize = 12.sp
                                                )
                                            }
                                            Text(stringResource(R.string.opacity_percent, (cur.opacity * 100).toInt()), color = Ui.text, fontSize = 13.sp)
                                            Slider(
                                                value = cur.opacity,
                                                onValueChange = { workingEdit = cur.copy(opacity = it) },
                                                valueRange = 0f..1f,
                                                modifier = Modifier.sliderSemantics(
                                                    stringResource(R.string.param_opacity),
                                                    app.revela.core.ParamFormat.percentValue((cur.opacity * 100).toInt())
                                                )
                                            )
                                            Text(
                                                stringResource(R.string.scale_rotation_combo, (cur.scale * 100).toInt(), app.revela.core.ParamFormat.signedDegrees(cur.rotationDeg)),
                                                color = Ui.text, fontSize = 13.sp
                                            )
                                            Slider(
                                                value = cur.scale,
                                                onValueChange = { workingEdit = cur.copy(scale = it) },
                                                valueRange = 0.5f..2f,
                                                modifier = Modifier.sliderSemantics(
                                                    stringResource(R.string.param_size),
                                                    app.revela.core.ParamFormat.percentValue((cur.scale * 100).toInt())
                                                )
                                            )
                                            Slider(
                                                value = cur.rotationDeg,
                                                onValueChange = { workingEdit = cur.copy(rotationDeg = it) },
                                                valueRange = -45f..45f,
                                                modifier = Modifier.sliderSemantics(
                                                    stringResource(R.string.param_rotation),
                                                    app.revela.core.ParamFormat.signedDegrees(cur.rotationDeg)
                                                )
                                            )
                                            Text(
                                                stringResource(R.string.double_expo_hint),
                                                color = Ui.textDim, fontSize = 12.sp
                                            )
                                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                                OutlinedButton(onClick = {
                                                    resetTool(Tool.DOUBLE_EXPO)
                                                    // La foto se va con la capa: la carga de
                                                    // abajo ve que ya no hay URI y la suelta.
                                                }) { Text(stringResource(R.string.reset)) }
                                                Button(
                                                    // Sin 2a foto no hay doble exposicion que
                                                    // aplicar: antes dejaba una capa en la pila
                                                    // que no pintaba nada (#126).
                                                    enabled = cur.uri != null,
                                                    onClick = {
                                                        commitWorkingEdit(cur)
                                                        activeTool = null
                                                    }
                                                ) { Text(stringResource(R.string.apply)) }
                                            }
                                        }
                                    }

                                    EditorTool.TEXT -> {
                                        val cur = (workingEdit as? Edit.TextOverlay)
                                            ?: stack.stepLayers().filterIsInstance<Edit.TextOverlay>().firstOrNull()
                                            ?: app.revela.core.OpeningLook.text()
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(Ui.panel)
                                                // El panel de texto es el que mas controles
                                                // tiene; con tope y scroll propio la foto no
                                                // se queda sin sitio (#46).
                                                .heightIn(max = 470.dp)
                                                .verticalScroll(rememberScrollState())
                                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                        ) {
                                            OutlinedTextField(
                                                value = cur.content,
                                                onValueChange = { workingEdit = cur.copy(content = it) },
                                                label = { Text(stringResource(R.string.tool_text)) },
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                            StyleChips(
                                                ids = app.revela.core.TextPreset.ids,
                                                selected = "",
                                                label = { textPresetLabel(it) },
                                                onSelect = {
                                                    workingEdit = app.revela.core.TextPreset.applyTo(cur, it)
                                                }
                                            )
                                            StyleChips(
                                                ids = app.revela.core.TextFont.ids,
                                                selected = cur.font,
                                                label = { textFontLabel(it) },
                                                onSelect = { workingEdit = cur.copy(font = it) }
                                            )
                                            ColorSwatches(
                                                elegido = cur.colorInt,
                                                onSelect = { workingEdit = cur.copy(colorInt = it) }
                                            )
                                            Text(stringResource(R.string.size_percent, (cur.sizePct * 100).toInt()), color = Ui.text, fontSize = 13.sp)
                                            Slider(
                                                value = cur.sizePct,
                                                onValueChange = { workingEdit = cur.copy(sizePct = it) },
                                                valueRange = 0.02f..0.5f,
                                                modifier = Modifier.sliderSemantics(
                                                    stringResource(R.string.param_size),
                                                    app.revela.core.ParamFormat.percentValue((cur.sizePct * 100).toInt())
                                                )
                                            )
                                            Text(
                                                stringResource(
                                                    R.string.text_opacity_percent,
                                                    (cur.opacity * 100).toInt()
                                                ),
                                                color = Ui.text, fontSize = 13.sp
                                            )
                                            Slider(
                                                value = cur.opacity,
                                                onValueChange = { workingEdit = cur.copy(opacity = it) },
                                                valueRange = 0f..1f,
                                                modifier = Modifier.sliderSemantics(
                                                    stringResource(R.string.param_opacity),
                                                    app.revela.core.ParamFormat.percentValue((cur.opacity * 100).toInt())
                                                )
                                            )
                                            Text(
                                                stringResource(R.string.text_rotation_deg, app.revela.core.ParamFormat.signedDegrees(cur.rotationDeg)),
                                                color = Ui.text, fontSize = 13.sp
                                            )
                                            Slider(
                                                value = cur.rotationDeg,
                                                onValueChange = { workingEdit = cur.copy(rotationDeg = it) },
                                                valueRange = -180f..180f,
                                                modifier = Modifier.sliderSemantics(
                                                    stringResource(R.string.param_rotation),
                                                    app.revela.core.ParamFormat.signedDegrees(cur.rotationDeg)
                                                )
                                            )
                                            Text(
                                                stringResource(
                                                    R.string.text_outline_percent,
                                                    (cur.outlinePct * 100).toInt()
                                                ),
                                                color = Ui.text, fontSize = 13.sp
                                            )
                                            Slider(
                                                value = cur.outlinePct,
                                                onValueChange = { workingEdit = cur.copy(outlinePct = it) },
                                                valueRange = 0f..0.15f,
                                                modifier = Modifier.sliderSemantics(
                                                    stringResource(R.string.param_outline),
                                                    app.revela.core.ParamFormat.percentValue((cur.outlinePct * 100).toInt())
                                                )
                                            )
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .horizontalScroll(rememberScrollState()),
                                                horizontalArrangement = Arrangement.Center
                                            ) {
                                                listOf("top" to R.string.top, "center" to R.string.center, "bottom" to R.string.bottom)
                                                    .forEach { (id, label) ->
                                                        FilterChip(
                                                            // Elegir gravedad DEVUELVE el texto a su
                                                            // sitio: es la unica forma de deshacer un
                                                            // arrastre sin borrar el texto.
                                                            selected = cur.gravity == id && !cur.placed,
                                                            onClick = {
                                                                workingEdit = cur.copy(
                                                                    gravity = id, posX = -1f, posY = -1f
                                                                )
                                                            },
                                                            label = { Text(stringResource(label), fontSize = 12.sp) },
                                                            modifier = Modifier.padding(horizontal = 4.dp)
                                                        )
                                                    }
                                                FilterChip(
                                                    selected = cur.inverted,
                                                    onClick = { workingEdit = cur.copy(inverted = !cur.inverted) },
                                                    label = {
                                                        Text(stringResource(R.string.text_invert), fontSize = 12.sp)
                                                    },
                                                    modifier = Modifier.padding(horizontal = 4.dp)
                                                )
                                            }
                                            Text(
                                                stringResource(R.string.text_invert_hint),
                                                color = Ui.textDim, fontSize = 12.sp
                                            )
                                            Text(
                                                stringResource(
                                                    if (cur.placed) R.string.text_placed_hint
                                                    else R.string.text_drag_hint
                                                ),
                                                color = Ui.textDim, fontSize = 12.sp
                                            )
                                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                                OutlinedButton(onClick = { resetTool(Tool.TEXT) }) { Text(stringResource(R.string.reset)) }
                                                Button(onClick = {
                                                    commitWorkingEdit(workingEdit as? Edit.TextOverlay ?: cur)
                                                    activeTool = null
                                                }) { Text(stringResource(R.string.apply)) }
                                            }
                                        }
                                    }

                                    EditorTool.FRAME -> {
                                        val cur = (workingEdit as? Edit.Frame)
                                            ?: stack.stepLayers().filterIsInstance<Edit.Frame>().firstOrNull()
                                            ?: app.revela.core.OpeningLook.frame()
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(Ui.panel)
                                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                        ) {
                                            ColorSwatches(
                                                elegido = cur.colorInt,
                                                onSelect = { workingEdit = cur.copy(colorInt = it) }
                                            )
                                            StyleChips(
                                                ids = app.revela.core.FrameStyle.ids,
                                                selected = cur.style,
                                                label = { frameStyleLabel(it) },
                                                onSelect = { id ->
                                                    // Tocar el chip ya elegido pasa a la
                                                    // variacion siguiente; elegir otro estilo
                                                    // vuelve a la variacion de fabrica (#426).
                                                    workingEdit = if (id == cur.style) {
                                                        cur.copy(
                                                            variation = app.revela.core.FrameVariation.cycle(
                                                                id, cur.variation
                                                            )
                                                        )
                                                    } else {
                                                        cur.copy(style = id, variation = 0)
                                                    }
                                                }
                                            )
                                            val variaciones = app.revela.core.FrameVariation.count(cur.style)
                                            if (variaciones > 1) {
                                                Text(
                                                    stringResource(
                                                        R.string.frame_variation,
                                                        app.revela.core.FrameVariation.normalise(cur.style, cur.variation) + 1,
                                                        variaciones
                                                    ),
                                                    color = Ui.textDim, fontSize = 12.sp
                                                )
                                            }
                                            Text(stringResource(R.string.thickness_percent, (cur.widthPct * 100).toInt()), color = Ui.text, fontSize = 13.sp)
                                            Slider(
                                                value = cur.widthPct,
                                                onValueChange = { workingEdit = cur.copy(widthPct = it) },
                                                valueRange = 0.01f..0.25f,
                                                modifier = Modifier.sliderSemantics(
                                                    stringResource(R.string.param_thickness),
                                                    app.revela.core.ParamFormat.percentValue((cur.widthPct * 100).toInt())
                                                )
                                            )
                                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                                OutlinedButton(onClick = { resetTool(Tool.FRAME) }) { Text(stringResource(R.string.reset)) }
                                                Button(onClick = {
                                                    commitWorkingEdit(workingEdit as? Edit.Frame ?: cur)
                                                    activeTool = null
                                                }) { Text(stringResource(R.string.apply)) }
                                            }
                                        }
                                    }

                                    else -> {}

                                }
                    }
                }
            }
            toolPanels()
        // Sin velo: la foto queda a brillo normal con el cajon abierto. Para cerrar basta
        // tocar la zona de la foto visible (tap fuera del panel, como hacia el velo antes)
        if (toolsPanelOpen) {
            // fillMaxSize: cubre la caja de la foto y la zona por donde sube el panel;
            // el propio panel se dibuja despues y sigue recibiendo sus toques
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable { bottomTab = BottomTab.NONE }
            )
        }
        // Panel de herramientas: sube por encima de la parte inferior de la foto, o entra
        // por el lado si la banda vive en la columna lateral (#225).
        androidx.compose.animation.AnimatedVisibility(
            modifier = Modifier.bandSlot(this, wide, sideColumnW),
            visible = activeTool == null && bottomTab == BottomTab.TOOLS && base != null,
            enter = bandEnter(wide, spring(dampingRatio = 0.82f, stiffness = 380f)) +
                fadeIn(tween(140)),
            exit = bandExit(wide, tween(150, easing = FastOutSlowInEasing)) +
                fadeOut(tween(150))
        ) {
            // Panel de herramientas: solo la rejilla completa; la fila de favoritos
            // grande que habia aqui se consideraba un bug (duplicaba la FavoritesBar).
            // Alto de CONTENIDO (wrapContentHeight): entra el numero de filas que
            // necesite la rejilla y no queda hueco muerto por debajo. Si el contenido
            // no cabe en el hueco que deja la foto, se queda en el maximo y la rejilla
            // mantiene su scroll interno.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight()
                    .heightIn(max = toolsPanelMaxH)
                    .onGloballyPositioned { coords ->
                        // Alto de LAYOUT: la traslacion de entrada es de capa y no
                        // contamina la medida.
                        panelHWinPx = coords.size.height.toFloat()
                    }
                    .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                    .background(Ui.sheet)
            ) {
                ToolsGrid(
                    modifier = Modifier.fillMaxWidth(),
                    favorites = favorites.toSet(),
                    onToggleFavorite = { toggleFavorite(it) },
                    onSelect = {
                        openTool(it)
                    },
                    showDevelop = rawInfo != null,
                    onContentHeight = { panelNaturalHpx = it.toFloat() }
                )
            }
        }
        // Carrusel de estilos: sube por encima de la parte inferior de la foto.
        // entrada con tween suave: sin muelle, sin rebote
        androidx.compose.animation.AnimatedVisibility(
            modifier = Modifier.bandSlot(this, wide, sideColumnW),
            visible = activeTool == null && bottomTab == BottomTab.LOOKS && base != null,
            enter = bandEnter(wide, tween(240, easing = FastOutSlowInEasing)) +
                fadeIn(tween(180)),
            exit = bandExit(wide, tween(150, easing = FastOutSlowInEasing)) +
                fadeOut(tween(150))
        ) {
            if (activeTool == null && base != null) {
            // Altura FIJA (no depende del contenido): con looks custom o miniaturas
            // async el strip mide lo mismo en el frame 1 y en el final; sin esto el
            // wrapContentHeight "saltaba" a mitad de la animacion (rebote raro)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(app.revela.core.LooksStrip.BAND_DP.dp)
                    .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                    .background(Ui.sheet),
                verticalArrangement = Arrangement.Bottom
            ) {
                Box(modifier = Modifier.fillMaxWidth().wrapContentHeight()) {
                    LooksCarousel(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth(),
                        thumbs = lookThumbs,
                        selectedId = stack.edits.filterIsInstance<Edit.Look>().lastOrNull()?.id ?: "none",
                        onSelect = { look ->
                            if (look.id == "none") stack.removeTool(Tool.LOOK)
                            else stack.apply(Edit.Look(look.id))
                            stackVersion++
                            persistSession()
                        },
                        customStyles = customStyles,
                        customThumbs = customThumbs,
                        selectedCustomId = selectedCustomId,
                        onSelectCustom = { cs ->
                            runCatching { EditStack.fromJson(cs.editsJson) }.getOrNull()?.let { st ->
                                // Encima de lo que la foto ya tenga, no en su lugar (#190):
                                // sustituir la pila entera se llevaba por delante todo lo
                                // editado y el deshacer no lo recuperaba.
                                stack.applyStyle(st.edits)
                                selectedCustomId = cs.id
                                stackVersion++
                                persistSession()
                            }
                        },
                        onDeleteCustom = { deleteStyle = it },
                        onManageCustom = { manageStyle = it },
                        onSaveNew = {
                            showStyleNameDialog = true
                        }
                    )
                }
            }
            }
        }
        // Franja de favoritos SUPERPUESTA a la foto (misma banda que el carrusel de Estilos):
        // al abrir Estilos/Herramientas se desliza abajo y en su lugar sube el panel, EN LA
        // MISMA BANDA; la foto no cambia de tamano ni de posicion ni un pixel (issue #2).
        androidx.compose.animation.AnimatedVisibility(
            modifier = Modifier.bandSlot(this, wide, sideColumnW),
            visible = activeTool == null && base != null && bottomTab == BottomTab.NONE,
            exit = bandExit(wide, tween(150, easing = FastOutSlowInEasing)) +
                fadeOut(tween(150)),
            enter = bandEnter(wide, tween(220, easing = FastOutSlowInEasing)) +
                fadeIn(tween(140))
        ) {
            // Altura fija igual que el carrusel (LooksStrip.BAND_DP) y fondo solido: ocupa exactamente
            // la banda que cede al carrusel, sin reubicar la foto.
            // El contenido va pegado ABAJO: el aire interior arriba es indistinguible del
            // fondo y la fila de iconos queda tocando el menu de pestanas (sin hueco visible).
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(app.revela.core.LooksStrip.BAND_DP.dp)
                    .background(Ui.bg),
                verticalArrangement = Arrangement.Bottom
            ) {
                FavoritesBar(
                    favorites = favorites,
                    onSelect = {
                        openTool(it)
                    },
                    onEdit = { showFavEditor = true },
                    showDevelop = rawInfo != null
                )
            }
        }
        }
        // Barra de pestañas fija (la foto nunca cambia de altura al abrir paneles)
        if (activeTool == null) {
            Column(
                modifier = Modifier
                    // En ancho las pestanas son el pie de la columna lateral: se quedan
                    // con su ancho y pegadas al lado, justo debajo de la banda.
                    .then(
                        if (wide) Modifier.align(Alignment.End).width(sideColumnW)
                        else Modifier.fillMaxWidth()
                    )
                    .background(Ui.panel)
                    .navigationBarsPadding()
            ) {
                                BottomTabs(
                                    selected = bottomTab,
                                    enabled = base != null,
                                    onSelect = { bottomTab = it },
                                    onExport = { showExportDialog = true }
                                )
            }
        }
        }

        // Barra superior como overlay: ocultarse ya no reencuadra la foto
        // Barra superior: se oculta suavemente SOLO con el cajon de Herramientas
        // abierto (con Estilos sigue visible); reaparece igual al cerrar el cajon
        androidx.compose.animation.AnimatedVisibility(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding(),
            visible = !(activeTool == null && bottomTab == BottomTab.TOOLS && base != null),
            enter = fadeIn(tween(150)) + slideInVertically(
                initialOffsetY = { -it / 2 },
                animationSpec = tween(150, easing = FastOutSlowInEasing)
            ),
            exit = fadeOut(tween(150)) + slideOutVertically(
                targetOffsetY = { -it / 2 },
                animationSpec = tween(150, easing = FastOutSlowInEasing)
            )
        ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned {
                    val b = it.boundsInWindow()
                    topBarBottomWinPx = b.bottom
                    topBarTopWinPx = b.top
                    topBarLeftWinPx = b.left
                    topBarRightWinPx = b.right
                }
                // Sombra detras de los controles, solo donde la foto se mete debajo
                // (#250). Va aqui, antes del padding, para cubrir la fila entera, y
                // DETRAS del contenido: los iconos no se oscurecen, solo lo que hay bajo
                // ellos. No cambia el tamano de la fila, asi que la medida de arriba
                // sigue valiendo y no se realimenta.
                .drawBehind {
                    val banda = app.revela.core.TopBarScrim.band(
                        topBarLeftWinPx, topBarTopWinPx, topBarRightWinPx, topBarBottomWinPx,
                        photoWinLeftPx, photoWinTopPx, photoWinRightPx, photoWinBottomPx,
                        scrimTailPx
                    ) ?: return@drawBehind
                    val arriba = banda.top - topBarTopWinPx
                    val corte = app.revela.core.TopBarScrim
                        .fadeStart(banda, topBarBottomWinPx)
                        .coerceAtMost(0.999f)
                    // Del color del FONDO de la app, no negro: en tema claro los iconos
                    // son oscuros y un velo negro los dejaba peor que al principio
                    // (1,67:1 medido). Asi el velo empuja hacia el fondo contra el que la
                    // app eligio sus iconos, sea cual sea el tema.
                    val sombra = Ui.bg.copy(alpha = app.revela.core.TopBarScrim.ALPHA)
                    drawRect(
                        brush = Brush.verticalGradient(
                            0f to sombra,
                            corte to sombra,
                            1f to Color.Transparent,
                            startY = arriba,
                            endY = arriba + banda.height
                        ),
                        topLeft = Offset(banda.left - topBarLeftWinPx, arriba),
                        size = Size(banda.width, banda.height)
                    )
                }
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = {
            thumbJob?.cancel()
            scope.launch {
                persistSession()
                thumbJob?.cancel()
                flushThumb()
                onHome()
            }
        }) { Icon(Icons.Outlined.Home, stringResource(R.string.back_to_library), tint = Ui.icon) }
        TextButton(onClick = {
            pickerLauncher.launch("image/*")
        }) {
            Text(
                stringResource(R.string.open),
                color = Ui.textDim,
                fontSize = 16.sp,
                letterSpacing = 1.sp,
                fontWeight = FontWeight.Medium
            )
        }
        Spacer(Modifier.weight(1f))

        if (activeTool == null) {
            IconButton(
                onClick = {
                    if (stack.undo()) {
                        geometryState.value = stack.geometry
                        stackVersion++
                        persistSession()
                    }
                },
                enabled = stack.canUndo
            ) { Icon(Icons.AutoMirrored.Outlined.Undo, stringResource(R.string.undo), tint = Ui.icon) }
            IconButton(
                onClick = {
                    if (stack.redo()) {
                        geometryState.value = stack.geometry
                        stackVersion++
                        persistSession()
                    }
                },
                enabled = stack.canRedo
            ) { Icon(Icons.AutoMirrored.Outlined.Redo, stringResource(R.string.redo), tint = Ui.icon) }
            // El press se lee de la propia fuente de interaccion del boton, no de un
            // `pointerInput` por fuera: el `clickable` que IconButton lleva dentro ve el
            // evento antes que el modificador externo y lo consume, asi que
            // `detectTapGestures` nunca llegaba a disparar y comparar con la original no
            // hacia absolutamente nada (#145).
            val compareInteraction = remember { MutableInteractionSource() }
            val comparing by compareInteraction.collectIsPressedAsState()
            LaunchedEffect(comparing) { showOriginal = comparing }
            IconButton(
                onClick = {},
                interactionSource = compareInteraction
            ) { Icon(Icons.Outlined.Visibility, stringResource(R.string.compare_original), tint = Ui.icon) }
            // Acceso directo a la pila de ediciones, como Snapseed: el numero del badge
            // es el de filas de la hoja (encuadre tocado + una por capa, ocultas incluidas).
            // A cero no se pinta el badge, pero el boton sigue: la pila esta a un toque.
            val editCount = LayerList.rowCount(stack, geometry, stringResource(R.string.tool_crop))
            val editsDescription = if (editCount > 0) {
                stringResource(R.string.edits_count, editCount)
            } else {
                stringResource(R.string.layers_title)
            }
            BadgedBox(
                badge = {
                    if (editCount > 0) {
                        Badge(containerColor = Ui.accent, contentColor = Color.White) {
                            Text("$editCount")
                        }
                    }
                }
            ) {
                IconButton(onClick = { showLayers = true }) {
                    Icon(Icons.Outlined.Layers, editsDescription, tint = Ui.icon)
                }
            }
            Box {
                IconButton(
                    onClick = { showMenu = true },
                    enabled = sourceUri != null
                ) { Icon(Icons.Outlined.MoreVert, stringResource(R.string.menu), tint = Ui.icon) }
                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.image_details)) },
                        onClick = {
                            showMenu = false
                            showImageDetails = true
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.note_menu)) },
                        onClick = {
                            showMenu = false
                            val u = sourceUri
                            noteText = if (u != null) {
                                val id = SessionIndexStore.idFor(u.toString())
                                SessionIndexStore.list(context.filesDir)
                                    .firstOrNull { it.id == id }?.note ?: ""
                            } else ""
                            showNote = true
                        }
                    )
                    // La pila de ediciones ya vive en la barra superior (icono de capas
                    // con su numero, #449): no se duplica aqui.
                    // Histograma en la pantalla principal, como en Snapseed (#412).
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.histogram)) },
                        trailingIcon = {
                            if (appSettings.showHistogram) {
                                Icon(Icons.Filled.Check, contentDescription = null, tint = Ui.icon)
                            }
                        },
                        modifier = Modifier.semantics {
                            toggleableState = androidx.compose.ui.state.ToggleableState(appSettings.showHistogram)
                        },
                        onClick = {
                            showMenu = false
                            appSettings = appSettings.copy(showHistogram = !appSettings.showHistogram)
                            app.revela.core.SettingsStore.save(context.filesDir, appSettings)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.revert_all)) },
                        onClick = {
                            showMenu = false
                            showRevertConfirm = true
                        },
                        enabled = stack.edits.isNotEmpty() || geometry != GeometryModel()
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.import_style)) },
                        onClick = {
                            showMenu = false
                            showImportLook = true
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.settings)) },
                        onClick = {
                            showMenu = false
                            showSettings = true
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.about)) },
                        onClick = {
                            showMenu = false
                            showAbout = true
                        }
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                stringResource(R.string.delete_original),
                                color = Color(0xFFD32F2F)
                            )
                        },
                        onClick = {
                            showMenu = false
                            showDeleteOriginal = true
                        }
                    )
                }
            }
        } else {
            // Consejo de la herramienta activa (patron Snapseed: la ayuda vive en la barra)
            // El texto sale de los recursos (#499), asi que sigue al idioma que se ve en pantalla.
            val activeTip = activeTool?.let { tool ->
                Tutorials.tipRes(tool.id)?.let { res ->
                    val tip = stringResource(res)
                    if (Tutorials.addsStep(tool.id)) "$tip ${stringResource(R.string.tip_new_step)}" else tip
                }
            }
            if (activeTip != null) {
                IconButton(onClick = { showTip = activeTip }) {
                    Icon(Icons.Outlined.HelpOutline, stringResource(R.string.tool_tip), tint = Ui.icon)
                }
            }
            // Mismo patron que el ojo del editor (#145): el press sale de la fuente de
            // interaccion del boton. Aqui compara con la foto de ANTES de abrir la
            // herramienta, que es la pregunta que uno se hace con el deslizador en la mano.
            if (ToolCompare.offered(activeTool?.id)) {
                val toolCompareInteraction = remember { MutableInteractionSource() }
                val pressingTool by toolCompareInteraction.collectIsPressedAsState()
                LaunchedEffect(pressingTool) { comparingTool = pressingTool }
                IconButton(
                    onClick = {},
                    interactionSource = toolCompareInteraction
                ) { Icon(Icons.Outlined.Visibility, stringResource(R.string.compare_before_tool), tint = Ui.icon) }
            }
            IconButton(onClick = { closeTool() }) { Icon(Icons.Outlined.Close, stringResource(R.string.close_tool), tint = Ui.icon) }
            IconButton(onClick = {
                when (activeTool) {
                    // Ajustar imagen confirma aqui, no en cada dedo levantado (#226), y los
                    // parametros de la visita entran juntos: un tick, un deshacer.
                    EditorTool.TUNE -> {
                        val adj = workingAdj
                        if (adj != null && tuneTouched.isNotEmpty()) {
                            val edits = EffectiveAdjustments.workingEditsFor(tuneTouched.toList(), adj)
                            if (stack.applyAll(edits)) {
                                stackVersion++
                                persistSession()
                            }
                        }
                    }
                    EditorTool.CROP -> {
                        workingGeometry?.let { commitGeometry(it) }
                    }
                    EditorTool.SELECTIVE -> {
                        val wp = workingPoint
                        if (wp != null && activePoint >= 0) {
                            stack.updateSelectivePoint(activePoint, wp)
                            stackVersion++
                            persistSession()
                        }
                    }
                    EditorTool.PERSPECTIVE -> {
                        (workingEdit as? Edit.Perspective)?.let {
                            stack.apply(it)
                            stackVersion++
                            persistSession()
                        }
                    }
                    EditorTool.EXPAND -> {
                        (workingEdit as? Edit.Expand)?.let {
                            stack.apply(it)
                            stackVersion++
                            persistSession()
                        }
                    }
                    EditorTool.HEAD_POSE -> {
                        (workingEdit as? Edit.HeadPose)?.let {
                            stack.apply(it)
                            stackVersion++
                            persistSession()
                        }
                    }
                    EditorTool.BRUSH -> commitBrush()
                    EditorTool.HEAL -> {
                        // Aplicar mete todos los trazos visibles de la visita como un unico
                        // paso de deshacer; Cancelar (la X) los descarta sin tocar la pila
                        // (#421). Es la misma llamada que ya ensenaba la previa.
                        if (stack.setHeal(healSession.visible)) {
                            stackVersion++
                            persistSession()
                        }
                    }
                    EditorTool.MASK -> {
                        maskTarget?.let { id ->
                            stack.setMask(id, pendingMask())
                            stackVersion++
                            persistSession()
                        }
                        maskTarget = null
                        maskStrokes = emptyList()
                        maskOpacities = emptyList()
                        strokeX.clear(); strokeBreaks.clear()
                        strokeY.clear()
                    }
                    // Confirmar es confirmar (#164). Antes esto era `else -> {}`, asi que el
                    // tick de la barra se comia el trabajo de los catorce paneles que llevan
                    // su propio boton Aplicar: se abria Noir, se pulsaba el tick y la foto
                    // volvia a color con la pila vacia, sin avisar de nada.
                    else -> {
                        // Quitar una herramienta tambien se confirma: "Color" en Blanco y
                        // negro no es un ajuste, es deshacer la conversion.
                        // La vineta tiene su propia variable porque es la que mira el preview.
                        val enCurso = if (activeTool == EditorTool.VIGNETTE) {
                            workingVignette ?: workingEdit
                        } else {
                            workingEdit
                        }
                        if (app.revela.core.Confirm.applyTo(stack, workingRemoval, enCurso)) {
                            stackVersion++
                            persistSession()
                        }
                    }
                }
                workingAdj = null
                tuneTouched = emptySet()
                workingGeometry = null
                workingPoint = null
                activePoint = -1
                activeTool = null
                workingEdit = null
                workingVignette = null
                workingRemoval = null
            }) { Icon(Icons.Outlined.Check, stringResource(R.string.done), tint = Ui.icon) }
        }
    }
    }

    if (showRevertConfirm) {
        RevertAllDialog(
            onConfirm = {
                revertAll()
                showRevertConfirm = false
            },
            onDismiss = { showRevertConfirm = false }
        )
    }

    if (showStyleNameDialog) {
        StyleNameDialog(
            onSave = { name ->
                if (name.isNotEmpty()) {
                    val cs = CustomStyle(
                        id = "c" + System.currentTimeMillis(),
                        name = name,
                        // Lo que se ve: guardar un estilo es "que otras fotos queden como
                        // esta", y una capa oculta esta fuera de esta (#119).
                        //
                        // Y "otras fotos" es lo que deja fuera el curado, el pincel, el
                        // selectivo y la pose (#192): son una posicion sobre ESTA foto, y
                        // en otra caen donde toque. Medido: un estilo con un trazo de
                        // curado borro entero el disco negro de la foto siguiente.
                        editsJson = app.revela.core.StyleLayers.reusableJson(
                            LayerList.visibleStack(stack, hiddenLayers).toJson()
                        )
                    )
                    customStyles = customStyles + cs
                    app.revela.render.CustomStylesStore.save(context, customStyles)
                    selectedCustomId = cs.id
                }
                showStyleNameDialog = false
            },
            onDismiss = { showStyleNameDialog = false },
            positionBound = app.revela.core.StyleLayers.hasPositionBound(
                LayerList.visibleStack(stack, hiddenLayers).edits
            )
        )
    }

    // La foto de una sesion guardada ya no se alcanza. En vez de echar al usuario a la
    // biblioteca con un aviso que se va solo, se le dice que ha pasado y se le ofrece
    // senalar donde esta la foto: las ediciones no se han perdido.
    if (relinkSession != null) {
        AlertDialog(
            onDismissRequest = {
                relinkSession = null
                onHome()
            },
            title = {
                Text(
                    stringResource(
                        if (relinkDeleted) R.string.relink_deleted_title else R.string.relink_title
                    )
                )
            },
            text = {
                Column {
                    Text(
                        stringResource(
                            if (relinkDeleted) R.string.relink_deleted_body else R.string.relink_body
                        )
                    )
                    if (relinkTaken) {
                        Text(
                            stringResource(R.string.relink_taken),
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 12.dp)
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = { relinkPicker.launch("image/*") }) {
                    Text(
                        stringResource(
                            if (relinkDeleted) R.string.relink_find_copy else R.string.relink_find
                        )
                    )
                }
            },
            dismissButton = {
                OutlinedButton(onClick = {
                    relinkSession = null
                    onHome()
                }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    // Detalles de la imagen: dimensiones + EXIF basico de la foto original
    if (showImageDetails) {
        ImageDetailsDialog(uri = sourceUri, onDismiss = { showImageDetails = false })
    }

    // Configuracion: formato y calidad de export por defecto
    if (showSettings) {
        SettingsDialog(
            settings = appSettings,
            onSave = { updated, systemDark ->
                val langChanged = updated.language != appSettings.language
                val themeChanged = updated.theme != appSettings.theme
                appSettings = updated
                app.revela.core.SettingsStore.save(context.filesDir, appSettings)
                Ui.setDark(app.revela.core.ThemeMode.isDark(updated.theme, systemDark))
                showSettings = false
                if (langChanged || themeChanged) (context as? android.app.Activity)?.recreate()
            },
            onDismiss = { showSettings = false },
            // Restaurar una copia toca el indice de sesiones, los estilos y los ajustes a la vez.
            // Recrear es mas honesto que ir refrescando estado suelto y esperar no olvidar nada.
            onImported = {
                showSettings = false
                (context as? android.app.Activity)?.recreate()
            },
        )
    }

    // Editor de la barra de favoritos: lista completa con marcas
    if (showFavEditor) {
        FavoritesEditorDialog(
            favorites = favorites,
            onToggle = { toggleFavorite(it) },
            onDismiss = { showFavEditor = false },
            showDevelop = rawInfo != null
        )
    }

    if (showNote) {
        NoteDialog(
            initial = noteText,
            onSave = { text ->
                val u = sourceUri
                val ok = if (u == null) false else {
                    // La sesion puede no existir aun si la foto no tiene ediciones: crearla antes de la nota
                    persistSession()
                    SessionIndexStore.setNote(
                        context.filesDir,
                        SessionIndexStore.idFor(u.toString()),
                        text
                    )
                }
                Toast.makeText(
                    context,
                    resources.getString(if (ok) R.string.note_saved else R.string.note_error),
                    Toast.LENGTH_SHORT
                ).show()
                // La nota se escribe en el indice fuera del estado de Compose: avisar a la
                // biblioteca para que recalcule filtros y "Con nota" al volver.
                if (ok) onChanged()
                showNote = false
            },
            onDismiss = { showNote = false }
        )
    }

    showTip?.let { tip ->
        TipDialog(tip = tip, onDismiss = { showTip = null })
    }

    if (showLayers) {
        val rows = LayerList.rows(
            stack, hiddenLayers,
            geometry = geometry, geometryLabel = stringResource(R.string.tool_crop),
            detailFor = { layerDetail(it) }
        ) { layerLabel(it) }
        LayersSheet(
            rows = rows,
            canUndo = stack.canUndo,
            canRedo = stack.canRedo,
            canRevert = stack.edits.isNotEmpty() || geometry != GeometryModel(),
            canCopy = stack.edits.isNotEmpty(),
            canPaste = copiedStack != null,
            onUndo = {
                if (stack.undo()) {
                    geometryState.value = stack.geometry
                    stackVersion++
                    persistSession()
                    persistHidden()
                }
            },
            onRedo = {
                if (stack.redo()) {
                    geometryState.value = stack.geometry
                    stackVersion++
                    persistSession()
                    persistHidden()
                }
            },
            onRevert = { revertAll() },
            onCopy = {
                // Copiar no cierra la hoja: se puede pegar aqui mismo y en otra foto.
                // Se refresca el estado para que "Pegar" aparezca al momento.
                StackClipboard.save(context.filesDir, stack, hiddenLayers)
                copiedStack = StackClipboard.load(context.filesDir)
            },
            onPaste = { replace ->
                val c = copiedStack
                if (c != null) {
                    val idMap = stack.paste(StackClipboard.stackOf(c), replace, rawInfo != null)
                    if (idMap.isNotEmpty()) {
                        hiddenLayers = StackClipboard.pastedHidden(hiddenLayers, c, idMap, replace)
                        stackVersion++
                        persistSession()
                        persistHidden()
                        showLayers = false
                    }
                }
            },
            onToggle = { row ->
                hiddenLayers = if (row.hidden) hiddenLayers - row.layerId else hiddenLayers + row.layerId
                stackVersion++
                persistHidden()
            },
            onEdit = { row ->
                // La hoja solo se cierra si hay algo que abrir: cerrarla sin abrir nada es
                // lo que hacia parecer rota la fila (#366).
                when (val destino = layerReopen(row.tool)) {
                    is LayerReopen.OpenTool -> {
                        showLayers = false
                        // Retocar un paso de la pila lo deja en su sitio (#407): se abre un
                        // paso anclado a las capas que esa herramienta retoca.
                        openTool(destino.tool, layersKeptInPlace(stack, destino.tool, row))
                    }
                    LayerReopen.OpenLooks -> {
                        showLayers = false
                        bottomTab = BottomTab.LOOKS
                    }
                    LayerReopen.Nothing -> Unit
                }
            },
            onInsertAfter = { row ->
                // El slot se queda a la espera de la proxima herramienta que se aplique,
                // que caera justo detras de esta fila (#409). Mientras espera, la previa se
                // corta ahi y la hoja atenua lo de detras (#474). Tocar otra vez la misma
                // fila cancela la insercion y la hoja se queda abierta para verlo.
                if (stack.insertAfter == row.layerId) {
                    stack.insertAfter = null
                } else {
                    stack.insertAfter = row.layerId
                    showLayers = false
                }
                stackVersion++
            },
            onMask = { row ->
                showLayers = false
                maskTarget = row.layerId
                openTool(EditorTool.MASK)
            },
            onDelete = { row ->
                // La fila del encuadre no tiene edit que quitar: borrarla es devolver el
                // marco entero, y eso es un paso de deshacer como cualquier otro (#205).
                if (row.layerId == LayerList.GEOMETRY_ROW) {
                    commitGeometry(GeometryModel())
                } else {
                    stack.removeLayer(row.layerId)
                    hiddenLayers = hiddenLayers - row.layerId
                    stackVersion++
                    persistSession()
                    persistHidden()
                }
            },
            onDismiss = { showLayers = false }
        )
    }

    if (showDeleteOriginal) {
        DeleteOriginalDialog(
            onConfirm = {
                showDeleteOriginal = false
                deleteOriginalPhoto()
            },
            onDismiss = { showDeleteOriginal = false }
        )
    }

    if (showAbout) {
        AboutDialog(onDismiss = { showAbout = false })
    }

    deleteStyle?.let { cs ->
        DeleteStyleDialog(
            style = cs,
            onConfirm = {
                customStyles = customStyles.filterNot { it.id == cs.id }
                app.revela.render.CustomStylesStore.save(context, customStyles)
                if (selectedCustomId == cs.id) selectedCustomId = null
                deleteStyle = null
            },
            onDismiss = { deleteStyle = null }
        )
    }

    manageStyle?.let { cs ->
        ManageStyleDialog(
            style = cs,
            styles = customStyles,
            onMove = { dir ->
                customStyles = CustomStylesCodec.move(customStyles, cs.id, dir)
                app.revela.render.CustomStylesStore.save(context, customStyles)
                manageStyle = customStyles.firstOrNull { it.id == cs.id }
            },
            onRename = { name ->
                if (!CustomStylesCodec.nameTaken(customStyles, name, cs.id)) {
                    customStyles = CustomStylesCodec.rename(customStyles, cs.id, name)
                    app.revela.render.CustomStylesStore.save(context, customStyles)
                }
                manageStyle = null
            },
            onShare = {
                manageStyle = null
                shareStyle = cs
            },
            onDismiss = { manageStyle = null }
        )
    }

    shareStyle?.let { cs ->
        ShareLookDialog(
            style = cs,
            onShareText = { texto ->
                val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(android.content.Intent.EXTRA_TEXT, texto)
                    putExtra(android.content.Intent.EXTRA_SUBJECT, cs.name)
                }
                context.startActivity(
                    android.content.Intent.createChooser(
                        intent,
                        resources.getString(R.string.share_style)
                    )
                )
            },
            onCopy = { texto ->
                val cm = context.getSystemService(android.content.ClipboardManager::class.java)
                cm?.setPrimaryClip(
                    android.content.ClipData.newPlainText(cs.name, texto)
                )
                Toast.makeText(
                    context,
                    resources.getString(R.string.code_copied),
                    Toast.LENGTH_SHORT
                ).show()
            },
            onDismiss = { shareStyle = null }
        )
    }

    if (showImportLook) {
        ImportLookDialog(
            onScan = {
                qrPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            scanned = scannedLook,
            // El portapapeles se mira solo al abrir: lo normal es venir de copiar el
            // codigo de un chat, y asi no hay que pegarlo a mano.
            initial = run {
                val cm = context.getSystemService(android.content.ClipboardManager::class.java)
                val pegado = cm?.primaryClip?.takeIf { it.itemCount > 0 }
                    ?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                if (app.revela.core.LookCodec.decode(pegado) is app.revela.core.LookCodec.Result.Ok) {
                    pegado
                } else {
                    ""
                }
            },
            nameTaken = { name -> CustomStylesCodec.nameTaken(customStyles, name, null) },
            onImport = { cs ->
                customStyles = customStyles + cs
                app.revela.render.CustomStylesStore.save(context, customStyles)
                showImportLook = false
                Toast.makeText(
                    context,
                    resources.getString(R.string.look_imported, cs.name),
                    Toast.LENGTH_SHORT
                ).show()
            },
            onDismiss = { showImportLook = false }
        )
    }

    if (sourceUri != null && showExportDialog) {
        ExportDialog(
            defaults = appSettings,
            onDismiss = { showExportDialog = false },
            onExport = { options, share ->
                showExportDialog = false
                scope.launch {
                    // La cara va a la exportacion para que el fichero lleve el mismo
                    // alisado que la pantalla. Si la busqueda no ha llegado todavia y la
                    // pila la necesita, se espera: se busca sobre el MISMO base de previa,
                    // asi que da exactamente la cara que pinto el editor (#172).
                    val caraExport = detectedFace ?: base?.takeIf {
                        app.revela.core.LookExpansion.needsFace(stack.edits)
                    }?.let { b ->
                        val todas = withContext(Dispatchers.Default) {
                            val bmp = b.toBitmap()
                            try {
                                FaceFinder.findAll(bmp)
                            } finally {
                                bmp.recycle()
                            }
                        }
                        detectedFaces = todas
                        // La misma eleccion que habria hecho la pantalla, para que el
                        // fichero lleve el alisado sobre la misma cara (#300).
                        app.revela.core.FaceChoice.best(todas, b.width, b.height, geometry)
                            .also { detectedFace = it }
                    }
                    val result = ExportProcessor.export(
                        context, sourceUri!!, stack, geometry, options, hiddenLayers,
                        loadedOverlays(), caraExport, previewlessRaw, toGallery = !share
                    )
                    result.onFailure {
                        android.util.Log.e("revela", "export fallo", it)
                    }
                    val uri = result.getOrNull()
                    // Compartir no guarda nada (#475): el aviso de "guardada en Imagenes"
                    // mentiria. El selector del sistema ya es la respuesta.
                    if (result.isFailure || !share) {
                        Toast.makeText(
                            context,
                            if (result.isSuccess) resources.getString(R.string.export_saved)
                            else resources.getString(R.string.export_error, result.exceptionOrNull()?.message),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    if (share && uri != null) {
                        runCatching {
                            val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                type = if (options.png) "image/png" else "image/jpeg"
                                putExtra(android.content.Intent.EXTRA_STREAM, uri)
                                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(
                                android.content.Intent.createChooser(intent, resources.getString(R.string.share_image))
                            )
                        }
                    }
                }
            }
        )
    }
    }
}

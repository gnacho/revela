package app.revela

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Healing
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Vignette
import androidx.compose.material.icons.filled.FilterBAndW
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Tonality
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.Details
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Flare
import androidx.compose.material.icons.filled.HdrStrong
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Texture
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.revela.core.Edit
import app.revela.core.Look
import app.revela.core.CustomStyle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Transform
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.FaceRetouchingNatural
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.CropFree
import androidx.compose.material.icons.outlined.Details
import androidx.compose.material.icons.outlined.Exposure
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.FaceRetouchingNatural
import androidx.compose.material.icons.outlined.Flare
import androidx.compose.material.icons.outlined.HdrStrong
import androidx.compose.material.icons.outlined.Healing
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Grain
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Texture
import androidx.compose.material.icons.outlined.Tonality
import androidx.compose.material.icons.outlined.Transform
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Vignette
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.FilterBAndW

/** Barras del editor: pestanas, favoritos, rejilla de herramientas y carrusel de estilos (#17). */
/** Pestañas inferiores estilo Snapseed: texto plano en mayúsculas, seleccionado en azul. */
@Composable
fun BottomTabs(
    selected: BottomTab,
    enabled: Boolean,
    onSelect: (BottomTab) -> Unit,
    onExport: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Ui.card)
            .padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        TabButton(
            stringResource(R.string.tab_looks), selected == BottomTab.LOOKS, enabled, Modifier.weight(1f)
        ) { onSelect(if (selected == BottomTab.LOOKS) BottomTab.NONE else BottomTab.LOOKS) }
        TabButton(
            stringResource(R.string.tab_tools), selected == BottomTab.TOOLS, enabled, Modifier.weight(1f)
        ) { onSelect(if (selected == BottomTab.TOOLS) BottomTab.NONE else BottomTab.TOOLS) }
        TabButton(stringResource(R.string.tab_export), false, enabled, Modifier.weight(1f)) { onExport() }
    }
}

@Composable
fun TabButton(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    // La etiqueta se autoencoge hasta caber en UNA linea (issue #3): en pantallas
    // estrechas "HERRAMIENTAS" se partia en dos. La medida es exacta con
    // TextMeasurer; si aun asi no cupiera, maxLines=1 la recorta en vez de partirla.
    val textMeasurer = rememberTextMeasurer()
    val weight = if (selected) FontWeight.SemiBold else FontWeight.Normal
    BoxWithConstraints(modifier = modifier) {
        var fontSize = 14.sp
        while (fontSize.value > 9f) {
            val w = textMeasurer.measure(
                text = label,
                style = TextStyle(
                    fontSize = fontSize,
                    fontWeight = weight,
                    letterSpacing = 1.sp
                )
            ).size.width
            if (w <= constraints.maxWidth) break
            fontSize = (fontSize.value - 0.5f).sp
        }
        Text(
            label,
            color = when {
                !enabled -> Ui.line
                selected -> Ui.accent
                else -> Ui.textDim
            },
            fontSize = fontSize,
            fontWeight = weight,
            letterSpacing = 1.sp,
            maxLines = 1,
            softWrap = false,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .clickable(enabled = enabled, onClick = onClick)
                .padding(vertical = 4.dp)
        )
    }
}

/** Catalogo completo de herramientas (28, orden Snapseed) compartido por rejilla y barra de favoritos. Iconos outline estilo Snapseed. Revelar solo aparece en fotos RAW. */
fun toolCatalog(showDevelop: Boolean = true): List<Triple<EditorTool, androidx.compose.ui.graphics.vector.ImageVector, Int>> = listOf(
    Triple(EditorTool.DEVELOP, Icons.Outlined.Exposure, R.string.tool_develop),
    Triple(EditorTool.TUNE, Icons.Outlined.Tune, R.string.tool_tune),
    Triple(EditorTool.DETAILS, Icons.Outlined.Details, R.string.tool_details),
    Triple(EditorTool.CURVES, Icons.Outlined.ShowChart, R.string.tool_curves),
    Triple(EditorTool.WB, Icons.Outlined.WbSunny, R.string.tool_white_balance),
    Triple(EditorTool.CROP, Icons.Outlined.Crop, R.string.tool_crop),
    Triple(EditorTool.ROTATE, Icons.Outlined.RotateRight, R.string.tool_rotate),
    Triple(EditorTool.PERSPECTIVE, Icons.Outlined.Transform, R.string.tool_perspective),
    Triple(EditorTool.EXPAND, Icons.Outlined.AspectRatio, R.string.tool_expand),
    Triple(EditorTool.SELECTIVE, Icons.Outlined.CenterFocusStrong, R.string.tool_selective),
    Triple(EditorTool.BRUSH, Icons.Outlined.Brush, R.string.tool_brush),
    Triple(EditorTool.HEAL, Icons.Outlined.Healing, R.string.tool_heal),
    Triple(EditorTool.HDR, Icons.Outlined.HdrStrong, R.string.tool_hdr),
    Triple(EditorTool.GLOW, Icons.Outlined.AutoAwesome, R.string.tool_glow),
    Triple(EditorTool.TONE, Icons.Outlined.Tonality, R.string.tool_tone),
    Triple(EditorTool.DRAMA, Icons.Outlined.Bolt, R.string.tool_drama),
    Triple(EditorTool.VINTAGE, Icons.Outlined.PhotoCamera, R.string.tool_vintage),
    Triple(EditorTool.GRAINY_FILM, Icons.Outlined.Movie, R.string.tool_grainy_film),
    Triple(EditorTool.GRAIN, Icons.Outlined.Grain, R.string.tool_grain),
    Triple(EditorTool.RETROLUX, Icons.Outlined.Flare, R.string.tool_retrolux),
    Triple(EditorTool.GRUNGE, Icons.Outlined.Texture, R.string.tool_grunge),
    Triple(EditorTool.BNW, Icons.Outlined.FilterBAndW, R.string.tool_bnw),
    Triple(EditorTool.NOIR, Icons.Outlined.Contrast, R.string.tool_noir),
    Triple(EditorTool.PORTRAIT, Icons.Outlined.Face, R.string.tool_portrait),
    Triple(EditorTool.HEAD_POSE, Icons.Outlined.FaceRetouchingNatural, R.string.tool_head_pose),
    Triple(EditorTool.LENS_BLUR, Icons.Outlined.BlurOn, R.string.tool_lens_blur),
    Triple(EditorTool.VIGNETTE, Icons.Outlined.Vignette, R.string.tool_vignette),
    Triple(EditorTool.DOUBLE_EXPO, Icons.Outlined.Layers, R.string.tool_double_expo),
    Triple(EditorTool.TEXT, Icons.Outlined.TextFields, R.string.tool_text),
    Triple(EditorTool.FRAME, Icons.Outlined.CropFree, R.string.tool_frame)
).filter { showDevelop || it.first != EditorTool.DEVELOP }

/** Barra de favoritos personalizable: franja horizontal estilo carrusel con icono + texto,
 * igual que las celdas de la rejilla; incluye acceso al editor de la barra. */
@Composable
fun FavoritesBar(
    favorites: List<String>,
    onSelect: (EditorTool) -> Unit,
    onEdit: () -> Unit,
    showDevelop: Boolean = true
) {
    // Sin favoritos la barra se queda solo con "Personalizar", y eso es a proposito: la
    // franja ocupa su alto igual (el contenedor la reserva), asi que esconder la fila no
    // ahorra sitio, solo se lleva por delante la unica puerta de vuelta que tenia el que
    // acaba de quitar el ultimo favorito (#211).
    val catalog = toolCatalog(showDevelop)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        favorites.forEach { id ->
            val item = catalog.find { it.first.id == id } ?: return@forEach
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(64.dp)
                    .clickable { onSelect(item.first) }
                    .padding(vertical = 4.dp)
            ) {
                Icon(item.second, stringResource(item.third), tint = Ui.icon, modifier = Modifier.size(26.dp))
                AutoShrinkLabel(
                    label = stringResource(item.third),
                    color = Ui.text,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                )
            }
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .width(64.dp)
                .clickable(onClick = onEdit)
                .padding(vertical = 4.dp)
        ) {
            Icon(Icons.Outlined.Edit, stringResource(R.string.customize_toolbar), tint = Ui.textDim, modifier = Modifier.size(24.dp))
            // El texto largo se queda como descripcion del icono para TalkBack; la etiqueta
            // visible usa la version corta, que es la que cabe en 64dp.
            AutoShrinkLabel(
                label = stringResource(R.string.customize_toolbar_short),
                color = Ui.textDim,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
            )
        }
    }
}

/** Panel de herramientas (overlay inferior animado; la foto queda visible detras del velo). */
@Composable
fun ToolsGrid(
    modifier: Modifier = Modifier,
    favorites: Set<String> = emptySet(),
    onToggleFavorite: (String) -> Unit = {},
    onSelect: (EditorTool) -> Unit,
    showDevelop: Boolean = true,
    /** Alto (px) de la rejilla entera, sin el tope del scroll (#494). */
    onContentHeight: (Int) -> Unit = {}
) {
    val tools = toolCatalog(showDevelop)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
            .background(Ui.sheet)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                // Dentro del scroll el contenido se mide sin tope: es la rejilla entera.
                .onSizeChanged { onContentHeight(it.height) }
                .padding(horizontal = 6.dp, vertical = 10.dp)
        ) {
            tools.chunked(app.revela.core.ToolsGrid.COLUMNS).forEach { rowTools ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    rowTools.forEach { (tool, icon, label) ->
                        val fav = tool.id in favorites
                        Box(modifier = Modifier.weight(1f)) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSelect(tool) }
                                    .padding(vertical = 8.dp)
                            ) {
                                Icon(
                                    icon, stringResource(label),
                                    tint = Ui.icon,
                                    modifier = Modifier.size(26.dp)
                                )
                                AutoShrinkLabel(
                                    label = stringResource(label),
                                    color = Ui.textDim,
                                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                                )
                            }
                            IconButton(
                                onClick = { onToggleFavorite(tool.id) },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(26.dp)
                            ) {
                                Icon(
                                    if (fav) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                    contentDescription = if (fav) stringResource(R.string.remove_from_favorites) else stringResource(R.string.add_to_favorites),
                                    tint = if (fav) Ui.accent else Ui.icon,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                    // Las celdas que faltan para completar la fila van vacias y pesan lo
                    // mismo (#255). Con weight(1f) y nada mas, una fila corta se repartia
                    // todo el ancho entre los que hubiera y sus celdas salian mas anchas
                    // que las de las filas llenas: medido en vertical, 263 px de paso en
                    // la ultima fila contra 211 px en las demas, o sea cuatro herramientas
                    // flotando sin alinearse con ninguna columna.
                    repeat(app.revela.core.ToolsGrid.fillers(rowTools.size)) {
                        Spacer(Modifier.weight(1f))
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}

/** Carrusel de estilos con miniaturas de la foto real filtrada en vivo. */
@Composable
fun LooksCarousel(
    modifier: Modifier = Modifier,
    thumbs: Map<String, ImageBitmap>,
    selectedId: String,
    onSelect: (Look) -> Unit,
    customStyles: List<CustomStyle> = emptyList(),
    customThumbs: Map<String, ImageBitmap> = emptyMap(),
    selectedCustomId: String? = null,
    onSelectCustom: (CustomStyle) -> Unit = {},
    onDeleteCustom: (CustomStyle) -> Unit = {},
    onManageCustom: (CustomStyle) -> Unit = {},
    onSaveNew: () -> Unit = {}
) {
    Row(
        modifier = modifier
            .background(Ui.bg)
            .horizontalScroll(rememberScrollState())
            // El aire vertical sale de LooksStrip: la banda tiene alto fijo y lo que
            // no cabe se recorta por abajo, o sea los nombres (#83).
            .padding(horizontal = 10.dp, vertical = app.revela.core.LooksStrip.ROW_PAD_V_DP.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Look.entries.forEach { look ->
            val sel = look.id == selectedId
            // look_thumbnail_state (patron Snapseed): transicion animada del estado seleccionado
            val scale by androidx.compose.animation.core.animateFloatAsState(
                targetValue = if (sel) 1.14f else 1f,
                animationSpec = androidx.compose.animation.core.tween(180, easing = FastOutSlowInEasing),
                label = "lookScale"
            )
            val borderW by androidx.compose.animation.core.animateDpAsState(
                targetValue = if (sel) 3.dp else 1.dp,
                animationSpec = androidx.compose.animation.core.tween(180, easing = FastOutSlowInEasing),
                label = "lookBorderW"
            )
            val borderA by androidx.compose.animation.core.animateFloatAsState(
                targetValue = if (sel) 1f else 0.35f,
                animationSpec = androidx.compose.animation.core.tween(180, easing = FastOutSlowInEasing),
                label = "lookBorderA"
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onSelect(look) }
                    .padding(horizontal = 4.dp, vertical = app.revela.core.LooksStrip.ITEM_PAD_V_DP.dp)
            ) {
                val th = thumbs[look.id]
                if (th != null) {
                    Image(
                        bitmap = th,
                        contentDescription = stringResource(look.labelRes),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(app.revela.core.LooksStrip.THUMB_DP.dp)
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                            }
                            .clip(RoundedCornerShape(8.dp))
                            .border(
                                width = borderW,
                                color = Ui.text.copy(alpha = borderA),
                                shape = RoundedCornerShape(8.dp)
                            )
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(app.revela.core.LooksStrip.THUMB_DP.dp)
                            .background(Ui.panel, RoundedCornerShape(8.dp))
                    )
                }
                Text(
                    stringResource(look.labelRes),
                    color = if (sel) Ui.text else Ui.textDim,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = app.revela.core.LooksStrip.LABEL_TOP_DP.dp)
                )
            }
        }
        customStyles.forEach { cs ->
            val sel = cs.id == selectedCustomId
            val scale by androidx.compose.animation.core.animateFloatAsState(
                targetValue = if (sel) 1.14f else 1f,
                animationSpec = androidx.compose.animation.core.tween(180, easing = FastOutSlowInEasing),
                label = "csScale"
            )
            val borderW by androidx.compose.animation.core.animateDpAsState(
                targetValue = if (sel) 3.dp else 1.dp,
                animationSpec = androidx.compose.animation.core.tween(180, easing = FastOutSlowInEasing),
                label = "csBorderW"
            )
            val borderA by androidx.compose.animation.core.animateFloatAsState(
                targetValue = if (sel) 1f else 0.35f,
                animationSpec = androidx.compose.animation.core.tween(180, easing = FastOutSlowInEasing),
                label = "csBorderA"
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .combinedClickable(
                        onClick = { onSelectCustom(cs) },
                        onLongClick = { onManageCustom(cs) }
                    )
                    .padding(horizontal = 4.dp, vertical = app.revela.core.LooksStrip.ITEM_PAD_V_DP.dp)
            ) {
                Box {
                    val th = customThumbs[cs.id]
                    if (th != null) {
                        Image(
                            bitmap = th,
                            contentDescription = cs.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(app.revela.core.LooksStrip.THUMB_DP.dp)
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                }
                                .clip(RoundedCornerShape(8.dp))
                                .border(
                                    width = borderW,
                                    color = Ui.accent.copy(alpha = borderA),
                                    shape = RoundedCornerShape(8.dp)
                                )
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(app.revela.core.LooksStrip.THUMB_DP.dp)
                                .background(Ui.panel, RoundedCornerShape(8.dp))
                        )
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(2.dp)
                            .size(18.dp)
                            .background(Color(0xCC101014), RoundedCornerShape(9.dp))
                            .clickable { onDeleteCustom(cs) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = stringResource(R.string.delete_style),
                            tint = Ui.text,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
                Text(
                    cs.name,
                    color = if (sel) Ui.accent else Color.Gray,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = app.revela.core.LooksStrip.LABEL_TOP_DP.dp)
                )
            }
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable { onSaveNew() }
                .padding(horizontal = 4.dp, vertical = app.revela.core.LooksStrip.ITEM_PAD_V_DP.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(app.revela.core.LooksStrip.THUMB_DP.dp)
                    .background(Ui.panel, RoundedCornerShape(8.dp))
                    .border(1.dp, Ui.line, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.Add,
                    contentDescription = stringResource(R.string.save_style),
                    tint = Ui.text,
                    modifier = Modifier.size(26.dp)
                )
            }
            Text(
                stringResource(R.string.save),
                color = Ui.textDim,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = app.revela.core.LooksStrip.LABEL_TOP_DP.dp)
            )
        }
    }
}

package app.revela

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.revela.core.DramaStyle
import app.revela.core.Edit
import app.revela.core.FilterShuffle
import app.revela.core.GrainyFilmStyle
import app.revela.core.GrungeStyle
import app.revela.core.NoirStyle
import app.revela.core.PortraitStyle
import app.revela.core.RetroluxStyle
import app.revela.core.VintageStyle
import kotlin.random.Random

/**
 * Paneles de los filtros que tienen estilos propios (#54-#59).
 *
 * Viven fuera de MainActivity porque el `when` de paneles acabo generando un metodo de
 * mas de 64 KB de bytecode y el compilador lo rechazo con "Method too large": cada rama
 * del when se inlinea dentro del mismo lambda del Composable padre, asi que cada panel
 * nuevo engorda ese unico metodo. Sacarlos a funciones de primer nivel corta ese
 * crecimiento, y de paso cada filtro queda junto a sus propios controles.
 *
 * Todos reciben el edit en curso y devuelven el nuevo por callback, sin tocar estado del
 * editor: quien decide que hacer con el sigue siendo MainActivity.
 */

/** Fila de Restablecer + Aplicar, igual en todos los paneles de filtro. */
@Composable
private fun FilterActions(
    onReset: () -> Unit,
    onApply: () -> Unit,
    extra: @Composable () -> Unit = {}
) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        extra()
        OutlinedButton(onClick = onReset) { Text(stringResource(R.string.reset)) }
        Button(onClick = onApply) { Text(stringResource(R.string.apply)) }
    }
}

@Composable
private fun FilterPanel(scrollable: Boolean = false, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Ui.panel)
            .then(
                if (scrollable) {
                    Modifier
                        .heightIn(max = 470.dp)
                        .verticalScroll(rememberScrollState())
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) { content() }
}

/** Drama (#54). */
@Composable
fun DramaPanel(
    cur: Edit.Drama,
    onEdit: (Edit.Drama) -> Unit,
    onReset: () -> Unit,
    onApply: () -> Unit
) {
    FilterPanel {
        StyleChips(ids = DramaStyle.ids, selected = cur.style, label = { dramaStyleLabel(it) }) {
            onEdit(cur.copy(style = it))
        }
        ParamSlider(stringResource(R.string.intensity), cur.strength) {
            onEdit(cur.copy(strength = it))
        }
        ParamSlider(stringResource(R.string.saturation), cur.saturation, range = -1f..1f) {
            onEdit(cur.copy(saturation = it))
        }
        FilterActions(onReset, onApply)
    }
}

/** Vintage (#55): ademas de los estilos, su propia vineta descentrable. */
@Composable
fun VintagePanel(
    cur: Edit.Vintage,
    onEdit: (Edit.Vintage) -> Unit,
    onReset: () -> Unit,
    onApply: () -> Unit
) {
    FilterPanel {
        StyleChips(ids = VintageStyle.ids, selected = cur.style, label = { vintageStyleLabel(it) }) {
            onEdit(cur.copy(style = it))
        }
        ParamSlider(stringResource(R.string.intensity), cur.strength) {
            onEdit(cur.copy(strength = it))
        }
        ParamSlider(stringResource(R.string.brightness), cur.brightness, range = -1f..1f) {
            onEdit(cur.copy(brightness = it))
        }
        ParamSlider(stringResource(R.string.saturation), cur.saturation, range = -1f..1f) {
            onEdit(cur.copy(saturation = it))
        }
        ParamSlider(stringResource(R.string.vignette_strength), cur.vignette) {
            onEdit(cur.copy(vignette = it))
        }
        // Desenfoque de la vineta, como en Snapseed (#400).
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(
                    value = cur.vignetteBlur,
                    onValueChange = { onEdit(cur.copy(vignetteBlur = it)) },
                    role = androidx.compose.ui.semantics.Role.Switch
                ),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            Text(stringResource(R.string.vignette_blur), color = Ui.text, fontSize = 12.sp)
            androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
            androidx.compose.material3.Switch(checked = cur.vignetteBlur, onCheckedChange = null)
        }
        Text(stringResource(R.string.vintage_center_hint), color = Ui.textDim, fontSize = 11.sp)
        FilterActions(onReset, onApply)
    }
}

/** Pelicula granulada (#56). */
@Composable
fun GrainyFilmPanel(
    capa: Edit.GrainyFilm,
    onEdit: (Edit.GrainyFilm) -> Unit,
    onReset: () -> Unit,
    onApply: () -> Unit
) {
    // Una capa vieja se pasa al grano independiente al tocarla (#399), con su mismo render.
    val cur = capa.upgraded()
    FilterPanel {
        StyleChips(
            ids = GrainyFilmStyle.ids,
            selected = cur.style,
            label = { grainyFilmStyleLabel(it) }
        ) { onEdit(cur.copy(style = it)) }
        ParamSlider(stringResource(R.string.intensity), cur.strength) {
            onEdit(cur.copy(strength = it))
        }
        ParamSlider(stringResource(R.string.tool_grain), cur.grain) {
            onEdit(cur.copy(grain = it))
        }
        FilterActions(onReset, onApply)
    }
}

/**
 * Retrato (#66): estilos, alisado de piel, claridad de ojos y foco.
 *
 * Se dice si la cara se encontro o no. Es la diferencia entre tocar un deslizador que
 * actua donde se ve la cara y tocar uno que actua en el centro del encuadre por si acaso,
 * y el usuario tiene derecho a saber cual de las dos cosas esta haciendo.
 */
@Composable
fun PortraitPanel(
    cur: Edit.Portrait,
    onEdit: (Edit.Portrait) -> Unit,
    onReset: () -> Unit,
    onApply: () -> Unit
) {
    FilterPanel(scrollable = true) {
        Text(
            text = stringResource(
                if (cur.faceFound) R.string.face_found else R.string.face_not_found
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp)
        )
        StyleChips(
            ids = PortraitStyle.ids,
            selected = cur.style,
            label = { portraitStyleLabel(it) }
        ) { onEdit(cur.copy(style = it)) }
        // Tono de piel aparte del estilo, como en Snapseed (#398).
        Text(
            text = stringResource(R.string.skin_tone),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp)
        )
        StyleChips(
            ids = PortraitStyle.skinTones,
            selected = cur.skinTone,
            label = { skinToneLabel(it) }
        ) { onEdit(cur.copy(skinTone = it)) }
        ParamSlider(stringResource(R.string.intensity), cur.strength) {
            onEdit(cur.copy(strength = it))
        }
        ParamSlider(stringResource(R.string.skin_smoothing), cur.smoothing) {
            onEdit(cur.copy(smoothing = it))
        }
        ParamSlider(stringResource(R.string.eye_clarity), cur.eyes) { onEdit(cur.copy(eyes = it)) }
        ParamSlider(stringResource(R.string.face_spotlight), cur.spotlight) {
            onEdit(cur.copy(spotlight = it))
        }
        FilterActions(onReset, onApply)
    }
}

/** Noir (#59): peliculas en blanco y negro, lavado y grano. */
@Composable
fun NoirPanel(
    cur: Edit.Noir,
    onEdit: (Edit.Noir) -> Unit,
    onReset: () -> Unit,
    onApply: () -> Unit
) {
    FilterPanel(scrollable = true) {
        StyleChips(ids = NoirStyle.ids, selected = cur.style, label = { noirStyleLabel(it) }) {
            onEdit(cur.copy(style = it))
        }
        ParamSlider(stringResource(R.string.intensity), cur.strength) {
            onEdit(cur.copy(strength = it))
        }
        ParamSlider(stringResource(R.string.brightness), cur.brightness, range = -1f..1f) {
            onEdit(cur.copy(brightness = it))
        }
        ParamSlider(stringResource(R.string.wash), cur.wash) { onEdit(cur.copy(wash = it)) }
        ParamSlider(stringResource(R.string.tool_grain), cur.grain) { onEdit(cur.copy(grain = it)) }
        FilterActions(onReset, onApply)
    }
}

/** Grunge (#58): estilos de suciedad, textura, desenfoque y barajar. */
@Composable
fun GrungePanel(
    cur: Edit.Grunge,
    onEdit: (Edit.Grunge) -> Unit,
    onReset: () -> Unit,
    onApply: () -> Unit
) {
    FilterPanel(scrollable = true) {
        // Con variacion numerada el estilo con nombre no pinta, asi que ningun chip queda
        // marcado hasta que el usuario vuelve a elegir uno (#425).
        StyleChips(
            ids = GrungeStyle.ids,
            selected = if (cur.styleNumber == 0) cur.style else "",
            label = { grungeStyleLabel(it) }
        ) {
            // Tocar otra vez el estilo elegido recoloca la textura, como en Snapseed (#476).
            if (cur.styleNumber == 0 && it == cur.style) onEdit(FilterShuffle.grungeVariation(cur, Random.Default))
            else onEdit(cur.copy(style = it, styleNumber = 0))
        }
        GrungeStyleNumber(cur, onEdit)
        ParamSlider(stringResource(R.string.intensity), cur.strength) {
            onEdit(cur.copy(strength = it))
        }
        ParamSlider(stringResource(R.string.brightness), cur.brightness, range = -1f..1f) {
            onEdit(cur.copy(brightness = it))
        }
        ParamSlider(stringResource(R.string.contrast), cur.contrast, range = -1f..1f) {
            onEdit(cur.copy(contrast = it))
        }
        ParamSlider(stringResource(R.string.texture_strength), cur.texture) {
            onEdit(cur.copy(texture = it))
        }
        ParamSlider(stringResource(R.string.saturation), cur.saturation, range = -1f..1f) {
            onEdit(cur.copy(saturation = it))
        }
        ParamSlider(stringResource(R.string.blur_amount), cur.blur) {
            onEdit(cur.copy(blur = it))
        }
        FilterActions(onReset, onApply) {
            OutlinedButton(onClick = {
                // Barajar es sortear la capa entera: estilo numerado, deslizadores y semilla.
                // El resultado queda en la pila, asi que un deshacer lo revierte de una vez.
                onEdit(FilterShuffle.grunge(Random.Default))
            }) { Text(stringResource(R.string.shuffle)) }
        }
    }
}

/** Cuantos pixeles hay que arrastrar para pasar a la variacion numerada siguiente (#425). */
private const val STYLE_STEP_PX = 40f

/**
 * El numero de estilo de Grunge: deslizar a los lados lo recorre (como en Snapseed) y los
 * botones lo pisan de una en una (#425). Con 0 ensena el estilo con nombre elegido.
 */
@Composable
private fun GrungeStyleNumber(
    cur: Edit.Grunge,
    onEdit: (Edit.Grunge) -> Unit
) {
    val current = rememberUpdatedState(cur)
    val write = rememberUpdatedState(onEdit)
    var acc by remember { mutableFloatStateOf(0f) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { acc = 0f },
                    onHorizontalDrag = { _, amount ->
                        acc += amount
                        var n = current.value.styleNumber
                        var changed = false
                        while (acc >= STYLE_STEP_PX) {
                            n = GrungeStyle.stepStyleNumber(n, +1)
                            acc -= STYLE_STEP_PX
                            changed = true
                        }
                        while (acc <= -STYLE_STEP_PX) {
                            n = GrungeStyle.stepStyleNumber(n, -1)
                            acc += STYLE_STEP_PX
                            changed = true
                        }
                        if (changed) write.value(current.value.copy(styleNumber = n))
                    },
                    onDragEnd = { acc = 0f },
                    onDragCancel = { acc = 0f }
                )
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(stringResource(R.string.style_number), color = Ui.text, fontSize = 12.sp)
        Spacer(Modifier.weight(1f))
        OutlinedButton(onClick = {
            onEdit(cur.copy(styleNumber = GrungeStyle.stepStyleNumber(cur.styleNumber, -1)))
        }) { Text("-") }
        Text(
            text = grungeStyleNumberText(cur),
            color = Ui.textDim,
            fontSize = 12.sp,
            modifier = Modifier.padding(horizontal = 10.dp)
        )
        OutlinedButton(onClick = {
            onEdit(cur.copy(styleNumber = GrungeStyle.stepStyleNumber(cur.styleNumber, +1)))
        }) { Text("+") }
    }
}

/** Lo que la fila de estilo numerado lee en voz alta: el numero o el estilo con nombre (#425). */
@Composable
private fun grungeStyleNumberText(cur: Edit.Grunge): String =
    if (cur.styleNumber == 0) stringResource(grungeStyleLabel(cur.style))
    else cur.styleNumber.toString()

/** Retrolux (#57): estilos, rozones, fugas de luz y el boton de barajar. */
@Composable
fun RetroluxPanel(
    cur: Edit.Retrolux,
    onEdit: (Edit.Retrolux) -> Unit,
    onReset: () -> Unit,
    onApply: () -> Unit
) {
    FilterPanel(scrollable = true) {
        StyleChips(
            ids = RetroluxStyle.ids,
            selected = cur.style,
            label = { retroluxStyleLabel(it) }
        ) {
            // Tocar otra vez el estilo elegido sortea sus opciones, como en Snapseed (#476).
            if (it == cur.style) onEdit(FilterShuffle.retroluxVariation(cur, Random.Default))
            else onEdit(cur.copy(style = it))
        }
        ParamSlider(stringResource(R.string.intensity), cur.strength) {
            onEdit(cur.copy(strength = it))
        }
        ParamSlider(stringResource(R.string.brightness), cur.brightness, range = -1f..1f) {
            onEdit(cur.copy(brightness = it))
        }
        ParamSlider(stringResource(R.string.saturation), cur.saturation, range = -1f..1f) {
            onEdit(cur.copy(saturation = it))
        }
        ParamSlider(stringResource(R.string.contrast), cur.contrast, range = -1f..1f) {
            onEdit(cur.copy(contrast = it))
        }
        ParamSlider(stringResource(R.string.scratches), cur.scratches) {
            onEdit(cur.copy(scratches = it))
        }
        ParamSlider(stringResource(R.string.light_leaks), cur.leaks) {
            onEdit(cur.copy(leaks = it))
        }
        FilterActions(onReset, onApply) {
            OutlinedButton(onClick = {
                // Barajar es sortear la capa entera: estilo, deslizadores y semilla. El
                // resultado queda en la pila, asi que un deshacer lo revierte de una vez.
                onEdit(FilterShuffle.retrolux(Random.Default))
            }) { Text(stringResource(R.string.shuffle)) }
        }
    }
}

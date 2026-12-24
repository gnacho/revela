package app.revela

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.revela.core.DramaStyle
import app.revela.core.Edit
import app.revela.core.GrainyFilmStyle
import app.revela.core.GrungeStyle
import app.revela.core.NoirStyle
import app.revela.core.PortraitStyle
import app.revela.core.RetroluxStyle
import app.revela.core.VintageStyle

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
        StyleChips(
            ids = GrungeStyle.ids,
            selected = cur.style,
            label = { grungeStyleLabel(it) }
        ) { onEdit(cur.copy(style = it)) }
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
                onEdit(cur.copy(seed = cur.seed * 31 + 11))
            }) { Text(stringResource(R.string.shuffle)) }
        }
    }
}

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
        ) { onEdit(cur.copy(style = it)) }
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
                // Barajar es cambiar la semilla: los rozones y la fuga se vuelven a
                // sortear, y el resultado se puede volver a obtener porque queda
                // guardado en la pila.
                onEdit(cur.copy(seed = cur.seed * 31 + 11))
            }) { Text(stringResource(R.string.shuffle)) }
        }
    }
}

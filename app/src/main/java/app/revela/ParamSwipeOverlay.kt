package app.revela

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.revela.core.ParamSwipe
import app.revela.core.Tool
import app.revela.core.ToolParams
import kotlin.math.abs

/**
 * La etiqueta de un parametro, la MISMA que ensena su deslizador (#318).
 *
 * El menu del gesto y el panel tienen que llamar igual a lo mismo, o el dedo estaria
 * moviendo "Suavizado" mientras el panel habla de "Suavizar piel" y nadie sabria si son dos
 * cosas o una. Por eso el mapeo va por herramienta y parametro: el mismo `smoothing` se
 * llama "Suavizar piel" en Retrato y "Suavizado" en HDR, porque eso es lo que dicen los
 * paneles, y aqui no se unifica nada por nuestra cuenta.
 */
@StringRes
fun paramLabelRes(toolId: String, paramId: String): Int = when (toolId) {
    Tool.PORTRAIT -> when (paramId) {
        ToolParams.SMOOTHING -> R.string.skin_smoothing
        ToolParams.EYES -> R.string.eye_clarity
        ToolParams.SPOTLIGHT -> R.string.face_spotlight
        else -> paramLabelComun(paramId)
    }

    Tool.GRUNGE -> when (paramId) {
        ToolParams.TEXTURE -> R.string.texture_strength
        ToolParams.BLUR -> R.string.blur_amount
        else -> paramLabelComun(paramId)
    }

    Tool.RETROLUX -> when (paramId) {
        ToolParams.LEAKS -> R.string.light_leaks
        else -> paramLabelComun(paramId)
    }

    Tool.VINTAGE -> when (paramId) {
        ToolParams.VIGNETTE -> R.string.vignette_strength
        else -> paramLabelComun(paramId)
    }

    Tool.LENS_BLUR -> when (paramId) {
        ToolParams.RADIUS -> R.string.blur_radius
        ToolParams.TRANSITION -> R.string.blur_transition
        ToolParams.ANGLE -> R.string.blur_angle
        ToolParams.VIGNETTE -> R.string.blur_vignette
        else -> paramLabelComun(paramId)
    }

    Tool.VIGNETTE -> when (paramId) {
        ToolParams.OUTER -> R.string.outer_brightness
        ToolParams.INNER -> R.string.inner_brightness
        else -> paramLabelComun(paramId)
    }

    // El grano de la pelicula y el del blanco y negro se llaman distinto en sus paneles:
    // "Grano" a secas en el filtro de pelicula, y el del byn usa su propia cadena.
    Tool.NOIR, Tool.GRAINY_FILM -> when (paramId) {
        ToolParams.GRAIN -> R.string.tool_grain
        else -> paramLabelComun(paramId)
    }

    else -> paramLabelComun(paramId)
}

@StringRes
private fun paramLabelComun(paramId: String): Int = when (paramId) {
    ToolParams.INTENSITY -> R.string.intensity
    ToolParams.EXPOSURE -> R.string.exposure
    ToolParams.BRIGHTNESS -> R.string.brightness
    ToolParams.CONTRAST -> R.string.contrast
    ToolParams.SATURATION -> R.string.saturation
    ToolParams.WARMTH -> R.string.warmth
    ToolParams.SMOOTHING -> R.string.smoothing
    ToolParams.WASH -> R.string.wash
    ToolParams.GRAIN -> R.string.grain
    ToolParams.GRAIN_SIZE -> R.string.grain_size
    ToolParams.TEXTURE -> R.string.texture_strength
    ToolParams.BLUR -> R.string.blur_amount
    ToolParams.SCRATCHES -> R.string.scratches
    ToolParams.LEAKS -> R.string.light_leaks
    ToolParams.VIGNETTE -> R.string.vignette_strength
    ToolParams.STRUCTURE -> R.string.structure
    ToolParams.SHARPENING -> R.string.sharpening
    ToolParams.RADIUS -> R.string.blur_radius
    ToolParams.TRANSITION -> R.string.blur_transition
    ToolParams.ANGLE -> R.string.blur_angle
    ToolParams.EYES -> R.string.eye_clarity
    ToolParams.SPOTLIGHT -> R.string.face_spotlight
    ToolParams.INNER -> R.string.inner_brightness
    ToolParams.OUTER -> R.string.outer_brightness
    ToolParams.SHADOWS -> R.string.shadows
    ToolParams.MIDTONES -> R.string.midtones
    ToolParams.HIGHLIGHTS -> R.string.highlights
    ToolParams.SHADOW_PROTECT -> R.string.shadow_protect
    ToolParams.HIGHLIGHT_PROTECT -> R.string.highlight_protect
    ToolParams.TEMPERATURE -> R.string.temperature
    ToolParams.TINT -> R.string.tint
    ToolParams.THICKNESS -> R.string.param_thickness
    else -> R.string.intensity
}

/**
 * El gesto de parametros sobre la foto, para cualquier herramienta (#318).
 *
 * Es el gesto que Ajustar imagen tenia en exclusiva: deslizar en vertical elige parametro,
 * en horizontal lo mueve, y mientras se elige aparece a la derecha la lista con el activo
 * resaltado. Los deslizadores del panel siguen donde estaban: esto se SUMA, no sustituye.
 * Quien prefiera el panel no se entera de que existe, y quien venga de Snapseed encuentra lo
 * que espera en las dieciseis herramientas en vez de en una.
 *
 * ## Por que un solo dedo
 *
 * Porque dos son del visor: ampliar y mover la foto, o el pellizco de la propia herramienta.
 * Mientras no se decide que el dedo esta haciendo esto, no se consume nada, y al segundo
 * dedo el gesto se retira entero sin haber tocado un solo evento.
 *
 * ## Por que TODO el dedo se atiende aqui
 *
 * Porque dos detectores no se reparten el dedo, ni en nodos distintos ni en el mismo nodo.
 * Medido en el emulador con la vineta, que es la que mas cosas pide al dedo:
 *
 * - capa hermana encima: el toque que pone el centro dejaba de llegar (sin ella, tocar en
 *   (250,650) daba `centerX 0.2088`; con ella, la pila salia sin centro) y el pellizco del
 *   tamano tampoco movia nada.
 * - pellizco encadenado en el mismo nodo, antes o despues: el pellizco volvia (`size 0.9`)
 *   pero entonces eran el toque y el deslizamiento los que no llegaban.
 *
 * Asi que el toque ([onTap]) y el pellizco ([pinch]) entran por aqui y el dedo se reparte en
 * un sitio solo.
 *
 * @param params lo que el panel ensena, en su orden, con sus topes.
 * @param viewportWpx ancho de la foto en pantalla, que es la unidad del recorrido.
 * @param onParam lo que hay que escribir cuando el dedo mueve un valor.
 * @param onTap el toque suelto, para las herramientas que lo usan (el centro de la vineta,
 *   la zona nitida del desenfoque).
 * @param pinch el pellizco propio de la herramienta, hoy el tamano del centro de la vineta.
 *   Cuando es null, el segundo dedo no es nuestro y el gesto se retira entero.
 * @param handle el tirador que un dedo agarra y arrastra, cuando la herramienta tiene uno. Si
 *   el `down` cae sobre el tirador, el arrastre es suyo y no el deslizamiento de parametros.
 * @param transform el gesto de dos dedos completo (pellizco y giro), para las herramientas que
 *   forman su marca con los dos dedos a la vez. Tiene prioridad sobre [pinch].
 * @param onReadout que parametro esta elegido y cuanto vale, para el indicador que flota
 *   sobre la foto (#324). Se llama con null al cerrar la herramienta.
 * @param selection estado del parametro elegido cuando el panel tambien lo cambia. Null
 *   deja el estado dentro del gesto, como estaba.
 */
@Composable
fun <T> BoxScope.ParamSwipeOverlay(
    toolId: String,
    params: List<ToolParams.Bound<T>>,
    viewportWpx: Float,
    onParam: (T) -> Unit,
    onTap: ((Offset) -> Unit)? = null,
    pinch: ParamPinch? = null,
    handle: ParamHandle? = null,
    transform: ParamTransform? = null,
    onReadout: ((ParamReadout?) -> Unit)? = null,
    selection: androidx.compose.runtime.MutableIntState? = null
) {
    // Sin parametros el detector solo sirve si la herramienta trae sus propios dedos
    // (Perspectiva, #448): tiradores, pellizco o toque, sin deslizamiento de parametros.
    if (params.isEmpty() && onTap == null && pinch == null && handle == null && transform == null) return
    val haptics = LocalHapticFeedback.current
    // El parametro elegido sobrevive al dedo levantado, no al cambio de herramienta: la
    // clave de `remember` es la herramienta, asi que cada una empieza por el primero, que es
    // el de arriba del panel.
    // Con [selection] el panel de la herramienta comparte el parametro elegido con el dedo
    // (Revelar, #429): sus chips y el gesto vertical mueven el mismo estado.
    val propio = remember(toolId) { mutableIntStateOf(0) }
    var selected by (selection ?: propio)
    var menuVisible by remember(toolId) { mutableStateOf(false) }
    // El bloque del gesto se crea una vez y vive muchas composiciones, asi que la lista que
    // captura se queda vieja en cuanto alguien toca un deslizador del panel. Medido en el
    // emulador: sin esto, un deslizamiento de 500 px movia la intensidad de 50 a 52, porque
    // cada evento volvia a partir del valor que la lista tenia al crearse el bloque.
    val ahora = rememberUpdatedState(params)
    val escribe = rememberUpdatedState(onParam)
    val pellizco = rememberUpdatedState(pinch)
    val tirador = rememberUpdatedState(handle)
    val transformacion = rememberUpdatedState(transform)
    val toque = rememberUpdatedState(onTap)

    // Lo que el indicador de la foto tiene que decir (#324): el parametro elegido y lo que
    // vale AHORA. No hace falta pasarle el valor en curso del dedo: moverlo ya lo ha escrito
    // en la capa, asi que [params] vuelve a entrar con ese valor dentro y el indicador se
    // entera por el mismo camino que el deslizador del panel.
    //
    // Se publica en un SideEffect y se limpia en el onDispose porque asi el orden esta
    // garantizado al cambiar de herramienta: Compose avisa a los `remember` olvidados ANTES
    // de soltar los efectos secundarios, asi que el null de la herramienta que se va no
    // puede borrar el indicador de la que entra.
    val publica = rememberUpdatedState(onReadout)
    val elegido = params.getOrNull(selected)
    val indicador = elegido?.let { ParamReadout(toolId, it.id, it.min, it.max, it.value) }
    SideEffect { publica.value?.invoke(indicador) }
    DisposableEffect(Unit) { onDispose { publica.value?.invoke(null) } }

    Box(
        modifier = Modifier
            .matchParentSize()
            .pointerInput(toolId, viewportWpx) {
                // Un solo detector escrito a mano para todo lo que el dedo puede querer
                // decir aqui: elegir parametro, moverlo, tocar y pellizcar. El porque de que
                // no sean cuatro detectores esta arriba, con las medidas.
                //
                // Mientras no se decide, NO se consume nada, que es lo que deja que el toque
                // siga siendo un toque y que el segundo dedo llegue entero a quien le toque.
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var totalX = 0f
                    var totalY = 0f
                    var mode = ParamSwipe.Mode.UNDECIDED
                    val startIndex = selected
                    // El valor en curso se acumula aqui y no se relee del parametro en cada
                    // evento: el dedo manda sobre lo que el dedo ya ha movido. NaN es
                    // "todavia no he empezado", igual que en Ajustar imagen.
                    var enCurso = Float.NaN
                    var dosDedos = false
                    // Lo mismo para el pellizco: parte del valor que habia al aparecer el
                    // segundo dedo y se acumula, no se relee.
                    var tam = Float.NaN
                    // Un dedo que empieza sobre el tirador de la herramienta lo arrastra en
                    // vez de deslizar parametros (#422). Se decide una vez, en el down.
                    val agarrado = tirador.value?.grab?.invoke(down.position) == true
                    var agarradoArrastre = false

                    while (true) {
                        val ev = awaitPointerEvent()
                        val abajo = ev.changes.filter { it.pressed }
                        if (abajo.size > 1) dosDedos = true
                        // A partir del segundo dedo el gesto ya no es de parametros: o es el
                        // gesto de dos dedos de la herramienta (pellizco y giro), o el
                        // pellizco escalar de antes (#318), o es del visor y aqui no se toca
                        // nada.
                        if (dosDedos) {
                            menuVisible = false
                            val tr = transformacion.value
                            if (tr != null) {
                                if (abajo.size > 1) {
                                    tr.onGesture(
                                        ev.calculatePan(),
                                        ev.calculateZoom(),
                                        ev.calculateRotation()
                                    )
                                    ev.changes.forEach { it.consume() }
                                }
                                if (abajo.isEmpty()) break
                                continue
                            }
                            val pz = pellizco.value ?: break
                            if (abajo.size > 1) {
                                if (tam.isNaN()) tam = pz.start()
                                tam = pz.scale(tam, ev.calculateZoom())
                                pz.write(tam)
                                ev.changes.forEach { it.consume() }
                            }
                            if (abajo.isEmpty()) break
                            continue
                        }
                        if (abajo.isEmpty()) break
                        val ch = abajo.first()
                        val amount = ch.positionChange()
                        totalX += amount.x
                        totalY += amount.y
                        if (agarrado) {
                            // Pasado el umbral el arrastre es del tirador y ya no puede ser
                            // un toque. Antes no se consume nada, como en el resto del dedo.
                            if (!agarradoArrastre && (
                                        abs(totalX) > ParamSwipe.SLOP_PX ||
                                            abs(totalY) > ParamSwipe.SLOP_PX
                                        )
                            ) {
                                agarradoArrastre = true
                            }
                            if (agarradoArrastre) {
                                tirador.value?.drag?.invoke(amount)
                                ch.consume()
                            }
                            continue
                        }
                        val sinParametros = ahora.value.isEmpty()
                        if (mode == ParamSwipe.Mode.UNDECIDED) {
                            mode = ParamSwipe.decide(totalX, totalY)
                            if (mode == ParamSwipe.Mode.PARAM && !sinParametros) menuVisible = true
                        }
                        // Sin parametros no hay nada que deslizar (#448): el dedo se queda sin
                        // consumir, y como ya se ha decidido que se movio, tampoco es un toque.
                        if (sinParametros) continue
                        when (mode) {
                            ParamSwipe.Mode.PARAM -> {
                                val idx =
                                    ParamSwipe.paramIndex(startIndex, totalY, ahora.value.size)
                                if (idx != selected) {
                                    selected = idx
                                    // Cambiar de parametro reinicia el acumulado: el nuevo
                                    // parte de SU valor y no del que llevaba el anterior.
                                    enCurso = Float.NaN
                                    // El tic es lo que permite elegir sin mirar la lista,
                                    // igual que en Ajustar imagen.
                                    haptics.performHapticFeedback(
                                        HapticFeedbackType.TextHandleMove
                                    )
                                }
                                ch.consume()
                            }

                            ParamSwipe.Mode.VALUE -> {
                                val pr = ahora.value.getOrNull(selected)
                                if (pr != null) {
                                    if (enCurso.isNaN()) enCurso = pr.value
                                    enCurso = ParamSwipe.nextValue(
                                        current = enCurso,
                                        dxPx = amount.x,
                                        viewportWpx = viewportWpx,
                                        min = pr.min,
                                        max = pr.max
                                    )
                                    escribe.value(pr.with(enCurso))
                                }
                                ch.consume()
                            }

                            ParamSwipe.Mode.UNDECIDED -> {}
                        }
                    }

                    menuVisible = false
                    // Un dedo que se levanta sin haber recorrido el umbral es un toque, y en
                    // las herramientas que lo usan es suyo: el centro de la vineta, la zona
                    // nitida del desenfoque, el centro de la vineta del vintage.
                    //
                    // Levantar el dedo NO confirma la capa (#226): el valor se queda en
                    // curso hasta el tick, igual que si se hubiera movido el deslizador. Ni
                    // el agarre que ya arrastro ni el segundo dedo cuentan como toque.
                    if (!dosDedos && !agarradoArrastre && mode == ParamSwipe.Mode.UNDECIDED) {
                        toque.value?.invoke(down.position)
                    }
                }
            }
    )

    if (menuVisible) {
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .background(Color(0xCC101014), RoundedCornerShape(8.dp))
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            params.forEachIndexed { i, p ->
                Text(
                    stringResource(paramLabelRes(toolId, p.id)),
                    color = if (i == selected) Color.White else Color.Gray,
                    fontSize = if (i == selected) 16.sp else 13.sp,
                    modifier = Modifier.padding(vertical = 6.dp)
                )
            }
        }
    }
}

/**
 * El pellizco propio de una herramienta (#318).
 *
 * El gesto de parametros no sabe nada de tamanos de vineta, asi que la herramienta dice de
 * donde parte el valor ([start]), como lo mueve el pellizco ([scale]) y donde se escribe
 * ([write]). El acumulado lo lleva el gesto, porque el valor de partida es el de cuando
 * aparecio el segundo dedo y no el de cada evento.
 */
class ParamPinch(
    val start: () -> Float,
    val scale: (Float, Float) -> Float,
    val write: (Float) -> Unit
)

/**
 * El tirador de una herramienta que un dedo agarra y arrastra (#422).
 *
 * [grab] decide, sobre la posicion del `down`, si el toque cae sobre el tirador (en
 * coordenadas de la caja de la foto). [drag] recibe el desplazamiento de cada evento
 * mientras se arrastra. Si el toque no cae sobre el tirador, el dedo sigue siendo del gesto
 * de parametros de siempre, asi que el resto de herramientas que no lo pasan no cambian.
 */
class ParamHandle(
    val grab: (Offset) -> Boolean,
    val drag: (Offset) -> Unit
)

/**
 * El gesto de dos dedos completo de una herramienta: pellizco y giro a la vez (#422).
 *
 * [onGesture] recibe el desplazamiento del centroide ([pan]), el factor de pellizco ([zoom])
 * y el giro en grados ([rotation]), como `detectTransformGestures`. Tiene prioridad sobre el
 * [ParamSwipeOverlay.pinch] escalar; si ninguno de los dos esta puesto, los dos dedos no son
 * de la herramienta y el gesto se retira entero.
 */
class ParamTransform(
    val onGesture: (pan: Offset, zoom: Float, rotation: Float) -> Unit
)

/**
 * Lo que el indicador de la foto ensena mientras el gesto esta puesto (#324).
 *
 * Lleva los topes del parametro ademas del valor porque el indicador pinta una linea con un
 * punto, y para saber donde cae el punto hace falta saber entre que dos numeros se mueve. El
 * [min] ademas decide el signo: ver [app.revela.core.ParamFormat].
 */
data class ParamReadout(
    val toolId: String,
    val paramId: String,
    val min: Float,
    val max: Float,
    val value: Float
)

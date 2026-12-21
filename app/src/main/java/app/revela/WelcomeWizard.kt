package app.revela

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Paleta propia de la bienvenida (#219).
 *
 * Esta pantalla NO sigue el tema a proposito: es la primera y va siempre sobre un fondo
 * casi negro. Por eso todos sus colores son suyos. El titulo se habia quedado con
 * `Ui.text`, que en tema claro es gris oscuro, y sobre este fondo daba 1,95:1 medido:
 * el unico texto de la pantalla que se perdia era el que la encabeza.
 */
internal object WelcomeColors {
    val bg = Color(0xFF0B0B10)
    val accent = Color(0xFFB388FF)
    val title = Color(0xFFE8E8E8)
    val body = Color(0xFF9A9AA6)
    val dotOff = Color(0xFF3A3A46)
    val skip = Color(0xFF9E9E9E)
}

/**
 * La pagina de privacidad depende del sabor (#220).
 *
 * El build de F-Droid no lleva actualizador ni permiso de INTERNET, asi que prometer una
 * conexion que no existe sobra justo en la pantalla que habla de la red. El resto de la
 * interfaz ya se guia por esta misma bandera para esconder "Buscar actualizaciones".
 */
internal fun welcomePrivacyBody(updatesEnabled: Boolean): Int =
    if (updatesEnabled) R.string.welcome_body2 else R.string.welcome_body2_offline

/** Asistente de bienvenida de 3 pasos (solo la primera vez; reanudable desde el menu). */
@Composable
fun WelcomeWizard(updatesEnabled: Boolean, onFinish: () -> Unit) {
    var page by remember { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(WelcomeColors.bg)
            .statusBarsPadding()
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.weight(0.3f))

        AnimatedContent(
            targetState = page,
            transitionSpec = {
                if (targetState > initialState) {
                    (slideInHorizontally { it / 3 } + fadeIn()) togetherWith
                        (slideOutHorizontally { -it / 3 } + fadeOut())
                } else {
                    (slideInHorizontally { -it / 3 } + fadeIn()) togetherWith
                        (slideOutHorizontally { it / 3 } + fadeOut())
                }
            },
            label = "welcome"
        ) { p ->
            val (icon, title, body) = when (p) {
                0 -> Triple(
                    Icons.Filled.Palette,
                    stringResource(R.string.welcome_title),
                    stringResource(R.string.welcome_body1)
                )
                1 -> Triple(
                    Icons.Filled.Lock,
                    stringResource(R.string.welcome_title2),
                    stringResource(welcomePrivacyBody(updatesEnabled))
                )
                else -> Triple(
                    Icons.Filled.TouchApp,
                    stringResource(R.string.welcome_title3),
                    stringResource(R.string.welcome_body3)
                )
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                // Decorativo: el titulo de la pagina, justo debajo, dice lo mismo.
                Icon(
                    icon,
                    contentDescription = null,
                    tint = WelcomeColors.accent,
                    modifier = Modifier.size(72.dp)
                )
                Spacer(Modifier.height(24.dp))
                Text(
                    title,
                    color = WelcomeColors.title,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    body,
                    color = WelcomeColors.body,
                    fontSize = 15.sp,
                    lineHeight = 22.sp
                )
            }
        }

        Spacer(Modifier.weight(0.5f))

        Row(horizontalArrangement = Arrangement.Center) {
            repeat(3) { i ->
                Box(
                    modifier = Modifier
                        .padding(horizontal = 5.dp)
                        .size(if (i == page) 10.dp else 7.dp)
                        .background(
                            if (i == page) WelcomeColors.accent else WelcomeColors.dotOff,
                            CircleShape
                        )
                )
            }
        }

        Spacer(Modifier.height(28.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onFinish) { Text(stringResource(R.string.skip), color = WelcomeColors.skip) }
            Spacer(Modifier.weight(1f))
            Button(onClick = { if (page < 2) page++ else onFinish() }) {
                Text(if (page < 2) stringResource(R.string.next) else stringResource(R.string.start))
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

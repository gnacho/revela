package app.revela

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.revela.core.Qr
import kotlin.math.floor

/**
 * Dibuja un codigo QR (#68).
 *
 * Va siempre en negro sobre blanco, tambien con el tema oscuro: un lector espera que lo
 * oscuro sean los datos, y en oscuro se invertiria. El blanco se pinta a mano por lo
 * mismo, y con margen, porque sin margen alrededor muchos lectores no encuentran el
 * codigo.
 */
@Composable
fun QrImage(code: Qr.Code, size: Dp = 240.dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size)) {
        Canvas(Modifier.size(size)) {
            // El lado del modulo se redondea hacia abajo: con decimales, los modulos se
            // solapan medio pixel y el codigo sale con el borde sucio.
            val quiet = 4
            val total = code.size + quiet * 2
            val cell = floor(minOf(this.size.width, this.size.height) / total)
            val side = cell * total
            val left = (this.size.width - side) / 2
            val top = (this.size.height - side) / 2
            drawRect(Color.White, topLeft = Offset(left, top), size = Size(side, side))
            for (y in 0 until code.size) {
                for (x in 0 until code.size) {
                    if (!code[x, y]) continue
                    drawRect(
                        Color.Black,
                        topLeft = Offset(left + (x + quiet) * cell, top + (y + quiet) * cell),
                        size = Size(cell, cell)
                    )
                }
            }
        }
    }
}

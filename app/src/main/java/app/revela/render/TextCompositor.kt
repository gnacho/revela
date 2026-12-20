package app.revela.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.graphics.withClip
import app.revela.core.Edit
import app.revela.core.FrameStyle
import app.revela.core.FrameWindow
import app.revela.core.TextFont
import kotlin.math.min

/**
 * Composicion de overlays sobre el marco terminado (tras FramePipeline):
 * texto (TextOverlay) y marco (Frame). Se aplica en preview y export en el MISMO
 * punto para que preview == export. Nada de android.graphics entra en core.
 */
object TextCompositor {

    /**
     * [window] es el trozo del lienzo que sobrevive al recorte. El marco y el texto se
     * componen DENTRO de el, no sobre el lienzo entero: un marco del 10% con un recorte
     * 1:1 salia en el fichero con 228 px de borde arriba, 229 abajo y nada a los lados,
     * porque lo de los lados se iba con el recorte (#130). Sin ventana, el lienzo entero,
     * que es lo que se hacia siempre.
     */
    fun apply(bitmap: Bitmap, edits: List<Edit>, window: FrameWindow? = null) {
        if (edits.none { it is Edit.TextOverlay || it is Edit.Frame }) return
        val win = window ?: FrameWindow.whole(bitmap.width, bitmap.height)
        val canvas = Canvas(bitmap)
        for (e in edits) {
            // Recortar ademas de trasladar: una firma colocada al borde del encuadre no
            // debe pintarse en la parte del lienzo que el recorte se va a llevar.
            canvas.withClip(
                win.left.toFloat(), win.top.toFloat(), win.right.toFloat(), win.bottom.toFloat()
            ) {
                translate(win.left.toFloat(), win.top.toFloat())
                when (e) {
                    is Edit.TextOverlay -> drawText(this, win.width, win.height, e)
                    is Edit.Frame -> drawFrame(this, win.width, win.height, e)
                    else -> {}
                }
            }
        }
    }

    /**
     * Tipografias del sistema: no se empaqueta ninguna fuente.
     *
     * Meter ocho ficheros .ttf en el APK por ocho estilos de letra habria costado mas
     * megas que toda la aplicacion. Android ya trae estas familias y el usuario las
     * reconoce porque son las de su telefono.
     */
    private fun typefaceFor(id: String): Typeface = when (id) {
        TextFont.SANS_LIGHT -> Typeface.create("sans-serif-light", Typeface.NORMAL)
        TextFont.SANS_BLACK -> Typeface.create("sans-serif-black", Typeface.BOLD)
        TextFont.CONDENSED -> Typeface.create("sans-serif-condensed", Typeface.BOLD)
        TextFont.SERIF -> Typeface.SERIF
        TextFont.SERIF_BOLD -> Typeface.create(Typeface.SERIF, Typeface.BOLD)
        TextFont.MONO -> Typeface.MONOSPACE
        TextFont.CURSIVE -> Typeface.create("cursive", Typeface.NORMAL)
        else -> Typeface.DEFAULT
    }

    private fun drawText(canvas: Canvas, w: Int, h: Int, e: Edit.TextOverlay) {
        if (e.content.isEmpty()) return
        val opacity = e.opacity.coerceIn(0f, 1f)
        if (opacity <= 0f) return
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = e.colorInt.toInt()
            textSize = (h * e.sizePct).coerceAtLeast(4f)
            textAlign = Paint.Align.CENTER
            typeface = typefaceFor(e.font)
            alpha = (android.graphics.Color.alpha(e.colorInt.toInt()) * opacity).toInt()
                .coerceIn(0, 255)
        }
        val fm = paint.fontMetrics
        // Colocado a mano manda sobre la gravedad; sin colocar se dibuja igual que antes
        // de #75, que es lo que mantiene identica cualquier pila ya guardada.
        val x = if (e.placed) e.posX * w else w / 2f
        val baseline = if (e.placed) {
            e.posY * h - (fm.ascent + fm.descent) / 2f
        } else {
            when (e.gravity) {
                "top" -> -fm.top + paint.textSize * 0.15f
                "bottom" -> h - fm.bottom - paint.textSize * 0.15f
                else -> h / 2f - (fm.ascent + fm.descent) / 2f
            }
        }
        val save = canvas.save()
        if (e.rotationDeg != 0f) {
            // El giro es alrededor del propio texto, no del centro de la foto: si no,
            // inclinar una firma de la esquina la mandaria fuera del encuadre.
            canvas.rotate(e.rotationDeg, x, baseline - paint.textSize * 0.35f)
        }
        if (e.inverted) {
            drawInverted(canvas, w, h, e, paint, x, baseline, opacity)
        } else {
            if (e.outlinePct > 0f) {
                val stroke = Paint(paint).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = paint.textSize * e.outlinePct
                    strokeJoin = Paint.Join.ROUND
                }
                canvas.drawText(e.content, x, baseline, stroke)
            }
            canvas.drawText(e.content, x, baseline, paint)
        }
        canvas.restoreToCount(save)
    }

    /**
     * Texto recortado: en vez de pintar las letras se pinta un velo del color elegido
     * y se BORRAN las letras de ese velo, asi que la foto se ve por dentro de ellas.
     *
     * Hace falta una capa aparte porque el borrado tiene que comerse solo el velo. Sin
     * capa, PorterDuff.CLEAR agujerearia la foto entera y las letras saldrian negras.
     */
    private fun drawInverted(
        canvas: Canvas,
        w: Int,
        h: Int,
        e: Edit.TextOverlay,
        paint: Paint,
        x: Float,
        baseline: Float,
        opacity: Float
    ) {
        val layer = canvas.saveLayer(0f, 0f, w.toFloat(), h.toFloat(), null)
        val veil = Paint().apply {
            color = e.colorInt.toInt()
            alpha = (255 * opacity).toInt().coerceIn(0, 255)
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), veil)
        val cut = Paint(paint).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
            alpha = 255
        }
        if (e.outlinePct > 0f) {
            canvas.drawText(e.content, x, baseline, Paint(cut).apply {
                style = Paint.Style.STROKE
                strokeWidth = paint.textSize * e.outlinePct
                strokeJoin = Paint.Join.ROUND
            })
        }
        canvas.drawText(e.content, x, baseline, cut)
        canvas.restoreToCount(layer)
    }

    private fun drawFrame(canvas: Canvas, boxW: Int, boxH: Int, e: Edit.Frame) {
        val w = boxW.toFloat()
        val h = boxH.toFloat()
        val t = (min(w, h) * e.widthPct).coerceAtLeast(1f)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = e.colorInt.toInt()
            style = Paint.Style.FILL
        }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = e.colorInt.toInt()
            style = Paint.Style.STROKE
            strokeWidth = t
        }
        when (e.style) {
            FrameStyle.INSET -> {
                canvas.drawRect(RectF(t / 2f, t / 2f, w - t / 2f, h - t / 2f), stroke)
                val thin = Paint(stroke).apply { strokeWidth = (t * 0.12f).coerceAtLeast(1f) }
                val d = t * 1.6f
                canvas.drawRect(RectF(d, d, w - d, h - d), thin)
            }
            FrameStyle.DOUBLE -> {
                val line = Paint(stroke).apply { strokeWidth = (t * 0.35f).coerceAtLeast(1f) }
                val outer = line.strokeWidth / 2f
                val inner = t - line.strokeWidth / 2f
                canvas.drawRect(RectF(outer, outer, w - outer, h - outer), line)
                canvas.drawRect(RectF(inner, inner, w - inner, h - inner), line)
            }
            FrameStyle.ROUNDED -> {
                val r = t * 2f
                canvas.drawRoundRect(RectF(t / 2f, t / 2f, w - t / 2f, h - t / 2f), r, r, stroke)
            }
            FrameStyle.CORNERS -> {
                // Solo las esquinas: marca el encuadre sin encerrar la foto.
                val len = min(w, h) * 0.12f
                val o = t / 2f
                val arm = Paint(stroke).apply { strokeCap = Paint.Cap.SQUARE }
                canvas.drawLine(o, o, o + len, o, arm)
                canvas.drawLine(o, o, o, o + len, arm)
                canvas.drawLine(w - o, o, w - o - len, o, arm)
                canvas.drawLine(w - o, o, w - o, o + len, arm)
                canvas.drawLine(o, h - o, o + len, h - o, arm)
                canvas.drawLine(o, h - o, o, h - o - len, arm)
                canvas.drawLine(w - o, h - o, w - o - len, h - o, arm)
                canvas.drawLine(w - o, h - o, w - o, h - o - len, arm)
            }
            FrameStyle.FILM -> drawFilm(canvas, w, h, t, fill)
            FrameStyle.POLAROID -> {
                // La banda de abajo mas ancha, que es donde se escribia la fecha. Se
                // acota al alto: multiplicar por tres un grosor ya grande se comia la
                // mitad de la foto.
                val pie = minOf(t * 3f, h * 0.22f)
                canvas.drawRect(0f, 0f, w, t, fill)
                canvas.drawRect(0f, 0f, t, h, fill)
                canvas.drawRect(w - t, 0f, w, h, fill)
                canvas.drawRect(0f, h - pie, w, h, fill)
            }
            FrameStyle.HAIRLINE -> {
                val thin = Paint(stroke).apply { strokeWidth = (t * 0.15f).coerceAtLeast(1f) }
                canvas.drawRect(RectF(t, t, w - t, h - t), thin)
            }
            // El de siempre: borde recto pegado al canto.
            else -> canvas.drawRect(RectF(t / 2f, t / 2f, w - t / 2f, h - t / 2f), stroke)
        }
    }

    /**
     * Pelicula de 35 mm: bandas anchas arriba y abajo con sus perforaciones.
     *
     * Las perforaciones se BORRAN de la banda, no se pintan de otro color: un agujero
     * de una pelicula deja pasar lo que hay detras, y aqui detras esta la foto.
     */
    private fun drawFilm(canvas: Canvas, w: Float, h: Float, t: Float, fill: Paint) {
        // La banda se acota al alto y las perforaciones al ancho: si las dos colgaran
        // solo del grosor, subirlo dejaba dos franjas enormes con un agujero cada una
        // en vez de una tira de pelicula.
        val band = minOf(t * 2.5f, h * 0.14f)
        val layer = canvas.saveLayer(0f, 0f, w, h, null)
        canvas.drawRect(0f, 0f, w, band, fill)
        canvas.drawRect(0f, h - band, w, h, fill)
        canvas.drawRect(0f, 0f, t, h, fill)
        canvas.drawRect(w - t, 0f, w, h, fill)
        val holeW = w / 16f
        val holeH = minOf(band * 0.45f, holeW * 0.8f)
        val gap = holeW * 0.6f
        val cut = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        }
        var x = gap
        while (x + holeW < w - gap) {
            val r = holeH * 0.25f
            canvas.drawRoundRect(
                RectF(x, (band - holeH) / 2f, x + holeW, (band + holeH) / 2f), r, r, cut
            )
            canvas.drawRoundRect(
                RectF(x, h - (band + holeH) / 2f, x + holeW, h - (band - holeH) / 2f), r, r, cut
            )
            x += holeW + gap
        }
        canvas.restoreToCount(layer)
    }
}

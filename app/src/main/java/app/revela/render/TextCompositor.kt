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
import app.revela.core.FrameGeometry
import app.revela.core.FrameShape
import app.revela.core.FrameStyle
import app.revela.core.FrameWindow
import app.revela.core.OverlayOrder
import app.revela.core.OverlayPainter
import app.revela.core.TextFont
import kotlin.math.min

/**
 * Composicion de overlays sobre el marco terminado (tras FramePipeline):
 * texto (TextOverlay) y marco (Frame). Se aplica en preview y export en el MISMO
 * punto para que preview == export. Nada de android.graphics entra en core.
 * Los que van en su sitio de la pila (#420) los pinta el pase de marco con [painter].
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
        // Solo los de encima de todo: los que van en su sitio de la pila ya los ha pintado
        // el pase de marco con [painter] (#420).
        draw(bitmap, OverlayOrder.onTop(edits), window)
    }

    /**
     * El pintor que recibe el pase de marco para el texto y el marco que van en su sitio
     * de la pila (#420). Dibuja con el MISMO codigo que [apply], asi que una capa en su sitio
     * que quede la ultima de la pila sale igual que encima de todo.
     */
    val painter = OverlayPainter { pixels, w, h, edit, window ->
        val bmp = mutableBitmap(pixels, w, h)
        draw(bmp, listOf(edit), window)
        bmp.getPixels(pixels, 0, w, 0, 0, w, h)
        bmp.recycle()
    }

    private fun draw(bitmap: Bitmap, edits: List<Edit>, window: FrameWindow?) {
        if (edits.none { OverlayOrder.isOverlay(it) }) return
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
        val color = e.colorInt.toInt()
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.FILL
        }
        val shapes = FrameGeometry.shapes(e.style, e.variation, w, h, t)
        // La pelicula perfora su banda: el borrado solo puede comerse el velo de la capa,
        // no la foto, asi que sus agujeros van sobre una capa aparte.
        val film = e.style == FrameStyle.FILM
        val layer = if (film) canvas.saveLayer(0f, 0f, w, h, null) else 0
        for (s in shapes) {
            when (s) {
                is FrameShape.RectStroke ->
                    canvas.drawRect(RectF(s.l, s.t, s.r, s.b), strokePaint(color, s.width))

                is FrameShape.RectFill ->
                    canvas.drawRect(RectF(s.l, s.t, s.r, s.b), fill)

                is FrameShape.RoundRectStroke ->
                    canvas.drawRoundRect(RectF(s.l, s.t, s.r, s.b), s.rx, s.ry, strokePaint(color, s.width))

                is FrameShape.RoundRectClear -> {
                    val cut = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
                    }
                    canvas.drawRoundRect(RectF(s.l, s.t, s.r, s.b), s.rx, s.ry, cut)
                }

                is FrameShape.Line -> {
                    val arm = strokePaint(color, s.width).apply { strokeCap = Paint.Cap.SQUARE }
                    canvas.drawLine(s.x0, s.y0, s.x1, s.y1, arm)
                }
            }
        }
        if (film) canvas.restoreToCount(layer)
    }

    private fun strokePaint(color: Int, width: Float): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.STROKE
        strokeWidth = width
    }
}

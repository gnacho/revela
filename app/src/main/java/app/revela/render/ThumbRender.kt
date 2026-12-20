package app.revela.render

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import app.revela.core.Edit
import app.revela.core.EditStack
import app.revela.core.FrameMath
import app.revela.core.FramePipeline
import app.revela.core.Look
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Miniaturas del carrusel de estilos: la foto actual con cada look aplicado encima de la pila. */
object ThumbRender {

    fun looks(
        base: BaseImage,
        stack: EditStack,
        edits: List<Edit>,
        quarterTurns: Int,
        maxSide: Int = 220
    ): Map<String, ImageBitmap> {
        val baseImg = preparedBase(base, quarterTurns, maxSide)
        val out = mutableMapOf<String, ImageBitmap>()
        for (look in Look.entries) {
            val withoutLooks = edits.filterNot { it is Edit.Look }
            val e = if (look.id == "none") withoutLooks else withoutLooks + Edit.Look(look.id)
            out[look.id] = renderEdits(baseImg, stack, e)
        }
        return out
    }

    /** Miniatura de la foto con una lista de edits arbitraria (estilos personalizados). */
    fun forEdits(
        base: BaseImage,
        stack: EditStack,
        edits: List<Edit>,
        /** Capas ocultas. Sin default: la tarjeta de la biblioteca tiene que ensenar lo mismo que el editor. */
        hidden: Set<String>,
        /**
         * La segunda foto de la doble exposicion, si la capa la tiene cargada. Sin default
         * por lo mismo que [hidden]: una tarjeta sin la mezcla no es esta foto (#126).
         */
        overlay: BaseImage?,
        quarterTurns: Int,
        maxSide: Int = 220
    ): ImageBitmap = renderEdits(
        preparedBase(base, quarterTurns, maxSide),
        app.revela.core.LayerList.visibleStack(stack, hidden),
        app.revela.core.LayerList.visibleEdits(edits, hidden),
        overlay
    )

    private data class Prepared(val px: IntArray, val w: Int, val h: Int)

    private fun preparedBase(base: BaseImage, quarterTurns: Int, maxSide: Int): Prepared {
        val scale = min(1f, maxSide.toFloat() / maxOf(base.width, base.height))
        val tw = max(1, (base.width * scale).roundToInt())
        val th = max(1, (base.height * scale).roundToInt())
        val src = Bitmap.createScaledBitmap(base.toBitmap(), tw, th, true)
        var px = IntArray(tw * th)
        src.getPixels(px, 0, tw, 0, 0, tw, th)
        var w = tw
        var h = th
        if (((quarterTurns % 4) + 4) % 4 != 0) {
            val r = FrameMath.rotateQuarter(px, tw, th, quarterTurns)
            px = r.first
            w = r.second
            h = r.third
        }
        return Prepared(px, w, h)
    }

    private fun renderEdits(
        prep: Prepared,
        stack: EditStack,
        edits: List<Edit>,
        overlay: BaseImage? = null
    ): ImageBitmap {
        val copy = prep.px.copyOf()
        FramePipeline.apply(
            copy, prep.w, prep.h, stack, edits,
            overlay = overlay?.let { app.revela.core.OverlayFrame(it.pixels, it.width, it.height) }
        )
        return Bitmap.createBitmap(copy, prep.w, prep.h, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
}

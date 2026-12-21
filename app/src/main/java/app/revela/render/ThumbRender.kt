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

    /**
     * Lado mayor de una miniatura del carrusel. Tambien lo necesita quien le prepara la
     * segunda foto de la doble exposicion, para no decodificarla mas grande que el sitio
     * donde se va a mezclar (#198).
     */
    const val MAX_SIDE = 220

    fun looks(
        base: BaseImage,
        stack: EditStack,
        edits: List<Edit>,
        /**
         * La segunda foto de la doble exposicion de la pila, si la capa la tiene cargada.
         * Sin default a proposito, por lo mismo que en [forEdits]: la tira es la foto de
         * AHORA con cada look encima, y sin la mezcla no es esta foto (#200). La primera
         * miniatura es "None", que literalmente quiere decir "lo que ya tienes": pintarla
         * sin la segunda foto la aleja 28,6 puntos de brillo de lo que hay en pantalla.
         */
        overlay: BaseImage?,
        quarterTurns: Int,
        maxSide: Int = MAX_SIDE
    ): Map<String, ImageBitmap> {
        // Una sola busqueda de cara para las dieciocho miniaturas: el look de Retrato lleva
        // capa de Retrato, asi que al carrusel le hace falta siempre (#172). Medido en el
        // emulador sobre una miniatura de 219x146: 8 ms, y la cara sale a 0,003 de la que da
        // la foto entera, que en una miniatura de 220 px es menos de un pixel.
        val baseImg = preparedBase(base, quarterTurns, maxSide, buscarCara = true)
        val out = mutableMapOf<String, ImageBitmap>()
        for (look in Look.entries) {
            val withoutLooks = edits.filterNot { it is Edit.Look }
            val e = if (look.id == "none") withoutLooks else withoutLooks + Edit.Look(look.id)
            out[look.id] = renderEdits(baseImg, stack, e, overlay)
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
        maxSide: Int = MAX_SIDE
    ): ImageBitmap {
        val visibles = app.revela.core.LayerList.visibleEdits(edits, hidden)
        return renderEdits(
            // La tarjeta de la biblioteca ensena la foto de OTRA sesion, asi que la cara la
            // busca ella: nadie se la puede pasar. Solo cuando la pila lleva un look con
            // capa de Retrato, que es lo unico que la necesita (#172).
            preparedBase(base, quarterTurns, maxSide, app.revela.core.LookExpansion.needsFace(visibles)),
            app.revela.core.LayerList.visibleStack(stack, hidden),
            visibles,
            overlay
        )
    }

    private data class Prepared(
        val px: IntArray,
        val w: Int,
        val h: Int,
        val face: app.revela.core.PortraitMath.Face?,
        /** Cuartos de vuelta horneados, que es lo que le falta saber a las caras (#176). */
        val turns: Int
    )

    private fun preparedBase(
        base: BaseImage,
        quarterTurns: Int,
        maxSide: Int,
        buscarCara: Boolean
    ): Prepared {
        val scale = min(1f, maxSide.toFloat() / maxOf(base.width, base.height))
        val tw = max(1, (base.width * scale).roundToInt())
        val th = max(1, (base.height * scale).roundToInt())
        val src = Bitmap.createScaledBitmap(base.toBitmap(), tw, th, true)
        // La cara se busca en la base SIN girar, que es la misma convencion que usa la
        // previa: asi la miniatura y el editor cuentan lo mismo. Los cuartos de vuelta se
        // hornean despues y viajan con la cara, para que el pase sepa recolocarla (#176).
        val face = if (buscarCara) FaceFinder.find(src) else null
        var px = IntArray(tw * th)
        src.getPixels(px, 0, tw, 0, 0, tw, th)
        var w = tw
        var h = th
        val turns = ((quarterTurns % 4) + 4) % 4
        if (turns != 0) {
            val r = FrameMath.rotateQuarter(px, tw, th, quarterTurns)
            px = r.first
            w = r.second
            h = r.third
        }
        return Prepared(px, w, h, face, turns)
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
            overlay = overlay?.let { app.revela.core.OverlayFrame(it.pixels, it.width, it.height) },
            face = prep.face,
            // La cara se busca sobre la miniatura SIN girar, unas lineas antes del giro
            // (#176).
            quarterTurns = prep.turns
        )
        return Bitmap.createBitmap(copy, prep.w, prep.h, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
}

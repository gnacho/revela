package app.revela.render

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import app.revela.core.Edit
import app.revela.core.EditStack
import app.revela.core.FrameMath
import app.revela.core.FramePipeline
import app.revela.core.Look
import app.revela.core.Tool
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
        /**
         * Las segundas fotos de la doble exposicion de la pila, por uri de capa (#416).
         * Sin default a proposito, por lo mismo que en [forEdits]: la tira es la foto de
         * AHORA con cada look encima, y sin las mezclas no es esta foto (#200). La primera
         * miniatura es "None", que literalmente quiere decir "lo que ya tienes": pintarla
         * sin las segundas fotos la aleja 28,6 puntos de brillo de lo que hay en pantalla.
         */
        overlays: Map<String, BaseImage>,
        /**
         * El encuadre entero, no solo los cuartos de vuelta: el enderezado y el recorte
         * cambian lo que se ve tanto como ellos (#202).
         */
        geometry: app.revela.core.GeometryModel,
        maxSide: Int = MAX_SIDE
    ): Map<String, ImageBitmap> {
        // Una sola busqueda de cara para las dieciocho miniaturas: el look de Retrato lleva
        // capa de Retrato, asi que al carrusel le hace falta siempre (#172). Medido en el
        // emulador sobre una miniatura de 219x146: 8 ms, y la cara sale a 0,003 de la que da
        // la foto entera, que en una miniatura de 220 px es menos de un pixel.
        val baseImg = preparedBase(base, geometry, maxSide, buscarCara = true)
        val out = mutableMapOf<String, ImageBitmap>()
        for (look in Look.entries) {
            // Copia sin paso: quitar el look que haya y poner este es lo que hace la tira, con
            // las mascaras de las demas capas alineadas a sus ids (#409).
            val s = EditStack(stack.edits, stack.layerMasks, stack.layerIds)
            s.removeTool(Tool.LOOK)
            if (look.id != "none") s.apply(Edit.Look(look.id))
            out[look.id] = renderEdits(baseImg, s, overlays, geometry)
        }
        return out
    }

    /** Miniatura de la foto con una lista de edits arbitraria (estilos personalizados). */
    fun forEdits(
        base: BaseImage,
        stack: EditStack,
        /** Capas ocultas (por id de capa). Sin default: la tarjeta de la biblioteca tiene que ensenar lo mismo que el editor. */
        hidden: Set<String>,
        /**
         * Las segundas fotos de la doble exposicion, por uri de capa. Sin default por lo
         * mismo que [hidden]: una tarjeta sin las mezclas no es esta foto (#126).
         */
        overlays: Map<String, BaseImage>,
        /** El encuadre entero, por lo mismo que en [looks] (#202). */
        geometry: app.revela.core.GeometryModel,
        maxSide: Int = MAX_SIDE
    ): ImageBitmap {
        val visible = app.revela.core.LayerList.visibleStack(stack, hidden)
        return renderEdits(
            // La tarjeta de la biblioteca ensena la foto de OTRA sesion, asi que la cara la
            // busca ella: nadie se la puede pasar. Solo cuando la pila lleva un look con
            // capa de Retrato, que es lo unico que la necesita (#172).
            preparedBase(base, geometry, maxSide, app.revela.core.LookExpansion.needsFace(visible.edits)),
            visible,
            overlays,
            geometry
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
        geometry: app.revela.core.GeometryModel,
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
        val turns = ((geometry.quarterTurns % 4) + 4) % 4
        if (turns != 0) {
            val r = FrameMath.rotateQuarter(px, tw, th, geometry.quarterTurns)
            px = r.first
            w = r.second
            h = r.third
        }
        // El espejo va aqui, FUERA del if: una foto sin girar tambien se voltea, y el orden
        // es el mismo que en la previa y en la exportacion (giro, espejo, enderezado) (#302).
        if (geometry.mirrorX) FrameMath.mirrorHorizontalInPlace(px, w, h)
        // El enderezado se hornea aqui, con el recorte al rectangulo inscrito, igual que en
        // la previa y en la exportacion (#139, #140, #202). Sin esto una foto enderezada 45
        // grados salia recta en la miniatura, y ademas la vineta, el marco y el texto corrian
        // sobre un lienzo distinto del que ve el editor.
        if (geometry.straightenDeg != 0f) {
            val up = mutableBitmap(px, w, h)
            val baked = StraightenBake.apply(up, geometry.straightenDeg)
            if (baked != up) up.recycle()
            px = IntArray(baked.width * baked.height)
            baked.getPixels(px, 0, baked.width, 0, 0, baked.width, baked.height)
            w = baked.width
            h = baked.height
            baked.recycle()
        }
        return Prepared(px, w, h, face, turns)
    }

    private fun renderEdits(
        prep: Prepared,
        stack: EditStack,
        overlays: Map<String, BaseImage>,
        geometry: app.revela.core.GeometryModel
    ): ImageBitmap {
        val copy = prep.px.copyOf()
        val (gFrame, gW, gH) = FramePipeline.apply(
            copy, prep.w, prep.h, stack, stack.edits,
            overlays = overlays.mapValues { (_, img) -> app.revela.core.OverlayFrame(img.pixels, img.width, img.height) },
            // El trozo que sobrevive al recorte, que es contra lo que se miden la vineta, el
            // marco y el texto (#137, #202). El lienzo ya viene girado y enderezado, asi que
            // la ventana es solo el recorte, igual que en la exportacion.
            window = app.revela.core.FrameWindow.of(geometry, prep.w, prep.h),
            face = prep.face,
            // La cara se busca sobre la miniatura SIN girar, unas lineas antes del giro
            // (#176) y del enderezado (#179).
            quarterTurns = prep.turns, mirror = geometry.mirrorX,
            straightenDeg = geometry.straightenDeg,
            geometry = geometry,
            overlayPainter = TextCompositor.painter
        )
        // El otro pase que corren la previa y la exportacion y aqui faltaba (#203): el del
        // texto, que pinta tambien el marco. Sin el una foto con texto salia sin texto en la
        // tira, en la tarjeta de la biblioteca y en la miniatura de un estilo que lo lleve.
        // El lienzo sale del pase de marco porque Expand lo puede agrandar (#275).
        val bmp = mutableBitmap(gFrame, gW, gH)
        TextCompositor.apply(bmp, stack.edits, app.revela.core.FrameWindow.of(geometry, gW, gH))
        // El MISMO rectangulo que acaban de usar la vineta, el marco y el texto, por lo
        // mismo que en la exportacion: calcularlo aparte dejaria el borde del marco medio
        // pixel fuera.
        val win = app.revela.core.FrameWindow.of(geometry, bmp.width, bmp.height)
        val cropped = Bitmap.createBitmap(bmp, win.left, win.top, win.width, win.height)
        if (cropped != bmp) bmp.recycle()
        return cropped.asImageBitmap()
    }
}

package app.revela.core

/**
 * Arrastrar un texto que se pinta en su sitio de la pila (#420, #464).
 *
 * El dedo habla del encuadre final, pero un texto posicional se pinta sobre el lienzo que
 * hay en SU punto de la pila. Si detras vienen capas que cambian donde esta cada cosa
 * (Ampliar, Perspectiva, Pose de la cabeza), los dos lienzos no coinciden: con un Ampliar
 * detras, el texto corria mas que el dedo, y con una Perspectiva ademas se torcia.
 *
 * La cuenta es la misma que la de [SourcePoint], pero solo con las capas de DETRAS del
 * texto: se lleva el punto del encuadre final al lienzo de la capa deshaciendo cada paso, de
 * la ultima capa hacia atras. Los warps ya estan escritos de destino a origen, asi que no
 * hay que invertir nada. Sin capas geometricas detras, la cuenta es la identidad y el
 * arrastre queda exactamente como antes.
 *
 * Las posiciones son fracciones de la VENTANA del recorte, que es como las guarda el texto:
 * [FrameWindow.of] aplica las mismas fracciones del recorte al lienzo de cada punto.
 */
object OverlayDrag {

    /** Recorte en fracciones del lienzo, como [GeometryModel]. */
    data class Crop(val left: Float = 0f, val top: Float = 0f, val width: Float = 1f, val height: Float = 1f)

    /**
     * Del encuadre final al lienzo de la capa. [after] son las capas de detras del texto, en
     * orden; [layerW] x [layerH], lo que mide el lienzo en el punto de la capa.
     */
    class Mapper internal constructor(
        private val crop: Crop,
        private val layerW: Float,
        private val layerH: Float,
        private val pasos: List<Paso>,
        private val finalW: Float,
        private val finalH: Float
    ) {
        /** ([fx], [fy]), fracciones de la ventana final, en fracciones de la ventana de la capa. */
        fun toLayer(fx: Float, fy: Float): Pair<Float, Float> {
            if (pasos.isEmpty()) return Pair(fx, fy)
            var px = (crop.left + fx * crop.width) * finalW
            var py = (crop.top + fy * crop.height) * finalH
            for (p in pasos.asReversed()) {
                when (p) {
                    is Paso.Metido -> {
                        px -= p.left
                        py -= p.top
                    }
                    is Paso.Torcido -> {
                        val u = px / p.w
                        val v = py / p.h
                        val s = when (val e = p.edit) {
                            is Edit.Perspective -> PerspectiveMath.sourceOf(e.corners, u, v).let { Pair(it[0], it[1]) }
                            is Edit.HeadPose -> HeadPoseMath.sourceOf(p.w.toInt(), p.h.toInt(), e, u, v)
                            else -> Pair(u, v)
                        }
                        px = s.first * p.w
                        py = s.second * p.h
                    }
                }
            }
            return Pair(
                (px / layerW - crop.left) / crop.width,
                (py / layerH - crop.top) / crop.height
            )
        }

        /**
         * Posicion nueva del texto tras mover el dedo de [from] a [to], en fracciones de la
         * ventana final: se suma lo que se ha movido EN LA CAPA, y se deja dentro del marco
         * con [margin], igual que [OverlayGesture.movedInFrame].
         */
        fun moved(
            current: Pair<Float, Float>,
            from: Pair<Float, Float>,
            to: Pair<Float, Float>,
            margin: Float
        ): Pair<Float, Float> {
            val a = toLayer(from.first, from.second)
            val b = toLayer(to.first, to.second)
            return Pair(
                (current.first + b.first - a.first).coerceIn(margin, 1f - margin),
                (current.second + b.second - a.second).coerceIn(margin, 1f - margin)
            )
        }
    }

    internal sealed interface Paso {
        class Metido(val left: Float, val top: Float) : Paso
        class Torcido(val w: Float, val h: Float, val edit: Edit) : Paso
    }

    /**
     * El camino de vuelta para un texto cuyo lienzo mide [layerW] x [layerH] y que tiene
     * detras las capas [after]. Las capas que no mueven pixeles se ignoran.
     */
    fun mapper(after: List<Edit>, layerW: Int, layerH: Int, crop: Crop = Crop()): Mapper {
        val pasos = ArrayList<Paso>()
        var w = layerW.toFloat().coerceAtLeast(1f)
        var h = layerH.toFloat().coerceAtLeast(1f)
        for (e in after) {
            if (e is Edit.Expand) {
                if (e.edges.isEmpty()) continue
                // Misma cuenta que [SourcePoint.mapper] y que el pase (#275).
                val (nw, nh) = ExpandMath.outputSize(w.toInt(), h.toInt(), e.edges)
                val ec = e.edges.clamped()
                val left = (nw - w) * ec.left / (ec.left + ec.right).coerceAtLeast(1e-6f)
                val top = (nh - h) * ec.top / (ec.top + ec.bottom).coerceAtLeast(1e-6f)
                pasos.add(Paso.Metido(left, top))
                w = nw.toFloat()
                h = nh.toFloat()
            } else if (e is Edit.Perspective && !e.corners.isIdentity() || e is Edit.HeadPose) {
                pasos.add(Paso.Torcido(w, h, e))
            }
        }
        return Mapper(crop, layerW.toFloat().coerceAtLeast(1f), layerH.toFloat().coerceAtLeast(1f), pasos, w, h)
    }
}

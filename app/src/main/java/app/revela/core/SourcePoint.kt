package app.revela.core

import kotlin.math.cos
import kotlin.math.sin

/**
 * De vuelta del lienzo que se ve a la foto tal como se cargo (#285).
 *
 * El dedo habla del lienzo que hay en pantalla, que llega con los cuartos de vuelta y el
 * enderezado ya horneados y con el relleno de Expand ya metido. Hay una herramienta que
 * necesita el camino de vuelta: el cuentagotas del balance de blancos lee el color REAL de
 * un punto, y el unico sitio donde ese color esta sin tocar es la foto de partida.
 *
 * Sin esto el cuentagotas indexaba la foto de partida con fracciones del lienzo girado. En
 * una foto de 1200x800 en cuatro cuadrantes planos, girada un cuarto a la derecha, tocar el
 * cuadrante calido daba la respuesta del frio a la decima: Temperature +0.8 en vez de -0.7.
 *
 * Es la inversa de [PortraitMath.Face.turned], [PortraitMath.Face.straightened] y
 * [PortraitMath.Face.expanded], deshechas en el orden contrario al que se aplican, y hay un
 * test que lo comprueba haciendo el viaje de ida con ellas y el de vuelta con esta.
 *
 * Desde #288 tambien deshace los dos warps que mueven pixeles sin cambiar el tamaño del
 * lienzo, [Edit.Perspective] y [Edit.HeadPose]. Esos dos no hay que invertirlos: los pases
 * ya estan escritos de destino a origen, porque es como muestrean, asi que basta con
 * preguntarles de donde sale UN punto en vez de todos.
 */
object SourcePoint {

    /**
     * Lo que le pasa al lienzo por debajo del punto, en el orden en que se aplica. Solo las
     * capas que mueven donde esta cada cosa: las demas cambian el color, que es justo lo
     * que el cuentagotas NO quiere leer.
     */
    internal sealed interface Paso {
        /** Expand: el lienzo de antes queda en ([left], [top]) dentro de uno mayor. */
        class Metido(
            val left: Float,
            val top: Float,
            val antesW: Float,
            val antesH: Float
        ) : Paso

        /**
         * Un warp de los que no cambian el tamaño del lienzo ([Edit.Perspective],
         * [Edit.HeadPose]): no hay margenes que descontar, se le pregunta de donde sale el
         * punto sobre el lienzo de [w] x [h] que tenia debajo (#288).
         */
        class Torcido(val w: Float, val h: Float, val edit: Edit) : Paso
    }

    /**
     * El camino de vuelta ya resuelto, listo para preguntarle por muchos puntos (#290).
     *
     * La cadena de la pila se recorre UNA vez, al construirlo, y despues cada punto solo
     * paga las cuentas que le tocan. Lo pide el AUTO de un toque, que mide el encuadre
     * entero: con [of] rehaciendo la cadena en cada muestra serian decenas de miles de
     * recorridos de la pila para una sola pulsacion.
     *
     * [canvasW] x [canvasH] es lo que mide el lienzo que se ve, que es contra lo que hay
     * que medir la ventana del recorte.
     */
    class Mapper internal constructor(
        private val t: Int,
        private val giradoW: Float,
        private val giradoH: Float,
        private val rectoW: Float,
        private val rectoH: Float,
        private val straightenDeg: Float,
        private val mirror: Boolean,
        private val pasos: List<Paso>,
        val canvasW: Int,
        val canvasH: Int
    ) {
        /**
         * Donde cae ([nx], [ny]), fracciones del lienzo que se ve, dentro de la foto, en
         * fracciones tambien. Nulo donde no hay foto debajo.
         */
        fun of(nx: Float, ny: Float): Pair<Float, Float>? {
            var px = nx * canvasW
            var py = ny * canvasH

            // 1. Deshacer la pila, de la ultima capa a la primera.
            for (p in pasos.asReversed()) {
                when (p) {
                    // Sacar el relleno de Expand. Fuera del lienzo de antes es relleno: ahi
                    // no hay foto que leer.
                    is Paso.Metido -> {
                        px -= p.left
                        py -= p.top
                        if (px < 0f || py < 0f || px > p.antesW || py > p.antesH) return null
                    }

                    // Los warps no se invierten: ya estan escritos de destino a origen, que
                    // es como muestrean. Solo hay que pedirselo de un punto (#288).
                    is Paso.Torcido -> {
                        val u = px / p.w
                        val v = py / p.h
                        val s = when (val e = p.edit) {
                            is Edit.Perspective -> {
                                val r = PerspectiveMath.sourceOf(e.corners, u, v)
                                // Donde la foto ya no llega, el pase pinta el relleno
                                // elegido. Si es un color plano, ahi no hay foto; si es el
                                // borde replicado, lo que se ve ES un pixel de la foto, el
                                // del borde, y el clamp de mas abajo lo deja justo en el.
                                if (ExpandFill.flatColor(e.fill) != null &&
                                    (r[0] < 0f || r[0] > 1f || r[1] < 0f || r[1] > 1f)
                                ) {
                                    return null
                                }
                                Pair(r[0], r[1])
                            }

                            is Edit.HeadPose ->
                                HeadPoseMath.sourceOf(p.w.toInt(), p.h.toInt(), e, u, v)

                            else -> Pair(u, v)
                        }
                        px = s.first.coerceIn(0f, 1f) * p.w
                        py = s.second.coerceIn(0f, 1f) * p.h
                    }
                }
            }

            // 2. Deshacer el enderezado: el punto esta en el inscrito y vuelve al lienzo
            //    recto.
            //
            //    Mismo giro que hornea `StraightenBake`, del reves. No lleva factor de
            //    escala porque los dos lienzos ya lo traen: la ida mide el punto en pixeles
            //    del RECTO, lo gira y lo divide entre el RECORTADO, que es menor; la vuelta
            //    hace lo mismo al reves. Ese es el `canvasW * k` de
            //    [PortraitMath.Face.straightened], que es exactamente el lado del recto.
            if (straightenDeg != 0f && rectoW > 0f && rectoH > 0f) {
                val rad = Math.toRadians(straightenDeg.toDouble()).toFloat()
                val c = cos(rad)
                val s = sin(rad)
                val rx = px - rectoW / 2f
                val ry = py - rectoH / 2f
                px = (rx * c + ry * s) + giradoW / 2f
                py = (-rx * s + ry * c) + giradoH / 2f
            }

            // 3. Deshacer el espejo, que en la ida va entre el giro y el enderezado: aqui
            //    toca justo al reves, ya deshecho el enderezado y antes de desgirar. Se
            //    deshace solo, porque reflejar dos veces es no hacer nada (#302).
            val fx0 = (px / giradoW).coerceIn(0f, 1f)
            val fy = (py / giradoH).coerceIn(0f, 1f)
            val fx = if (mirror) 1f - fx0 else fx0

            // 4. Desgirar, que es girar lo que falta para la vuelta entera.
            return PointTurn.fraction(fx, fy, (4 - t) % 4)
        }
    }

    /**
     * El camino de vuelta de una foto de [srcW] x [srcH] bajo esta geometria y esta pila.
     *
     * [edits] es la pila del usuario tal cual, en orden: de ella salen las capas que mueven
     * pixeles de sitio y se ignora el resto. Nulo si la foto no mide nada o si el
     * enderezado no deja rectangulo inscrito.
     */
    fun mapper(
        quarterTurns: Int,
        straightenDeg: Float,
        edits: List<Edit>,
        srcW: Int,
        srcH: Int,
        mirror: Boolean = false
    ): Mapper? {
        if (srcW <= 0 || srcH <= 0) return null
        val t = ((quarterTurns % 4) + 4) % 4

        // Ida, solo para saber que medía el lienzo en cada paso: los cuartos de vuelta
        // intercambian los lados, el enderezado recorta al inscrito y cada Expand mete el
        // lienzo dentro de uno mayor.
        val giradoW = if (t % 2 == 1) srcH.toFloat() else srcW.toFloat()
        val giradoH = if (t % 2 == 1) srcW.toFloat() else srcH.toFloat()

        var rectoW = giradoW
        var rectoH = giradoH
        if (straightenDeg != 0f) {
            val rad = Math.toRadians(straightenDeg.toDouble()).toFloat()
            val (iw, ih) = GeometryMath.largestInscribed(giradoW, giradoH, rad, giradoW / giradoH)
            if (iw <= 0f || ih <= 0f) return null
            rectoW = iw
            rectoH = ih
        }

        // La pila, recorrida hacia delante solo para apuntar que medía el lienzo debajo de
        // cada capa. De Expand ademas donde quedo el lienzo de antes dentro del de despues,
        // con la misma cuenta que el pase (#275): el margen se reparte entre los dos lados
        // en proporcion a lo que pide cada uno.
        val pasos = ArrayList<Paso>()
        var w = rectoW
        var h = rectoH
        for (e in edits) {
            if (e is Edit.Expand) {
                if (e.edges.isEmpty()) continue
                val (nw, nh) = ExpandMath.outputSize(w.toInt(), h.toInt(), e.edges)
                val ec = e.edges.clamped()
                val left = (nw - w) * ec.left / (ec.left + ec.right).coerceAtLeast(1e-6f)
                val top = (nh - h) * ec.top / (ec.top + ec.bottom).coerceAtLeast(1e-6f)
                pasos.add(Paso.Metido(left, top, w, h))
                w = nw.toFloat()
                h = nh.toFloat()
            } else if (e is Edit.Perspective || e is Edit.HeadPose) {
                pasos.add(Paso.Torcido(w, h, e))
            }
        }

        return Mapper(
            t, giradoW, giradoH, rectoW, rectoH, straightenDeg, mirror, pasos, w.toInt(), h.toInt()
        )
    }

    /**
     * Donde cae ([nx], [ny]), fracciones del lienzo que se ve, dentro de una foto de
     * [srcW] x [srcH], tambien en fracciones. Atajo para quien pregunta por un solo punto,
     * como el cuentagotas del balance de blancos.
     */
    fun of(
        nx: Float,
        ny: Float,
        quarterTurns: Int,
        straightenDeg: Float,
        edits: List<Edit>,
        srcW: Int,
        srcH: Int,
        mirror: Boolean = false
    ): Pair<Float, Float>? =
        mapper(quarterTurns, straightenDeg, edits, srcW, srcH, mirror)?.of(nx, ny)
}

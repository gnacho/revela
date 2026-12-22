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
 */
object SourcePoint {

    /**
     * Donde cae ([nx], [ny]), fracciones del lienzo que se ve, dentro de una foto de
     * [srcW] x [srcH], tambien en fracciones.
     *
     * [expands] son las aristas de las capas Expand de la pila, en el orden en que se
     * aplican. Nulo si el punto cae en el relleno que metio Expand, que no es parte de la
     * foto y no tiene color propio que leer.
     */
    fun of(
        nx: Float,
        ny: Float,
        quarterTurns: Int,
        straightenDeg: Float,
        expands: List<ExpandEdges>,
        srcW: Int,
        srcH: Int
    ): Pair<Float, Float>? {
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

        // Cada Expand, con donde quedo el lienzo de antes dentro del de despues. Misma
        // cuenta que el pase (#275): el margen se reparte entre los dos lados en proporcion
        // a lo que pide cada uno.
        data class Paso(val left: Float, val top: Float, val antesW: Float, val antesH: Float)

        val pasos = ArrayList<Paso>()
        var w = rectoW
        var h = rectoH
        for (e in expands) {
            if (e.isEmpty()) continue
            val (nw, nh) = ExpandMath.outputSize(w.toInt(), h.toInt(), e)
            val ec = e.clamped()
            val left = (nw - w) * ec.left / (ec.left + ec.right).coerceAtLeast(1e-6f)
            val top = (nh - h) * ec.top / (ec.top + ec.bottom).coerceAtLeast(1e-6f)
            pasos.add(Paso(left, top, w, h))
            w = nw.toFloat()
            h = nh.toFloat()
        }

        // Vuelta. En pixeles del lienzo que se ve.
        var px = nx * w
        var py = ny * h

        // 1. Sacar el relleno de Expand, del ultimo al primero. Fuera del lienzo de antes es
        //    relleno: ahi no hay foto que leer.
        for (p in pasos.asReversed()) {
            px -= p.left
            py -= p.top
            if (px < 0f || py < 0f || px > p.antesW || py > p.antesH) return null
        }

        // 2. Deshacer el enderezado: el punto esta en el inscrito y vuelve al lienzo recto.
        //
        //    Mismo giro que hornea `StraightenBake`, del reves. No lleva factor de escala
        //    porque los dos lienzos ya lo traen: la ida mide el punto en pixeles del RECTO,
        //    lo gira y lo divide entre el RECORTADO, que es menor; la vuelta hace lo mismo
        //    al reves. Ese es el `canvasW * k` de [PortraitMath.Face.straightened], que es
        //    exactamente el lado del lienzo recto.
        if (straightenDeg != 0f && rectoW > 0f && rectoH > 0f) {
            val rad = Math.toRadians(straightenDeg.toDouble()).toFloat()
            val c = cos(rad)
            val s = sin(rad)
            val rx = px - rectoW / 2f
            val ry = py - rectoH / 2f
            px = (rx * c + ry * s) + giradoW / 2f
            py = (-rx * s + ry * c) + giradoH / 2f
        }

        // 3. Desgirar, que es girar lo que falta para la vuelta entera.
        val fx = (px / giradoW).coerceIn(0f, 1f)
        val fy = (py / giradoH).coerceIn(0f, 1f)
        return PointTurn.fraction(fx, fy, (4 - t) % 4)
    }
}

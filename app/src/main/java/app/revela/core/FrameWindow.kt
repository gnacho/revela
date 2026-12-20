package app.revela.core

import kotlin.math.roundToInt

/**
 * Los dos rectangulos que un pase necesita para saber donde esta (#130, #137).
 *
 * - la VENTANA ([left], [top], [width], [height]): el trozo que va a sobrevivir al recorte,
 *   o sea el encuadre que acaba viendo quien mira la foto.
 * - el LIENZO LOGICO ([canvasLeft], [canvasTop], [canvasWidth], [canvasHeight]): el marco de
 *   referencia de las coordenadas que guardan los edits, el centro de la vineta entre ellas.
 *   Son fracciones del lienzo completo, sin recortar, asi que hay que saber donde cae ese
 *   lienzo dentro del que se esta pintando ahora.
 *
 * Los dos, en pixeles del lienzo sobre el que corren los pases.
 *
 * Existe porque el orden de operaciones estaba deducido en dos sitios, la vista previa y la
 * exportacion, y los dos habian derivado. Los pases con un TAMANO o un CENTRO propios (la
 * vineta, el marco, el texto) se dimensionaban contra el lienzo entero, asi que:
 *
 * - un marco del 10% con un recorte 1:1 salia en el fichero con borde solo arriba y abajo,
 *   porque el de los lados caia fuera del recorte y se cortaba;
 * - con el enderezado, la vineta del fichero y la de la pantalla ni se parecian: a 30 grados
 *   la esquina medida era 36 en el fichero y 128 en pantalla, de 255.
 *
 * El lienzo logico es el que mantiene el centro de la vineta donde el usuario lo puso: el
 * editor guarda ese centro como fraccion del lienzo completo, y lo dibuja en pantalla con esa
 * misma cuenta, asi que medirlo contra el encuadre lo movia respecto al dedo en cuanto habia
 * un recorte. Lo que SI se mide contra la ventana es la caida: el borde que hay que oscurecer
 * es el del encuadre.
 */
data class FrameWindow(
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int,
    val canvasLeft: Int,
    val canvasTop: Int,
    val canvasWidth: Int,
    val canvasHeight: Int
) {
    val right: Int get() = left + width
    val bottom: Int get() = top + height

    /** Punto del lienzo logico ([nx], [ny] en 0..1) en pixeles del lienzo actual. */
    fun canvasX(nx: Float): Float = canvasLeft + nx * canvasWidth
    fun canvasY(ny: Float): Float = canvasTop + ny * canvasHeight

    /** True si la ventana es el lienzo entero, que es el caso de siempre sin recorte. */
    fun isWhole(w: Int, h: Int): Boolean = left == 0 && top == 0 && width == w && height == h

    companion object {

        fun whole(w: Int, h: Int) = FrameWindow(0, 0, w, h, 0, 0, w, h)

        /**
         * Ventana de [g] sobre un lienzo [w] x [h].
         *
         * [straightenTrimmed] dice si el lienzo YA viene recortado al rectangulo inscrito del
         * enderezado. La exportacion lo recorta antes de los pases; la vista previa no lo
         * recorta nunca (ahi el enderezado es un `rotationZ` del Composable), asi que para que
         * las dos midan lo mismo hay que decirlo.
         */
        fun of(
            g: GeometryModel,
            w: Int,
            h: Int,
            straightenTrimmed: Boolean
        ): FrameWindow {
            val rad = Math.toRadians(g.straightenDeg.toDouble()).toFloat()

            // Lienzo logico: el completo, sin el recorte del enderezado, en coordenadas del
            // lienzo de ahora. Si el enderezado ya se aplico, el lienzo de ahora es el
            // inscrito y el logico es MAYOR, asi que empieza en negativo.
            var canvasW = w.toFloat()
            var canvasH = h.toFloat()
            if (straightenTrimmed && g.straightenDeg != 0f) {
                // largestInscribed escala con el lienzo cuando el aspecto no cambia, y el
                // inscrito conserva el aspecto, asi que pedirlo otra vez sobre el propio
                // inscrito devuelve el mismo factor y basta con dividir.
                val (iw, _) = GeometryMath.largestInscribed(w.toFloat(), h.toFloat(), rad, w.toFloat() / h)
                val s = iw / w
                if (s > 0f) {
                    canvasW = w / s
                    canvasH = h / s
                }
            }
            val canvasLeft = (w - canvasW) / 2f
            val canvasTop = (h - canvasH) / 2f

            // Ventana: el recorte se mide sobre el lienzo YA enderezado, que es lo que hace
            // la exportacion desde siempre, asi que si el enderezado todavia no se ha
            // aplicado hay que descontarlo primero. (El visor del editor lo mide sobre el
            // lienzo entero, que es otra discrepancia, pero de las de su propia issue.)
            var x = 0f
            var y = 0f
            var ww = w.toFloat()
            var hh = h.toFloat()
            if (!straightenTrimmed && g.straightenDeg != 0f) {
                val (iw, ih) = GeometryMath.largestInscribed(ww, hh, rad, ww / hh)
                x += (ww - iw) / 2f
                y += (hh - ih) / 2f
                ww = iw
                hh = ih
            }

            // Misma aritmetica que el recorte final de la exportacion, a proposito: la ventana
            // TIENE que ser el mismo rectangulo que se recorta, o la vineta y el marco se
            // centran un pixel al lado de donde acaba la foto.
            val width = (ww * g.cropWidthNorm).roundToInt().coerceIn(1, w)
            val height = (hh * g.cropHeightNorm).roundToInt().coerceIn(1, h)
            return FrameWindow(
                left = (x + ww * g.cropLeft).roundToInt().coerceIn(0, w - width),
                top = (y + hh * g.cropTop).roundToInt().coerceIn(0, h - height),
                width = width,
                height = height,
                canvasLeft = canvasLeft.roundToInt(),
                canvasTop = canvasTop.roundToInt(),
                canvasWidth = canvasW.roundToInt(),
                canvasHeight = canvasH.roundToInt()
            )
        }
    }
}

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
         * Ventana de [g] sobre un lienzo [w] x [h] que YA trae horneados los cuartos de
         * vuelta y el enderezado, que es lo que le llega a los pases por los dos lados: la
         * exportacion lo hornea y la previa tambien desde #140.
         *
         * El lienzo logico es por tanto el lienzo entero. Sigue haciendo falta decirlo porque
         * las coordenadas que guarda el editor (el centro de la vineta entre ellas) son
         * fracciones del lienzo COMPLETO, no del encuadre: el recorte va despues.
         */
        fun of(g: GeometryModel, w: Int, h: Int): FrameWindow {
            val width = (w * g.cropWidthNorm).roundToInt().coerceIn(1, w)
            val height = (h * g.cropHeightNorm).roundToInt().coerceIn(1, h)
            // Misma aritmetica que el recorte final de la exportacion, a proposito: la ventana
            // TIENE que ser el mismo rectangulo que se recorta, o la vineta y el marco se
            // centran un pixel al lado de donde acaba la foto.
            return FrameWindow(
                left = (w * g.cropLeft).roundToInt().coerceIn(0, w - width),
                top = (h * g.cropTop).roundToInt().coerceIn(0, h - height),
                width = width,
                height = height,
                canvasLeft = 0,
                canvasTop = 0,
                canvasWidth = w,
                canvasHeight = h
            )
        }
    }
}

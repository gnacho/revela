package app.revela.core

import app.revela.render.BaseImage
import kotlin.math.roundToInt

/**
 * Recorre lo que se VE de la foto, que es lo que tienen que medir los dos AUTO de un toque
 * (#290).
 *
 * Los dos miraban la foto entera, asi que medían tambien lo que el recorte ya habia tirado:
 * con tres cuartos de cielo claro y el motivo oscuro abajo a la izquierda, recortar el
 * motivo y pulsar AUTO dejaba la exposicion igual, porque el cielo que ya no esta sigue
 * saliendo bien expuesto.
 *
 * Lo que se ve no es un trozo de la foto: es la ventana del recorte sobre un lienzo que
 * puede venir girado, enderezado, ampliado y deformado. Por eso el recorrido va por el
 * lienzo y cada muestra vuelve a la foto por el mismo camino que usa el cuentagotas del
 * balance de blancos ([SourcePoint.Mapper], #285 y #288), y por eso se mide la foto BASE y
 * no la pila pintada: AUTO sustituye los ajustes tonales, asi que medir su propio resultado
 * haria que la segunda pulsacion cambiara la primera.
 */
object FrameSampler {

    /** A lo sumo esto por lado, que es el submuestreo que los dos AUTO ya hacian. */
    const val MAX_SIDE = 256

    /**
     * Entrega el color de cada muestra de lo que se ve.
     *
     * Sin [window] ni [mapper] recorre la foto entera, que es lo que se hacia antes de
     * #290: asi quien todavia no sabe de ventanas sigue midiendo exactamente lo mismo.
     *
     * Las muestras que caen donde no hay foto - el relleno de Expand, el de una perspectiva
     * con relleno plano - no se entregan: su color se lo invento el relleno y promediarlo
     * arrastra la medida hacia el.
     */
    inline fun each(
        image: BaseImage,
        window: FrameWindow?,
        mapper: SourcePoint.Mapper?,
        body: (r: Int, g: Int, b: Int) -> Unit
    ) {
        if (window == null || mapper == null) {
            val stepX = maxOf(1, image.width / MAX_SIDE)
            val stepY = maxOf(1, image.height / MAX_SIDE)
            var y = 0
            while (y < image.height) {
                val row = y * image.width
                var x = 0
                while (x < image.width) {
                    val p = image.pixels[row + x]
                    body((p shr 16) and 0xFF, (p shr 8) and 0xFF, p and 0xFF)
                    x += stepX
                }
                y += stepY
            }
            return
        }

        val cw = mapper.canvasW
        val ch = mapper.canvasH
        if (cw <= 0 || ch <= 0) return
        val stepX = maxOf(1, window.width / MAX_SIDE)
        val stepY = maxOf(1, window.height / MAX_SIDE)
        var y = window.top
        while (y < window.bottom) {
            var x = window.left
            while (x < window.right) {
                val s = mapper.of((x + 0.5f) / cw, (y + 0.5f) / ch)
                if (s != null) {
                    val sx = (s.first * image.width - 0.5f)
                        .roundToInt().coerceIn(0, image.width - 1)
                    val sy = (s.second * image.height - 0.5f)
                        .roundToInt().coerceIn(0, image.height - 1)
                    val p = image.pixels[sy * image.width + sx]
                    body((p shr 16) and 0xFF, (p shr 8) and 0xFF, p and 0xFF)
                }
                x += stepX
            }
            y += stepY
        }
    }
}

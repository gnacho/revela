package app.revela.core

import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader

/**
 * Leer el QR de una imagen (#170).
 *
 * La app sabia dibujar un QR con un estilo y no sabia leer ninguno, asi que el otro movil
 * veia un cuadrado de puntos y tenia que teclear el base64 a mano, que es justo lo que el
 * QR venia a evitar. [Qr] se queda como esta: codificar son unos cientos de lineas y estan
 * escritas y probadas contra `qrencode`.
 *
 * Decodificar es otra cosa: correccion de errores Reed-Solomon, deteccion de los patrones
 * de busqueda y correccion de perspectiva, que es por lo que nadie lo escribe a mano. De ahi
 * la unica dependencia que hace algo que la app no se hace a si misma, `com.google.zxing:core`,
 * Apache 2.0 y Java puro, sin Play Services, de forma que el sabor de F-Droid la admite
 * igual que el otro.
 *
 * Esto vive en `core` y trabaja con un IntArray, no con un Bitmap, para que se pueda probar
 * en la JVM contra el codificador propio: lo que escribe [Qr.encode] lo lee esto.
 */
object QrScan {

    /**
     * El texto del primer QR de la imagen, o null si no hay ninguno legible.
     *
     * [pixels] en ARGB como los da `Bitmap.getPixels`. El alfa se ignora: lo que mira el
     * binarizador es la luminancia de RGB.
     *
     * Se prueban varias cosas porque el lector falla de formas distintas segun de donde
     * venga la imagen, y todas se han medido:
     *
     * - **La imagen entera, deteccion normal.** La captura de pantalla de siempre.
     * - **PURE_BARCODE.** Para la imagen que es SOLO el codigo, modulo a modulo y sin un
     *   pixel de ruido. Suena a caso facil y es al reves: el detector normal busca los
     *   cuadrados de orientacion y sobre una imagen perfecta se equivoca de rejilla.
     * - **A la mitad y a la cuarta parte.** Lo mas raro de todo: una captura de 1080x1920
     *   con un codigo nitido en medio da `NotFoundException` a tamano completo y se lee
     *   entera reducida a 540x960. El promediado de reducir redondea los bordes y el
     *   detector entonces si encuentra los patrones. `zbarimg` lee esa misma imagen a la
     *   primera, asi que es cosa del detector, no del codigo.
     * - **En negativo.** Una captura con el tema oscuro trae el codigo al reves.
     */
    fun decode(pixels: IntArray, w: Int, h: Int): String? {
        if (w <= 0 || h <= 0 || pixels.size < w * h) return null
        val normal = mapOf<DecodeHintType, Any>(DecodeHintType.TRY_HARDER to true)
        val puro = normal + (DecodeHintType.PURE_BARCODE to true)
        val reader = QRCodeReader()

        for (factor in ESCALAS) {
            val (px, pw, ph) = if (factor == 1) Triple(pixels, w, h) else reducir(pixels, w, h, factor)
            // El minimo es para las reducciones, no para la imagen que mando el usuario: un
            // QR guardado a un pixel por modulo son 41x41 y se lee, pero reducirlo lo borra.
            if (factor != 1 && (pw < MIN_LADO || ph < MIN_LADO)) continue
            val fuente = RGBLuminanceSource(pw, ph, px)
            val intentos = listOf(
                fuente to normal,
                fuente to puro,
                fuente.invert() to normal,
                fuente.invert() to puro
            )
            for ((s: LuminanceSource, hints) in intentos) {
                val texto = runCatching {
                    reader.reset()
                    reader.decode(BinaryBitmap(HybridBinarizer(s)), hints).text
                }.getOrNull()
                // Que no haya codigo es el caso normal, no un error: una foto cualquiera no
                // lleva ninguno. `NotFoundException`, un checksum que no cuadra y un formato
                // que no se entiende quieren decir todos lo mismo de cara al usuario, "esta
                // imagen no trae un codigo", y ninguno justifica tirar el dialogo abajo.
                if (texto != null) return texto
            }
        }
        return null
    }

    /**
     * Las reducciones que se prueban, en orden.
     *
     * La 3 no esta por capricho: con la 2 y la 4 se leyo una captura que con la 3 no, asi
     * que el factor que le va bien a un codigo no es predecible y sale mas barato probar
     * cuatro que adivinar.
     */
    private val ESCALAS = intArrayOf(1, 2, 3, 4)

    /** Por debajo de esto, reducir no deja codigo que leer, solo manchas. */
    private const val MIN_LADO = 60

    /**
     * Reduce promediando, que es lo que hace un escalado de verdad.
     *
     * Tirando pixeles en vez de promediarlos no se gana nada: lo que ayuda al detector es
     * precisamente que el borde entre un modulo y el siguiente deje de ser un escalon.
     */
    private fun reducir(px: IntArray, w: Int, h: Int, f: Int): Triple<IntArray, Int, Int> {
        val nw = w / f
        val nh = h / f
        val out = IntArray(nw * nh)
        val n = f * f
        for (y in 0 until nh) {
            for (x in 0 until nw) {
                var r = 0
                var g = 0
                var b = 0
                for (dy in 0 until f) {
                    val fila = (y * f + dy) * w
                    for (dx in 0 until f) {
                        val p = px[fila + x * f + dx]
                        r += (p shr 16) and 0xFF
                        g += (p shr 8) and 0xFF
                        b += p and 0xFF
                    }
                }
                out[y * nw + x] = (0xFF shl 24) or ((r / n) shl 16) or ((g / n) shl 8) or (b / n)
            }
        }
        return Triple(out, nw, nh)
    }
}

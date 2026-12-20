package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * El lector de QR (#170), probado contra el codificador de la propia app.
 *
 * Lo que la app dibuja tiene que poder leerlo la app, que es el circulo que estaba abierto:
 * [Qr.encode] estaba escrito y probado contra `qrencode`, y no habia nada al otro lado.
 */
class QrScanTest {

    private val BLANCO = (0xFF shl 24) or 0xFFFFFF
    private val NEGRO = (0xFF shl 24)

    /**
     * Pinta el codigo como lo pinta la pantalla: modulos cuadrados, zona de silencio de
     * cuatro y nada mas. El tamano de modulo imita el de un movil, donde 240 dp sobre un
     * codigo de unos 50 modulos salen a unos 5 px cada uno.
     */
    private fun rasterizar(code: Qr.Code, escala: Int = 6, silencio: Int = 4): Triple<IntArray, Int, Int> {
        val total = (code.size + silencio * 2) * escala
        val px = IntArray(total * total) { BLANCO }
        for (y in 0 until code.size) {
            for (x in 0 until code.size) {
                if (!code[x, y]) continue
                for (dy in 0 until escala) {
                    for (dx in 0 until escala) {
                        val py = (y + silencio) * escala + dy
                        val pxx = (x + silencio) * escala + dx
                        px[py * total + pxx] = NEGRO
                    }
                }
            }
        }
        return Triple(px, total, total)
    }

    @Test
    fun `lo que dibuja la app lo lee la app`() {
        val texto = "revela1:eyJpZCI6ImNhbGlkbyIsIm5hbWUiOiJUYXJkZSJ9"
        val code = assertNotNull(Qr.encode(texto), "el codificador deberia poder con esto")
        val (px, w, h) = rasterizar(code)
        assertEquals(texto, QrScan.decode(px, w, h), "el codigo de la app tiene que leerse")
    }

    @Test
    fun `un look va y vuelve entero`() {
        // La prueba que le importa al usuario: el estilo que sale de un movil entra en otro.
        val estilo = CustomStyle(
            id = "abc123",
            name = "Tarde de agosto",
            editsJson = EditStack().also {
                it.apply(Edit.Look("calido"))
                it.apply(Edit.Vignette(strength = 0.4f))
            }.toJson()
        )
        val texto = LookCodec.encode(estilo)
        val code = assertNotNull(Qr.encode(texto), "un estilo de dos capas tiene que caber en un QR")
        val (px, w, h) = rasterizar(code)
        val leido = assertNotNull(QrScan.decode(px, w, h), "no se pudo leer el codigo")
        val vuelta = LookCodec.decode(leido)
        assertTrue(vuelta is LookCodec.Result.Ok, "el texto leido no vale como look: $vuelta")
        assertEquals(estilo.name, vuelta.style.name)
        assertEquals(estilo.editsJson, vuelta.style.editsJson, "las capas tienen que llegar igual")
    }

    @Test
    fun `tambien se lee en negativo`() {
        // Una captura hecha con el tema oscuro trae el codigo al reves, y el lector de zxing
        // solo entiende modulos oscuros sobre fondo claro.
        val texto = "revela1:negativo"
        val code = assertNotNull(Qr.encode(texto))
        val (px, w, h) = rasterizar(code)
        val invertido = IntArray(px.size) { if (px[it] == NEGRO) BLANCO else NEGRO }
        assertEquals(texto, QrScan.decode(invertido, w, h), "un QR en negativo sigue siendo un QR")
    }

    @Test
    fun `el codigo se encuentra dentro de una captura de pantalla`() {
        // El caso real: no se recorta el codigo, se manda la pantalla entera.
        val texto = "revela1:dentrodeunacaptura"
        val code = assertNotNull(Qr.encode(texto))
        val (qr, qw, qh) = rasterizar(code)
        val w = 1080
        val h = 2400
        // Fondo con textura, para que el binarizador tenga que distinguir de verdad.
        val pantalla = IntArray(w * h) { i ->
            val x = i % w
            val y = i / w
            val v = ((x / 7 + y / 11) % 60) + 90
            (0xFF shl 24) or (v shl 16) or (v shl 8) or (v + 10).coerceAtMost(255)
        }
        val x0 = 120
        val y0 = 700
        for (y in 0 until qh) {
            for (x in 0 until qw) {
                pantalla[(y0 + y) * w + x0 + x] = qr[y * qw + x]
            }
        }
        assertEquals(texto, QrScan.decode(pantalla, w, h), "el codigo estaba ahi, pegado en la captura")
    }

    @Test
    fun `el codigo nitido en una captura de movil tambien se lee`() {
        // El caso que fallaba de verdad, medido en el emulador: el estilo compartido, un QR
        // de 53 modulos a 7 px, pegado en el centro de una captura de 1080x1920 con el fondo
        // oscuro. A tamano completo el detector de zxing no encuentra los patrones; la
        // imagen se lee entera cuando se prueba reducida.
        val estilo = CustomStyle(
            id = "f00d",
            name = "Tarde de agosto",
            editsJson = EditStack().also {
                it.apply(Edit.Look("calido"))
                it.apply(Edit.Vignette(strength = 0.4f))
                it.apply(Edit.Details(structure = 0.3f, sharpening = 0.2f))
            }.toJson()
        )
        val texto = LookCodec.encode(estilo)
        val code = assertNotNull(Qr.encode(texto))
        val (qr, qw, _) = rasterizar(code, escala = 7, silencio = 4)
        val w = 1080
        val h = 1920
        val fondo = IntArray(w * h) { i ->
            val v = 34 + (i / w) * 51 / h
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        val x0 = (w - qw) / 2
        val y0 = (h - qw) / 2
        for (y in 0 until qw) {
            for (x in 0 until qw) {
                fondo[(y0 + y) * w + x0 + x] = qr[y * qw + x]
            }
        }
        assertEquals(texto, QrScan.decode(fondo, w, h), "el codigo de la captura no se leyo")
    }

    @Test
    fun `un codigo a un pixel por modulo se lee igual`() {
        // El otro extremo del anterior: la imagen que es EXACTAMENTE el codigo, un pixel por
        // modulo, 41x41 con la zona de silencio incluida. Medido: el detector normal da
        // `NotFoundException` y solo sale con `PURE_BARCODE`, y reducirla la destruiria, asi
        // que el tamano original se prueba siempre aunque sea mas pequeno que el minimo de
        // las reducciones.
        val texto = "revela1:" + "k".repeat(40)
        val code = assertNotNull(Qr.encode(texto))
        val (px, w, _) = rasterizar(code, escala = 1, silencio = 4)
        assertEquals(41, w, "la imagen no mide lo que decia el caso")
        assertEquals(texto, QrScan.decode(px, w, w), "el codigo a tamano minimo no se leyo")
    }

    @Test
    fun `una foto sin codigo no inventa ninguno`() {
        val w = 300
        val h = 200
        val foto = IntArray(w * h) { i ->
            val v = (i % w) * 255 / (w - 1)
            (0xFF shl 24) or (v shl 16) or ((255 - v) shl 8) or 128
        }
        assertNull(QrScan.decode(foto, w, h), "un degradado no es un codigo")
        assertNull(QrScan.decode(IntArray(0), 0, 0), "una imagen vacia tampoco")
        assertNull(QrScan.decode(IntArray(10), 100, 100), "ni un array mas corto que la imagen")
    }
}

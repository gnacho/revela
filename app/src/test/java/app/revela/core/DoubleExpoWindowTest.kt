package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * La 2a foto se ajusta al ENCUADRE, no al lienzo entero (#282).
 *
 * Es la regla de #130 y #137 aplicada a la capa que faltaba: la que tiene un centro, un
 * tamano y un giro propios se mide contra el trozo que sobrevive al recorte, que es lo que
 * ve quien mira la foto.
 *
 * La 2a foto de las pruebas lleva un cuadrado blanco en su centro sobre gris, asi que el
 * centroide de lo blanco dice donde ha quedado su centro. La foto de abajo es negra, un
 * color que no aparece en la 2a, asi que contarlo dice que no se ha tocado.
 */
class DoubleExpoWindowTest {

    private val w = 1200
    private val h = 800
    private val fondo = 0xFF shl 24

    /** 2a foto cuadrada: gris con un cuadrado blanco de [marca] px en el centro. */
    private fun segunda(lado: Int = 400, marca: Int = 80): IntArray {
        val o = IntArray(lado * lado) { (0xFF shl 24) or 0x808080 }
        val d = (lado - marca) / 2
        for (y in d until d + marca) for (x in d until d + marca) {
            o[y * lado + x] = (0xFF shl 24) or 0xFFFFFF
        }
        return o
    }

    /** Recorte cuadrado de 800x800 pegado a la izquierda de un lienzo de 1200x800. */
    private fun ventanaIzquierda() = FrameWindow(
        left = 0, top = 0, width = 800, height = 800,
        canvasLeft = 0, canvasTop = 0, canvasWidth = w, canvasHeight = h
    )

    private fun mezcla(
        window: FrameWindow?,
        lado: Int = 400,
        scale: Float = 1f,
        rot: Float = 0f,
        offX: Float = 0f,
        offY: Float = 0f
    ): IntArray {
        val px = IntArray(w * h) { fondo }
        FrameMath.applyDoubleExpo(
            px, segunda(lado), lado, lado, w, h, "normal", 1f,
            scale = scale, rotationDeg = rot, offsetX = offX, offsetY = offY, window = window
        )
        return px
    }

    private fun centroBlanco(px: IntArray): Pair<Float, Float> {
        var sx = 0L
        var sy = 0L
        var n = 0
        for (i in px.indices) {
            val p = px[i]
            if (((p ushr 16) and 0xFF) > 200 && ((p ushr 8) and 0xFF) > 200 && (p and 0xFF) > 200) {
                sx += i % w
                sy += i / w
                n++
            }
        }
        assertTrue(n > 0, "no ha quedado nada de la marca de la 2a foto")
        return Pair(sx.toFloat() / n, sy.toFloat() / n)
    }

    private fun intactos(px: IntArray) = px.count { it == fondo }

    @Test
    fun `sin recorte la capa se centra en el lienzo, como siempre`() {
        val (cx, cy) = centroBlanco(mezcla(null))
        assertEquals(w / 2f, cx, 1f)
        assertEquals(h / 2f, cy, 1f)
    }

    @Test
    fun `con el recorte a un lado la capa se centra en el encuadre`() {
        // El encuadre va de 0 a 800, asi que su centro es 400. Antes de #282 la marca caia en
        // 600, el centro del lienzo, que con este recorte esta fuera de lo que se ve.
        val (cx, cy) = centroBlanco(mezcla(ventanaIzquierda()))
        assertEquals(400f, cx, 1f)
        assertEquals(400f, cy, 1f)
    }

    @Test
    fun `fuera del encuadre no se toca ni un pixel`() {
        val px = mezcla(ventanaIzquierda())
        for (y in 0 until h) for (x in 800 until w) {
            assertEquals(fondo, px[y * w + x], "tocado en ($x,$y), fuera del encuadre")
        }
    }

    @Test
    fun `la capa cubre el encuadre entero, no el lienzo`() {
        // Dentro de la ventana no puede quedar ni un hueco: `cover` se mide contra ella.
        val px = mezcla(ventanaIzquierda())
        val win = ventanaIzquierda()
        var huecos = 0
        for (y in win.top until win.bottom) for (x in win.left until win.right) {
            if (px[y * w + x] == fondo) huecos++
        }
        assertEquals(0, huecos, "han quedado huecos dentro del encuadre")
    }

    @Test
    fun `un encuadre desplazado tambien en vertical centra la capa en el`() {
        val win = FrameWindow(
            left = 300, top = 200, width = 400, height = 400,
            canvasLeft = 0, canvasTop = 0, canvasWidth = w, canvasHeight = h
        )
        val (cx, cy) = centroBlanco(mezcla(win))
        assertEquals(500f, cx, 1f)
        assertEquals(400f, cy, 1f)
    }

    @Test
    fun `la escala se mide contra el encuadre`() {
        // A media escala la capa ocupa un cuarto del ENCUADRE, no un cuarto del lienzo: tres
        // cuartos de la ventana son la foto de abajo y lo de fuera sigue sin tocar.
        val win = ventanaIzquierda()
        val px = mezcla(win, scale = 0.5f)
        var deAbajo = 0
        for (y in win.top until win.bottom) for (x in win.left until win.right) {
            if (px[y * w + x] == fondo) deAbajo++
        }
        assertEquals(0.75f, deAbajo.toFloat() / (win.width * win.height), 0.02f)
    }

    @Test
    fun `el arrastre se gasta en fracciones del encuadre`() {
        // Medio encuadre a la derecha deja el centro de la capa en el borde derecho de la
        // ventana, asi que la marca sale medio cortada por ese borde: la mitad que queda
        // dentro va de 720 a 800 y su centroide cae en 760. Medido contra el lienzo el mismo
        // 0.5 la sacaba 600 px, encuadre y medio, y la marca no se veia.
        val win = ventanaIzquierda()
        val px = mezcla(win, offX = 0.5f)
        val (cx, _) = centroBlanco(px)
        assertEquals(760f, cx, 4f)
        // Y llega justo hasta el borde: la ultima columna del encuadre es marca.
        val y = win.top + win.height / 2
        val p = px[y * w + win.right - 1]
        assertTrue(
            ((p ushr 16) and 0xFF) > 200 && (p and 0xFF) > 200,
            "la marca no llega al borde del encuadre"
        )
    }

    @Test
    fun `el giro es alrededor del centro del encuadre`() {
        // Un cuadrado centrado girado sobre su propio centro sigue centrado. Si el giro fuera
        // alrededor del centro del lienzo, la marca saldria despedida de la ventana.
        val (cx, cy) = centroBlanco(mezcla(ventanaIzquierda(), rot = 30f))
        assertEquals(400f, cx, 6f)
        assertEquals(400f, cy, 6f)
    }

    @Test
    fun `una ventana que es el lienzo entero da lo mismo que no pasar ninguna`() {
        val sin = mezcla(null, scale = 0.7f, rot = 12f, offX = 0.1f)
        val con = IntArray(w * h) { fondo }
        FrameMath.applyDoubleExpo(
            con, segunda(), 400, 400, w, h, "normal", 1f,
            scale = 0.7f, rotationDeg = 12f, offsetX = 0.1f, window = FrameWindow.whole(w, h)
        )
        assertTrue(sin.contentEquals(con), "la ventana entera no es el caso de siempre")
    }

    @Test
    fun `la 2a foto se marca como dependiente del encuadre`() {
        // Sin esto la previa no se rehace al mover el recorte y se queda una capa vieja en
        // pantalla, porque esta es la clave de cache del visor.
        assertTrue(FramePipeline.isWindowSensitive(Edit.DoubleExpo(uri = "x")))
    }
}

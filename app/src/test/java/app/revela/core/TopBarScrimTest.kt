package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * La sombra detras de los controles de arriba (#250).
 *
 * Las cifras salen de un telefono 1080x2400 a 420 dpi: la barra ocupa y=165..228 y una
 * foto 9:16 llena el alto libre, asi que su borde superior cae justo en y=165.
 */
class TopBarScrimTest {

    private val barLeft = 0f
    private val barTop = 165f
    private val barRight = 1080f
    private val barBottom = 228f
    private val cola = 50f

    private fun banda(
        pl: Float = 42f, pt: Float = 165f, pr: Float = 1038f, pb: Float = 1868f
    ) = TopBarScrim.band(barLeft, barTop, barRight, barBottom, pl, pt, pr, pb, cola)

    @Test
    fun `una foto que llega a la barra se oscurece solo donde esta la foto`() {
        val b = assertNotNull(banda(), "la foto 9:16 llega a la barra y deberia dar banda")
        assertEquals(42f, b.left, "la banda no puede salirse de la foto por la izquierda")
        assertEquals(1038f, b.right, "ni por la derecha")
        assertEquals(165f, b.top)
        assertEquals(barBottom + cola, b.bottom, "la cola baja por debajo de la barra")
    }

    @Test
    fun `una foto que empieza por debajo de la barra no pinta nada`() {
        // 3:4 en ese mismo telefono: el borde superior cae en y=353, muy por debajo.
        assertNull(banda(pt = 353f))
    }

    @Test
    fun `justo en el borde tampoco, porque ahi ya no hay solape`() {
        assertNull(banda(pt = barBottom))
        assertNotNull(banda(pt = barBottom - 1f))
    }

    @Test
    fun `la banda nunca se sale de la barra por los lados`() {
        // Foto mas ancha que la pantalla, que es lo normal con zoom.
        val b = assertNotNull(banda(pl = -300f, pr = 1380f))
        assertEquals(barLeft, b.left)
        assertEquals(barRight, b.right)
    }

    @Test
    fun `una foto apaisada que acaba a media barra corta la cola ahi`() {
        // No tiene mucho sentido fisico, pero es justo el caso que dejaria una mancha
        // oscura sobre el fondo de la app si la cola no se recortara.
        val b = assertNotNull(banda(pb = 200f))
        assertEquals(200f, b.bottom)
        assertTrue(b.height > 0f)
    }

    @Test
    fun `sin medidas no se dibuja nada`() {
        assertNull(banda(pt = Float.NaN))
        assertNull(banda(pl = Float.NaN))
        assertNull(
            TopBarScrim.band(
                Float.NaN, barTop, barRight, barBottom, 0f, 0f, 100f, 100f, cola
            )
        )
        assertNull(
            TopBarScrim.band(
                barLeft, barTop, barRight, barBottom, 0f, 0f, 100f, 100f, Float.NaN
            )
        )
    }

    @Test
    fun `una cola negativa no encoge la banda por encima de la barra`() {
        val b = assertNotNull(
            TopBarScrim.band(
                barLeft, barTop, barRight, barBottom, 42f, 165f, 1038f, 1868f, -40f
            )
        )
        assertEquals(barBottom, b.bottom, "sin cola la banda acaba donde acaba la barra")
    }

    @Test
    fun `el degradado empieza a desvanecerse justo al pie de la barra`() {
        val b = assertNotNull(banda())
        val f = TopBarScrim.fadeStart(b, barBottom)
        // La barra son 63 px de los 113 de la banda.
        assertEquals(63f / 113f, f, 0.001f)
        assertTrue(f in 0f..1f)
    }

    @Test
    fun `si la foto tapa solo el final de la barra el degradado es casi todo opaco`() {
        val b = assertNotNull(banda(pt = 220f, pb = 240f))
        assertEquals(220f, b.top)
        assertEquals(240f, b.bottom)
        assertEquals(0.4f, TopBarScrim.fadeStart(b, barBottom), 0.001f)
    }

    @Test
    fun `el velo saca del suspenso al tema oscuro, que es el caso del informe`() {
        // Icono #BDBDBD sobre foto blanca: 1,88:1 medido en el emulador.
        val antes = contraste(luminancia(189), luminancia(255))
        assertTrue(antes < 2.0, "el caso de partida daba 1,88:1, dio $antes")

        val despues = contraste(luminancia(189), luminancia(velado(255, 27)))
        assertTrue(despues >= 3.0, "WCAG pide 3:1 para un control, dio $despues")
    }

    @Test
    fun `y no estropea el tema claro, que es donde el primer intento fallo`() {
        // En tema claro los iconos son #616161 sobre un fondo #E3E3E3, asi que sobre una
        // foto blanca ya iban bien (6,2:1) y lo que hacia falta era no estropearlos. El
        // velo negro los hundia a 2,4:1 de cuenta, y a 1,67:1 medido en el emulador con
        // la opacidad del primer intento. Con el color del fondo se quedan como estaban.
        val icono = luminancia(97)
        val sinVelo = contraste(icono, luminancia(255))
        val conVeloNegro = contraste(icono, luminancia(velado(255, 0)))
        val conVeloDeFondo = contraste(icono, luminancia(velado(255, 227)))

        assertTrue(sinVelo > 4.5, "en tema claro sobre foto blanca ya se leia, dio $sinVelo")
        assertTrue(conVeloNegro < 3.0, "un velo negro aqui suspende, y por eso se descarto")
        assertTrue(conVeloDeFondo >= 3.0, "WCAG pide 3:1, dio $conVeloDeFondo")
    }

    @Test
    fun `el peor caso de cada tema pasa el minimo`() {
        // Tema oscuro: el peor es la foto mas clara. Tema claro: la mas oscura.
        val oscuro = contraste(luminancia(189), luminancia(velado(255, 27)))
        val claro = contraste(luminancia(97), luminancia(velado(0, 227)))
        assertTrue(oscuro >= 3.0, "tema oscuro dio $oscuro")
        assertTrue(claro >= 3.0, "tema claro dio $claro")
    }

    /** Canal resultante de poner el velo (color [velo]) sobre la foto (canal [foto]). */
    private fun velado(foto: Int, velo: Int): Int =
        (foto * (1f - TopBarScrim.ALPHA) + velo * TopBarScrim.ALPHA).toInt()

    private fun luminancia(canal: Int): Double {
        val s = canal / 255.0
        val lineal = if (s <= 0.03928) s / 12.92 else Math.pow((s + 0.055) / 1.055, 2.4)
        return lineal
    }

    private fun contraste(a: Double, b: Double): Double {
        val claro = maxOf(a, b)
        val oscuro = minOf(a, b)
        return (claro + 0.05) / (oscuro + 0.05)
    }
}

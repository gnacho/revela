package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * El cuadro de la curva segun lo alta que sea la ventana (#254).
 *
 * Lo que de verdad se protege aqui es que en una ventana baja quepan debajo del cuadro los
 * presets y los botones "Reset" y "Apply", que es lo que se perdia, y que un telefono en
 * pie no note el cambio.
 */
class CurveBoxTest {

    @Test
    fun `un telefono en pie mantiene el cuadro de siempre`() {
        // 914dp es el alto medido de la ventana en un telefono 1080x2400 a 420dpi.
        assertEquals(CurveBox.MAX_SIDE_DP, CurveBox.sideDp(914))
    }

    @Test
    fun `una tableta tampoco lo agranda`() {
        // Nunca pasa de 280: un cuadro gigante no ayuda a colocar un punto.
        assertEquals(CurveBox.MAX_SIDE_DP, CurveBox.sideDp(1280))
    }

    @Test
    fun `en apaisado el cuadro se encoge`() {
        // 411dp es el alto de la ventana de ese mismo telefono tumbado.
        val lado = CurveBox.sideDp(411)
        assertTrue(lado < CurveBox.MAX_SIDE_DP, "el cuadro tiene que ceder sitio, dio $lado")
        assertTrue(lado >= CurveBox.MIN_SIDE_DP, "pero no por debajo del suelo, dio $lado")
    }

    @Test
    fun `nunca baja del suelo por estrecha que sea la ventana`() {
        listOf(0, 100, 270, 300, 399).forEach {
            assertEquals(CurveBox.MIN_SIDE_DP, CurveBox.sideDp(it), "con $it dp de alto")
        }
    }

    @Test
    fun `el cuadro no crece mas deprisa que la ventana`() {
        // Entre dos ventanas, la mas alta nunca da un cuadro menor, y el cuadro nunca
        // crece mas que el alto que se ha ganado: eso es lo que evita que al girar el
        // telefono el panel se pase de largo.
        (200..1400 step 7).zipWithNext().forEach { (a, b) ->
            val la = CurveBox.sideDp(a)
            val lb = CurveBox.sideDp(b)
            assertTrue(lb >= la, "de $a a $b dp el cuadro encogio")
            assertTrue(lb - la <= b - a, "de $a a $b dp el cuadro crecio mas que la ventana")
        }
    }

    @Test
    fun `en la ventana mas baja que se admite siguen cabiendo los botones`() {
        // La app declara minSdk 29 y no fija un minimo de ventana, pero el caso real medido
        // es el telefono tumbado: 411dp. El cuadro mas lo que ocupa el resto del panel no
        // puede pasarse tanto que los botones queden fuera de alcance: se admite que haya
        // que desplazar un poco, no que el panel mida el doble que la ventana.
        val total = CurveBox.sideDp(411) + CurveBox.CHROME_DP
        assertTrue(total <= 411 + 40, "el panel mide $total dp en una ventana de 411")
    }
}

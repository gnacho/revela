package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Superposicion roja del alcance selectivo (#424).
 *
 * Fija que el mapa de pesos usa la misma funcion que el render y que el tinte rojo es
 * proporcional al peso y transparente fuera del area.
 */
class SelectiveOverlayTest {

    private fun pixel(r: Int, g: Int, b: Int): Int =
        (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    @Test
    fun `el peso de un pixel es decaimiento por similitud como el render`() {
        // Imagen uniforme: colorW = 1 en todas partes, asi que peso = (1 - dist)^2.
        val w = 10
        val h = 10
        val px = IntArray(w * h) { pixel(50, 50, 50) }
        val weights = SelectiveOverlay.weights(px, w, h, ControlPoint(0.5f, 0.5f, radius = 1f))
        // cx = 5, cy = 5, rPix = 10. Pixel (6,5): dx = 1, dist = 0.1, distW = 0.81.
        assertEquals(0.81f, weights[5 * w + 6], 1e-5f)
        // El centro: dist 0, peso 1.
        assertEquals(1f, weights[5 * w + 5], 1e-5f)
    }

    @Test
    fun `un color distinto dentro del radio pesa menos`() {
        val w = 40
        val h = 40
        val px = IntArray(w * h) { i ->
            val x = i % w
            val y = i / w
            if (x == 20 && y == 20) pixel(100, 100, 100) else pixel(180, 60, 60)
        }
        val weights = SelectiveOverlay.weights(px, w, h, ControlPoint(0.5f, 0.5f, radius = 0.4f))
        val center = weights[20 * w + 20]
        val near = weights[20 * w + 22]
        assertTrue(near < center, "el rojo pesa menos que el centro gris: $near vs $center")
        assertTrue(near > 0f, "pero dentro del radio aun pesa algo: $near")
    }

    @Test
    fun `fuera del radio el peso es cero`() {
        val w = 100
        val h = 100
        val px = IntArray(w * h) { pixel(100, 100, 100) }
        val weights = SelectiveOverlay.weights(px, w, h, ControlPoint(0.5f, 0.5f, radius = 0.1f))
        assertEquals(0f, weights[0], 0f, "esquina superior izquierda")
        assertEquals(0f, weights[w - 1], 0f, "esquina superior derecha")
    }

    @Test
    fun `el tinte es rojo con alfa proporcional y transparente fuera`() {
        val weights = floatArrayOf(0f, 0.5f, 1f)
        val tint = SelectiveOverlay.tint(weights)
        assertEquals(0, tint[0], "sin peso queda transparente")
        assertEquals((75 shl 24) or 0xFF0000, tint[1], "mitad de peso, mitad de alfa")
        assertEquals((150 shl 24) or 0xFF0000, tint[2], "peso maximo, alfa maximo")
    }

    @Test
    fun `donde el peso es cero el render tampoco mueve nada`() {
        val w = 30
        val h = 30
        val base = IntArray(w * h) { pixel(100, 100, 100) }
        val weights = SelectiveOverlay.weights(base, w, h, ControlPoint(0.5f, 0.5f, radius = 0.3f))
        val px = IntArray(w * h) { pixel(100, 100, 100) }
        FrameMath.applySelective(
            px, w, h,
            listOf(ControlPoint(0.5f, 0.5f, brightness = 1f, radius = 0.3f))
        )
        var fuera = 0
        var dentro = 0
        for (i in px.indices) {
            if (weights[i] <= 0f) {
                assertEquals(base[i], px[i], "sin peso el pixel $i no se mueve")
                fuera++
            } else {
                dentro++
            }
        }
        assertTrue(dentro > 0, "hay area con peso")
        assertTrue(fuera > 0, "hay area sin peso")
        // El centro, con peso maximo, se aclara con seguridad.
        val c = 15 * w + 15
        assertEquals(1f, weights[c], 1e-5f)
        assertTrue(((px[c] ushr 16) and 0xFF) > 100, "el centro se aclara")
    }

    @Test
    fun `coste del mapa de pesos en un marco de 750x563`() {
        val w = 750
        val h = 563
        val px = IntArray(w * h) { i ->
            val x = i % w
            val y = i / w
            val r = 40 + x * 200 / w
            val g = 60 + y * 180 / h
            val b = 200 - x * 100 / w
            (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        fun medir(point: ControlPoint): Double {
            SelectiveOverlay.weights(px, w, h, point)
            val t0 = System.nanoTime()
            repeat(5) { SelectiveOverlay.weights(px, w, h, point) }
            return (System.nanoTime() - t0) / 1_000_000.0 / 5.0
        }
        val tipico = medir(ControlPoint(0.5f, 0.5f, radius = 0.3f))
        val completo = medir(ControlPoint(0.5f, 0.5f, radius = 1f))
        println("SelectiveOverlay.weights 750x563 r=0.3: ${"%.2f".format(tipico)}ms")
        println("SelectiveOverlay.weights 750x563 r=1.0: ${"%.2f".format(completo)}ms")
        assertTrue(tipico < 250f, "demasiado lento (r=0.3): ${tipico}ms")
        assertTrue(completo < 250f, "demasiado lento (r=1.0): ${completo}ms")
    }
}

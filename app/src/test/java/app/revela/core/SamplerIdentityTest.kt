package app.revela.core

import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Remuestrear una imagen sobre si misma tiene que devolver la misma imagen (#132).
 *
 * `sampleBilinear` mapeaba la coordenada normalizada con `u * (w - 1)` (las ESQUINAS de
 * los pixeles) mientras quienes lo llaman la construyen con `(x + 0.5f) / w` (los
 * CENTROS). Medio pixel de desfase: acertaba en el centro de la imagen y fallaba medio
 * pixel en los dos bordes, asi que un remuestreo que deberia ser la identidad desenfocaba,
 * y mas hacia los lados que por el medio.
 *
 * Lo que faltaba era exactamente este test. Estos cuatro fallan con la cuenta vieja.
 */
class SamplerIdentityTest {

    /** Damero de [celda] px: el patron que no sobrevive a medio pixel de desfase. */
    private fun damero(w: Int, h: Int, celda: Int) = IntArray(w * h) { i ->
        val x = i % w
        val y = i / w
        if (((x / celda) + (y / celda)) % 2 == 0) 0xFFE6E6E6.toInt() else 0xFF1E1E1E.toInt()
    }

    /** Desviacion tipica de la luminosidad: cuanto detalle fino queda. */
    private fun contraste(px: IntArray): Double {
        var s = 0.0
        var s2 = 0.0
        for (p in px) {
            val l = ((p shr 16 and 0xFF) + (p shr 8 and 0xFF) + (p and 0xFF)) / 3.0
            s += l
            s2 += l * l
        }
        val m = s / px.size
        return sqrt(s2 / px.size - m * m)
    }

    @Test
    fun `muestrear el centro de cada pixel devuelve ese pixel`() {
        val w = 16
        val h = 12
        val src = damero(w, h, 1)   // sin dos pixeles iguales seguidos: no perdona nada
        for (y in 0 until h) {
            for (x in 0 until w) {
                val got = PerspectiveMath.sampleBilinear(src, w, h, (x + 0.5f) / w, (y + 0.5f) / h)
                assertEquals(src[y * w + x], got, "pixel ($x,$y)")
            }
        }
    }

    @Test
    fun `fuera de la imagen se clava el pixel del borde`() {
        // Medio pixel por fuera a cada lado no tiene vecino con el que mezclar.
        val w = 8
        val h = 8
        val src = damero(w, h, 1)
        assertEquals(src[0], PerspectiveMath.sampleBilinear(src, w, h, 0f, 0f), "esquina de arriba")
        assertEquals(
            src[w * h - 1], PerspectiveMath.sampleBilinear(src, w, h, 1f, 1f),
            "esquina de abajo"
        )
    }

    @Test
    fun `una doble exposicion a la misma resolucion no desenfoca la segunda foto`() {
        // Con mezcla normal y opacidad 1 el resultado ES la 2a foto, asi que el contraste
        // tiene que salir intacto. Con la cuenta vieja: 100 -> 66,75 con celdas de 2 px.
        val w = 400
        val h = 300
        val segunda = damero(w, h, 2)
        val base = IntArray(w * h) { 0xFF808080.toInt() }

        FrameMath.applyDoubleExpo(base, segunda, w, h, w, h, "normal", 1f)

        assertEquals(contraste(segunda), contraste(base), 0.01, "el contraste del damero")
        assertTrue(base.contentEquals(segunda), "y pixel a pixel es la misma imagen")
    }

    @Test
    fun `el giro de cabeza no toca los pixeles lejos de la cara`() {
        // El desplazamiento de la malla decae a 0 pasado el radio de la cara, asi que
        // ahi el remuestreo es la identidad. Antes esa zona salia borrosa sin motivo.
        val w = 200
        val h = 200
        val src = damero(w, h, 2)
        val edit = Edit.HeadPose(
            leftEye = ControlPoint(0.1f, 0.1f),
            rightEye = ControlPoint(0.2f, 0.1f),
            mouth = ControlPoint(0.15f, 0.2f),
            yawDeg = 20f
        )

        val out = HeadPoseMath.warp(src, w, h, edit)

        // Esquina opuesta a la cara, bien fuera del radio (eyeDist 0,1 -> radio 0,22).
        val lejos = IntArray(60 * 60) { i -> out[(140 + i / 60) * w + (140 + i % 60)] }
        val esperado = IntArray(60 * 60) { i -> src[(140 + i / 60) * w + (140 + i % 60)] }
        assertTrue(lejos.contentEquals(esperado), "la esquina lejos de la cara queda intacta")
    }
}

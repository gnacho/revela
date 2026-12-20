package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Los puntos que siembra el detector en Pose de cabeza (#162).
 *
 * Lo que hay que demostrar no es que las coordenadas sean unas concretas, es que con ellas
 * la herramienta YA FUNCIONA: antes de marcar los tres puntos a mano, [HeadPoseMath.warp]
 * devuelve una copia identica y los dos deslizadores no mueven un pixel.
 */
class HeadPoseSeedTest {

    private val caraCentrada = PortraitMath.Face(
        x = 0.5f,
        y = 0.45f,
        radius = 0.3f,
        eyeDistance = 0.2f,
        found = true
    )

    private fun pixel(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    /** Tablero para que el desplazamiento se note pixel a pixel. */
    private fun foto(w: Int, h: Int) = IntArray(w * h) { i ->
        val x = i % w
        val y = i / w
        if ((x / 4 + y / 4) % 2 == 0) pixel(240, 230, 210) else pixel(40, 50, 70)
    }

    @Test
    fun `sin cara no se siembra nada`() {
        assertNull(
            HeadPoseSeed.fromFace(PortraitMath.Face(found = false), 400, 300),
            "sin deteccion el panel tiene que seguir pidiendo los tres toques"
        )
        assertNull(
            HeadPoseSeed.fromFace(caraCentrada, 0, 300),
            "un lienzo sin ancho no da coordenadas"
        )
        assertNull(
            HeadPoseSeed.fromFace(caraCentrada.copy(eyeDistance = 0.001f), 400, 300),
            "una cara de dos pixeles deja los puntos amontonados"
        )
    }

    @Test
    fun `los dos ojos salen a la misma altura y la boca debajo`() {
        val p = assertNotNull(HeadPoseSeed.fromFace(caraCentrada, 400, 300))
        assertEquals(p.leftEye.y, p.rightEye.y, 1e-6f, "los ojos van en la misma linea")
        assertTrue(p.leftEye.x < p.rightEye.x, "el ojo izquierdo es el de la izquierda de la pantalla")
        assertTrue(p.mouth.y > p.leftEye.y, "la boca cae por debajo de los ojos")
        val centroOjos = (p.leftEye.x + p.rightEye.x) / 2f
        assertEquals(centroOjos, p.mouth.x, 1e-6f, "la boca esta centrada entre los ojos")
        assertEquals(0.5f, centroOjos, 1e-6f, "una cara centrada deja los ojos centrados")
    }

    @Test
    fun `los puntos nunca se van fuera del lienzo`() {
        // Una cara enorme pegada a la esquina de abajo deja la boca fuera del encuadre, y un
        // punto en 1.3 no se puede ni tocar para arrastrarlo.
        val pegada = PortraitMath.Face(x = 0.95f, y = 0.92f, radius = 0.8f, eyeDistance = 0.6f, found = true)
        val p = assertNotNull(HeadPoseSeed.fromFace(pegada, 400, 300))
        listOf(p.leftEye, p.rightEye, p.mouth).forEach {
            assertTrue(it.x in 0f..1f, "x fuera del lienzo: ${it.x}")
            assertTrue(it.y in 0f..1f, "y fuera del lienzo: ${it.y}")
        }
    }

    @Test
    fun `con los puntos sembrados la herramienta ya deforma`() {
        // Esta es la prueba de #162: sin los tres puntos, warp es una copia identica por
        // mucho que se gire el deslizador.
        val w = 200
        val h = 200
        val px = foto(w, h)
        val sinPuntos = HeadPoseMath.warp(px, w, h, Edit.HeadPose(yawDeg = 25f))
        assertTrue(px.contentEquals(sinPuntos), "sin puntos no deforma: ese era el problema")

        val p = assertNotNull(HeadPoseSeed.fromFace(caraCentrada, w, h))
        val conPuntos = HeadPoseMath.warp(
            px, w, h,
            Edit.HeadPose(p.leftEye, p.rightEye, p.mouth, yawDeg = 25f)
        )
        val tocados = px.indices.count { px[it] != conPuntos[it] }
        assertTrue(tocados > 0, "con los puntos del detector, girar 25 grados tiene que mover pixeles")
    }
}

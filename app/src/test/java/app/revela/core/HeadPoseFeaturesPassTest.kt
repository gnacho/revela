package app.revela.core

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Los tres retoques nuevos (#264) vistos desde el pase entero, no desde la formula.
 *
 * [HeadPoseFeaturesTest] comprueba las cuentas; aqui se comprueba que llegan al pixel: que
 * cada mando mueve algo, que lo mueve DONDE tiene que moverlo y que con todos a cero la
 * foto sale byte a byte como antes, que es lo unico que no puede fallar porque son las
 * sesiones ya guardadas.
 */
class HeadPoseFeaturesPassTest {

    private val n = 200

    /** Tablero fino: cualquier desplazamiento, por pequeno que sea, cambia pixeles. */
    private fun tablero(w: Int, h: Int) = IntArray(w * h) { i ->
        val x = i % w
        val y = i / w
        val v = if (((x / 4) + (y / 4)) % 2 == 0) 230 else 40
        (0xFF shl 24) or (v shl 16) or (v shl 8) or v
    }

    private val cara = Edit.HeadPose(
        leftEye = ControlPoint(0.42f, 0.40f),
        rightEye = ControlPoint(0.58f, 0.40f),
        mouth = ControlPoint(0.50f, 0.57f)
    )

    /** Cuantos pixeles cambian dentro de un circulo, en fracciones del lienzo. */
    private fun cambiosEn(
        a: IntArray,
        b: IntArray,
        fx: Float,
        fy: Float,
        fr: Float
    ): Int {
        var c = 0
        val cx = fx * n
        val cy = fy * n
        val r = fr * n
        for (y in 0 until n) {
            for (x in 0 until n) {
                val dx = x - cx
                val dy = y - cy
                if (dx * dx + dy * dy > r * r) continue
                val i = y * n + x
                if (abs((a[i] and 0xFF) - (b[i] and 0xFF)) > 8) c++
            }
        }
        return c
    }

    private fun cambiosFueraDe(
        a: IntArray,
        b: IntArray,
        fx: Float,
        fy: Float,
        fr: Float
    ): Int {
        var c = 0
        val cx = fx * n
        val cy = fy * n
        val r = fr * n
        for (y in 0 until n) {
            for (x in 0 until n) {
                val dx = x - cx
                val dy = y - cy
                if (dx * dx + dy * dy <= r * r) continue
                val i = y * n + x
                if (abs((a[i] and 0xFF) - (b[i] and 0xFF)) > 8) c++
            }
        }
        return c
    }

    @Test
    fun `una sesion de antes de los tres mandos sale igual que siempre`() {
        // Los campos nuevos nacen a cero al leer una sesion guardada: con los tres puntos
        // puestos y nada mas, el pase tiene que devolver la foto intacta.
        val src = tablero(n, n)
        val out = HeadPoseMath.warp(src, n, n, cara)
        assertTrue(src.contentEquals(out), "el pase ha tocado la foto sin que nadie se lo pida")
    }

    @Test
    fun `el tamano de la pupila mueve pixeles y solo alrededor de los ojos`() {
        val src = tablero(n, n)
        val out = HeadPoseMath.warp(src, n, n, cara.copy(pupilSize = 1f))
        val eyeDist = 0.16f
        val r = HeadPoseFeatures.PUPIL_RADIUS * eyeDist
        val enElOjo = cambiosEn(src, out, 0.42f, 0.40f, r)
        assertTrue(enElOjo > 20, "el ojo izquierdo no se ha movido ($enElOjo pixeles)")
        val enElOtro = cambiosEn(src, out, 0.58f, 0.40f, r)
        assertTrue(enElOtro > 20, "el ojo derecho no se ha movido ($enElOtro pixeles)")
        // La boca esta a 0,17 de los ojos, bastante mas que el radio del ojo: ahi no se
        // puede haber movido nada.
        assertEquals(
            0, cambiosEn(src, out, 0.50f, 0.57f, 0.03f),
            "agrandar los ojos ha movido la boca"
        )
    }

    @Test
    fun `la sonrisa mueve la boca y no los ojos`() {
        val src = tablero(n, n)
        val out = HeadPoseMath.warp(src, n, n, cara.copy(smile = 1f))
        val enLaBoca = cambiosEn(src, out, 0.50f, 0.57f, 0.06f)
        assertTrue(enLaBoca > 20, "la boca no se ha movido ($enLaBoca pixeles)")
        assertEquals(
            0, cambiosEn(src, out, 0.42f, 0.40f, 0.02f),
            "sonreir ha movido el ojo izquierdo"
        )
    }

    @Test
    fun `la focal mueve la cara y no el fondo`() {
        val src = tablero(n, n)
        val out = HeadPoseMath.warp(src, n, n, cara.copy(focalLength = 1f))
        val eyeDist = 0.16f
        val r = HeadPoseFeatures.FOCAL_RADIUS * eyeDist
        val enLaCara = cambiosEn(src, out, 0.50f, 0.48f, r * 0.8f)
        assertTrue(enLaCara > 100, "la cara no se ha movido ($enLaCara pixeles)")
        // El circulo de la focal esta centrado en la nariz, que cae entre los ojos y la
        // boca; fuera de el la foto es la de antes.
        //
        // El margen son dos celdas de la malla: los nodos de dentro del circulo llevan
        // desplazamiento y los de fuera no, y la interpolacion entre unos y otros reparte
        // un resto diminuto hasta una celda mas alla del borde. Es como funciona una malla,
        // no un efecto que se escape: con dos celdas de margen tiene que estar a cero.
        val celda = 2f / HeadPoseFeatures.meshResolution(r, 1f)
        val noseX = 0.50f
        val noseY = 0.40f + 0.16f * 0.55f
        assertEquals(
            0, cambiosFueraDe(src, out, noseX, noseY, r + celda),
            "la focal se ha salido de la cara"
        )
    }

    @Test
    fun `sin los tres puntos los mandos nuevos no hacen nada`() {
        // Igual que el giro: sin saber donde esta la cara no hay nada que deformar.
        val src = tablero(n, n)
        val suelto = Edit.HeadPose(pupilSize = 1f, smile = 1f, focalLength = 1f)
        assertTrue(src.contentEquals(HeadPoseMath.warp(src, n, n, suelto)))
        val medias = suelto.copy(leftEye = cara.leftEye, rightEye = cara.rightEye)
        assertTrue(src.contentEquals(HeadPoseMath.warp(src, n, n, medias)))
    }

    @Test
    fun `los tres mandos y el giro se pueden usar a la vez`() {
        // Se suman: cada uno aporta lo suyo y ninguno pisa a los demas.
        val src = tablero(n, n)
        val todo = cara.copy(yawDeg = 20f, pupilSize = 1f, smile = 1f, focalLength = 1f)
        val out = HeadPoseMath.warp(src, n, n, todo)
        val soloGiro = HeadPoseMath.warp(src, n, n, cara.copy(yawDeg = 20f))
        assertTrue(
            cambiosEn(soloGiro, out, 0.50f, 0.48f, 0.3f) > 100,
            "con los tres mandos encima sale lo mismo que con el giro solo"
        )
    }

    @Test
    fun `en una foto vertical el ojo tambien se mueve`() {
        // La malla divide los dos ejes en el mismo numero de trozos, asi que en un lienzo
        // alargado la celda es mas alta que ancha; si no se contara la proporcion, el
        // efecto del ojo se perderia justo aqui.
        val w = 120
        val h = 280
        val src = tablero(w, h)
        val out = HeadPoseMath.warp(src, w, h, cara.copy(pupilSize = 1f))
        var c = 0
        for (i in src.indices) if (abs((src[i] and 0xFF) - (out[i] and 0xFF)) > 8) c++
        assertTrue(c > 10, "en vertical el ojo no se ha movido ($c pixeles)")
    }
}

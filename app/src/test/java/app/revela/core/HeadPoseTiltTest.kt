package app.revela.core

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Pose de cabeza con la cabeza tumbada (#180).
 *
 * Los tres puntos dicen entre ellos donde esta la cabeza Y como esta inclinada, y el pase
 * se saltaba lo segundo: ponia la nariz siempre mas abajo en el lienzo y empujaba el giro
 * horizontal siempre hacia la derecha de la pantalla. Con una cabeza tumbada eso no la
 * giraba, la volcaba sobre una oreja.
 *
 * La prueba de fondo no es una formula, es una simetria: una cabeza inclinada y la misma
 * cabeza derecha tienen que salir una girada de la otra, porque girar la foto y girar la
 * cabeza son el mismo giro.
 */
class HeadPoseTiltTest {

    private val LADO = 160

    /** Degradado suave: al girarlo y volverlo a girar no aparecen escalones de muestreo. */
    private fun suave(w: Int, h: Int) = IntArray(w * h) { i ->
        val x = (i % w).toFloat() / w
        val y = (i / w).toFloat() / h
        val v = (40 + 170 * (0.5f + 0.5f * x) * (0.3f + 0.7f * y)).toInt().coerceIn(0, 255)
        (0xFF shl 24) or (v shl 16) or (v shl 8) or v
    }

    private fun giraPunto(p: ControlPoint, turns: Int) = when (((turns % 4) + 4) % 4) {
        1 -> ControlPoint(1f - p.y, p.x)
        2 -> ControlPoint(1f - p.x, 1f - p.y)
        3 -> ControlPoint(p.y, 1f - p.x)
        else -> p
    }

    private val derecha = Edit.HeadPose(
        leftEye = ControlPoint(0.42f, 0.40f),
        rightEye = ControlPoint(0.58f, 0.40f),
        mouth = ControlPoint(0.50f, 0.57f)
    )

    /** Diferencia media de brillo entre dos lienzos del mismo tamano. */
    private fun distancia(a: IntArray, b: IntArray): Float {
        var s = 0.0
        for (i in a.indices) s += abs((a[i] and 0xFF) - (b[i] and 0xFF))
        return (s / a.size).toFloat()
    }

    @Test
    fun `una cabeza tumbada sale igual que su gemela derecha, girada`() {
        // Lienzo cuadrado para que el giro de pixeles sea exacto y la unica diferencia
        // posible venga del pase.
        val n = LADO
        val src = suave(n, n)
        for ((yaw, pitch) in listOf(30f to 0f, 0f to 30f, -20f to 15f)) {
            val arriba = HeadPoseMath.warp(src, n, n, derecha.copy(yawDeg = yaw, pitchDeg = pitch))
            for (turns in 1..3) {
                val (girado, gw, gh) = FrameMath.rotateQuarter(src, n, n, turns)
                val tumbada = derecha.copy(
                    leftEye = giraPunto(derecha.leftEye!!, turns),
                    rightEye = giraPunto(derecha.rightEye!!, turns),
                    mouth = giraPunto(derecha.mouth!!, turns),
                    yawDeg = yaw,
                    pitchDeg = pitch
                )
                val deformado = HeadPoseMath.warp(girado, gw, gh, tumbada)
                // Se devuelve al derecho para poder compararlo pixel a pixel.
                val (vuelto, _, _) = FrameMath.rotateQuarter(deformado, gw, gh, 4 - turns)
                val d = distancia(arriba, vuelto)
                assertTrue(
                    d < 1.2f,
                    "yaw $yaw pitch $pitch, giro $turns: la cabeza tumbada sale distinta de la derecha ($d niveles de media)"
                )
            }
        }
    }

    @Test
    fun `el giro horizontal empuja por el eje de los ojos`() {
        // La medida que abrio la issue: con la cabeza tumbada el ojo se desplazaba igual
        // que con la cabeza derecha, o sea hacia la derecha de la PANTALLA, 90 grados fuera.
        val n = LADO
        val derechaMov = desplazamientoDelOjo(derecha.copy(yawDeg = 30f), n)
        assertTrue(
            abs(derechaMov.second) < abs(derechaMov.first) * 0.2f,
            "cabeza derecha: el empuje deberia ser casi todo horizontal, y fue $derechaMov"
        )
        val tumbada = derecha.copy(
            leftEye = giraPunto(derecha.leftEye!!, 1),
            rightEye = giraPunto(derecha.rightEye!!, 1),
            mouth = giraPunto(derecha.mouth!!, 1),
            yawDeg = 30f
        )
        val tumbadaMov = desplazamientoDelOjo(tumbada, n)
        assertTrue(
            abs(tumbadaMov.first) < abs(tumbadaMov.second) * 0.2f,
            "cabeza tumbada: el empuje deberia ser casi todo vertical, y fue $tumbadaMov"
        )
        // Y del mismo tamano: es el mismo giro de la misma cabeza.
        assertEquals(
            kotlin.math.hypot(derechaMov.first, derechaMov.second),
            kotlin.math.hypot(tumbadaMov.first, tumbadaMov.second),
            1.5f,
            "tumbada se mueve otra cantidad que derecha"
        )
    }

    /** Donde acaba una marca puesta sobre el ojo izquierdo, menos donde estaba, en PIXELES. */
    private fun desplazamientoDelOjo(e: Edit.HeadPose, w: Int, h: Int = w): Pair<Float, Float> {
        val marca = 0xFFFFFFFF.toInt()
        val px = IntArray(w * h)
        val ix = (e.leftEye!!.x * w).toInt()
        val iy = (e.leftEye.y * h).toInt()
        px[iy * w + ix] = marca
        val out = HeadPoseMath.warp(px, w, h, e)
        var mejor = -1
        var top = 0
        out.forEachIndexed { i, c -> val b = c and 0xFF; if (b > top) { top = b; mejor = i } }
        assertTrue(mejor >= 0, "la marca se ha perdido")
        return ((mejor % w) - ix).toFloat() to ((mejor / w) - iy).toFloat()
    }

    @Test
    fun `en un lienzo alargado los dos deslizadores mueven lo mismo`() {
        // La otra mitad del mismo fallo: la cuenta se hacia mezclando fracciones de x con
        // fracciones de y, asi que en un lienzo que no fuera cuadrado el giro horizontal y
        // el vertical movian cantidades distintas de pixeles, y la cara se deformaba
        // estirada. Son el mismo giro de la misma cabeza: tienen que mover lo mismo.
        val w = 240
        val h = 120
        val yaw = desplazamientoDelOjo(derecha.copy(yawDeg = 30f), w, h)
        val pitch = desplazamientoDelOjo(derecha.copy(pitchDeg = 30f), w, h)
        assertTrue(abs(yaw.first) > 2f, "el giro horizontal no ha movido nada: $yaw")
        assertEquals(
            kotlin.math.hypot(yaw.first, yaw.second),
            kotlin.math.hypot(pitch.first, pitch.second),
            1.5f,
            "horizontal movio $yaw px y vertical $pitch px"
        )
    }

    @Test
    fun `en un lienzo cuadrado y con la cabeza derecha sale lo de siempre`() {
        // El caso comun no se puede mover: son las sesiones ya guardadas. Estos dos numeros
        // estan medidos con la version de antes, sobre un lienzo cuadrado.
        val n = 200
        val e = Edit.HeadPose(
            leftEye = ControlPoint(0.42f, 0.40f),
            rightEye = ControlPoint(0.58f, 0.40f),
            mouth = ControlPoint(0.50f, 0.57f),
            yawDeg = 30f
        )
        val (dx, dy) = desplazamientoDelOjo(e, n)
        assertEquals(7f, dx, 0.5f, "el empuje horizontal ha cambiado en el caso comun")
        assertEquals(0f, dy, 0.5f, "el empuje vertical ha cambiado en el caso comun")
    }

    /** Cuanto se mueve una marca puesta en (fx, fy), en pixeles. */
    private fun movimientoEn(e: Edit.HeadPose, n: Int, fx: Float, fy: Float): Float {
        val marca = 0xFFFFFFFF.toInt()
        val ix = (fx * n).toInt().coerceIn(0, n - 1)
        val iy = (fy * n).toInt().coerceIn(0, n - 1)
        val px = IntArray(n * n)
        px[iy * n + ix] = marca
        val out = HeadPoseMath.warp(px, n, n, e)
        var mejor = -1
        var top = 0
        out.forEachIndexed { i, c -> val b = c and 0xFF; if (b > top) { top = b; mejor = i } }
        assertTrue(mejor >= 0, "la marca se ha perdido")
        return kotlin.math.hypot((mejor % n - ix).toFloat(), (mejor / n - iy).toFloat())
    }

    @Test
    fun `la nariz va hacia la barbilla, no hacia abajo del lienzo`() {
        // La nariz es el punto que mas se mueve de los cuatro, asi que se la encuentra
        // mirando donde el pase empuja mas fuerte. Con la cabeza tumbada tiene que estar
        // hacia la barbilla; donde la ponia antes, mas abajo en el lienzo, hay una mejilla.
        val n = 240
        val tumbada = derecha.copy(
            leftEye = giraPunto(derecha.leftEye!!, 1),
            rightEye = giraPunto(derecha.rightEye!!, 1),
            mouth = giraPunto(derecha.mouth!!, 1),
            yawDeg = 30f
        )
        val le = tumbada.leftEye!!
        val re = tumbada.rightEye!!
        val sep = kotlin.math.hypot(re.x - le.x, re.y - le.y)
        val medX = (le.x + re.x) / 2f
        val medY = (le.y + re.y) / 2f
        // Hacia la barbilla: perpendicular al eje de los ojos, del lado de la boca.
        var bx = -(re.y - le.y) / sep
        var by = (re.x - le.x) / sep
        if ((tumbada.mouth!!.x - medX) * bx + (tumbada.mouth.y - medY) * by < 0f) { bx = -bx; by = -by }

        val enLaNariz = movimientoEn(tumbada, n, medX + bx * sep * 0.55f, medY + by * sep * 0.55f)
        val dondeEstaba = movimientoEn(tumbada, n, medX, medY + sep * 0.55f)
        assertTrue(
            enLaNariz > dondeEstaba + 1f,
            "la nariz empuja $dondeEstaba px en la mejilla y solo $enLaNariz px donde esta de verdad"
        )
    }

    @Test
    fun `la boca decide donde esta la barbilla`() {
        // Los mismos ojos con la boca al otro lado son una cabeza del reves, y el giro
        // vertical tiene que empujar al otro lado. Si la perpendicular se eligiera sola, sin
        // mirar la boca, las dos saldrian iguales.
        val n = LADO
        val src = suave(n, n)
        val abajo = derecha.copy(pitchDeg = 30f)
        val arriba = derecha.copy(mouth = ControlPoint(0.50f, 0.23f), pitchDeg = 30f)
        val a = HeadPoseMath.warp(src, n, n, abajo)
        val b = HeadPoseMath.warp(src, n, n, arriba)
        assertTrue(
            distancia(a, b) > 1f,
            "con la boca arriba o abajo sale lo mismo: no se esta mirando donde esta la boca"
        )
    }
}

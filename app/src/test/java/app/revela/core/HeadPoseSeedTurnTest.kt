package app.revela.core

import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * La siembra de Pose de cabeza en una foto girada (#178).
 *
 * Los tres puntos se guardan en fracciones del lienzo QUE SE VE: ahi los pone el dedo del
 * usuario y de ahi los lee el pase. La cara, en cambio, llega medida sobre la foto sin
 * girar, asi que [app.revela.MainActivity] la gira antes de sembrar. Aqui se fija la parte
 * que vive en el nucleo: que [HeadPoseSeed.fromFace] acepte una cara ya girada y que los
 * tres puntos salgan donde esta la cabeza, tumbada o no.
 *
 * Antes de esto la siembra devolvia null en los giros impares, porque media la separacion de
 * los ojos en horizontal y a un cuarto de vuelta los ojos quedan uno ENCIMA del otro.
 */
class HeadPoseSeedTurnTest {

    private val MARCA = 0xFFFF0000.toInt()

    private val cara = PortraitMath.Face(
        x = 0.34f,
        y = 0.40f,
        radius = 0.20f,
        eyeDistance = 0.12f,
        found = true
    )

    private val W = 160
    private val H = 120

    /** El lienzo que queda tras girar [turns] cuartos. */
    private fun lienzo(turns: Int) = if (turns % 2 == 0) W to H else H to W

    /** Donde acaba el pixel (ix, iy) tras girar el lienzo, en pixeles del lienzo girado. */
    private fun pixelGirado(ix: Int, iy: Int, turns: Int): Pair<Float, Float> {
        val px = IntArray(W * H)
        px[iy * W + ix] = MARCA
        val (r, rw, _) = FrameMath.rotateQuarter(px, W, H, turns)
        val i = r.indexOfFirst { it == MARCA }
        assertTrue(i >= 0, "la marca se perdio al girar $turns cuartos")
        return (i % rw + 0.5f) to (i / rw + 0.5f)
    }

    @Test
    fun `la siembra sobrevive a un cuarto de vuelta`() {
        // Este era el sintoma: con la cara tumbada no se sembraba NADA, asi que la
        // herramienta volvia a pedir los tres toques a mano justo en las fotos giradas.
        for (turns in 0..3) {
            val (cw, ch) = lienzo(turns)
            assertNotNull(
                HeadPoseSeed.fromFace(cara.turned(turns, W, H), cw, ch),
                "giro $turns: la siembra se ha caido"
            )
        }
        // Y la guarda de la cara de dos pixeles sigue en pie, que es para lo que estaba: lo
        // que no puede es dispararse solo porque los ojos esten en vertical.
        assertNull(
            HeadPoseSeed.fromFace(cara.copy(eyeDistance = 0.001f).turned(1, W, H), H, W),
            "una cara de dos pixeles sigue sin dar puntos agarrables"
        )
    }

    @Test
    fun `sembrar sobre el lienzo gira la cara y cambia los ejes`() {
        // La pantalla le pasa la cara tal y como sale del detector y el giro de la geometria,
        // y espera los puntos listos para guardarlos. Si esto se olvidara de girar, la
        // siembra volveria a caer a un tercio de ancho de los ojos.
        for (turns in 0..3) {
            val (cw, ch) = lienzo(turns)
            val sobreLienzo = assertNotNull(
                HeadPoseSeed.fromFaceOnCanvas(cara, W, H, turns),
                "giro $turns: no ha sembrado"
            )
            assertEquals(
                HeadPoseSeed.fromFace(cara.turned(turns, W, H), cw, ch), sobreLienzo,
                "giro $turns: no coincide con sembrar a mano la cara girada"
            )
            if (turns % 2 == 1) {
                // Y lo que hacia antes (la cara sin girar, sobre el lienzo sin cambiar de
                // ejes) tiene que quedar lejos: ese es el tamano del fallo.
                val antes = assertNotNull(HeadPoseSeed.fromFace(cara, W, H))
                val lejos = hypot(
                    antes.leftEye.x - sobreLienzo.leftEye.x,
                    antes.leftEye.y - sobreLienzo.leftEye.y
                )
                assertTrue(
                    lejos > 0.2f,
                    "giro $turns: la siembra nueva salio a $lejos de la vieja, o sea donde la vieja"
                )
            }
        }
        // Un giro de cero y una vuelta entera tienen que dar lo mismo que la siembra de
        // siempre, para que las sesiones guardadas se abran como se guardaron.
        assertEquals(HeadPoseSeed.fromFace(cara, W, H), HeadPoseSeed.fromFaceOnCanvas(cara, W, H, 0))
        assertEquals(HeadPoseSeed.fromFace(cara, W, H), HeadPoseSeed.fromFaceOnCanvas(cara, W, H, 4))
        assertEquals(
            HeadPoseSeed.fromFaceOnCanvas(cara, W, H, 3), HeadPoseSeed.fromFaceOnCanvas(cara, W, H, -1),
            "un cuarto hacia atras es tres hacia delante"
        )
    }

    @Test
    fun `los ojos sembrados caen donde caen los ojos al girar`() {
        // La correspondencia no es una formula mia: el ojo tiene que acabar donde acaba el
        // pixel que tenia debajo, y quien decide eso es FrameMath.rotateQuarter.
        val ojosBase = cara.eyes(W, H)
        for (turns in 0..3) {
            val (cw, ch) = lienzo(turns)
            val p = assertNotNull(HeadPoseSeed.fromFace(cara.turned(turns, W, H), cw, ch))
            val sembrados = listOf(p.leftEye, p.rightEye).map { it.x * cw to it.y * ch }
            val esperados = ojosBase.map { (ox, oy) ->
                pixelGirado(ox.toInt().coerceIn(0, W - 1), oy.toInt().coerceIn(0, H - 1), turns)
            }
            esperados.zip(sembrados).forEachIndexed { i, (esperado, real) ->
                assertEquals(esperado.first, real.first, 2f, "giro $turns, ojo $i: x fuera de sitio")
                assertEquals(esperado.second, real.second, 2f, "giro $turns, ojo $i: y fuera de sitio")
            }
        }
    }

    @Test
    fun `la boca cae por el lado de la barbilla`() {
        // "Debajo de los ojos" no es "mas abajo en el lienzo": es la perpendicular al eje de
        // los ojos, del lado contrario a la coronilla. Con la cabeza tumbada sale de lado, y
        // sumarle altura en el lienzo la dejaba en una oreja.
        for (turns in 0..3) {
            val (cw, ch) = lienzo(turns)
            val girada = cara.turned(turns, W, H)
            val p = assertNotNull(HeadPoseSeed.fromFace(girada, cw, ch))
            val izq = p.leftEye.x * cw to p.leftEye.y * ch
            val der = p.rightEye.x * cw to p.rightEye.y * ch
            val boca = p.mouth.x * cw to p.mouth.y * ch
            val medioX = (izq.first + der.first) / 2f
            val medioY = (izq.second + der.second) / 2f
            val sep = hypot(der.first - izq.first, der.second - izq.second)

            // A la distancia de siempre, medida en separaciones de ojos.
            assertEquals(
                sep * HeadPoseSeed.MOUTH_BELOW_EYES,
                hypot(boca.first - medioX, boca.second - medioY),
                1f,
                "giro $turns: la boca no esta a la distancia de siempre"
            )
            // Y en perpendicular al eje de los ojos.
            val ejeX = (der.first - izq.first) / sep
            val ejeY = (der.second - izq.second) / sep
            assertEquals(
                0f,
                (boca.first - medioX) * ejeX + (boca.second - medioY) * ejeY,
                1f,
                "giro $turns: la boca se ha ido hacia un ojo"
            )
            // Del lado contrario a la coronilla: los ojos estan entre el centro de la cara y
            // la coronilla, asi que ese vector apunta a la coronilla.
            val coronillaX = medioX - girada.x * cw
            val coronillaY = medioY - girada.y * ch
            assertTrue(
                (boca.first - medioX) * coronillaX + (boca.second - medioY) * coronillaY < 0f,
                "giro $turns: la boca ha salido por la coronilla"
            )
        }
    }

    @Test
    fun `sin giro la siembra es exactamente la de antes`() {
        // El default tiene que reproducir el render anterior al pixel: una cara derecha deja
        // los ojos en horizontal y la boca justo debajo, centrada.
        val p = assertNotNull(HeadPoseSeed.fromFace(cara, W, H))
        assertEquals(p.leftEye.y, p.rightEye.y, 1e-6f, "los ojos de una cara derecha van a la misma altura")
        assertTrue(p.leftEye.x < p.rightEye.x, "el ojo izquierdo sigue siendo el de la izquierda")
        val sep = (p.rightEye.x - p.leftEye.x) * W
        assertEquals(cara.eyeDistance * W, sep, 0.01f, "la separacion de ojos no es la que dice la cara")
        assertEquals((p.leftEye.x + p.rightEye.x) / 2f, p.mouth.x, 1e-6f, "la boca estaba centrada entre los ojos")
        assertEquals(
            p.leftEye.y * H + sep * HeadPoseSeed.MOUTH_BELOW_EYES,
            p.mouth.y * H,
            0.01f,
            "la boca estaba a 1.05 separaciones por debajo"
        )
    }
}

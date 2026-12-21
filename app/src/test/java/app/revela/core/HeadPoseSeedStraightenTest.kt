package app.revela.core

import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Pose de cabeza siembra sobre el lienzo enderezado (#185).
 *
 * Hermana de [HeadPoseSeedTurnTest], que hizo lo mismo con los cuartos de vuelta. Los
 * renderizadores hornean el enderezado y ademas RECORTAN al rectangulo inscrito, asi que el
 * lienzo que ve el usuario esta girado un angulo cualquiera y es mas pequeno, mientras que la
 * cara viene medida sobre la foto recta. Sembrando con la cara sin convertir, medido a 10
 * grados, el ojo izquierdo caia a 3,24 separaciones de ojos del ojo.
 *
 * Lo que se fija no es la formula: se marcan los dos ojos en la foto, se hornea el enderezado
 * igual que lo hornea el renderizador y se mira DONDE HAN IDO A PARAR, que es la unica forma
 * de que el test no pueda equivocarse de la misma manera que el codigo.
 */
class HeadPoseSeedStraightenTest {

    private val OJO_IZQ = 0xFF00FF00.toInt()
    private val OJO_DER = 0xFF0000FF.toInt()

    private val cara = PortraitMath.Face(
        x = 0.30f, y = 0.26f, radius = 0.18f, eyeDistance = 0.10f, found = true
    )

    @Test
    fun `los dos ojos sembrados caen sobre los ojos de la foto enderezada`() {
        val w = 800
        val h = 600
        // Una cara lo bastante adentro: las dos marcas tienen que caber ENTERAS en el
        // recorte, porque si el borde se come un trozo el centro de lo que queda se desplaza
        // hacia dentro y entonces lo que falla es la medida y no el mapeo. Que una cara
        // pegada al borde no deje puntos fuera del lienzo lo mira otro test.
        val cara = cara.copy(x = 0.42f, y = 0.40f)
        for (grados in listOf(5f, 10f, -10f, 20f, -25f)) {
            val (izqPx, derPx) = cara.eyes(w, h)
            // Dos marcas distinguibles: si el arreglo confundiera los ojos entre si, una
            // sola no lo notaria.
            val lienzo = CanvasBakeFake.conMarca(w, h, izqPx.first / w, izqPx.second / h, 5f, OJO_IZQ)
            val der = CanvasBakeFake.conMarca(w, h, derPx.first / w, derPx.second / h, 5f, OJO_DER)
            for (i in lienzo.indices) if (der[i] != 0) lienzo[i] = der[i]

            val (horneado, hw, hh) = CanvasBakeFake.endereza(lienzo, w, h, grados)
            val dondeIzq = assertNotNull(
                CanvasBakeFake.centroDe(horneado, hw, OJO_IZQ),
                "a $grados grados la marca del ojo izquierdo se ha salido del recorte"
            )
            val dondeDer = assertNotNull(
                CanvasBakeFake.centroDe(horneado, hw, OJO_DER),
                "a $grados grados la marca del ojo derecho se ha salido del recorte"
            )

            val p = assertNotNull(
                HeadPoseSeed.fromFaceOnCanvas(cara, w, h, 0, grados),
                "a $grados grados no se ha sembrado nada"
            )
            // Medio pixel de la rejilla del remuestreo mas el redondeo del recorte.
            val tol = 2.5f / hw
            assertEquals(dondeIzq.first, p.leftEye.x, tol, "a $grados grados la x del ojo izquierdo no cuadra")
            assertEquals(dondeIzq.second, p.leftEye.y, tol, "a $grados grados la y del ojo izquierdo no cuadra")
            assertEquals(dondeDer.first, p.rightEye.x, tol, "a $grados grados la x del ojo derecho no cuadra")
            assertEquals(dondeDer.second, p.rightEye.y, tol, "a $grados grados la y del ojo derecho no cuadra")
        }
    }

    @Test
    fun `los ojos sembrados quedan inclinados los mismos grados`() {
        // No basta con moverlos: la cabeza queda TORCIDA, y si los dos puntos salen
        // horizontales el usuario tiene que recolocar los tres aunque el primero cuadre.
        val w = 800
        val h = 600
        val recto = assertNotNull(HeadPoseSeed.fromFaceOnCanvas(cara, w, h, 0, 0f))
        val anguloRecto = angulo(recto, w, h)
        for (grados in listOf(10f, -25f)) {
            val rad = (grados * Math.PI / 180.0).toFloat()
            val (iw, ih) = GeometryMath.largestInscribed(w.toFloat(), h.toFloat(), rad, w.toFloat() / h)
            val torcido = assertNotNull(HeadPoseSeed.fromFaceOnCanvas(cara, w, h, 0, grados))
            val giro = angulo(torcido, iw.roundToInt(), ih.roundToInt()) - anguloRecto
            assertEquals(
                grados.toDouble(), giro, 1.0,
                "a $grados grados el eje de los ojos sembrados gira $giro"
            )
        }
    }

    @Test
    fun `la boca sembrada sigue al lado de la barbilla`() {
        // La boca se deduce perpendicular al eje de los ojos, asi que tiene que girar con
        // ellos: si se quedara "hacia abajo del lienzo", con 25 grados saldria del lado
        // equivocado de la cara y el giro de cabeza empujaria hacia la oreja.
        val w = 800
        val h = 600
        for (grados in listOf(0f, 10f, -25f)) {
            val p = assertNotNull(HeadPoseSeed.fromFaceOnCanvas(cara, w, h, 0, grados))
            val rad = (grados * Math.PI / 180.0).toFloat()
            val (fiw, fih) = GeometryMath.largestInscribed(w.toFloat(), h.toFloat(), rad, w.toFloat() / h)
            val iw = fiw.roundToInt()
            val ih = fih.roundToInt()
            val ejeX = (p.rightEye.x - p.leftEye.x) * iw
            val ejeY = (p.rightEye.y - p.leftEye.y) * ih
            val centroX = (p.leftEye.x + p.rightEye.x) / 2f * iw
            val centroY = (p.leftEye.y + p.rightEye.y) / 2f * ih
            val haciaBocaX = p.mouth.x * iw - centroX
            val haciaBocaY = p.mouth.y * ih - centroY
            // Perpendicular al eje de los ojos: el producto escalar con el eje es cero.
            val sep = hypot(ejeX, ejeY)
            val proyeccion = (haciaBocaX * ejeX + haciaBocaY * ejeY) / sep
            assertEquals(
                0f, proyeccion, sep * 0.05f,
                "a $grados grados la boca se va de lado respecto al eje de los ojos"
            )
            assertEquals(
                sep * HeadPoseSeed.MOUTH_BELOW_EYES, hypot(haciaBocaX, haciaBocaY), sep * 0.05f,
                "a $grados grados la boca no esta a la distancia de siempre"
            )
        }
    }

    @Test
    fun `sin enderezado se siembra exactamente lo de siempre`() {
        // El caso comun. Un angulo de cero tiene que dejar el resultado bit a bit como estaba,
        // porque si no, cualquier foto sin enderezar cambiaria de siembra al instalar esto.
        val w = 800
        val h = 600
        for (turns in 0..3) {
            val cw = if (turns % 2 == 0) w else h
            val ch = if (turns % 2 == 0) h else w
            val antes = assertNotNull(HeadPoseSeed.fromFace(cara.turned(turns, w, h), cw, ch))
            val ahora = assertNotNull(HeadPoseSeed.fromFaceOnCanvas(cara, w, h, turns, 0f))
            assertEquals(antes, ahora, "con $turns cuartos y cero grados la siembra ha cambiado")
        }
    }

    @Test
    fun `los cuartos y el enderezado se componen en ese orden`() {
        // El lienzo se hornea girando los cuartos y DESPUES enderezando el resultado, asi que
        // la cara tiene que recorrer los dos pasos en ese mismo orden.
        //
        // Los angulos de la lista no son decorado. A 15 grados los dos ordenes dan
        // EXACTAMENTE el mismo resultado en todas las proporciones que se prueban aqui, asi
        // que con ese solo angulo invertir el orden no rompia nada. A 5 grados se separan,
        // hasta 0,088 del lienzo. Asi que el angulo pequeno es el que convierte esto en una
        // prueba, y es ademas el caso REAL: un enderezado tipico son dos o tres grados.
        for ((w, h) in listOf(800 to 600, 333 to 777, 1600 to 900)) {
            for (grados in listOf(5f, 15f, -22f, 40f)) {
                for (turns in 1..3) {
                    val cw = if (turns % 2 == 0) w else h
                    val ch = if (turns % 2 == 0) h else w
                    val aMano = assertNotNull(
                        HeadPoseSeed.fromFace(cara.turned(turns, w, h).straightened(grados, cw, ch), cw, ch)
                    )
                    val p = assertNotNull(HeadPoseSeed.fromFaceOnCanvas(cara, w, h, turns, grados))
                    assertEquals(aMano, p, "en ${w}x$h con $turns cuartos y $grados grados el orden no cuadra")
                }
            }
        }
    }

    @Test
    fun `da igual medir sobre el lienzo girado que sobre el recortado`() {
        // Por que `fromFaceOnCanvas` no calcula el recorte: el recorte conserva la proporcion,
        // y tanto `straightened` como `fromFace` dividen por el mismo lado del que salen, asi
        // que cualquier par de dimensiones con esa proporcion da las mismas fracciones.
        // Repetir aqui la cuenta del inscrito seria trabajo para llegar al mismo numero.
        val w = 800
        val h = 600
        for (grados in listOf(7f, 20f, -30f)) {
            val rad = (grados * Math.PI / 180.0).toFloat()
            val (fiw, fih) = GeometryMath.largestInscribed(w.toFloat(), h.toFloat(), rad, w.toFloat() / h)
            val iw = fiw.roundToInt()
            val ih = fih.roundToInt()
            val porElRecortado = assertNotNull(
                HeadPoseSeed.fromFace(cara.straightened(grados, iw, ih), iw, ih)
            )
            val porElGirado = assertNotNull(HeadPoseSeed.fromFaceOnCanvas(cara, w, h, 0, grados))
            assertEquals(
                porElRecortado.leftEye.x, porElGirado.leftEye.x, 0.002f,
                "a $grados grados medir por el recortado da otra x"
            )
            assertEquals(
                porElRecortado.leftEye.y, porElGirado.leftEye.y, 0.002f,
                "a $grados grados medir por el recortado da otra y"
            )
            assertEquals(
                porElRecortado.mouth.y, porElGirado.mouth.y, 0.002f,
                "a $grados grados medir por el recortado mueve la boca"
            )
        }
    }

    @Test
    fun `sin cara no se siembra nada aunque haya enderezado`() {
        assertNull(
            HeadPoseSeed.fromFaceOnCanvas(PortraitMath.Face(found = false), 800, 600, 0, 20f),
            "sin cara no se deberia inventar una siembra"
        )
        assertNull(
            HeadPoseSeed.fromFaceOnCanvas(cara.copy(eyeDistance = 0.0005f), 800, 600, 0, 20f),
            "una cara de un pixel de ancho no deberia sembrar tres puntos amontonados"
        )
    }

    @Test
    fun `los puntos sembrados se quedan dentro del lienzo`() {
        // Una cara en una esquina con el enderezado puesto se va mas alla del borde del
        // recorte, y un punto en 1,2 no se puede arrastrar porque no hay donde tocarlo.
        for (grados in listOf(20f, -40f, 45f)) {
            for (f in listOf(cara.copy(x = 0.03f, y = 0.03f), cara.copy(x = 0.97f, y = 0.96f))) {
                val p = assertNotNull(HeadPoseSeed.fromFaceOnCanvas(f, 800, 600, 0, grados))
                for ((nombre, punto) in listOf("ojo izq" to p.leftEye, "ojo der" to p.rightEye, "boca" to p.mouth)) {
                    assertTrue(
                        punto.x in 0f..1f && punto.y in 0f..1f,
                        "a $grados grados el $nombre de ${f.x}/${f.y} cae fuera: ${punto.x}/${punto.y}"
                    )
                }
            }
        }
    }

    private fun angulo(p: HeadPoseSeed.Points, w: Int, h: Int): Double = Math.toDegrees(
        kotlin.math.atan2(
            ((p.rightEye.y - p.leftEye.y) * h).toDouble(),
            ((p.rightEye.x - p.leftEye.x) * w).toDouble()
        )
    )
}

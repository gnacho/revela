package app.revela.core

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * La cara se endereza con el lienzo (#179).
 *
 * Hermana de [FaceTurnTest]. Los renderizadores hornean el enderezado DESPUES de los cuartos
 * de vuelta y ademas recortan el resultado al rectangulo inscrito, asi que al pase de Retrato
 * le llegaba un lienzo girado un angulo cualquiera y mas pequeno, con una cara que seguia
 * hablando del lienzo recto: el foco caia bastante por debajo de la cara y el ovalo media de
 * menos, porque el lado corto habia encogido y el radio va en fracciones de el.
 *
 * El sentido del giro no se fija aqui con una formula, se fija con un caso que ya esta
 * anclado a los pixeles: enderezar 90 grados un lienzo cuadrado es un cuarto de vuelta, y de
 * los cuartos de vuelta responde [FrameMath.rotateQuarter].
 */
class FaceStraightenTest {

    private val cara = PortraitMath.Face(
        x = 0.28f, y = 0.22f, radius = 0.18f, eyeDistance = 0.09f, found = true
    )

    @Test
    fun `enderezar noventa grados un lienzo cuadrado es un cuarto de vuelta`() {
        // El unico angulo en el que las dos vias tienen que coincidir exactamente: en un
        // cuadrado el inscrito del giro de 90 grados es el cuadrado entero, asi que no hay
        // recorte que compensar y queda solo el sentido del giro.
        val n = 300
        for (f in listOf(cara, cara.copy(x = 0.7f, y = 0.1f), cara.copy(x = 0.5f, y = 0.5f))) {
            val porCuartos = f.turned(1, n, n)
            val porGrados = f.straightened(90f, n, n)
            assertEquals(porCuartos.x, porGrados.x, 0.002f, "la x de ${f.x}/${f.y} no cuadra")
            assertEquals(porCuartos.y, porGrados.y, 0.002f, "la y de ${f.x}/${f.y} no cuadra")
        }
    }

    @Test
    fun `la cara no encoge al enderezar, solo encoge el lienzo`() {
        // El recorte se come parte del lienzo, asi que la MISMA cara pasa a ser una fraccion
        // mayor de el. Lo que no puede cambiar es cuanto mide en pixeles: si el radio se
        // dejara como estaba, el ovalo se quedaria corto justo en lo que el recorte quito.
        val w = 1600
        val h = 1200
        val radioPx = cara.radius * min(w, h)
        val sepPx = cara.eyeDistance * w
        for (grados in listOf(5f, 20f, -20f, 45f)) {
            val rad = (grados * Math.PI / 180.0).toFloat()
            val (iw, ih) = GeometryMath.largestInscribed(w.toFloat(), h.toFloat(), rad, w.toFloat() / h)
            val e = cara.straightened(grados, w, h)
            assertEquals(
                radioPx, e.radius * min(iw, ih), radioPx * 0.01f,
                "a $grados grados el radio pasa de $radioPx px a ${e.radius * min(iw, ih)} px"
            )
            assertEquals(
                sepPx, e.eyeDistance * iw, sepPx * 0.01f,
                "a $grados grados la separacion de ojos pasa de $sepPx px a ${e.eyeDistance * iw} px"
            )
        }
    }

    @Test
    fun `la cara acaba donde acaba el pixel que tenia debajo`() {
        // Con un angulo cualquiera y un lienzo que no es cuadrado, que es donde entra el
        // recorte. El lienzo enderezado se fabrica aqui, pixel a pixel, en vez de pedirselo
        // al Matrix de Android, que en la JVM no existe.
        val w = 400
        val h = 300
        for (grados in listOf(10f, 20f, -15f)) {
            // Caras lo bastante adentro: el disco de marca tiene que caber entero en el
            // recorte, porque si el borde se come un trozo el centro de lo que queda se
            // desplaza hacia dentro y lo que falla es la medida, no el mapeo.
            for (f in listOf(cara.copy(x = 0.35f, y = 0.38f), cara.copy(x = 0.62f, y = 0.6f))) {
                val px = pinta(w, h, f.x, f.y)
                val (horneado, hw, hh) = horneaEnderezado(px, w, h, grados)
                val (mx, my) = centroDeLaMarca(horneado, hw, hh)
                val e = f.straightened(grados, hw, hh)
                // Medio pixel de la rejilla del remuestreo, ni uno mas.
                assertEquals(mx, e.x, 1.5f / hw, "a $grados grados la x de ${f.x}/${f.y} no cuadra")
                assertEquals(my, e.y, 1.5f / hh, "a $grados grados la y de ${f.x}/${f.y} no cuadra")
            }
        }
    }

    @Test
    fun `los ojos se inclinan con el lienzo`() {
        // La cara no solo se mueve, tambien queda torcida: con el enderezado puesto el eje de
        // los ojos forma esos mismos grados con el de antes. Si se moviera sin inclinarse, los
        // dos puntos de brillo de los ojos caerian fuera de ellos en cuanto la cara fuera
        // grande.
        val n = 400
        val rectos = cara.eyes(n, n)
        for (grados in listOf(12f, -30f)) {
            val e = cara.straightened(grados, n, n)
            // Los ojos se piden sobre el lienzo que de verdad llega al pase, que es el
            // RECORTADO: es mas pequeno, y por eso la cara ocupa en el mas fraccion.
            val rad = (grados * Math.PI / 180.0).toFloat()
            val (fiw, fih) = GeometryMath.largestInscribed(n.toFloat(), n.toFloat(), rad, 1f)
            val torcidos = e.eyes(fiw.roundToInt(), fih.roundToInt())
            val a = Math.toDegrees(
                kotlin.math.atan2(
                    (rectos[1].second - rectos[0].second).toDouble(),
                    (rectos[1].first - rectos[0].first).toDouble()
                )
            )
            val b = Math.toDegrees(
                kotlin.math.atan2(
                    (torcidos[1].second - torcidos[0].second).toDouble(),
                    (torcidos[1].first - torcidos[0].first).toDouble()
                )
            )
            assertEquals(grados.toDouble(), b - a, 0.5, "a $grados grados el eje de los ojos gira ${b - a}")
            // Y siguen separados lo mismo en pixeles: inclinarse no es alejarse.
            val sepRecta = hypot(rectos[1].first - rectos[0].first, rectos[1].second - rectos[0].second)
            val sepTorcida = hypot(torcidos[1].first - torcidos[0].first, torcidos[1].second - torcidos[0].second)
            assertEquals(sepRecta, sepTorcida, sepRecta * 0.02f, "a $grados grados los ojos se separan distinto")
        }
    }

    @Test
    fun `el pase de retrato sigue a la cara enderezada`() {
        // De punta a punta por la tuberia, con el mismo truco del cuadrado: pintar sobre un
        // lienzo girado un cuarto y decirle al pase que han sido 90 grados de enderezado
        // tiene que dar lo mismo que decirle que ha sido un cuarto de vuelta.
        val n = 160
        val base = IntArray(n * n) { 0xFF808080.toInt() }
        val edit = Edit.Portrait(
            strength = 1f, smoothing = 0f, eyes = 0f, spotlight = 1f,
            faceX = 0.3f, faceY = 0.25f, faceRadius = 0.22f, eyeDistance = 0.1f, faceFound = true
        )
        val (girado, gw, gh) = FrameMath.rotateQuarter(base, n, n, 1)

        val porCuartos = girado.copyOf()
        FramePipeline.apply(porCuartos, gw, gh, EditStack(), listOf(edit), quarterTurns = 1)
        val porGrados = girado.copyOf()
        FramePipeline.apply(porGrados, gw, gh, EditStack(), listOf(edit), straightenDeg = 90f)
        val sinNada = girado.copyOf()
        FramePipeline.apply(sinNada, gw, gh, EditStack(), listOf(edit))

        val a = centroDelCambio(porCuartos, girado, gw, gh)
        val b = centroDelCambio(porGrados, girado, gw, gh)
        val c = centroDelCambio(sinNada, girado, gw, gh)
        assertEquals(a.first, b.first, 0.01f, "el foco cae en $a por cuartos y en $b por grados")
        assertEquals(a.second, b.second, 0.01f, "el foco cae en $a por cuartos y en $b por grados")
        // Y que la comparacion no sea trivial: sin contarselo, el foco cae en otro sitio.
        assertTrue(
            hypot(c.first - a.first, c.second - a.second) > 0.1f,
            "sin enderezado el foco ya caia en $c, asi que el test no prueba nada"
        )
    }

    @Test
    fun `sin enderezado no se toca nada y el apano sin cara tampoco`() {
        // El default tiene que reproducir el render anterior exactamente: son las sesiones ya
        // guardadas. Y el apano de cuando no hay cara dice "el centro del encuadre", que sigue
        // siendo el centro despues de enderezar, asi que tampoco se mueve.
        assertSame(cara, cara.straightened(0f, 400, 300), "cero grados deberia devolver la misma cara")
        val sinCara = PortraitMath.Face(found = false)
        assertSame(sinCara, sinCara.straightened(20f, 400, 300), "el apano sin cara no deberia moverse")
        assertSame(cara, cara.straightened(20f, 0, 300), "un lienzo sin ancho no deberia mover la cara")
    }

    @Test
    fun `el centro del encuadre se queda en el centro`() {
        // El giro es alrededor del centro y el recorte va centrado: una cara justo en medio no
        // se entera. Es lo que hace que el apano sin cara no necesite tocarse.
        val centrada = cara.copy(x = 0.5f, y = 0.5f)
        for (grados in listOf(7f, 20f, -33f)) {
            val e = centrada.straightened(grados, 400, 300)
            assertEquals(0.5f, e.x, 1e-4f, "a $grados grados la x del centro se ha movido")
            assertEquals(0.5f, e.y, 1e-4f, "a $grados grados la y del centro se ha movido")
        }
    }

    // --- utilidades ---------------------------------------------------------------------

    private val MARCA = 0xFFFF0000.toInt()

    /** Un disco de marca en (fx, fy), que sobrevive al remuestreo por vecino mas cercano. */
    private fun pinta(w: Int, h: Int, fx: Float, fy: Float): IntArray {
        val px = IntArray(w * h) { 0xFF000000.toInt() }
        val cx = (fx * w).toInt()
        val cy = (fy * h).toInt()
        for (y in cy - 4..cy + 4) {
            for (x in cx - 4..cx + 4) {
                if (x in 0 until w && y in 0 until h && hypot((x - cx).toFloat(), (y - cy).toFloat()) <= 4f) {
                    px[y * w + x] = MARCA
                }
            }
        }
        return px
    }

    /**
     * Lo que hace `StraightenBake.apply`, sin Android: girar [deg] alrededor del centro y
     * recortar al inscrito, centrado. Se recorre el DESTINO y se busca de donde viene cada
     * pixel, que es la unica forma de no dejar agujeros.
     */
    private fun horneaEnderezado(px: IntArray, w: Int, h: Int, deg: Float): Triple<IntArray, Int, Int> {
        val rad = (deg * Math.PI / 180.0).toFloat()
        val (fiw, fih) = GeometryMath.largestInscribed(w.toFloat(), h.toFloat(), rad, w.toFloat() / h)
        val iw = fiw.roundToInt()
        val ih = fih.roundToInt()
        val c = cos(rad)
        val s = sin(rad)
        val out = IntArray(iw * ih)
        for (j in 0 until ih) {
            for (i in 0 until iw) {
                // Del destino al origen: el giro de vuelta.
                val dx = i - iw / 2f + 0.5f
                val dy = j - ih / 2f + 0.5f
                val ox = dx * c + dy * s + w / 2f - 0.5f
                val oy = -dx * s + dy * c + h / 2f - 0.5f
                val sx = ox.roundToInt()
                val sy = oy.roundToInt()
                out[j * iw + i] = if (sx in 0 until w && sy in 0 until h) px[sy * w + sx] else 0
            }
        }
        return Triple(out, iw, ih)
    }

    /** Centro del disco de marca, en fracciones. */
    private fun centroDeLaMarca(px: IntArray, w: Int, h: Int): Pair<Float, Float> {
        var sx = 0.0
        var sy = 0.0
        var n = 0
        px.forEachIndexed { i, c -> if (c == MARCA) { sx += i % w; sy += i / w; n++ } }
        assertTrue(n > 10, "la marca se ha perdido al enderezar: $n pixeles")
        return ((sx / n + 0.5) / w).toFloat() to ((sy / n + 0.5) / h).toFloat()
    }

    /** Centro de masa de lo que el pase ha cambiado, en fracciones. */
    private fun centroDelCambio(despues: IntArray, antes: IntArray, w: Int, h: Int): Pair<Float, Float> {
        var sx = 0.0
        var sy = 0.0
        var tot = 0.0
        for (i in antes.indices) {
            val d = abs((despues[i] and 0xFF) - (antes[i] and 0xFF)).toDouble()
            if (d < 2) continue
            sx += (i % w) * d
            sy += (i / w) * d
            tot += d
        }
        assertTrue(tot > 1.0, "el pase no ha cambiado nada")
        return (sx / tot / w).toFloat() to (sy / tot / h).toFloat()
    }
}

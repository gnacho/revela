package app.revela.core

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Los dos warps que mueven pixeles sin cambiar el tamaño del lienzo (#288).
 *
 * Aqui el viaje redondo no se hace con la matematica de la cara, como en [SourcePointTest],
 * sino contra el pase mismo, que es la referencia de verdad: la foto es una RAMPA en la que
 * cada pixel lleva escrito donde estaba - el rojo dice su x y el azul su y -, asi que el
 * color que el pase deja en un punto delata de donde lo saco. Si [SourcePoint] y el pase no
 * estan de acuerdo, el cuentagotas lee un pixel que no es el que se ve.
 */
class SourcePointWarpTest {

    private val w = 240
    private val h = 240

    /** Cada pixel lleva su propia posicion: rojo = x, azul = y. */
    private fun rampa(): IntArray = IntArray(w * h) { i ->
        val r = (i % w * 255f / (w - 1)).roundToInt()
        val b = (i / w * 255f / (h - 1)).roundToInt()
        (0xFF shl 24) or (r shl 16) or (0x80 shl 8) or b
    }

    /** Donde estaba, en pixeles, el pixel que acabo valiendo [p]. */
    private fun venia(p: Int): Pair<Float, Float> = Pair(
        ((p shr 16) and 0xFF) / 255f * (w - 1),
        (p and 0xFF) / 255f * (h - 1)
    )

    /** La pila aplicada de verdad, con los mismos pases que usa el pipeline. */
    private fun pase(edits: List<Edit>): Triple<IntArray, Int, Int> {
        var px = rampa()
        var cw = w
        var ch = h
        for (e in edits) {
            when (e) {
                is Edit.Expand -> {
                    val r = ExpandMath.expand(px, cw, ch, e.edges, e.fillMode)
                    px = r.first; cw = r.second; ch = r.third
                }
                is Edit.Perspective -> px = PerspectiveMath.warp(px, cw, ch, e.corners, e.fill)
                is Edit.HeadPose -> px = HeadPoseMath.warp(px, cw, ch, e)
                else -> {}
            }
        }
        return Triple(px, cw, ch)
    }

    /**
     * El desvio maximo, en pixeles de la foto, entre lo que dice [SourcePoint] y de donde el
     * pase saco el pixel de verdad. Solo por dentro: en el borde el muestreo clava el borde
     * y la rampa deja de decir de donde venia.
     */
    private fun desvio(edits: List<Edit>): Float {
        val (out, cw, ch) = pase(edits)
        var peor = 0f
        var mirados = 0
        for (y in 40 until ch - 40 step 20) {
            for (x in 40 until cw - 40 step 20) {
                val s = SourcePoint.of((x + 0.5f) / cw, (y + 0.5f) / ch, 0, 0f, edits, w, h)
                    ?: continue
                val (vx, vy) = venia(out[y * cw + x])
                peor = maxOf(peor, abs(s.first * w - 0.5f - vx), abs(s.second * h - 0.5f - vy))
                mirados++
            }
        }
        assertTrue(mirados > 40, "apenas se han mirado $mirados puntos")
        return peor
    }

    private val esquina = PerspectiveCorners(tlX = 0.20f)
    private val libre = PerspectiveCorners(tlY = 0.10f, trY = -0.02f, brY = 0.95f)
    private val cabeza = Edit.HeadPose(
        leftEye = ControlPoint(0.38f, 0.40f),
        rightEye = ControlPoint(0.62f, 0.40f),
        mouth = ControlPoint(0.50f, 0.62f),
        yawDeg = 30f
    )

    @Test
    fun `la perspectiva dice de donde saco el pase cada pixel`() {
        for (c in listOf(esquina, libre, PerspectiveCorners(tlX = 0.12f, trX = 0.88f))) {
            val d = desvio(listOf(Edit.Perspective(corners = c)))
            // Menos de un pixel y medio: lo que queda es el redondeo de la rampa a 8 bits,
            // que son 0,94 px por escalon.
            assertTrue(d < 1.5f, "se desvia $d px de donde el pase leyo, con $c")
        }
    }

    @Test
    fun `la pose de cabeza dice de donde saco el pase cada pixel`() {
        for (e in listOf(cabeza, cabeza.copy(pitchDeg = -20f), cabeza.copy(smile = 0.8f))) {
            val d = desvio(listOf(e))
            assertTrue(d < 1.5f, "se desvia $d px de donde el pase leyo")
        }
    }

    @Test
    fun `sin deshacer el warp el punto esta a varios pixeles, que es el fallo`() {
        // Lo que hacia main: leer el mismo punto de pantalla. Medido aqui para que el test
        // no pase por casualidad con un warp que no mueva nada.
        val out = PerspectiveMath.warp(rampa(), w, h, esquina)
        var peor = 0f
        for (y in 40 until h - 40 step 23) {
            for (x in 40 until w - 40 step 23) {
                val (vx, vy) = venia(out[y * w + x])
                peor = maxOf(peor, abs(x - vx), abs(y - vy))
            }
        }
        assertTrue(peor > 8f, "este warp apenas mueve nada ($peor px): no prueba nada")
    }

    @Test
    fun `un warp que no deforma deja el punto donde estaba`() {
        val quietos = listOf<Edit>(
            Edit.Perspective(corners = PerspectiveCorners.IDENTITY),
            Edit.HeadPose(),
            Edit.HeadPose(leftEye = ControlPoint(0.4f, 0.4f)),
            cabeza.copy(yawDeg = 0f)
        )
        for (e in quietos) {
            val d = SourcePoint.of((100 + 0.5f) / w, (140 + 0.5f) / h, 0, 0f, listOf(e), w, h)
                ?.let { Pair(it.first * w - 0.5f, it.second * h - 0.5f) }
            assertNotNull(d, "un warp que no deforma ha dicho que ahi no hay foto: $e")
            assertTrue(abs(d.first - 100f) < 0.01f && abs(d.second - 140f) < 0.01f, "$e movio el punto a $d")
        }
    }

    @Test
    fun `una pila mixta se deshace en su orden`() {
        // La misma perspectiva y el mismo Expand en los dos ordenes, cada uno contra su
        // propio pase. Deformar y luego agrandar no es lo mismo que agrandar y luego
        // deformar, asi que una vuelta que no respete el orden falla en uno de los dos.
        val p = Edit.Perspective(corners = libre)
        val x = Edit.Expand(edges = ExpandEdges(left = 0.3f, bottom = 0.2f))
        for (pila in listOf(listOf(p, x), listOf(x, p))) {
            val d = desvio(pila)
            assertTrue(d < 1.5f, "se desvia $d px con la pila ${pila.map { it.toolId }}")
        }
    }

    @Test
    fun `el warp va sobre el lienzo que tenia debajo, no sobre el final`() {
        // Con un Expand delante, la perspectiva deforma el lienzo YA agrandado. Si se le
        // preguntara por fracciones del lienzo de la foto, el punto saldria de otro sitio.
        val edits = listOf<Edit>(
            Edit.Expand(edges = ExpandEdges(left = 0.5f)),
            Edit.Perspective(corners = esquina)
        )
        val v = SourcePoint.of(0.8f, 0.5f, 0, 0f, edits, w, h)
        assertNotNull(v, "ha dicho que ahi no hay foto")
        assertTrue(v.first in 0f..1f && v.second in 0f..1f, "fuera de la foto: $v")
    }

    @Test
    fun `con relleno plano, fuera de la foto no hay color que leer`() {
        // El mando mete la esquina de arriba a la izquierda un 20%: esa franja de arriba se
        // queda sin foto y el pase la pinta del color elegido.
        val blanco = Edit.Perspective(corners = esquina, fill = ExpandFill.WHITE)
        val fuera = (0 until w step 8).mapNotNull { x ->
            if (SourcePoint.of((x + 0.5f) / w, 0.01f, 0, 0f, listOf(blanco), w, h) == null) x else null
        }
        assertTrue(fuera.isNotEmpty(), "ningun punto del borde de arriba ha salido como relleno")
        assertNotNull(
            SourcePoint.of(0.5f, 0.5f, 0, 0f, listOf(blanco), w, h),
            "el centro no es relleno"
        )
    }

    @Test
    fun `con el borde replicado siempre hay un pixel de la foto`() {
        // Sin relleno plano, lo que se ve fuera de la foto ES un pixel suyo, el del borde:
        // el cuentagotas puede leerlo porque es el color que el usuario esta viendo.
        val pegado = Edit.Perspective(corners = esquina)
        for (x in 0 until w step 8) {
            val v = SourcePoint.of((x + 0.5f) / w, 0.01f, 0, 0f, listOf(pegado), w, h)
            assertNotNull(v, "ha dicho que no hay foto donde el pase clava el borde")
            assertTrue(v.first in 0f..1f && v.second in 0f..1f, "fuera de la foto: $v")
        }
    }

    @Test
    fun `fuera de la foto, el warp se queda clavado en su borde`() {
        // Con un Expand por la derecha y la perspectiva encima, la esquina de arriba a la
        // izquierda se queda sin foto y el pase clava el borde: ahi se ve un pixel de la
        // foto y el cuentagotas tiene que poder leerlo.
        //
        // Lo que lo delata es que detras viene otro paso. Un punto que salga del warp con
        // coordenada negativa y llegue asi a deshacer el Expand se toma por relleno y el
        // panel contesta que ahi no hay foto, cuando lo que se ve es el borde.
        val edits = listOf<Edit>(
            Edit.Expand(edges = ExpandEdges(right = 0.3f)),
            Edit.Perspective(corners = esquina)
        )
        val v = SourcePoint.of(0.02f, 0.01f, 0, 0f, edits, w, h)
        assertNotNull(v, "ha dicho que no hay foto donde el pase clava el borde")
        assertTrue(v.first in 0f..1f && v.second in 0f..1f, "fuera de la foto: $v")
    }

    @Test
    fun `una capa que solo cambia el color no mueve el punto`() {
        // La pila llega entera, asi que hay que comprobar que lo que no es geometria se
        // ignora: si un Vignette o un Curves colara, el punto saldria movido.
        val sin = SourcePoint.of(0.3f, 0.7f, 1, 10f, listOf(Edit.Perspective(corners = esquina)), w, h)!!
        val con = SourcePoint.of(
            0.3f, 0.7f, 1, 10f,
            listOf(Edit.Vignette(), Edit.Perspective(corners = esquina), Edit.Noir()),
            w, h
        )!!
        assertTrue(
            abs(sin.first - con.first) < 1e-5f && abs(sin.second - con.second) < 1e-5f,
            "una capa de color ha movido el punto: $sin vs $con"
        )
    }

    @Test
    fun `el warp se combina con el giro y el enderezado`() {
        // Los tres juntos, que es donde se cruzan #285 y #288: el punto tiene que seguir
        // cayendo dentro de la foto y no en una esquina.
        val edits = listOf<Edit>(Edit.Perspective(corners = libre), cabeza)
        for (t in 0..3) {
            val v = SourcePoint.of(0.45f, 0.55f, t, 12f, edits, 1200, 800)
            assertNotNull(v, "turns=$t ha dicho que ahi no hay foto")
            assertTrue(v.first in 0.05f..0.95f && v.second in 0.05f..0.95f, "turns=$t fuera: $v")
        }
    }

    @Test
    fun `dos warps seguidos se deshacen los dos`() {
        // Deshacer solo el ultimo deja el punto a medio camino, asi que el desvio contra el
        // pase lo delata sin tener que comparar una pila con otra.
        val d = desvio(listOf(Edit.Perspective(corners = esquina), cabeza))
        assertTrue(d < 1.5f, "se desvia $d px con dos warps encadenados")
    }

    @Test
    fun `sin warps en la pila el punto sale como antes de 288`() {
        // La red de #285: una pila sin geometria que deforme tiene que dar exactamente lo
        // mismo que daba cuando SourcePoint solo sabia de Expand.
        for (t in 0..3) {
            val a = SourcePoint.of(0.3f, 0.7f, t, 8f, emptyList(), 1200, 800)
            val b = SourcePoint.of(
                0.3f, 0.7f, t, 8f, listOf(Edit.Vignette(), Edit.Noir()), 1200, 800
            )
            assertNotNull(a)
            assertTrue(abs(a.first - b!!.first) < 1e-6f && abs(a.second - b.second) < 1e-6f)
        }
        assertNull(
            SourcePoint.of(0.05f, 0.5f, 0, 0f, listOf(Edit.Expand(edges = ExpandEdges(left = 0.3f))), 1200, 800),
            "el relleno de Expand ha dejado de ser relleno"
        )
    }
}

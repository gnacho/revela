package app.revela.core

import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * El borde del pincel y de las mascaras (#272).
 *
 * El gaussiano se cortaba en el radio cuando todavia valia 0,25, asi que el contorno de
 * cada pincelada era un escalon: 0,2494 de densidad entre dos pixeles vecinos, 35 niveles
 * de gris con la exposicion a tope. En un pincel y en una mascara, el borde es justo lo
 * que no se tiene que ver.
 */
class BrushEdgeTest {

    private val w = 400
    private val h = 400

    private fun sello(radio: Float) = BrushMath.buildDensity(
        listOf(HealStroke(radiusNorm = radio, xs = listOf(0.5f), ys = listOf(0.5f))), w, h
    )

    private fun saltoMaximo(d: FloatArray): Float {
        var m = 0f
        val fila = (h / 2) * w
        for (x in 0 until w - 1) m = maxOf(m, abs(d[fila + x] - d[fila + x + 1]))
        return m
    }

    @Test
    fun `la densidad llega a cero en el borde en vez de saltar`() {
        val d = sello(0.2f)
        assertTrue(
            saltoMaximo(d) < 0.05f,
            "el contorno salta ${saltoMaximo(d)} de densidad entre dos pixeles vecinos"
        )
    }

    @Test
    fun `el escalon del borde encoge con el radio en vez de ser fijo`() {
        // Esto es lo que separa una caida de un corte. Antes el gaussiano se cortaba
        // siempre al mismo cuarto de su altura, asi que el escalon valia 0,25 con cualquier
        // radio: un pincel enorme tenia el contorno igual de duro que uno diminuto. Ahora
        // la caida reparte el desnivel entre los pixeles que haya, asi que cuanto mas
        // grande es la pincelada mas suave es su borde. Con el radio minimo, 2 px, no hay
        // donde repartir nada y el escalon es inevitable.
        val grande = saltoMaximo(sello(0.4f))
        val medio = saltoMaximo(sello(0.05f))
        val pequeno = saltoMaximo(sello(0.02f))
        assertTrue(
            grande < medio && medio < pequeno,
            "el escalon no depende del radio: $grande / $medio / $pequeno"
        )
        assertTrue(grande < 0.02f, "con un pincel de medio lienzo el borde salta $grande")
    }

    @Test
    fun `el centro de la pincelada sigue pintando del todo`() {
        // Suavizar el borde no puede costar intensidad en el medio: el pincel al maximo
        // tiene que seguir dando el efecto entero donde pasa el dedo.
        val d = sello(0.2f)
        assertEquals(1f, d[(h / 2) * w + w / 2], 0.001f)
    }

    @Test
    fun `la densidad baja de forma monotona del centro al borde`() {
        val d = sello(0.2f)
        val fila = (h / 2) * w
        var previo = d[fila + w / 2]
        for (x in w / 2 until w / 2 + 81) {
            val v = d[fila + x]
            assertTrue(v <= previo + 1e-5f, "la densidad sube en x=$x: $previo -> $v")
            previo = v
        }
        assertEquals(0f, previo, 0.02f, "al llegar al radio tendria que estar en cero")
    }

    @Test
    fun `fuera del radio no se pinta nada`() {
        val d = sello(0.2f)
        val r = 0.2f * 400f
        for (i in d.indices) {
            val dx = (i % w) - w / 2f
            val dy = (i / w) - h / 2f
            if (sqrt(dx * dx + dy * dy) > r + 1.5f) {
                assertEquals(0f, d[i], 0f, "hay densidad fuera del radio en $i")
            }
        }
    }

    @Test
    fun `a lo largo de un trazo la densidad no ondula`() {
        // Los sellos se solapan tomando el maximo, asi que si van muy separados el trazo
        // sale a rayas. Con el borde ya suavizado el paso entre sellos tiene que seguir
        // siendo bastante fino.
        val d = BrushMath.buildDensity(
            listOf(HealStroke(0.08f, listOf(0.2f, 0.8f), listOf(0.5f, 0.5f))), w, h
        )
        val fila = (h / 2) * w
        var mn = 2f
        var mx = 0f
        for (x in 120 until 280) {
            val v = d[fila + x]
            if (v < mn) mn = v
            if (v > mx) mx = v
        }
        assertTrue(mx - mn < 0.05f, "el trazo ondula un ${(mx - mn) * 100}%")
    }

    @Test
    fun `con el efecto a tope el contorno no se ve como un corte`() {
        val px = IntArray(w * h) { (0xFF shl 24) or (120 shl 16) or (120 shl 8) or 120 }
        BrushMath.applyValue(
            px, w, h, BrushMath.EXPOSURE,
            BrushMath.buildValue(
                listOf(BrushStrokes.Dab(HealStroke(0.2f, listOf(0.5f), listOf(0.5f)), 1f)), w, h
            )
        )
        val fila = (h / 2) * w
        var maxPx = 0
        for (x in 0 until w - 1) {
            maxPx = maxOf(maxPx, abs((px[fila + x] and 0xFF) - (px[fila + x + 1] and 0xFF)))
        }
        assertTrue(maxPx <= 8, "el contorno da un salto de $maxPx niveles de gris")
    }

    @Test
    fun `la mascara de capa hereda el mismo borde`() {
        // `LayerMask` construye su densidad con el mismo `buildDensity`, asi que el arreglo
        // tiene que llegarle gratis: una mascara con escalon se ve todavia mas que un
        // pincel, porque recorta un efecto entero.
        val mask = LayerMask(strokes = listOf(HealStroke(0.2f, listOf(0.5f), listOf(0.5f))))
        val d = MaskMath.density(mask, w, h) ?: error("la mascara no genero densidad")
        var m = 0f
        val fila = (h / 2) * w
        for (x in 0 until w - 1) m = maxOf(m, abs(d[fila + x] - d[fila + x + 1]))
        assertTrue(m < 0.05f, "el borde de la mascara salta $m")
    }
}

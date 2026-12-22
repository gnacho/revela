package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * El camino de vuelta del lienzo que se ve a la foto que se cargo (#285).
 *
 * La prueba de fondo es el viaje redondo: la ida se hace con la matematica que ya estaba
 * validada, la de [PortraitMath.Face], y la vuelta con [SourcePoint]. Si las dos no son la
 * misma cuenta en sentidos contrarios, el punto no vuelve a su sitio.
 */
class SourcePointTest {

    private val srcW = 1200
    private val srcH = 800

    private fun cara(x: Float, y: Float) = PortraitMath.Face(
        found = true, x = x, y = y, radius = 0.2f, eyeDistance = 0.1f
    )

    /** Donde acaba un punto de la foto en el lienzo, con la matematica de la cara. */
    private fun ida(
        x: Float,
        y: Float,
        turns: Int,
        deg: Float,
        expands: List<ExpandEdges> = emptyList()
    ): Pair<Float, Float> {
        var f = cara(x, y).turned(turns, srcW, srcH)
        val t = ((turns % 4) + 4) % 4
        var w = if (t % 2 == 1) srcH else srcW
        var h = if (t % 2 == 1) srcW else srcH
        if (deg != 0f) {
            val rad = Math.toRadians(deg.toDouble()).toFloat()
            val (iw, ih) = GeometryMath.largestInscribed(
                w.toFloat(), h.toFloat(), rad, w.toFloat() / h
            )
            f = f.straightened(deg, w, h)
            w = iw.toInt()
            h = ih.toInt()
        }
        for (e in expands) {
            if (e.isEmpty()) continue
            val (nw, nh) = ExpandMath.outputSize(w, h, e)
            val ec = e.clamped()
            val left = ((nw - w) * ec.left / (ec.left + ec.right).coerceAtLeast(1e-6f)).toInt()
            val top = ((nh - h) * ec.top / (ec.top + ec.bottom).coerceAtLeast(1e-6f)).toInt()
            f = f.expanded(left, top, w, h, nw, nh)
            w = nw
            h = nh
        }
        return Pair(f.x, f.y)
    }

    private fun vuelta(
        nx: Float,
        ny: Float,
        turns: Int,
        deg: Float,
        expands: List<ExpandEdges> = emptyList()
    ) = SourcePoint.of(nx, ny, turns, deg, expands.map { Edit.Expand(edges = it) }, srcW, srcH)

    private fun redondo(x: Float, y: Float, turns: Int, deg: Float, expands: List<ExpandEdges>) {
        val (cx, cy) = ida(x, y, turns, deg, expands)
        val v = vuelta(cx, cy, turns, deg, expands)
        assertTrue(v != null, "la vuelta ha dicho que es relleno y era un punto de la foto")
        assertEquals(x, v.first, 0.01f, "x con turns=$turns deg=$deg")
        assertEquals(y, v.second, 0.01f, "y con turns=$turns deg=$deg")
    }

    @Test
    fun `sin geometria el punto es el mismo`() {
        val v = vuelta(0.3f, 0.7f, 0, 0f)
        assertEquals(0.3f, v!!.first, 1e-5f)
        assertEquals(0.7f, v.second, 1e-5f)
    }

    @Test
    fun `viaje redondo con los cuatro cuartos de vuelta`() {
        for (t in 0..3) {
            redondo(0.25f, 0.75f, t, 0f, emptyList())
            redondo(0.9f, 0.1f, t, 0f, emptyList())
        }
    }

    @Test
    fun `un cuarto a la derecha cruza la foto, que es el fallo medido`() {
        // Con la foto girada un cuarto, el cuadrante de arriba a la izquierda se ve arriba a
        // la derecha. Tocarlo ahi tiene que leer de la izquierda de la foto, no de la
        // derecha: esta es la medida de la issue, donde el calido daba la respuesta del frio.
        val v = vuelta(0.75f, 0.25f, 1, 0f)!!
        assertTrue(v.first < 0.5f, "ha leido de la mitad derecha de la foto: ${v.first}")
        assertTrue(v.second < 0.5f, "ha leido de la mitad de abajo de la foto: ${v.second}")
        // Sin el arreglo esto seria (0.75, 0.25), el cuadrante de enfrente.
        assertEquals(0.25f, v.first, 0.01f)
        assertEquals(0.25f, v.second, 0.01f)
    }

    @Test
    fun `viaje redondo con el enderezado`() {
        for (deg in listOf(-20f, -5f, 5f, 20f)) {
            redondo(0.5f, 0.5f, 0, deg, emptyList())
            redondo(0.4f, 0.6f, 0, deg, emptyList())
        }
    }

    @Test
    fun `viaje redondo con giro y enderezado a la vez`() {
        redondo(0.35f, 0.65f, 1, 12f, emptyList())
        redondo(0.35f, 0.65f, 3, -12f, emptyList())
    }

    @Test
    fun `viaje redondo con Expand`() {
        val e = listOf(ExpandEdges(left = 0.3f, top = 0.1f))
        redondo(0.5f, 0.5f, 0, 0f, e)
        redondo(0.2f, 0.8f, 0, 0f, e)
        redondo(0.5f, 0.5f, 1, 0f, e)
    }

    @Test
    fun `viaje redondo con dos Expand por el mismo lado`() {
        // Dos margenes seguidos por la izquierda. Los margenes se restan, asi que el punto
        // sale igual en cualquier orden, pero los limites de cada paso NO: deshechos del
        // primero al ultimo, un punto a 0.95 del lienzo final se toma por relleno cuando es
        // foto, porque se mide contra el lienzo pequeno antes de haberle quitado su margen.
        val e = listOf(ExpandEdges(left = 0.4f), ExpandEdges(left = 0.4f))
        redondo(0.9f, 0.5f, 0, 0f, e)
        redondo(0.6f, 0.2f, 0, 0f, e)
    }

    @Test
    fun `viaje redondo con los tres a la vez`() {
        val e = listOf(ExpandEdges(left = 0.2f, bottom = 0.2f), ExpandEdges(right = 0.15f))
        redondo(0.45f, 0.55f, 2, 8f, e)
    }

    @Test
    fun `el centro sigue siendo el centro`() {
        // Giro, enderezado y Expand simetrico conservan el centro, asi que es el punto fijo
        // que delata un signo cambiado sin depender de la ida.
        for (t in 0..3) {
            val v = vuelta(0.5f, 0.5f, t, 15f, listOf(ExpandEdges(0.2f, 0.2f, 0.2f, 0.2f)))!!
            assertEquals(0.5f, v.first, 0.01f, "x con turns=$t")
            assertEquals(0.5f, v.second, 0.01f, "y con turns=$t")
        }
    }

    @Test
    fun `el relleno de Expand no tiene color que leer`() {
        // Un margen del 30% por la izquierda: el 23% izquierdo del lienzo nuevo es relleno.
        val e = listOf(ExpandEdges(left = 0.3f))
        assertNull(vuelta(0.05f, 0.5f, 0, 0f, e), "el relleno ha devuelto un punto de la foto")
        assertTrue(vuelta(0.5f, 0.5f, 0, 0f, e) != null, "el centro no es relleno")
    }

    @Test
    fun `una foto sin tamano no devuelve nada`() {
        assertNull(SourcePoint.of(0.5f, 0.5f, 0, 0f, emptyList<Edit>(), 0, 800))
        assertNull(SourcePoint.of(0.5f, 0.5f, 0, 0f, emptyList<Edit>(), 1200, 0))
    }

    @Test
    fun `las fracciones se quedan dentro de la foto`() {
        for (t in 0..3) for (deg in listOf(0f, 18f)) {
            for (nx in listOf(0f, 0.5f, 1f)) for (ny in listOf(0f, 0.5f, 1f)) {
                val v = vuelta(nx, ny, t, deg) ?: continue
                assertTrue(v.first in 0f..1f && v.second in 0f..1f, "fuera de la foto: $v")
            }
        }
    }
}

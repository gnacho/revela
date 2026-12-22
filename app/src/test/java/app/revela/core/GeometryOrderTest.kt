package app.revela.core

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Donde cae lo que se pinta cuando la pila lleva una deformacion geometrica (#273).
 *
 * El pase geometrico corria al final de todo, asi que Head pose arrastraba el pincel, el
 * parche y los puntos selectivos: el trazo se guardaba bien pero el efecto salia en otro
 * sitio. Medido en el emulador: 49 px a la derecha y 63 px arriba sobre una caja de foto
 * de 664 px de alto.
 */
class GeometryOrderTest {

    private val w = 240
    private val h = 160

    /** Un damero, para que cualquier deformacion se note al comparar. */
    private fun base(): IntArray = IntArray(w * h) { i ->
        val v = 60 + ((i % w) / 8 + (i / w) / 8) % 3 * 40
        (0xFF shl 24) or (v shl 16) or (v shl 8) or v
    }

    /** Lo mismo que hace la vista previa: pase de marco y despues pase geometrico. */
    private fun render(edits: List<Edit>): Triple<IntArray, Int, Int> {
        val px = base()
        FramePipeline.apply(px, w, h, EditStack(edits), edits)
        return GeometryPass.apply(px, w, h, edits)
    }

    private val cabeza = Edit.HeadPose(
        leftEye = ControlPoint(0.35f, 0.40f),
        rightEye = ControlPoint(0.65f, 0.40f),
        mouth = ControlPoint(0.50f, 0.62f),
        yawDeg = 22f,
        pitchDeg = -18f
    )

    private val trazo = HealStroke(
        radiusNorm = 0.07f,
        xs = listOf(0.48f, 0.52f),
        ys = listOf(0.50f, 0.50f)
    )

    private fun pincel(amount: Float = 1f) = Edit.Brush(
        param = BrushMath.EXPOSURE,
        amount = amount,
        strokes = listOf(trazo),
        amounts = listOf(amount)
    )

    /** Centro de masas de lo que cambia entre dos marcos, en fracciones del lienzo. */
    private fun centro(a: IntArray, b: IntArray, ancho: Int): Pair<Float, Float>? {
        var sx = 0L
        var sy = 0L
        var n = 0
        for (i in a.indices) {
            if (abs((a[i] and 0xFF) - (b[i] and 0xFF)) > 4) {
                sx += i % ancho
                sy += i / ancho
                n++
            }
        }
        val alto = a.size / ancho
        return if (n == 0) null else Pair(sx.toFloat() / n / ancho, sy.toFloat() / n / alto)
    }

    @Test
    fun `lo pintado despues de head pose sale donde se pinto`() {
        val soloCabeza = render(listOf(cabeza))
        val conPincel = render(listOf(cabeza, pincel()))
        val c = centro(soloCabeza.first, conPincel.first, soloCabeza.second)
            ?: error("el pincel no pinto nada")
        assertTrue(
            abs(c.first - 0.5f) < 0.03f && abs(c.second - 0.5f) < 0.03f,
            "el trazo se pinto en el centro y el efecto salio en (${c.first}, ${c.second})"
        )
    }

    @Test
    fun `lo pintado despues de perspective sale donde se pinto`() {
        val persp = Edit.Perspective(
            corners = PerspectiveCorners(tlX = 0.12f, trX = -0.12f)
        )
        val solo = render(listOf(persp))
        val con = render(listOf(persp, pincel()))
        val c = centro(solo.first, con.first, solo.second) ?: error("el pincel no pinto nada")
        assertTrue(
            abs(c.first - 0.5f) < 0.04f && abs(c.second - 0.5f) < 0.04f,
            "el efecto salio en (${c.first}, ${c.second}) en vez de en el centro"
        )
    }

    @Test
    fun `lo pintado ANTES de head pose si se deforma con ella`() {
        // Es el otro lado de la misma moneda y tiene que seguir pasando: si la pintura se
        // puso antes, forma parte de la foto y la deformacion se la lleva, igual que al
        // resto de los pixeles.
        val soloPincel = render(listOf(pincel()))
        val deformado = render(listOf(pincel(), cabeza))
        val limpio = render(listOf(cabeza))
        val c = centro(limpio.first, deformado.first, limpio.second)
            ?: error("el pincel no pinto nada")
        assertTrue(
            abs(c.first - 0.5f) > 0.03f || abs(c.second - 0.5f) > 0.03f,
            "la pintura de debajo tendria que haberse movido con la deformacion"
        )
        assertTrue(
            centro(soloPincel.first, deformado.first, w) != null,
            "deformar tiene que cambiar algo"
        )
    }

    @Test
    fun `el warp se aplica una sola vez`() {
        // El peligro del reparto entre el bucle y el pase final es justamente este: que los
        // dos crean que les toca y la foto salga deformada dos veces.
        val porElPipeline = render(listOf(cabeza)).first
        val unaVez = HeadPoseMath.warp(base(), w, h, cabeza)
        assertTrue(
            porElPipeline.contentEquals(unaVez),
            "el marco no coincide con una sola pasada del warp"
        )
    }

    @Test
    fun `el parche tambien cae donde se paso el dedo`() {
        val hueco = Edit.Heal(strokes = listOf(trazo))
        val solo = render(listOf(cabeza))
        val con = render(listOf(cabeza, hueco))
        val c = centro(solo.first, con.first, solo.second) ?: error("el parche no toco nada")
        assertTrue(
            abs(c.first - 0.5f) < 0.04f && abs(c.second - 0.5f) < 0.04f,
            "el parche salio en (${c.first}, ${c.second})"
        )
    }

    @Test
    fun `un punto selectivo tambien`() {
        val punto = Edit.Selective(
            points = listOf(ControlPoint(0.5f, 0.5f, brightness = 1f, radius = 0.12f))
        )
        val solo = render(listOf(cabeza))
        val con = render(listOf(cabeza, punto))
        val c = centro(solo.first, con.first, solo.second) ?: error("el punto no toco nada")
        assertTrue(
            abs(c.first - 0.5f) < 0.04f && abs(c.second - 0.5f) < 0.04f,
            "el punto salio en (${c.first}, ${c.second})"
        )
    }

    @Test
    fun `sin expand el pase final ya no toca la geometria`() {
        val px = base()
        FramePipeline.apply(px, w, h, EditStack(listOf(cabeza)), listOf(cabeza))
        val antes = px.copyOf()
        val despues = GeometryPass.apply(px, w, h, listOf(cabeza)).first
        assertTrue(antes.contentEquals(despues), "el pase final ha vuelto a deformar")
    }

    @Test
    fun `con expand en la pila los warps siguen yendo al final`() {
        // Expand cambia el tamano del lienzo y de momento sigue sacado al final, asi que
        // mientras este en la pila los warps tienen que esperarle: hacerlos antes
        // invertiria el orden de los dos (#275).
        val expand = Edit.Expand(edges = ExpandEdges(left = 0.2f), fill = ExpandFill.MIRROR)
        assertTrue(GeometryPass.warpsAlFinal(listOf(expand, cabeza)))
        assertEquals(false, GeometryPass.warpsAlFinal(listOf(cabeza)))

        val px = base()
        val edits = listOf(expand, cabeza)
        FramePipeline.apply(px, w, h, EditStack(edits), edits)
        assertTrue(px.contentEquals(base()), "el bucle no tenia que haber deformado nada")

        val (f, fw, fh) = GeometryPass.apply(px, w, h, edits)
        val expandido = ExpandMath.expand(base(), w, h, expand.edges, expand.fillMode)
        assertEquals(expandido.second, fw)
        assertEquals(expandido.third, fh)
        assertTrue(
            f.contentEquals(HeadPoseMath.warp(expandido.first, fw, fh, cabeza)),
            "con expand el orden tiene que seguir siendo expand y luego el warp"
        )
    }

    @Test
    fun `con expand en la pila perspective tampoco se adelanta`() {
        // La misma guarda que head pose, y hace falta comprobarla aparte: si solo se vigila
        // una de las dos, la otra se aplica en el bucle Y otra vez en el pase final, o sea
        // dos deformaciones encima de la foto.
        val expand = Edit.Expand(edges = ExpandEdges(top = 0.2f), fill = ExpandFill.MIRROR)
        val persp = Edit.Perspective(corners = PerspectiveCorners(tlX = 0.12f, trX = -0.12f))
        val edits = listOf(expand, persp)

        val px = base()
        FramePipeline.apply(px, w, h, EditStack(edits), edits)
        assertTrue(px.contentEquals(base()), "el bucle no tenia que haber deformado nada")

        val (f, fw, fh) = GeometryPass.apply(px, w, h, edits)
        val expandido = ExpandMath.expand(base(), w, h, expand.edges, expand.fillMode)
        assertTrue(
            f.contentEquals(
                PerspectiveMath.warp(expandido.first, fw, fh, persp.corners, persp.fill)
            ),
            "con expand la perspectiva tiene que ir despues y una sola vez"
        )
    }

    @Test
    fun `un expand vacio no cuenta como expand`() {
        // `warpsAlFinal` mira el contenido, no el tipo: una capa de Expand sin bordes no
        // cambia el lienzo, asi que no hay motivo para retrasar los warps.
        assertEquals(
            false,
            GeometryPass.warpsAlFinal(listOf(Edit.Expand(edges = ExpandEdges()), cabeza))
        )
    }
}

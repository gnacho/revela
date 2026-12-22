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

    /** Lo mismo que hace la vista previa: un solo pase, que ya devuelve el lienzo. */
    private fun render(edits: List<Edit>): Triple<IntArray, Int, Int> =
        FramePipeline.apply(base(), w, h, EditStack(edits), edits)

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
    fun `expand antes del warp en la pila sale expand y luego el warp`() {
        // Expand tambien va en su sitio de la pila (#275). Con el delante, el warp tiene que
        // caer sobre el lienzo YA expandido, que es lo unico que hacia bien el pase final.
        val expand = Edit.Expand(edges = ExpandEdges(left = 0.2f), fill = ExpandFill.MIRROR)
        val (f, fw, fh) = render(listOf(expand, cabeza))
        val expandido = ExpandMath.expand(base(), w, h, expand.edges, expand.fillMode)
        assertEquals(expandido.second, fw)
        assertEquals(expandido.third, fh)
        assertTrue(
            f.contentEquals(HeadPoseMath.warp(expandido.first, fw, fh, cabeza)),
            "con expand delante el orden tiene que ser expand y luego el warp"
        )
    }

    @Test
    fun `el warp antes de expand en la pila sale al reves`() {
        // Y este es el caso que el pase final no sabia hacer: con el warp delante, lo que se
        // expande es la foto YA deformada, asi que el margen replica el borde deformado. Los
        // dos resultados tienen que ser distintos o el orden de la pila no se respeta.
        val expand = Edit.Expand(edges = ExpandEdges(left = 0.2f), fill = ExpandFill.MIRROR)
        val (f, fw, fh) = render(listOf(cabeza, expand))
        val deformado = HeadPoseMath.warp(base(), w, h, cabeza)
        val esperado = ExpandMath.expand(deformado, w, h, expand.edges, expand.fillMode)
        assertEquals(esperado.second, fw)
        assertEquals(esperado.third, fh)
        assertTrue(f.contentEquals(esperado.first), "con el warp delante hay que deformar primero")

        val alReves = render(listOf(expand, cabeza)).first
        assertTrue(!f.contentEquals(alReves), "el orden de la pila no cambia nada")
    }

    @Test
    fun `con expand en la pila perspective tampoco se adelanta ni se repite`() {
        // Hace falta comprobar los dos warps por separado: si solo se arregla uno, el otro
        // se puede quedar aplicandose dos veces o ninguna.
        val expand = Edit.Expand(edges = ExpandEdges(top = 0.2f), fill = ExpandFill.MIRROR)
        val persp = Edit.Perspective(corners = PerspectiveCorners(tlX = 0.12f, trX = -0.12f))
        val (f, fw, fh) = render(listOf(expand, persp))
        val expandido = ExpandMath.expand(base(), w, h, expand.edges, expand.fillMode)
        assertEquals(expandido.second, fw)
        assertEquals(expandido.third, fh)
        assertTrue(
            f.contentEquals(
                PerspectiveMath.warp(expandido.first, fw, fh, persp.corners, persp.fill)
            ),
            "con expand delante la perspectiva va despues y una sola vez"
        )
    }

    @Test
    fun `lo pintado despues de expand cae en el lienzo expandido`() {
        // El motivo de #275 visto desde la mano del usuario: el trazo se guarda en
        // fracciones de lo que se ve en pantalla, que es el lienzo YA expandido. Si el
        // expand se deja para el final, el pincel se aplica sobre el lienzo de antes y el
        // efecto sale corrido hacia un lado, ademas de no poder tocar el margen.
        val expand = Edit.Expand(edges = ExpandEdges(left = 0.4f), fill = ExpandFill.MIRROR)
        val solo = render(listOf(expand))
        val con = render(listOf(expand, pincel()))
        assertEquals(solo.second, con.second, "el lienzo no puede cambiar por pintar")
        val c = centro(solo.first, con.first, solo.second) ?: error("el pincel no pinto nada")
        assertTrue(
            abs(c.first - 0.5f) < 0.04f && abs(c.second - 0.5f) < 0.04f,
            "el trazo se pinto en el centro de lo que se ve y el efecto salio en (${c.first}, ${c.second})"
        )
    }

    @Test
    fun `un expand vacio deja el lienzo como estaba`() {
        // Una capa de Expand sin bordes es lo que queda al poner la herramienta a cero, y no
        // tiene que cambiar ni el tamano ni un solo pixel.
        val (f, fw, fh) = render(listOf(Edit.Expand(edges = ExpandEdges()), cabeza))
        assertEquals(w, fw)
        assertEquals(h, fh)
        assertTrue(
            f.contentEquals(HeadPoseMath.warp(base(), w, h, cabeza)),
            "un expand vacio ha tocado algo"
        )
    }
}

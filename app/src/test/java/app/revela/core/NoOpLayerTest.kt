package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Capas sin efecto (#312).
 *
 * Perspectiva y Ampliar son las dos unicas herramientas que se abren SIN cambiar nada de
 * la foto, asi que confirmarlas sin tocar nada no es una decision del usuario sobre un
 * efecto que esta viendo: es una capa identidad que se colaba en la pila, salia listada en
 * `View edits` y gastaba un paso de deshacer. Vineta y Desenfoque son el contraejemplo que
 * mantiene honesta la regla: esas si ensenan su efecto por defecto nada mas abrirse.
 */
class NoOpLayerTest {

    private val deformada = PerspectiveCorners(tlX = 0.17f, tlY = 0.18f)

    @Test
    fun `una perspectiva identidad no entra en la pila`() {
        val s = EditStack()
        assertFalse(s.apply(Edit.Perspective()))
        assertEquals(emptyList(), s.edits)
        assertFalse(s.canUndo)
    }

    @Test
    fun `una perspectiva identidad no entra aunque traiga modo y relleno`() {
        val s = EditStack()
        assertFalse(s.apply(Edit.Perspective(mode = "tilt", fill = ExpandFill.WHITE)))
        assertEquals(emptyList(), s.edits)
    }

    @Test
    fun `una perspectiva deformada si entra`() {
        val s = EditStack()
        assertTrue(s.apply(Edit.Perspective(corners = deformada)))
        assertEquals(1, s.edits.size)
        assertTrue(s.canUndo)
    }

    @Test
    fun `volver a la identidad QUITA la perspectiva que ya habia`() {
        val s = EditStack()
        s.apply(Edit.Perspective(corners = deformada))
        assertTrue(s.apply(Edit.Perspective()))
        assertEquals(emptyList(), s.edits)
    }

    @Test
    fun `quitar la perspectiva es un paso de deshacer que la devuelve`() {
        val s = EditStack()
        val capa = Edit.Perspective(corners = deformada)
        s.apply(capa)
        s.apply(Edit.Perspective())
        assertTrue(s.undo())
        assertEquals(listOf<Edit>(capa), s.edits)
    }

    @Test
    fun `al quitar la perspectiva se va tambien su mascara`() {
        val s = EditStack()
        s.apply(Edit.Perspective(corners = deformada))
        val id = s.layerIds.single()
        s.setMask(
            id,
            LayerMask(strokes = listOf(HealStroke(radiusNorm = 0.1f, xs = listOf(0.5f), ys = listOf(0.5f))))
        )
        assertTrue(s.maskFor(id) != null)
        s.apply(Edit.Perspective())
        assertEquals(null, s.maskFor(id))
        assertTrue(s.layerMasks.isEmpty())
    }

    @Test
    fun `una ampliacion sin bordes no entra en la pila`() {
        val s = EditStack()
        assertFalse(s.apply(Edit.Expand(fill = ExpandFill.EDGE)))
        assertEquals(emptyList(), s.edits)
    }

    @Test
    fun `una ampliacion con un solo borde si entra`() {
        val s = EditStack()
        assertTrue(s.apply(Edit.Expand(edges = ExpandEdges(right = 0.2f))))
        assertEquals(1, s.edits.size)
    }

    /** Lo que escribe la herramienta al confirmarla recien abierta, medido en #312. */
    private val vinetaDeFabrica = Edit.Vignette(strength = 0.5f)
    private val desenfoqueDeFabrica = Edit.LensBlur(strength = 0.5f, radius = 0.35f, transition = 0.35f)

    @Test
    fun `la vineta de fabrica SI entra, que es el efecto que ensena al abrirse`() {
        val s = EditStack()
        assertTrue(s.apply(vinetaDeFabrica))
        assertEquals(1, s.edits.size)
    }

    @Test
    fun `el desenfoque de fabrica SI entra`() {
        val s = EditStack()
        assertTrue(s.apply(desenfoqueDeFabrica))
        assertEquals(1, s.edits.size)
    }

    @Test
    fun `una capa sin efecto no borra la capa de OTRA herramienta`() {
        val s = EditStack()
        s.apply(vinetaDeFabrica)
        assertFalse(s.apply(Edit.Perspective()))
        assertEquals(listOf<Edit>(vinetaDeFabrica), s.edits)
    }

    @Test
    fun `una perspectiva deformada sustituye a la anterior sin apilar dos`() {
        val s = EditStack()
        s.apply(Edit.Perspective(corners = deformada))
        s.apply(Edit.Perspective(corners = PerspectiveCorners(tlX = 0.3f)))
        assertEquals(1, s.edits.size)
    }

    @Test
    fun `una doble exposicion sin segunda foto no entra en la pila`() {
        // #319: con el panel diciendo "Sin imagen", tocar la foto creaba la capa igual y
        // confirmarla la dejaba en la pila. Sin uri no hay nada que mezclar.
        val s = EditStack()
        assertFalse(s.apply(Edit.DoubleExpo()))
        assertEquals(emptyList(), s.edits)
        assertFalse(s.canUndo)
    }

    @Test
    fun `una doble exposicion sin foto no entra ni movida ni agrandada`() {
        // El gesto escribe desplazamiento, escala y giro; ninguno de los tres pinta nada
        // mientras no haya una segunda foto.
        val s = EditStack()
        assertFalse(
            s.apply(Edit.DoubleExpo(offsetX = 0.3f, scale = 2f, rotationDeg = 30f))
        )
        assertEquals(emptyList(), s.edits)
    }

    @Test
    fun `con segunda foto SI entra, aunque todo lo demas sea de fabrica`() {
        val s = EditStack()
        assertTrue(s.apply(Edit.DoubleExpo(uri = "content://x/1")))
        assertEquals(1, s.edits.size)
    }

    @Test
    fun `quitar la segunda foto QUITA la capa que ya habia`() {
        val s = EditStack()
        assertTrue(s.apply(Edit.DoubleExpo(uri = "content://x/1", opacity = 0.8f)))
        assertTrue(s.apply(Edit.DoubleExpo(opacity = 0.8f)))
        assertEquals(emptyList(), s.edits, "la capa vacia tiene que irse, no quedarse")
    }
}

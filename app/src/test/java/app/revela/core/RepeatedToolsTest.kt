package app.revela.core

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * Herramientas repetidas e insertar despues (#409, fase 2).
 *
 * Abrir una herramienta desde el menu abre un paso SIN anclas, de modo que el primer commit
 * crea una capa nueva (encima, o en el slot de insercion). Retocar desde la lista abre el paso
 * anclado a la capa de la fila. El plegado de color vuelca la pasada antes de meter una
 * herramienta repetida, asi que dos exposiciones se aplican una tras otra y no "la ultima gana".
 */
class RepeatedToolsTest {

    private val w = 32
    private val h = 24

    private fun base(): IntArray = IntArray(w * h) { i ->
        val x = i % w
        val y = i / w
        val r = 40 + x * 6
        val g = 60 + y * 8
        val b = 200 - x * 5
        (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun render(edits: List<Edit>): IntArray {
        val px = base()
        FramePipeline.apply(px, w, h, EditStack(edits))
        return px
    }

    /** Referencia: cada paso se aplica con un pase propio sobre la salida del anterior. */
    private fun renderSteps(steps: List<List<Edit>>): IntArray {
        var px = base()
        for (step in steps) {
            px = FramePipeline.apply(px, w, h, EditStack(step)).first
        }
        return px
    }

    @Test
    fun `tune pelicula tune da tres pasos en orden con render igual al secuencial`() {
        val stack = EditStack()
        stack.beginStep()
        stack.applyAll(listOf(Edit.Exposure(0.4f), Edit.Contrast(0.2f)))
        stack.endStep()
        stack.beginStep()
        stack.apply(Edit.GrainyFilm(strength = 0.6f))
        stack.endStep()
        stack.beginStep()
        stack.applyAll(listOf(Edit.Exposure(-0.3f), Edit.Saturation(0.5f)))
        stack.endStep()

        assertEquals(
            listOf(Tool.EXPOSURE, Tool.CONTRAST, Tool.GRAINY_FILM, Tool.EXPOSURE, Tool.SATURATION),
            stack.edits.map { it.toolId }
        )
        assertEquals(5, stack.layerIds.toSet().size, "cada capa lleva su id")

        val full = base()
        FramePipeline.apply(full, w, h, stack)
        val ref = renderSteps(
            listOf(
                listOf(Edit.Exposure(0.4f), Edit.Contrast(0.2f)),
                listOf(Edit.GrainyFilm(strength = 0.6f)),
                listOf(Edit.Exposure(-0.3f), Edit.Saturation(0.5f))
            )
        )
        assertContentEquals(ref, full, "el render completo es el de los pasos uno a uno")
    }

    @Test
    fun `dos exposiciones de medio punto suman en vez de plegarse a la ultima`() {
        val stack = EditStack()
        stack.beginStep()
        stack.apply(Edit.Exposure(0.5f))
        stack.endStep()
        stack.beginStep()
        stack.apply(Edit.Exposure(0.5f))
        stack.endStep()

        val full = base()
        FramePipeline.apply(full, w, h, stack)
        val ref = renderSteps(listOf(listOf(Edit.Exposure(0.5f)), listOf(Edit.Exposure(0.5f))))
        val sola = render(listOf(Edit.Exposure(0.5f)))

        assertContentEquals(ref, full, "dos capas de exposicion se aplican una tras otra")
        assertFalse(full.contentEquals(sola), "no es lo mismo que una sola de medio punto")
    }

    @Test
    fun `insertar despues del paso uno deja el orden y un deshacer lo quita`() {
        val stack = EditStack()
        stack.apply(Edit.Vignette(0.5f))
        stack.apply(Edit.Grain(0.3f))
        stack.apply(Edit.Details(0.2f, 0.1f))
        val ids = stack.layerIds

        stack.insertAfter = ids[0]
        stack.beginStep()
        stack.apply(Edit.GrainyFilm(strength = 0.4f))
        stack.endStep()

        assertEquals(
            listOf(Tool.VIGNETTE, Tool.GRAINY_FILM, Tool.GRAIN, Tool.DETAILS),
            stack.edits.map { it.toolId }
        )
        assertEquals(null, stack.insertAfter, "el slot se limpia al cerrar el paso que lo uso")
        assertEquals(4, stack.undoDepth, "la insercion gasto un solo paso de deshacer")

        assertTrue(stack.undo())
        assertEquals(listOf(Tool.VIGNETTE, Tool.GRAIN, Tool.DETAILS), stack.edits.map { it.toolId })
    }

    @Test
    fun `un commit de varias capas por el slot queda contiguo y en orden`() {
        val stack = EditStack()
        stack.apply(Edit.Vignette(0.5f))
        stack.apply(Edit.Grain(0.3f))

        stack.insertAfter = stack.layerIds[0]
        stack.beginStep()
        stack.applyAll(listOf(Edit.Exposure(0.4f), Edit.Contrast(0.2f)))
        stack.endStep()

        assertEquals(
            listOf(Tool.VIGNETTE, Tool.EXPOSURE, Tool.CONTRAST, Tool.GRAIN),
            stack.edits.map { it.toolId }
        )
    }

    @Test
    fun `un commit por el slot delante de una capa anclada la retoca a ella y no a la nueva`() {
        val stack = EditStack()
        stack.apply(Edit.Vignette(0.5f))
        stack.apply(Edit.Exposure(0.4f))
        val (vinetaId, exposureId) = stack.layerIds

        stack.insertAfter = vinetaId
        stack.beginStep(setOf(exposureId))
        stack.applyAll(listOf(Edit.Contrast(0.2f), Edit.Exposure(0.9f)))
        stack.endStep()

        assertEquals(listOf(Tool.VIGNETTE, Tool.CONTRAST, Tool.EXPOSURE), stack.edits.map { it.toolId })
        assertEquals(exposureId, stack.layerIds[2], "la capa anclada conserva su id")
        assertEquals(0.9f, (stack.edits[2] as Edit.Exposure).stops, 1e-6f)
    }

    @Test
    fun `reeditar el paso dos lo deja en su sitio y con su id`() {
        val stack = EditStack()
        stack.apply(Edit.Vignette(0.5f))
        stack.apply(Edit.Exposure(0.4f))
        stack.apply(Edit.Grain(0.3f))
        val exposureId = stack.layerIds[1]

        stack.beginStep(setOf(exposureId))
        stack.apply(Edit.Exposure(0.9f))
        stack.endStep()

        assertEquals(listOf(Tool.VIGNETTE, Tool.EXPOSURE, Tool.GRAIN), stack.edits.map { it.toolId })
        assertEquals(exposureId, stack.layerIds[1], "la capa reedita conserva su id y su posicion")
        assertEquals(0.9f, (stack.edits[1] as Edit.Exposure).stops, 1e-6f)
    }

    @Test
    fun `la mascara va por capa con herramientas repetidas`() {
        val stack = EditStack()
        stack.beginStep()
        stack.apply(Edit.Exposure(0.9f))
        stack.endStep()
        stack.beginStep()
        stack.apply(Edit.Exposure(0.4f))
        stack.endStep()
        val primera = stack.layerIds.first()
        val segunda = stack.layerIds.last()

        val mask = LayerMask(listOf(HealStroke(radiusNorm = 0.2f, xs = listOf(0.5f), ys = listOf(0.5f))))
        stack.setMask(segunda, mask)
        assertEquals(mask, stack.maskFor(segunda), "la mascara queda en la segunda")
        assertTrue(stack.maskFor(primera) == null, "la primera sigue entera")
    }

    @Test
    fun `ocultar una de dos exposiciones solo quita esa visita`() {
        val stack = EditStack()
        stack.beginStep()
        stack.apply(Edit.Exposure(0.9f))
        stack.endStep()
        stack.beginStep()
        stack.apply(Edit.Exposure(0.4f))
        stack.endStep()
        val primera = stack.layerIds.first()
        val segunda = stack.layerIds.last()

        val ocultaSegunda = base()
        FramePipeline.apply(ocultaSegunda, w, h, LayerList.visibleStack(stack, setOf(segunda)))
        assertContentEquals(render(listOf(Edit.Exposure(0.9f))), ocultaSegunda, "sin la segunda queda solo la primera")

        val ocultaPrimera = base()
        FramePipeline.apply(ocultaPrimera, w, h, LayerList.visibleStack(stack, setOf(primera)))
        assertContentEquals(render(listOf(Edit.Exposure(0.4f))), ocultaPrimera, "sin la primera queda solo la segunda")
    }

    @Test
    fun `una pila sin ids con herramientas repetidas recibe ids unicos con la primera igual al toolId`() {
        val stack = EditStack(listOf(Edit.Exposure(0.4f), Edit.Exposure(0.9f)))
        assertEquals(2, stack.layerIds.size)
        assertEquals(Tool.EXPOSURE, stack.layerIds.first(), "la primera capa conserva su toolId")
        assertNotEquals(Tool.EXPOSURE, stack.layerIds.last(), "la segunda no puede repetir el id")
        assertEquals(2, stack.layerIds.toSet().size, "los ids son unicos")
    }

    @Test
    fun `fuera de un paso aplicar sigue reemplazando por herramienta`() {
        val stack = EditStack()
        stack.apply(Edit.Exposure(0.4f))
        stack.apply(Edit.Exposure(0.9f))
        assertEquals(1, stack.edits.size, "fuera de un paso una herramienta aparece una sola vez")
        assertEquals(0.9f, (stack.edits.single() as Edit.Exposure).stops, 1e-6f)
    }

    @Test
    fun `la doble exposicion del menu no crea una segunda capa`() {
        // #416: la doble exposicion es de una sola capa en esta fase. Abrirla desde el menu
        // la ancla a su capa existente, asi que el commit la reemplaza en su sitio.
        val stack = EditStack()
        stack.apply(Edit.DoubleExpo(opacity = 0.5f, uri = "content://x"))
        val existing = stack.layerIds.single()

        stack.beginStep(app.revela.openStepAnchors(stack, app.revela.EditorTool.DOUBLE_EXPO, emptySet()))
        stack.apply(Edit.DoubleExpo(opacity = 0.8f, uri = "content://x"))
        stack.endStep()

        assertEquals(1, stack.edits.count { it is Edit.DoubleExpo }, "sigue habiendo una sola capa")
        assertEquals(existing, stack.layerIds.single(), "y es la misma capa, reemplazada")
        assertEquals(0.8f, (stack.edits.single() as Edit.DoubleExpo).opacity, 1e-6f)
    }

    @Test
    fun `dos commits en la misma visita retocan la capa que creo la primera`() {
        val stack = EditStack()
        stack.apply(Edit.Vignette(0.5f))
        stack.beginStep()
        stack.apply(Edit.Exposure(0.2f))
        stack.apply(Edit.Exposure(0.5f))
        stack.endStep()

        assertEquals(listOf(Tool.VIGNETTE, Tool.EXPOSURE), stack.edits.map { it.toolId })
        assertEquals(0.5f, (stack.edits[1] as Edit.Exposure).stops, 1e-6f)
    }

    @Test
    fun `la mascara de un look no recorta las capas de su receta`() {
        // Aceptado en el plan de la fase 2: la mascara es de la capa del usuario, no de la
        // receta. Un trazo en una esquina deja el look casi fuera, pero Glow y Details de
        // "smooth" se pintan enteros y el centro cambia.
        val look = EditStack(listOf(Edit.Look("smooth")))
        val id = look.layerIds.single()
        val esquina = LayerMask(listOf(HealStroke(0.01f, listOf(0f), listOf(0f))))
        val px = base()
        FramePipeline.apply(px, w, h, EditStack(look.edits, mapOf(id to esquina), look.layerIds))
        val centro = (h / 2) * w + w / 2
        assertNotEquals(base()[centro], px[centro])
    }

    @Test
    fun `en Ajustar imagen el empate va a la capa de numero menor, la que se ve arriba en la lista`() {
        val stack = EditStack()
        stack.apply(Edit.Exposure(0.3f))
        stack.apply(Edit.Contrast(0.2f))
        stack.beginStep()
        stack.apply(Edit.Exposure(0.8f))
        stack.endStep()
        val ids = stack.layerIds
        val fila = LayerList.rows(stack, emptySet()) { "" }.first { it.layerId == ids[1] }

        assertEquals(setOf(ids[0], ids[1]), app.revela.layersKeptInPlace(stack, app.revela.EditorTool.TUNE, fila))
    }

    @Test
    fun `la copia del preview conserva el paso abierto y retoca la capa anclada`() {
        val stack = EditStack()
        stack.apply(Edit.Exposure(0.3f))
        val id = stack.layerIds.single()
        stack.beginStep(setOf(id))

        val copia = stack.copy()
        copia.apply(Edit.Exposure(0.9f))

        assertEquals(listOf(id), copia.layerIds, "en su sitio, sin capa nueva")
        assertEquals(0.3f, (stack.edits.single() as Edit.Exposure).stops, 1e-6f, "el original no cambia")
    }

    @Test
    fun `las capas del paso son solo las ancladas`() {
        val stack = EditStack()
        stack.apply(Edit.Exposure(0.3f))
        stack.apply(Edit.Vignette(0.5f))
        stack.beginStep()
        assertEquals(emptyList(), stack.stepLayers(), "desde el menu se siembra desde neutro")
        stack.endStep()
        stack.beginStep(setOf(stack.layerIds[0]))
        assertEquals(listOf(Tool.EXPOSURE), stack.stepLayers().map { it.toolId })
        stack.endStep()
    }
}

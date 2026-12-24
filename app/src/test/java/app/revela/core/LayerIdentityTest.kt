package app.revela.core

import java.nio.ByteBuffer
import java.util.zip.CRC32
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Identidad estable de las capas (#409, fase 1).
 *
 * El golden se congelo sobre `main` ANTES del cambio: es la unica forma de demostrar en un
 * test de JVM que una sesion vieja sigue pintando exactamente lo mismo.
 */
class LayerIdentityTest {

    private val w = 16
    private val h = 12

    /** Sesion en el formato de antes de los ids: mascara por herramienta, look y una oculta. */
    private val legacySession = """
        {"edits":[
          {"type":"exposure","stops":0.6},
          {"type":"look","id":"pop"},
          {"type":"vignette","strength":0.7},
          {"type":"saturation","amount":-0.4},
          {"type":"contrast","amount":0.3}
        ],
        "masks":{"exposure":{"strokes":[{"radiusNorm":0.3,"xs":[0.25],"ys":[0.3]}],"inverted":false}}}
    """.trimIndent()

    private val legacyHidden = """{"hidden":["s1|saturation"]}"""

    private fun base(): IntArray = IntArray(w * h) { i ->
        val x = i % w
        val y = i / w
        val r = 40 + x * 12
        val g = 60 + y * 14
        val b = 200 - x * 6
        (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun crc(px: IntArray): Long {
        val buf = ByteBuffer.allocate(px.size * 4)
        px.forEach { buf.putInt(it) }
        return CRC32().apply { update(buf.array()) }.value
    }

    /** Render como lo hace la app: ocultas fuera, looks expandidos, mascaras de la pila. */
    private fun renderLegacy(session: String = legacySession, hiddenText: String = legacyHidden): Long {
        val stack = EditStack.fromJson(session)
        val hidden = HiddenLayers.decode(hiddenText)["s1"].orEmpty()
        val visible = LayerList.visibleStack(stack, hidden)
        val px = base()
        FramePipeline.apply(px, w, h, visible)
        return crc(px)
    }

    @Test
    fun `una sesion vieja pinta exactamente lo mismo que en main`() {
        assertEquals(GOLDEN_CRC, renderLegacy())
    }

    @Test
    fun `el fixture depende de la mascara la oculta y el look`() {
        val sinMascara = legacySession.substringBefore(",\n\"masks\"") + "}"
        assertNotEquals(GOLDEN_CRC, renderLegacy(session = sinMascara))
        assertNotEquals(GOLDEN_CRC, renderLegacy(hiddenText = "{}"))
        assertNotEquals(GOLDEN_CRC, renderLegacy(session = legacySession.replace("\"pop\"", "\"none\"")))
    }

    @Test
    fun `una sesion vieja abre con id de capa igual a su herramienta`() {
        val stack = EditStack.fromJson(legacySession)
        assertEquals(stack.edits.map { it.toolId }, stack.layerIds)
        assertEquals(setOf(Tool.EXPOSURE), stack.layerMasks.keys)
        val hidden = HiddenLayers.decode(legacyHidden)["s1"].orEmpty()
        val rows = LayerList.rows(stack, hidden) { it.toolId }
        assertEquals(listOf(Tool.SATURATION), rows.filter { it.hidden }.map { it.tool })
        assertEquals(listOf(Tool.EXPOSURE), rows.filter { it.masked }.map { it.tool })
    }

    @Test
    fun `guardar y reabrir conserva ids mascaras y ocultas en su capa`() {
        val stack = EditStack.fromJson(legacySession)
        stack.apply(Edit.Grain(0.4f))
        val grano = stack.layerIds.last()
        stack.setMask(grano, LayerMask(listOf(HealStroke(0.2f, listOf(0.5f), listOf(0.5f)))))
        val hidden = setOf(grano, Tool.SATURATION)

        val vuelta = EditStack.fromJson(stack.toJson())
        assertEquals(stack.layerIds, vuelta.layerIds)
        assertEquals(stack.layerMasks, vuelta.layerMasks)
        val rows = LayerList.rows(vuelta, HiddenLayers.decode(HiddenLayers.encode(mapOf("s1" to hidden)))["s1"]!!) { "" }
        assertEquals(listOf(Tool.SATURATION, Tool.GRAIN), rows.filter { it.hidden }.map { it.tool })
        assertEquals(listOf(Tool.EXPOSURE, Tool.GRAIN), rows.filter { it.masked }.map { it.tool })
        assertEquals(
            listOf(Tool.EXPOSURE, Tool.LOOK, Tool.VIGNETTE, Tool.CONTRAST),
            LayerList.visibleStack(vuelta, hidden).edits.map { it.toolId },
            "el render filtra por id de capa"
        )
    }

    @Test
    fun `una capa nueva recibe un id que no es su herramienta`() {
        val stack = EditStack()
        stack.apply(Edit.Exposure(0.5f))
        val id = stack.layerIds.single()
        assertNotEquals(Tool.EXPOSURE, id)
        assertEquals(id, EditStack.fromJson(stack.toJson()).layerIds.single())
    }

    @Test
    fun `volver a aplicar una herramienta conserva su id y su mascara`() {
        val stack = EditStack.fromJson(legacySession)
        stack.apply(Edit.Exposure(0.9f))
        assertEquals(Tool.EXPOSURE, stack.layerIds.last(), "se va al final con su id")
        assertTrue(stack.maskFor(Tool.EXPOSURE) != null)
        assertTrue(stack.layerMasks[Tool.EXPOSURE] != null, "y el render la sigue encontrando")
    }

    @Test
    fun `deshacer y rehacer devuelven los mismos ids con sus mascaras`() {
        val stack = EditStack()
        stack.applyAll(listOf(Edit.Exposure(0.5f), Edit.Vignette(0.4f), Edit.Grain(0.3f)))
        val ids = stack.layerIds
        val mask = LayerMask(listOf(HealStroke(0.2f, listOf(0.3f), listOf(0.3f))))

        stack.setMask(ids[1], mask)
        stack.removeLayer(ids[2])
        stack.beginStep(setOf(ids[0]))
        stack.apply(Edit.Exposure(0.8f))
        assertEquals(ids.take(2), stack.layerIds, "retocar en su sitio no cambia el id")

        stack.undo()
        assertEquals(ids.take(2), stack.layerIds)
        stack.undo()
        assertEquals(ids, stack.layerIds, "deshacer el borrado devuelve la capa con su id")
        assertEquals(mask, stack.maskFor(ids[1]))
        stack.undo()
        assertNull(stack.maskFor(ids[1]))
        stack.redo()
        stack.redo()
        assertEquals(ids.take(2), stack.layerIds)
        assertEquals(mask, stack.maskFor(ids[1]))
    }

    @Test
    fun `una doble exposicion sin foto se cae con su id`() {
        val state = EditState(
            edits = listOf(Edit.Exposure(0.5f), Edit.DoubleExpo(), Edit.Grain(0.3f)),
            ids = listOf("a", "b", "c")
        )
        assertEquals(listOf("a", "c"), EditStack.fromState(state).layerIds)
    }

    @Test
    fun `ids que no casan con las capas se ignoran`() {
        val corto = EditState(listOf(Edit.Exposure(0.5f), Edit.Grain(0.3f)), ids = listOf("a"))
        assertEquals(listOf(Tool.EXPOSURE, Tool.GRAIN), EditStack.fromState(corto).layerIds)
        val repetidos = EditState(listOf(Edit.Exposure(0.5f), Edit.Grain(0.3f)), ids = listOf("a", "a"))
        assertEquals(listOf(Tool.EXPOSURE, Tool.GRAIN), EditStack.fromState(repetidos).layerIds)
    }

    @Test
    fun `estilos y codigos de look no llevan ids`() {
        val stack = EditStack()
        stack.applyAll(listOf(Edit.Exposure(0.5f), Edit.Heal(listOf(HealStroke(0.1f, listOf(0.5f), listOf(0.5f))))))
        val estilo = StyleLayers.reusableJson(stack.toJson())
        assertFalse("ids" in estilo, estilo)
        val codigo = LookCodec.encode(CustomStyle("x", "n", stack.toJson()))
        val ok = LookCodec.decode(codigo) as LookCodec.Result.Ok
        assertFalse("ids" in ok.style.editsJson, ok.style.editsJson)
    }

    @Test
    fun `quitar el ultimo punto selectivo se lleva la mascara de su capa`() {
        val stack = EditStack()
        stack.applySelectivePoint(ControlPoint(0.5f, 0.5f))
        val id = stack.layerIds.single()
        stack.setMask(id, LayerMask(listOf(HealStroke(0.2f, listOf(0.3f), listOf(0.3f)))))
        stack.applySelectivePoint(ControlPoint(0.2f, 0.2f))
        assertEquals(id, stack.layerIds.single(), "un punto mas no cambia la capa")
        stack.removeSelectivePoint(0)
        stack.removeSelectivePoint(0)
        assertTrue(stack.layerIds.isEmpty())
        assertTrue(stack.layerMasks.isEmpty())
    }

    @Test
    fun `restablecer reutiliza el id de cada herramienta`() {
        val stack = EditStack()
        stack.applyAll(listOf(Edit.Exposure(0.5f), Edit.Grain(0.3f)))
        val ids = stack.layerIds
        stack.setMask(ids[0], LayerMask(listOf(HealStroke(0.2f, listOf(0.3f), listOf(0.3f)))))
        stack.reset(listOf(Edit.Exposure(0.1f), Edit.Vignette(0.4f)))
        assertEquals(ids[0], stack.layerIds[0])
        assertFalse(stack.layerIds[1] in ids)
        assertEquals(setOf(ids[0]), stack.layerMasks.keys)
    }

    private companion object {
        const val GOLDEN_CRC = 2463504340L
    }
}

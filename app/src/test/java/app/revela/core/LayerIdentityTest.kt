package app.revela.core

import java.nio.ByteBuffer
import java.util.zip.CRC32
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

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
        val visible = LookExpansion.expand(LayerList.visibleEdits(stack.edits, hidden))
        val px = base()
        FramePipeline.apply(px, w, h, stack, visible, masks = stack.masks)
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

    private companion object {
        const val GOLDEN_CRC = 1725854469L
    }
}

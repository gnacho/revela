package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Ajustar imagen confirma en el tick (#226).
 *
 * Antes cada dedo levantado hacia `stack.apply`, con lo que la X de la barra no tenia
 * nada que descartar - el valor ya estaba en la pila - y una visita en la que se tocaban
 * tres parametros costaba tres deshaceres. Details y Balance de blancos, que estan al
 * lado y llevan su propio Aplicar, si descartaban. Aqui se prueba la mitad que vive
 * fuera de la pantalla: aplicar varias capas como un solo paso y pintar varios
 * parametros en curso a la vez.
 */
class TuneCommitTest {

    @Test
    fun `varias capas a la vez son UN paso de deshacer`() {
        val stack = EditStack()
        stack.applyAll(
            listOf(Edit.Exposure(0.5f), Edit.Contrast(0.3f), Edit.Saturation(-0.2f))
        )
        assertEquals(3, stack.edits.size)
        assertTrue(stack.undo())
        assertEquals(emptyList(), stack.edits, "un tick tiene que deshacerse de una vez")
        assertFalse(stack.canUndo)
    }

    @Test
    fun `aplicar una por una cuesta un deshacer por capa`() {
        // El comportamiento viejo, aqui para que se vea la diferencia que motiva el cambio.
        val stack = EditStack()
        stack.apply(Edit.Exposure(0.5f))
        stack.apply(Edit.Contrast(0.3f))
        stack.apply(Edit.Saturation(-0.2f))
        stack.undo()
        assertEquals(2, stack.edits.size)
    }

    @Test
    fun `cada capa sustituye a la de su herramienta y se va al final`() {
        val stack = EditStack()
        stack.apply(Edit.Exposure(0.1f))
        stack.apply(Edit.Vignette(0.4f, 0.5f, 0.5f))
        stack.applyAll(listOf(Edit.Exposure(0.9f), Edit.Contrast(0.2f)))
        assertEquals(
            listOf(Tool.VIGNETTE, Tool.EXPOSURE, Tool.CONTRAST),
            stack.edits.map { it.toolId }
        )
        assertEquals(0.9f, (stack.edits.first { it is Edit.Exposure } as Edit.Exposure).stops)
    }

    @Test
    fun `una lista vacia no gasta un paso de deshacer`() {
        val stack = EditStack()
        stack.apply(Edit.Exposure(0.1f))
        assertFalse(stack.applyAll(emptyList()))
        assertTrue(stack.undo())
        assertEquals(emptyList(), stack.edits)
        assertFalse(stack.canUndo, "el tick sin nada tocado no puede dejar un paso vacio")
    }

    @Test
    fun `el preview mezcla todos los parametros tocados, no solo el activo`() {
        val base = EffectiveAdjustments.fromEdits(listOf(Edit.Exposure(0.1f)))
        val working = ColorMath.Adjustments(
            exposureStops = 1.5f,
            contrast = 0.4f,
            saturation = -0.6f
        )
        val visto = EffectiveAdjustments.withWorking(
            base,
            listOf(Tool.EXPOSURE, Tool.CONTRAST, Tool.SATURATION),
            working
        )
        assertEquals(1.5f, visto.exposureStops)
        assertEquals(0.4f, visto.contrast)
        assertEquals(-0.6f, visto.saturation)
    }

    @Test
    fun `sin nada en curso el preview es la pila tal cual`() {
        val base = EffectiveAdjustments.fromEdits(listOf(Edit.Exposure(0.1f)))
        assertEquals(
            base,
            EffectiveAdjustments.withWorking(base, listOf(Tool.EXPOSURE, Tool.CONTRAST), null)
        )
    }

    @Test
    fun `los parametros de una visita se encadenan sin pisarse`() {
        // Lo que fallo al medir en el emulador: con cada parametro leyendo de la pila en
        // vez de lo que ya estaba en curso, el tick guardaba exposicion y contraste a
        // cero y solo respetaba el ultimo valor tocado.
        val pila = EffectiveAdjustments.fromEdits(emptyList())
        var curso = EffectiveAdjustments.withParam(pila, Tool.EXPOSURE, WbParam.TEMPERATURE, 0.8f)
        curso = EffectiveAdjustments.withParam(curso, Tool.CONTRAST, WbParam.TEMPERATURE, 0.45f)
        curso = EffectiveAdjustments.withParam(curso, Tool.SATURATION, WbParam.TEMPERATURE, 0.33f)
        assertEquals(0.8f, curso.exposureStops)
        assertEquals(0.45f, curso.contrast)
        assertEquals(0.33f, curso.saturation)

        val edits = EffectiveAdjustments.workingEditsFor(
            listOf(Tool.EXPOSURE, Tool.CONTRAST, Tool.SATURATION),
            curso
        )
        assertEquals(0.8f, (edits[0] as Edit.Exposure).stops)
        assertEquals(0.45f, (edits[1] as Edit.Contrast).amount)
        assertEquals(0.33f, (edits[2] as Edit.Saturation).amount)
    }

    @Test
    fun `temperatura y tinte son el mismo edit y no se borran entre si`() {
        var curso = EffectiveAdjustments.withParam(
            ColorMath.Adjustments(), Tool.WHITE_BALANCE, WbParam.TEMPERATURE, 0.6f
        )
        curso = EffectiveAdjustments.withParam(curso, Tool.WHITE_BALANCE, WbParam.TINT, -0.4f)
        assertEquals(0.6f, curso.temperature)
        assertEquals(-0.4f, curso.tint)
    }

    @Test
    fun `los edits en curso salen uno por herramienta y en el orden pedido`() {
        val a = ColorMath.Adjustments(exposureStops = 1f, contrast = 0.5f, temperature = 0.3f, tint = -0.2f)
        val edits = EffectiveAdjustments.workingEditsFor(
            listOf(Tool.CONTRAST, Tool.WHITE_BALANCE, Tool.EXPOSURE),
            a
        )
        assertEquals(listOf(Tool.CONTRAST, Tool.WHITE_BALANCE, Tool.EXPOSURE), edits.map { it.toolId })
        val wb = edits.first { it is Edit.WhiteBalance } as Edit.WhiteBalance
        assertEquals(0.3f, wb.temperature)
        assertEquals(-0.2f, wb.tint)
    }
}

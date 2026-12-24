package app.revela

import app.revela.core.BrushMath
import app.revela.core.Tool
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Que dos capas de la misma herramienta no se lean igual en la hoja de capas (#368).
 *
 * La etiqueta de una fila es (herramienta, parametro). Se prueba con los ids de recurso y no
 * con el texto porque en JVM no hay `Resources`, y lo que se rompio fue justo eso: dos filas
 * con el mismo par de ids, cada una con su papelera.
 */
class LayerLabelTest {

    private fun etiqueta(toolId: String) = toolLabelRes(toolId) to layerParamLabelRes(toolId)

    private val ajustar = listOf(
        Tool.EXPOSURE, Tool.CONTRAST, Tool.SATURATION,
        Tool.AMBIANCE, Tool.HIGHLIGHTS, Tool.SHADOWS
    )

    @Test
    fun everyTuneLayerHasItsOwnLabel() {
        val etiquetas = ajustar.map(::etiqueta)
        assertEquals(ajustar.size, etiquetas.toSet().size, "filas de Ajustar imagen que se leen igual: $etiquetas")
        // Y todas siguen diciendo que son de Ajustar imagen.
        assertEquals(setOf(R.string.tool_tune), etiquetas.map { it.first }.toSet())
    }

    @Test
    fun everyBrushLayerHasItsOwnLabel() {
        val ids = BrushMath.PARAMS.map { "${Tool.BRUSH}:${it.first}" }
        val etiquetas = ids.map(::etiqueta)
        assertEquals(ids.size, etiquetas.toSet().size, "filas de Pincel que se leen igual: $etiquetas")
        for ((id, label) in BrushMath.PARAMS) {
            assertEquals(label, layerParamLabelRes("${Tool.BRUSH}:$id"), id)
        }
    }

    @Test
    fun theParameterIsTheOneTheSliderShows() {
        for (p in TuneParam.entries.filter { it.toolId != Tool.WHITE_BALANCE }) {
            assertEquals(p.labelRes, layerParamLabelRes(p.toolId), p.name)
        }
    }

    /** Temperatura y Matiz escriben la misma capa: llamarla por uno de los dos seria falso. */
    @Test
    fun whiteBalanceKeepsItsPlainName() {
        assertEquals(0, layerParamLabelRes(Tool.WHITE_BALANCE))
    }

    /** La fila lleva el detalle que se le pide, y sin pedirlo se queda como estaba. */
    @Test
    fun rowsCarryTheDetailAndDefaultToNone() {
        val edits = listOf(app.revela.core.Edit.Ambiance(0.3f), app.revela.core.Edit.Exposure(stops = 0.6f))
        val sin = app.revela.core.LayerList.rows(app.revela.core.EditStack(edits), emptySet()) { it.toolId }
        assertEquals(listOf("", ""), sin.map { it.detail })
        val con = app.revela.core.LayerList.rows(app.revela.core.EditStack(edits), emptySet(), detailFor = { "d:" + it.toolId }) { it.toolId }
        assertEquals(listOf("d:${Tool.AMBIANCE}", "d:${Tool.EXPOSURE}"), con.map { it.detail })
        // La etiqueta principal no cambia: el detalle va aparte, como subtitulo.
        assertEquals(listOf(Tool.AMBIANCE, Tool.EXPOSURE), con.map { it.label })
    }

    /** Las herramientas de una sola capa no ganan sufijo: su nombre ya es unico. */
    @Test
    fun singleLayerToolsAreUnchanged() {
        for (id in listOf(Tool.VIGNETTE, Tool.CURVES, Tool.LOOK, Tool.CROP, Tool.DETAILS)) {
            assertEquals(0, layerParamLabelRes(id), id)
        }
        assertEquals(0, layerParamLabelRes("${Tool.BRUSH}:inventado"))
        assertEquals(0, layerParamLabelRes(Tool.BRUSH))
    }
}

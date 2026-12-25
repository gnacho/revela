package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals

class LayerCountTest {

    @Test
    fun emptyStackWithoutGeometryCountsZero() {
        assertEquals(
            0,
            LayerList.rowCount(EditStack(), GeometryModel(), "Crop")
        )
    }

    @Test
    fun countsOneRowPerEdit() {
        val stack = EditStack(
            listOf(Edit.Exposure(0.5f), Edit.Vignette(0.4f), Edit.Grain(0.3f))
        )
        assertEquals(3, LayerList.rowCount(stack))
    }

    @Test
    fun countsHiddenLayersToo() {
        // La hoja lista tambien las capas ocultas (con el ojo apagado): el numero del
        // icono coincide con las filas que se ven al abrirla, no con lo que se pinta.
        val stack = EditStack(listOf(Edit.Exposure(0.5f), Edit.Vignette(0.4f)))
        val hidden = setOf(Tool.EXPOSURE)
        val rows = LayerList.rows(stack, hidden) { it.toolId }
        assertEquals(2, rows.size)
        assertEquals(rows.size, LayerList.rowCount(stack))
    }

    @Test
    fun countsDevelopLayerAsOne() {
        // La capa Develop es una fila real de la hoja, aunque todos sus campos esten a cero.
        val stack = EditStack(listOf(Edit.Develop()))
        assertEquals(1, LayerList.rowCount(stack))
    }

    @Test
    fun touchedGeometryAddsOneRow() {
        val stack = EditStack(listOf(Edit.Exposure(0.5f)))
        val geometry = GeometryModel(quarterTurns = 1)
        assertEquals(2, LayerList.rowCount(stack, geometry, "Crop"))
    }

    @Test
    fun geometryWithoutLabelAddsNothing() {
        // Sin etiqueta no se pinta la fila del encuadre (lo necesitan las llamadas sin
        // texto traducido): el conteo debe seguir a la hoja.
        val stack = EditStack(emptyList())
        val geometry = GeometryModel(quarterTurns = 1)
        assertEquals(0, LayerList.rowCount(stack, geometry, ""))
    }

    @Test
    fun matchesTheRowsTheSheetLists() {
        val edits = listOf(Edit.Develop(), Edit.Exposure(0.2f), Edit.Vignette(0.3f))
        val stack = EditStack(edits)
        val hidden = setOf(Tool.VIGNETTE)
        val geometry = GeometryModel(straightenDeg = 3f)

        val rows = LayerList.rows(stack, hidden, geometry, "Crop") { it.toolId }
        val count = LayerList.rowCount(stack, geometry, "Crop")

        assertEquals(rows.size, count)
        assertEquals(4, count) // encuadre + develop + exposicion + vineta (oculta incluida)
    }
}

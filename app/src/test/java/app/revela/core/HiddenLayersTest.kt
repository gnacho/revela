package app.revela.core

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class HiddenLayersTest {

    private fun tempDir(): File = kotlin.io.path.createTempDirectory("revela_hidden").toFile()

    @Test
    fun emptyWhenNothingSaved() {
        val dir = tempDir()
        assertTrue(HiddenLayers.load(dir, "s1").isEmpty())
    }

    @Test
    fun savesAndLoadsPerSession() {
        val dir = tempDir()
        HiddenLayers.save(dir, "s1", setOf(Tool.VIGNETTE, Tool.GRAIN))
        HiddenLayers.save(dir, "s2", setOf(Tool.VIGNETTE))
        assertEquals(setOf(Tool.VIGNETTE, Tool.GRAIN), HiddenLayers.load(dir, "s1"))
        assertEquals(setOf(Tool.VIGNETTE), HiddenLayers.load(dir, "s2"))
        assertTrue(HiddenLayers.load(dir, "s3").isEmpty())
    }

    @Test
    fun savingEmptyRemovesTheSession() {
        val dir = tempDir()
        HiddenLayers.save(dir, "s1", setOf(Tool.VIGNETTE))
        HiddenLayers.save(dir, "s1", emptySet())
        assertTrue(HiddenLayers.load(dir, "s1").isEmpty())
        assertEquals(emptySet<String>(), HiddenLayers.loadAll(dir)["s1"].orEmpty())
    }

    @Test
    fun clearIsIdempotent() {
        val dir = tempDir()
        HiddenLayers.clear(dir, "nope")
        HiddenLayers.clear(dir, "nope")
        assertTrue(HiddenLayers.loadAll(dir).isEmpty())
    }

    @Test
    fun brokenFileFallsBackToEmpty() {
        val dir = tempDir()
        File(dir, "revela_ocultas.json").writeText("{ esto no es json")
        assertTrue(HiddenLayers.load(dir, "s1").isEmpty())
    }

    @Test
    fun visibleStackDropsOnlyHidden() {
        val stack = EditStack(
            listOf(
                Edit.Exposure(0.5f),
                Edit.Vignette(0.4f),
                Edit.Grain(0.3f)
            )
        )
        val visible = LayerList.visibleStack(stack, setOf(Tool.VIGNETTE))
        assertEquals(listOf(Tool.EXPOSURE, Tool.GRAIN), visible.edits.map { it.toolId })
    }

    @Test
    fun rowsKeepStackOrderAndFlagHidden() {
        val edits = listOf(Edit.Exposure(0.5f), Edit.Vignette(0.4f), Edit.Grain(0.3f))
        val rows = LayerList.rows(EditStack(edits), setOf(Tool.VIGNETTE)) { it.toolId.uppercase() }
        assertEquals(listOf("EXPOSURE", "VIGNETTE", "GRAIN"), rows.map { it.label })
        assertFalse(rows[0].hidden)
        assertTrue(rows[1].hidden)
        assertFalse(rows[2].hidden)
    }

    @Test
    fun brushLayersAreIndependent() {
        val edits = listOf(
            Edit.Brush("exposure", 0.5f),
            Edit.Brush("temperature", 0.2f)
        )
        val rows = LayerList.rows(EditStack(edits), setOf("brush:exposure")) { it.toolId }
        assertEquals(2, rows.size)
        assertTrue(rows[0].hidden)
        assertFalse(rows[1].hidden)
        assertEquals(
            listOf("brush:temperature"),
            LayerList.visibleStack(EditStack(edits), setOf("brush:exposure")).edits.map { it.toolId }
        )
    }


    @Test
    fun clearAllForgetsSeveralSessionsAtOnce() {
        val dir = tempDir()
        HiddenLayers.save(dir, "s1", setOf(Tool.VIGNETTE))
        HiddenLayers.save(dir, "s2", setOf(Tool.GRAIN))
        HiddenLayers.save(dir, "s3", setOf(Tool.VIGNETTE))

        HiddenLayers.clearAll(dir, setOf("s1", "s3"))

        assertTrue(HiddenLayers.load(dir, "s1").isEmpty())
        assertTrue(HiddenLayers.load(dir, "s3").isEmpty())
        assertEquals(setOf(Tool.GRAIN), HiddenLayers.load(dir, "s2"), "las demas no se tocan")
    }

    @Test
    fun clearAllOfNothingLeavesEverythingAlone() {
        val dir = tempDir()
        HiddenLayers.save(dir, "s1", setOf(Tool.VIGNETTE))
        HiddenLayers.clearAll(dir, emptySet())
        HiddenLayers.clearAll(dir, setOf("jamas-vista"))
        assertEquals(setOf(Tool.VIGNETTE), HiddenLayers.load(dir, "s1"))
    }

    @Test
    fun moveCarriesTheHidingToTheNewSession() {
        val dir = tempDir()
        HiddenLayers.save(dir, "viejo", setOf(Tool.VIGNETTE, Tool.GRAIN))
        HiddenLayers.save(dir, "otro", setOf(Tool.VIGNETTE))

        HiddenLayers.move(dir, "viejo", "nuevo")

        assertEquals(setOf(Tool.VIGNETTE, Tool.GRAIN), HiddenLayers.load(dir, "nuevo"))
        assertTrue(HiddenLayers.load(dir, "viejo").isEmpty(), "no se queda en los dos sitios")
        assertEquals(setOf(Tool.VIGNETTE), HiddenLayers.load(dir, "otro"))
    }

    @Test
    fun moveFromASessionWithoutHidingDoesNotWipeTheTarget() {
        val dir = tempDir()
        HiddenLayers.save(dir, "destino", setOf(Tool.GRAIN))
        HiddenLayers.move(dir, "sin-nada", "destino")
        assertEquals(setOf(Tool.GRAIN), HiddenLayers.load(dir, "destino"))
    }


    @Test
    fun visibleStackDropsHiddenLayersAndKeepsMasks() {
        val stack = EditStack(
            listOf(Edit.Exposure(0.5f), Edit.Vignette(0.4f)),
            mapOf(Tool.EXPOSURE to LayerMask(listOf(HealStroke(radiusNorm = 0.3f, xs = listOf(0.5f), ys = listOf(0.5f)))))
        )

        val visible = LayerList.visibleStack(stack, setOf(Tool.VIGNETTE))

        assertEquals(listOf(Tool.EXPOSURE), visible.edits.map { it.toolId })
        assertEquals(stack.layerMasks.keys, visible.layerMasks.keys, "las mascaras siguen siendo las suyas")
    }

    @Test
    fun visibleStackWithNothingHiddenIsTheSameStack() {
        val stack = EditStack(listOf(Edit.Exposure(0.5f)))
        assertSame(
            stack, LayerList.visibleStack(stack, emptySet()),
            "sin nada oculto no hace falta copiar la pila"
        )
    }

    @Test
    fun prunedHiddenDropsLayersThatNoLongerExist() {
        // Deshacer, revertir o aplicar un estilo cambian la pila por otra, y lo que sobra
        // no se queda quieto. Los ids son los de una sesion vieja (id = herramienta).
        val pruned = LayerList.prunedHidden(
            EditStack(listOf(Edit.Exposure(0.5f))).layerIds, setOf(Tool.EXPOSURE, Tool.LOOK)
        )

        assertEquals(setOf(Tool.EXPOSURE), pruned, "el look ya no esta en la pila")
    }

    @Test
    fun prunedHiddenKeepsEverythingWhenEveryLayerIsStillThere() {
        val hidden = setOf(Tool.EXPOSURE)
        val edits = listOf(Edit.Exposure(0.5f), Edit.Vignette(0.3f))

        assertSame(
            hidden, LayerList.prunedHidden(EditStack(edits).layerIds, hidden),
            "si no sobra nada no hace falta ni copiar el conjunto"
        )
    }

    @Test
    fun prunedHiddenOnAnEmptyStackHidesNothing() {
        assertEquals(
            emptySet(), LayerList.prunedHidden(emptyList(), setOf(Tool.LOOK)),
            "sin ediciones no hay nada que ocultar"
        )
    }

    @Test
    fun prunedHiddenWithNothingHiddenIsNotAProblem() {
        assertEquals(
            emptySet(), LayerList.prunedHidden(listOf(Tool.EXPOSURE), emptySet())
        )
    }
}

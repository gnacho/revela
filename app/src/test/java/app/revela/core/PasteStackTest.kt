package app.revela.core

import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Copiar y pegar pila (#409, fase 3).
 *
 * Replace deja exactamente las capas, mascaras e ids de A (y el encuadre de B intacto).
 * Insert mete el bloque de A justo detras del slot, o encima sin slot. Dos insert seguidos
 * dan copias independientes, y un deshacer revierte cada modo entero. El portapapeles vive
 * en disco hasta la siguiente copia.
 */
class PasteStackTest {

    private fun mask(): LayerMask =
        LayerMask(listOf(HealStroke(radiusNorm = 0.2f, xs = listOf(0.5f), ys = listOf(0.5f))))

    /** Pila A: exposicion y vineta, la vineta con mascara. */
    private fun a(): EditStack {
        val s = EditStack()
        s.apply(Edit.Exposure(0.4f))
        s.apply(Edit.Vignette(0.6f))
        s.setMask(s.layerIds[1], mask())
        return s
    }

    /** Pila B: grano, detalles y contraste, el grano con mascara. */
    private fun b(): EditStack {
        val s = EditStack()
        s.apply(Edit.Grain(0.3f))
        s.apply(Edit.Details(0.2f, 0.1f))
        s.apply(Edit.Contrast(0.2f))
        s.setMask(s.layerIds[0], mask())
        return s
    }

    @Test
    fun `replace deja exactamente las capas y mascaras de A y el encuadre de B`() {
        val src = a()
        val dst = b()
        dst.adoptGeometry(GeometryModel(quarterTurns = 1))
        val bIds = dst.layerIds.toSet()

        val map = dst.paste(src, replace = true, targetIsRaw = false)

        assertEquals(src.edits, dst.edits, "las capas son las de A, en su orden")
        assertEquals(src.layerIds.toSet(), map.keys, "todas las capas de A se pegan")
        assertEquals(dst.layerIds.toSet(), map.values.toSet(), "cada capa recibe un id nuevo")
        assertEquals(mask(), dst.layerMasks[dst.layerIds[1]], "la mascara de A viaja a su capa")
        assertTrue(dst.layerIds.none { it in bIds }, "no queda ningun id de B")
        assertEquals(GeometryModel(quarterTurns = 1), dst.geometry, "el encuadre de B no se toca")
    }

    @Test
    fun `insert con slot mete A entre el paso uno y el dos`() {
        val src = a()
        val dst = b()
        val bIds = dst.layerIds.toList()
        dst.insertAfter = bIds[0]

        dst.paste(src, replace = false, targetIsRaw = false)

        assertEquals(
            listOf(Tool.GRAIN, Tool.EXPOSURE, Tool.VIGNETTE, Tool.DETAILS, Tool.CONTRAST),
            dst.edits.map { it.toolId }
        )
        assertEquals(bIds[0], dst.layerIds[0], "la primera capa de B sigue donde estaba")
        assertEquals(bIds[1], dst.layerIds[3], "las capas de B no se mueven")
        assertEquals(bIds[2], dst.layerIds[4], "las capas de B no se mueven")
        assertEquals(mask(), dst.layerMasks[bIds[0]], "las mascaras de B no se tocan")
        assertEquals(mask(), dst.layerMasks[dst.layerIds[2]], "la mascara de A viaja a su vineta")
        assertNull(dst.insertAfter, "el slot se limpia al usarse")
    }

    @Test
    fun `insert sin slot o con slot perdido anade A encima`() {
        val src = a()
        val dst = b()
        dst.paste(src, replace = false, targetIsRaw = false)
        assertEquals(
            listOf(Tool.GRAIN, Tool.DETAILS, Tool.CONTRAST, Tool.EXPOSURE, Tool.VIGNETTE),
            dst.edits.map { it.toolId }
        )

        val dst2 = b()
        dst2.insertAfter = "id-que-ya-no-existe"
        dst2.paste(src, replace = false, targetIsRaw = false)
        assertEquals(
            listOf(Tool.GRAIN, Tool.DETAILS, Tool.CONTRAST, Tool.EXPOSURE, Tool.VIGNETTE),
            dst2.edits.map { it.toolId },
            "un slot perdido significa encima, como en place"
        )
    }

    @Test
    fun `dos insert seguidos dan ids disjuntos y mascaras independientes`() {
        val src = a()
        val dst = b()
        dst.insertAfter = dst.layerIds[0]
        val map1 = dst.paste(src, replace = false, targetIsRaw = false)
        dst.insertAfter = dst.layerIds[0]
        val map2 = dst.paste(src, replace = false, targetIsRaw = false)

        val set1 = map1.values.toSet()
        val set2 = map2.values.toSet()
        assertTrue(set1.intersect(set2).isEmpty(), "los ids de las dos copias no se tocan")
        assertTrue(set1.intersect(src.layerIds.toSet()).isEmpty(), "ninguno es id de A")
        assertTrue(set2.intersect(src.layerIds.toSet()).isEmpty(), "ninguno es id de A")

        val vign1 = map1.getValue(src.layerIds[1])
        val vign2 = map2.getValue(src.layerIds[1])
        assertEquals(mask(), dst.maskFor(vign1), "cada copia trae su propia mascara")
        assertEquals(mask(), dst.maskFor(vign2), "cada copia trae su propia mascara")

        dst.setMask(vign1, null)
        assertNull(dst.maskFor(vign1), "quitar la mascara de una copia")
        assertEquals(mask(), dst.maskFor(vign2), "no toca la de la otra")

        val visible = LayerList.visibleStack(dst, setOf(vign1))
        assertTrue(vign1 !in visible.layerIds, "ocultar una copia la quita del render")
        assertTrue(vign2 in visible.layerIds, "la otra sigue visible")
    }

    @Test
    fun `un deshacer revierte cada modo entero`() {
        val src = a()

        val replaceDst = b()
        val rEdits = replaceDst.edits
        val rIds = replaceDst.layerIds
        val rMasks = replaceDst.layerMasks
        val rDepth = replaceDst.undoDepth
        replaceDst.paste(src, replace = true, targetIsRaw = false)
        assertEquals(rDepth + 1, replaceDst.undoDepth, "el pegado gasta un solo paso de deshacer")
        assertTrue(replaceDst.undo())
        assertEquals(rEdits, replaceDst.edits)
        assertEquals(rIds, replaceDst.layerIds)
        assertEquals(rMasks, replaceDst.layerMasks)

        val insertDst = b()
        val iEdits = insertDst.edits
        val iIds = insertDst.layerIds
        val iMasks = insertDst.layerMasks
        insertDst.insertAfter = iIds[0]
        insertDst.paste(src, replace = false, targetIsRaw = false)
        assertTrue(insertDst.undo())
        assertEquals(iEdits, insertDst.edits)
        assertEquals(iIds, insertDst.layerIds)
        assertEquals(iMasks, insertDst.layerMasks)
    }

    @Test
    fun `pegar una pila vacia no hace nada`() {
        val dst = b()
        val depth = dst.undoDepth

        val map = dst.paste(EditStack(), replace = true, targetIsRaw = false)

        assertTrue(map.isEmpty())
        assertEquals(depth, dst.undoDepth, "no gasta ningun paso de deshacer")
        assertEquals(listOf(Tool.GRAIN, Tool.DETAILS, Tool.CONTRAST), dst.edits.map { it.toolId })
    }

    @Test
    fun `pastedHidden traslada los ocultos por el mapa`() {
        val copied = CopiedStack(hidden = listOf("a", "b"))
        val idMap = mapOf("a" to "x")

        assertEquals(
            setOf("x"),
            StackClipboard.pastedHidden(setOf("ya"), copied, idMap, replace = true),
            "Replace se queda solo con los copiados"
        )
        assertEquals(
            setOf("ya", "x"),
            StackClipboard.pastedHidden(setOf("ya"), copied, idMap, replace = false),
            "Insert conserva los actuales y anade los copiados"
        )
        assertEquals(
            emptySet(),
            StackClipboard.pastedHidden(emptySet(), CopiedStack(hidden = listOf("b")), idMap, replace = true),
            "un oculto cuyo id no se mapeo se descarta"
        )
    }

    @Test
    fun `el portapapeles va y viene del disco y la siguiente copia lo reemplaza`() {
        val dir = createTempDirectory("revela_clip").toFile()
        val s = a()
        StackClipboard.save(dir, s, setOf(s.layerIds[0], "otra-foto-o-capa-borrada"))

        val loaded = StackClipboard.load(dir)!!
        val round = StackClipboard.stackOf(loaded)
        assertEquals(s.edits, round.edits)
        assertEquals(s.layerMasks, round.layerMasks)
        assertEquals(setOf(s.layerIds[0]), loaded.hidden.toSet(), "solo viajan las ocultas de la pila copiada")

        val s2 = b()
        StackClipboard.save(dir, s2, emptySet())
        val loaded2 = StackClipboard.load(dir)!!
        assertEquals(s2.edits, StackClipboard.stackOf(loaded2).edits)
        assertTrue(loaded2.hidden.isEmpty())
    }

    @Test
    fun `el portapapeles lee como vacio ficheros malos y tolera claves desconocidas`() {
        val dir = createTempDirectory("revela_clip").toFile()
        assertNull(StackClipboard.load(dir), "sin fichero no hay portapapeles")

        File(dir, "revela_portapapeles.json").writeText("esto no es json")
        assertNull(StackClipboard.load(dir))

        File(dir, "revela_portapapeles.json").writeText("{}")
        assertNull(StackClipboard.load(dir), "un fichero vacio no lleva pila")

        val s = a()
        StackClipboard.save(dir, s, emptySet())
        val raw = File(dir, "revela_portapapeles.json").readText()
        File(dir, "revela_portapapeles.json").writeText(raw.dropLast(1) + ",\"extra\":123}")
        assertTrue(StackClipboard.load(dir) != null, "una clave desconocida no estorba")
    }

    @Test
    fun `insert pega la doble exposicion de A aunque B ya tenga una`() {
        // Desde #416 cada doble exposicion lleva su foto: pueden convivir.
        val src = EditStack()
        src.apply(Edit.Exposure(0.4f))
        src.apply(Edit.DoubleExpo(opacity = 0.5f, uri = "content://a"))
        src.setMask(src.layerIds[1], mask())

        val dst = EditStack()
        dst.apply(Edit.Grain(0.3f))
        dst.apply(Edit.DoubleExpo(opacity = 0.8f, uri = "content://b"))
        val bDe = dst.layerIds[1]

        val map = dst.paste(src, replace = false, targetIsRaw = false)

        assertEquals(
            listOf(Tool.GRAIN, Tool.DOUBLE_EXPO, Tool.EXPOSURE, Tool.DOUBLE_EXPO),
            dst.edits.map { it.toolId }
        )
        assertEquals(bDe, dst.layerIds[1], "la de B se queda")
        assertEquals("content://a", (dst.edits[3] as Edit.DoubleExpo).uri)
        assertEquals(setOf(src.layerIds[0], src.layerIds[1]), map.keys)
        assertTrue(dst.layerMasks.containsKey(map.getValue(src.layerIds[1])), "con su mascara")
    }

    @Test
    fun `insert conserva la doble exposicion de A cuando B no tiene`() {
        val src = EditStack()
        src.apply(Edit.Exposure(0.4f))
        src.apply(Edit.DoubleExpo(opacity = 0.5f, uri = "content://a"))

        val dst = EditStack()
        dst.apply(Edit.Grain(0.3f))

        val map = dst.paste(src, replace = false, targetIsRaw = false)

        assertEquals(listOf(Tool.GRAIN, Tool.EXPOSURE, Tool.DOUBLE_EXPO), dst.edits.map { it.toolId })
        assertEquals(1, dst.edits.count { it is Edit.DoubleExpo })
        assertEquals(setOf(src.layerIds[0], src.layerIds[1]), map.keys)
    }

    @Test
    fun `replace conserva la doble exposicion de A aunque B tuviera una`() {
        val src = EditStack()
        src.apply(Edit.Exposure(0.4f))
        src.apply(Edit.DoubleExpo(opacity = 0.5f, uri = "content://a"))

        val dst = EditStack()
        dst.apply(Edit.Grain(0.3f))
        dst.apply(Edit.DoubleExpo(opacity = 0.8f, uri = "content://b"))

        dst.paste(src, replace = true, targetIsRaw = false)

        assertEquals(listOf(Tool.EXPOSURE, Tool.DOUBLE_EXPO), dst.edits.map { it.toolId })
        assertEquals(1, dst.edits.count { it is Edit.DoubleExpo })
        assertEquals(0.5f, (dst.edits[1] as Edit.DoubleExpo).opacity, 1e-6f)
    }
}

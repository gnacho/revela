package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Reglas de pila de la capa Develop (#429): siempre al principio, una sola, paste y estilos. */
class DevelopStackTest {

    @Test
    fun `el Develop cae al indice 0 desde una pila vacia`() {
        val s = EditStack()
        s.apply(Edit.Develop(exposure = 0.5f))
        assertEquals(listOf(Tool.DEVELOP), s.edits.map { it.toolId })
        assertEquals(0.5f, (s.edits[0] as Edit.Develop).exposure, 1e-6f)
    }

    @Test
    fun `el Develop cae al indice 0 por delante de lo que ya habia`() {
        val s = EditStack()
        s.apply(Edit.Exposure(0.4f))
        s.apply(Edit.Develop())
        assertEquals(listOf(Tool.DEVELOP, Tool.EXPOSURE), s.edits.map { it.toolId })
    }

    @Test
    fun `volver a aplicar Develop sustituye en su sitio y conserva el id`() {
        val s = EditStack()
        s.apply(Edit.Exposure(0.4f))
        s.apply(Edit.Develop(exposure = 0.5f))
        val devId = s.layerIds[0]
        s.apply(Edit.Develop(temperature = 0.2f))
        assertEquals(listOf(Tool.DEVELOP, Tool.EXPOSURE), s.edits.map { it.toolId })
        assertEquals(devId, s.layerIds[0], "el id no cambia al sustituir en su sitio")
        assertEquals(1, s.edits.count { it is Edit.Develop })
        assertEquals(0.2f, (s.edits[0] as Edit.Develop).temperature, 1e-6f)
    }

    @Test
    fun `con paso abierto y slot de insercion el Develop sigue en el indice 0`() {
        val s = EditStack()
        s.apply(Edit.Exposure(0.4f))
        s.insertAfter = s.layerIds[0]
        s.beginStep()
        s.apply(Edit.Develop())
        assertEquals(listOf(Tool.DEVELOP, Tool.EXPOSURE), s.edits.map { it.toolId })
        assertEquals(1, s.edits.count { it is Edit.Develop })
    }

    @Test
    fun `deshacer quita el Develop`() {
        val s = EditStack()
        s.apply(Edit.Exposure(0.4f))
        s.apply(Edit.Develop())
        s.undo()
        assertEquals(listOf(Tool.EXPOSURE), s.edits.map { it.toolId })
    }

    @Test
    fun `aplicar un estilo de una pila con Develop no deja Develop`() {
        val conDevelop = EditStack()
        conDevelop.apply(Edit.Develop(exposure = 0.5f))
        conDevelop.apply(Edit.Exposure(0.4f))
        val estilo = StyleLayers.reusable(conDevelop.edits)

        val s = EditStack()
        s.applyStyle(estilo)
        assertTrue(s.edits.none { it is Edit.Develop }, "los estilos no llevan Develop")
        assertEquals(listOf(Tool.EXPOSURE), s.edits.map { it.toolId })
    }

    @Test
    fun `un estilo guardado desde una pila con Develop no lo incluye`() {
        val s = EditStack()
        s.apply(Edit.Develop())
        s.apply(Edit.Grain(0.3f))
        val json = StyleLayers.reusableJson(s.toJson())
        assertTrue(!json.contains("\"develop\""), json)
    }

    @Test
    fun `pegar sobre un RAW lleva el Develop del origen al indice 0 con id nuevo`() {
        val src = EditStack()
        src.apply(Edit.Develop(exposure = 0.5f))
        src.apply(Edit.Exposure(0.4f))

        val dst = EditStack()
        dst.apply(Edit.Develop(temperature = 0.2f))
        dst.apply(Edit.Grain(0.3f))
        val dstDevId = dst.layerIds[0]

        dst.paste(src, replace = true, targetIsRaw = true)

        assertEquals(listOf(Tool.DEVELOP, Tool.EXPOSURE), dst.edits.map { it.toolId })
        assertEquals(0.5f, (dst.edits[0] as Edit.Develop).exposure, 1e-6f)
        assertTrue(dst.layerIds[0] != dstDevId, "el Develop del origen recibe un id nuevo")
        assertEquals(1, dst.edits.count { it is Edit.Develop })
    }

    @Test
    fun `insertar sobre un RAW tambien sustituye el Develop del destino`() {
        val src = EditStack()
        src.apply(Edit.Develop(exposure = 0.5f))
        src.apply(Edit.Exposure(0.4f))

        val dst = EditStack()
        dst.apply(Edit.Develop(temperature = 0.2f))
        dst.apply(Edit.Grain(0.3f))

        dst.paste(src, replace = false, targetIsRaw = true)

        assertEquals(listOf(Tool.DEVELOP, Tool.GRAIN, Tool.EXPOSURE), dst.edits.map { it.toolId })
        assertEquals(0.5f, (dst.edits[0] as Edit.Develop).exposure, 1e-6f)
        assertEquals(1, dst.edits.count { it is Edit.Develop })
    }

    @Test
    fun `pegar sobre un no-RAW descarta el Develop en ambos modos`() {
        val src = EditStack()
        src.apply(Edit.Develop(exposure = 0.5f))
        src.apply(Edit.Exposure(0.4f))

        val dstReplace = EditStack()
        dstReplace.apply(Edit.Grain(0.3f))
        dstReplace.paste(src, replace = true, targetIsRaw = false)
        assertEquals(listOf(Tool.EXPOSURE), dstReplace.edits.map { it.toolId })

        val dstInsert = EditStack()
        dstInsert.apply(Edit.Grain(0.3f))
        dstInsert.paste(src, replace = false, targetIsRaw = false)
        assertEquals(listOf(Tool.GRAIN, Tool.EXPOSURE), dstInsert.edits.map { it.toolId })
    }

    @Test
    fun `el json de una capa Develop vacia son todos ceros`() {
        val s = EditStack.fromJson("""{"edits":[{"type":"develop"}]}""")
        val dev = s.edits.single() as Edit.Develop
        assertEquals(0f, dev.exposure)
        assertEquals(0f, dev.shadows)
        assertEquals(0f, dev.highlights)
        assertEquals(0f, dev.contrast)
        assertEquals(0f, dev.structure)
        assertEquals(0f, dev.temperature)
        assertEquals(0f, dev.tint)
    }

    @Test
    fun `el json redondea la capa Develop`() {
        val s = EditStack()
        s.apply(Edit.Develop(exposure = 0.5f, tint = -0.25f))
        val vuelta = EditStack.fromJson(s.toJson())
        assertEquals(s.edits, vuelta.edits)
    }

    @Test
    fun `la normalizacion deja un solo Develop al principio`() {
        val s = EditStack.fromJson(
            """{"edits":[{"type":"exposure","stops":0.5},
                {"type":"develop","exposure":1.0},
                {"type":"contrast","amount":0.3},
                {"type":"develop","temperature":0.5}]}"""
        )
        assertEquals(listOf(Tool.DEVELOP, Tool.EXPOSURE, Tool.CONTRAST), s.edits.map { it.toolId })
        assertEquals(1.0f, (s.edits[0] as Edit.Develop).exposure, 1e-6f)
        assertEquals(1, s.edits.count { it is Edit.Develop })
    }

    @Test
    fun `la mascara no se ofrece para Develop`() {
        assertTrue(!FramePipeline.isMaskable(Edit.Develop()))
        assertNull(DevelopControls.hookFor(Edit.Develop(), 1f))
    }
}

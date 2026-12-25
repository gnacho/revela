package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CropRatioTest {

    private val minSize = 0.08f

    private fun pixelRatio(g: GeometryModel, frameAspect: Float): Float =
        (g.cropWidthNorm / g.cropHeightNorm) * frameAspect

    private fun assertValid(g: GeometryModel, ratio: Float, frameAspect: Float) {
        assertTrue(g.cropLeft in 0f..1f, "left fuera: ${g.cropLeft}")
        assertTrue(g.cropTop in 0f..1f, "top fuera: ${g.cropTop}")
        assertTrue(g.cropRight in 0f..1f, "right fuera: ${g.cropRight}")
        assertTrue(g.cropBottom in 0f..1f, "bottom fuera: ${g.cropBottom}")
        assertTrue(g.cropWidthNorm >= minSize - 1e-4f, "ancho bajo minimo: ${g.cropWidthNorm}")
        assertTrue(g.cropHeightNorm >= minSize - 1e-4f, "alto bajo minimo: ${g.cropHeightNorm}")
        assertEquals(ratio, pixelRatio(g, frameAspect), 1e-3f, "proporcion derivada")
    }

    @Test
    fun freeHasNullPixelRatio() {
        assertNull(CropRatio.FREE.pixelRatio(1f))
    }

    @Test
    fun originalIsFrameAspect() {
        assertEquals(4f / 3f, CropRatio.ORIGINAL.pixelRatio(4f / 3f)!!, 1e-6f)
        assertEquals(3f / 4f, CropRatio.ORIGINAL.pixelRatio(3f / 4f)!!, 1e-6f)
    }

    @Test
    fun fixedRatiosAreAbsolute() {
        assertEquals(1f, CropRatio.SQUARE.pixelRatio(2f)!!, 1e-6f)
        assertEquals(3f / 2f, CropRatio.THREE_TWO.pixelRatio(2f)!!, 1e-6f)
        assertEquals(2f / 3f, CropRatio.TWO_THREE.pixelRatio(2f)!!, 1e-6f)
        assertEquals(16f / 9f, CropRatio.SIXTEEN_NINE.pixelRatio(2f)!!, 1e-6f)
    }

    @Test
    fun everyCornerKeepsPixelRatioAndBounds() {
        // Foto 4:3 con proporcion 1:1 en pixeles: en unidades normalizadas q = 0.75.
        val frameAspect = 4f / 3f
        val ratio = 1f
        val corners = listOf(
            CropHandle.TOP_LEFT to Pair(0.6f, 0.6f),
            CropHandle.TOP_RIGHT to Pair(0.4f, 0.6f),
            CropHandle.BOTTOM_LEFT to Pair(0.6f, 0.4f),
            CropHandle.BOTTOM_RIGHT to Pair(0.4f, 0.4f)
        )
        for ((handle, p) in corners) {
            val g = CropRatioMath.resizeLocked(
                GeometryModel(), handle, p.first, p.second, ratio, frameAspect, minSize
            )
            assertValid(g, ratio, frameAspect)
        }
    }

    @Test
    fun everyEdgeKeepsPixelRatioAndBounds() {
        val frameAspect = 4f / 3f
        val ratio = 1f
        val edges = listOf(
            CropHandle.LEFT to 0.3f,
            CropHandle.RIGHT to 0.7f,
            CropHandle.TOP to 0.3f,
            CropHandle.BOTTOM to 0.7f
        )
        for ((handle, d) in edges) {
            // dx/dy se reparten segun el borde: LEFT/RIGHT mueven x, TOP/BOTTOM mueven y.
            val dx = if (handle == CropHandle.LEFT || handle == CropHandle.RIGHT) d else 0.5f
            val dy = if (handle == CropHandle.TOP || handle == CropHandle.BOTTOM) d else 0.5f
            val g = CropRatioMath.resizeLocked(
                GeometryModel(), handle, dx, dy, ratio, frameAspect, minSize
            )
            assertValid(g, ratio, frameAspect)
        }
    }

    @Test
    fun cornerAnchorsOppositeCorner() {
        // Cuadrado 1:1 en pixeles sobre lienzo cuadrado: q = 1. Arrastrar TOP_LEFT a (0.25, 0.25)
        // ancla (1,1) y deja la esquina justo ahi.
        val g = CropRatioMath.resizeLocked(
            GeometryModel(), CropHandle.TOP_LEFT, 0.25f, 0.25f, 1f, 1f, minSize
        )
        assertEquals(0.25f, g.cropLeft, 1e-4f)
        assertEquals(0.25f, g.cropTop, 1e-4f)
        assertEquals(1f, g.cropRight, 1e-4f)
        assertEquals(1f, g.cropBottom, 1e-4f)
    }

    @Test
    fun edgeCentersTheOtherDimension() {
        // Borde IZQUIERDO a 0.25 sobre cuadrado 1:1: alto centrado en 0.5.
        val g = CropRatioMath.resizeLocked(
            GeometryModel(), CropHandle.LEFT, 0.25f, 0.5f, 1f, 1f, minSize
        )
        assertEquals(0.25f, g.cropLeft, 1e-4f)
        assertEquals(0.125f, g.cropTop, 1e-4f)
        assertEquals(0.875f, g.cropBottom, 1e-4f)
        assertEquals(1f, g.cropRight, 1e-4f)
    }

    @Test
    fun clampsToBoundsOnOvershoot() {
        // Esquina arrastrada fuera del lienzo: queda pegada a 0..1.
        val g = CropRatioMath.resizeLocked(
            GeometryModel(), CropHandle.BOTTOM_RIGHT, 2f, 2f, 1f, 1f, minSize
        )
        assertTrue(g.cropRight <= 1f + 1e-4f)
        assertTrue(g.cropBottom <= 1f + 1e-4f)
        assertEquals(1f, pixelRatio(g, 1f), 1e-3f)
    }

    @Test
    fun respectsMinSizeWhenDraggingTiny() {
        val g = CropRatioMath.resizeLocked(
            GeometryModel(), CropHandle.BOTTOM_RIGHT, 0.001f, 0.001f, 1f, 1f, minSize
        )
        assertTrue(g.cropWidthNorm >= minSize - 1e-4f, "ancho: ${g.cropWidthNorm}")
        assertTrue(g.cropHeightNorm >= minSize - 1e-4f, "alto: ${g.cropHeightNorm}")
        assertEquals(1f, pixelRatio(g, 1f), 1e-3f)
    }
}

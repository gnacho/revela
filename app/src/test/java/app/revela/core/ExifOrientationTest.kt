package app.revela.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExifOrientationTest {

    /** Imagen 3x2 con un valor distinto por pixel: 1..6. */
    private fun sample(): IntArray = intArrayOf(1, 2, 3, 4, 5, 6)
    private val w = 3
    private val h = 2

    private fun applied(tag: Int): Triple<IntArray, Int, Int> =
        ExifOrientation.apply(sample(), w, h, ExifOrientation.transformOf(tag))

    @Test
    fun tagNormalEsIdentidad() {
        assertTrue(ExifOrientation.transformOf(ExifOrientation.NORMAL).isIdentity)
        val (px, pw, ph) = applied(ExifOrientation.NORMAL)
        assertEquals(listOf(1, 2, 3, 4, 5, 6), px.toList())
        assertEquals(3, pw)
        assertEquals(2, ph)
    }

    @Test
    fun tagDesconocidoOAusenteEsIdentidad() {
        assertTrue(ExifOrientation.transformOf(0).isIdentity)
        assertTrue(ExifOrientation.transformOf(-1).isIdentity)
        assertTrue(ExifOrientation.transformOf(99).isIdentity)
    }

    @Test
    fun flipHorizontalEspejaLasColumnas() {
        val (px, pw, ph) = applied(ExifOrientation.FLIP_HORIZONTAL)
        assertEquals(listOf(3, 2, 1, 6, 5, 4), px.toList())
        assertEquals(3, pw)
        assertEquals(2, ph)
    }

    @Test
    fun flipVerticalEspejaLasFilas() {
        val (px, pw, ph) = applied(ExifOrientation.FLIP_VERTICAL)
        assertEquals(listOf(4, 5, 6, 1, 2, 3), px.toList())
        assertEquals(3, pw)
        assertEquals(2, ph)
    }

    @Test
    fun rotate180InvierteTodo() {
        val (px, pw, ph) = applied(ExifOrientation.ROTATE_180)
        assertEquals(listOf(6, 5, 4, 3, 2, 1), px.toList())
        assertEquals(3, pw)
        assertEquals(2, ph)
    }

    @Test
    fun rotate90GiraHorarioEIntercambiaEjes() {
        val (px, pw, ph) = applied(ExifOrientation.ROTATE_90)
        // 1 2 3 / 4 5 6  ->  4 1 / 5 2 / 6 3
        assertEquals(listOf(4, 1, 5, 2, 6, 3), px.toList())
        assertEquals(2, pw)
        assertEquals(3, ph)
    }

    @Test
    fun rotate270GiraAntihorarioEIntercambiaEjes() {
        val (px, pw, ph) = applied(ExifOrientation.ROTATE_270)
        // 1 2 3 / 4 5 6  ->  3 6 / 2 5 / 1 4
        assertEquals(listOf(3, 6, 2, 5, 1, 4), px.toList())
        assertEquals(2, pw)
        assertEquals(3, ph)
    }

    /** Transpose = reflejo en la diagonal principal: salida(x, y) = entrada(y, x). */
    @Test
    fun transposeEsLaDiagonalPrincipal() {
        val (px, pw, ph) = applied(ExifOrientation.TRANSPOSE)
        assertEquals(2, pw)
        assertEquals(3, ph)
        val src = sample()
        for (y in 0 until ph) {
            for (x in 0 until pw) {
                assertEquals("($x,$y)", src[x * w + y], px[y * pw + x])
            }
        }
    }

    /** Transverse = reflejo en la antidiagonal: salida(x, y) = entrada(w-1-y, h-1-x). */
    @Test
    fun transverseEsLaAntidiagonal() {
        val (px, pw, ph) = applied(ExifOrientation.TRANSVERSE)
        assertEquals(2, pw)
        assertEquals(3, ph)
        val src = sample()
        for (y in 0 until ph) {
            for (x in 0 until pw) {
                assertEquals("($x,$y)", src[(h - 1 - x) * w + (w - 1 - y)], px[y * pw + x])
            }
        }
    }

    @Test
    fun dosGirosDe90EquivalenA180() {
        val t = ExifOrientation.transformOf(ExifOrientation.ROTATE_90)
        val once = ExifOrientation.apply(sample(), w, h, t)
        val twice = ExifOrientation.apply(once.first, once.second, once.third, t)
        assertEquals(applied(ExifOrientation.ROTATE_180).first.toList(), twice.first.toList())
    }

    @Test
    fun swapsAxesSoloEnGirosImpares() {
        assertTrue(ExifOrientation.transformOf(ExifOrientation.ROTATE_90).swapsAxes)
        assertTrue(ExifOrientation.transformOf(ExifOrientation.ROTATE_270).swapsAxes)
        assertFalse(ExifOrientation.transformOf(ExifOrientation.ROTATE_180).swapsAxes)
        assertFalse(ExifOrientation.transformOf(ExifOrientation.NORMAL).swapsAxes)
    }

    @Test
    fun mirrorHorizontalEsSuPropiaInversa() {
        val px = sample()
        FrameMath.mirrorHorizontalInPlace(px, w, h)
        FrameMath.mirrorHorizontalInPlace(px, w, h)
        assertEquals(sample().toList(), px.toList())
    }
}

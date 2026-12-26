package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Bokeh del desenfoque de lente (#393). */
class BokehMathTest {

    private fun lum(p: Int) = ((p ushr 16) and 0xFF) + ((p ushr 8) and 0xFF) + (p and 0xFF)

    @Test
    fun `el disco tiene el ancho del circulo en cada fila, con borde fraccionario`() {
        val h = BokehMath.halfWidths(HighlightShape.DISC, 4)
        assertEquals(9, h.size)
        assertEquals(4f, h[4], 1e-6f)
        assertEquals(0f, h[0], 1e-6f)
        assertEquals(0f, h[8], 1e-6f)
        assertEquals(3.4641f, h[2], 1e-3f) // dy = -2: sqrt(16 - 4)
    }

    @Test
    fun `el hexagono es plano arriba y abajo y acaba en punta a los lados`() {
        val h = BokehMath.halfWidths(HighlightShape.HEXAGON, 4)
        assertEquals(4f, h[4], 1e-6f)          // centro: llega al vertice
        assertEquals(2.2679f, h[7], 1e-3f)      // dy = 3: 4 - 3/sqrt(3)
        assertTrue(h[0] < 0f && h[8] < 0f)      // por encima del lado plano, fuera
    }

    @Test
    fun `solo los brillos se realzan`() {
        assertEquals(1f, BokehMath.gain(0.5f), 0f)
        assertEquals(1f, BokehMath.gain(BokehMath.HIGHLIGHT_FROM), 0f)
        assertEquals(BokehMath.HIGHLIGHT_GAIN, BokehMath.gain(BokehMath.HIGHLIGHT_FULL), 1e-6f)
        assertEquals(BokehMath.HIGHLIGHT_GAIN, BokehMath.gain(1f), 1e-6f)
        val mid = BokehMath.gain((BokehMath.HIGHLIGHT_FROM + BokehMath.HIGHLIGHT_FULL) / 2f)
        assertEquals(1f + (BokehMath.HIGHLIGHT_GAIN - 1f) / 2f, mid, 1e-5f)
        // Curva suave (smoothstep), no rampa: al cuarto del tramo sube 0.15625 y no 0.25.
        val cuarto = BokehMath.gain(BokehMath.HIGHLIGHT_FROM + (BokehMath.HIGHLIGHT_FULL - BokehMath.HIGHLIGHT_FROM) / 4f)
        assertEquals(1f + (BokehMath.HIGHLIGHT_GAIN - 1f) * 0.15625f, cuarto, 1e-4f)
    }

    @Test
    fun `un gris plano no cambia de tono`() {
        val w = 64
        val h = 48
        val gris = 0xFF808080.toInt()
        val out = BokehMath.levels(IntArray(w * h) { gris }, w, h, intArrayOf(12), HighlightShape.DISC)[0]
        for (p in out) {
            for (s in intArrayOf(16, 8, 0)) {
                val v = (p ushr s) and 0xFF
                assertTrue(kotlin.math.abs(v - 0x80) <= 1, "canal $s = $v")
            }
        }
    }

    private fun puntoDeLuz(w: Int, h: Int): IntArray {
        val px = IntArray(w * h) { 0xFF101010.toInt() }
        for (y in h / 2 - 2..h / 2 + 2) for (x in w / 2 - 2..w / 2 + 2) px[y * w + x] = 0xFFFFFFFF.toInt()
        return px
    }

    @Test
    fun `un punto de luz se abre en un disco donde la caja lo apaga`() {
        val w = 240
        val h = 240
        val r = 40
        val src = puntoDeLuz(w, h)
        val bokeh = BokehMath.levels(src, w, h, intArrayOf(r), HighlightShape.DISC)[0]
        val caja = FrameMath.boxBlur(src, w, h, r)
        val c = h / 2 * w + w / 2
        val dentro = h / 2 * w + w / 2 + (r * 0.6f).toInt()
        val fuera = h / 2 * w + w / 2 + (r * 1.4f).toInt()
        // La caja deja el punto casi en el fondo; el bokeh lo mantiene claramente visible.
        assertTrue(lum(bokeh[c]) > lum(caja[c]) + 60, "centro ${lum(bokeh[c])} vs caja ${lum(caja[c])}")
        // Disco: dentro del radio, claro; bien fuera, vuelve al fondo.
        assertTrue(lum(bokeh[dentro]) > lum(bokeh[fuera]) + 60, "dentro ${lum(bokeh[dentro])} fuera ${lum(bokeh[fuera])}")
        assertTrue(lum(bokeh[fuera]) < 3 * 0x10 + 12)
    }

    @Test
    fun `el hexagono no llega tan arriba como el disco`() {
        val w = 240
        val h = 240
        val r = 40
        val src = puntoDeLuz(w, h)
        val disco = BokehMath.levels(src, w, h, intArrayOf(r), HighlightShape.DISC)[0]
        val hexa = BokehMath.levels(src, w, h, intArrayOf(r), HighlightShape.HEXAGON)[0]
        // En vertical a 0.95 r el disco aun cubre y el hexagono (lado plano a 0.866 r) no.
        val arriba = (h / 2 - (r * 0.95f).toInt()) * w + w / 2
        assertTrue(lum(disco[arriba]) > lum(hexa[arriba]) + 30, "disco ${lum(disco[arriba])} hexa ${lum(hexa[arriba])}")
    }

    @Test
    fun `el desenfoque de lente con bokeh mantiene la luz y sin el la apaga`() {
        val w = 240
        val h = 240
        val sin = puntoDeLuz(w, h)
        val con = sin.copyOf()
        // Zona nitida en la esquina: el punto del centro cae en pleno desenfoque.
        FrameMath.applyLensBlur(sin, w, h, 1f, centerX = 0f, centerY = 0f)
        FrameMath.applyLensBlur(con, w, h, 1f, centerX = 0f, centerY = 0f, highlightShape = HighlightShape.DISC)
        val c = h / 2 * w + w / 2
        assertTrue(lum(con[c]) > lum(sin[c]) + 40, "con ${lum(con[c])} sin ${lum(sin[c])}")
    }

    @Test
    fun `el borde de cada fila cuenta solo su parte fraccionaria`() {
        // Una fila con un impulso en x = 5 y media anchura 1.5: en x = 7 la ventana es 6..8
        // mas medio pixel a cada lado (x = 5 y x = 9), o sea 0.5 / (3 + 0.5 + 0.5).
        val a = FloatArray(11).also { it[5] = 1f }
        val out = BokehMath.spread(a, 11, 1, floatArrayOf(1.5f))
        assertEquals(0.125f, out[7], 1e-6f)
        assertEquals(0f, out[8], 1e-6f)
        assertEquals(1f / 4f, out[5], 1e-6f)
    }

    // --- #490: la version rapida da exactamente los mismos pixeles que la de antes ---

    private fun imagen(w: Int, h: Int, seed: Int): IntArray {
        val r = kotlin.random.Random(seed)
        return IntArray(w * h) {
            // Un 5 % de brillos casi blancos, para que el realce entre en juego.
            if (r.nextInt(20) == 0) 0xFFF8F4EE.toInt()
            else (0xFF shl 24) or (r.nextInt(256) shl 16) or (r.nextInt(256) shl 8) or r.nextInt(256)
        }
    }

    @Test
    fun `levels es identico bit a bit a la version anterior`() {
        val casos = listOf(Triple(97, 61, intArrayOf(3, 9, 17, 26)), Triple(1, 1, intArrayOf(1, 4)),
            Triple(5, 40, intArrayOf(2, 30)), Triple(130, 7, intArrayOf(8, 40)), Triple(64, 64, intArrayOf(1)))
        for ((w, h, radii) in casos) for (shape in listOf(HighlightShape.DISC, HighlightShape.HEXAGON)) {
            val src = imagen(w, h, w * 31 + h)
            val nuevo = BokehMath.levels(src, w, h, radii, shape)
            val viejo = BokehReference.levels(src, w, h, radii, shape)
            for (k in radii.indices) {
                kotlin.test.assertContentEquals(viejo[k], nuevo[k], "${w}x$h $shape radio ${radii[k]}")
            }
        }
    }

    @Test
    fun `spread es identico bit a bit con anchuras fraccionarias y enteras`() {
        val r = kotlin.random.Random(7)
        for ((w, h) in listOf(1 to 1, 3 to 9, 23 to 17, 90 to 5)) {
            val a = FloatArray(w * h) { r.nextFloat() }
            for (half in listOf(floatArrayOf(1.5f), floatArrayOf(0f, 2f, 0f), floatArrayOf(-1f, 3.25f, 7.9f, 3.25f, -1f),
                BokehMath.halfWidths(HighlightShape.DISC, 6), BokehMath.halfWidths(HighlightShape.HEXAGON, 11))) {
                kotlin.test.assertContentEquals(BokehReference.spread(a, w, h, half), BokehMath.spread(a, w, h, half), "${w}x$h")
            }
        }
    }

    @Test
    fun `la tabla de la raiz da el mismo byte que la raiz`() {
        fun exacta(v: Float) = (kotlin.math.sqrt(v.coerceIn(0f, 1f)) * 255f + 0.5f).toInt().coerceIn(0, 255)
        // Todos los floats de [0, 1] de 64 en 64 bits, mas los bordes y lo que cae fuera.
        var bits = 0
        val uno = 1f.toRawBits()
        while (bits <= uno) {
            val v = Float.fromBits(bits)
            kotlin.test.assertEquals(exacta(v), BokehMath.Gamma.toByte(v), "v=$v")
            bits += 64
        }
        for (v in floatArrayOf(-0f, -1f, 1.5f, Float.NaN, Float.MIN_VALUE, 1f, Math.nextDown(1f))) {
            kotlin.test.assertEquals(exacta(v), BokehMath.Gamma.toByte(v), "v=$v")
        }
    }
}

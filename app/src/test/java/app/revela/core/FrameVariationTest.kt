package app.revela.core

import java.nio.ByteBuffer
import java.util.zip.CRC32
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Variaciones de marco (#426): el ciclo puro y el render de cada variacion.
 *
 * El render se mide con un pintor de cobertura propio sobre las figuras de [FrameGeometry],
 * porque el marco de verdad se dibuja con un Canvas de android y no corre en la JVM. Las
 * figuras son las MISMAS que consume TextCompositor, asi que si una variacion cambia la
 * geometria aqui, tambien cambia lo que se ve en la pantalla y en el fichero.
 *
 * El golden se congelo con la variacion 0, que reproduce pixel a pixel el marco de antes
 * de #426: si alguien mueve esos numeros, el test lo delata.
 */
class FrameVariationTest {

    // Un grosor realista (el de fabrica sobre una foto de tamano medio) para que las dos
    // lineas del Doble queden separadas y la banda de Pelicula y el pie de Instantanea no
    // se queden clavados en su tope del alto: con un grosor de un pixel la variacion del
    // Doble no se ve y el test daria un falso "no cambia nada".
    private val w = 96
    private val h = 120
    private val t = 6f

    // --- ciclo puro ---

    @Test
    fun `cada estilo declara sus variaciones`() {
        assertEquals(2, FrameVariation.count(FrameStyle.SOLID))
        for (style in listOf(
            FrameStyle.INSET, FrameStyle.DOUBLE, FrameStyle.ROUNDED, FrameStyle.CORNERS,
            FrameStyle.FILM, FrameStyle.POLAROID, FrameStyle.HAIRLINE
        )) {
            assertEquals(3, FrameVariation.count(style), style)
        }
        assertEquals(1, FrameVariation.count("inventado"))
    }

    @Test
    fun `el ciclo pasa por todas y vuelve a cero`() {
        var v = 0
        val vistos = mutableListOf<Int>()
        repeat(FrameVariation.count(FrameStyle.INSET) + 1) {
            vistos.add(v)
            v = FrameVariation.cycle(FrameStyle.INSET, v)
        }
        assertEquals(listOf(0, 1, 2, 0), vistos)
    }

    @Test
    fun `la variacion guardada fuera de rango envuelve sin romper`() {
        assertEquals(0, FrameVariation.normalise(FrameStyle.INSET, 0))
        assertEquals(1, FrameVariation.normalise(FrameStyle.INSET, 1))
        assertEquals(2, FrameVariation.normalise(FrameStyle.INSET, 5))
        assertEquals(2, FrameVariation.normalise(FrameStyle.INSET, -1))
        assertEquals(0, FrameVariation.normalise("inventado", 7))
    }

    // --- render ---

    @Test
    fun `la variacion se omite en cero y se lee de una sesion vieja`() {
        // encodeDefaults=false: la variacion de fabrica no viaja en el fichero, asi que una
        // sesion guardada antes de #426 abre con la variacion 0 sin migrar nada.
        val sinVariacion = EditStack.editsJson(listOf(Edit.Frame()))
        assertFalse("variation" in sinVariacion, sinVariacion)
        assertEquals(0, (EditStack.fromJson(sinVariacion).edits.single() as Edit.Frame).variation)
        // Con el campo puesto se conserva.
        val conVariacion = EditStack.editsJson(listOf(Edit.Frame(style = FrameStyle.INSET, variation = 2)))
        assertEquals(2, (EditStack.fromJson(conVariacion).edits.single() as Edit.Frame).variation)
    }

    @Test
    fun `la variacion de fabrica de cada estilo es el spec neutro`() {
        // El spec neutro es exactamente lo que dibujaba el marco antes de #426: la variacion
        // 0 tiene que dar esos numeros, ni uno mas.
        for (style in FrameStyle.ids) {
            assertEquals(FrameSpec(), FrameGeometry.spec(style, 0), style)
        }
    }

    @Test
    fun `todas las variaciones de fabrica pintan el mismo golden`() {
        val imagenes = FrameStyle.ids.map { rasterize(it, 0) }
        assertEquals(GOLDEN_CRC, crc(imagenes))
    }

    @Test
    fun `cada variacion pinta distinto de la de fabrica`() {
        for (style in FrameStyle.ids) {
            val fabrica = rasterize(style, 0)
            assertTrue(fabrica.any { it != NEGRO }, "$style: la variacion 0 no pinta nada")
            for (v in 1 until FrameVariation.count(style)) {
                assertFalse(
                    fabrica.contentEquals(rasterize(style, v)),
                    "$style: la variacion $v no cambia el render"
                )
            }
        }
    }

    @Test
    fun `el marco ofrece el grosor al gesto de parametros`() {
        val f = ToolParams.of(Edit.Frame(widthPct = 0.05f))
        assertEquals(listOf(ToolParams.THICKNESS), f.map { it.id })
        assertEquals(0.01f, f[0].min)
        assertEquals(0.25f, f[0].max)
        assertEquals(0.05f, f[0].value)
        assertEquals(0.08f, (f[0].with(0.08f) as Edit.Frame).widthPct, 1e-6f)
        // Mover el grosor no toca la variacion.
        val conVariacion = Edit.Frame(widthPct = 0.05f, variation = 1)
        assertEquals(1, (ToolParams.of(conVariacion)[0].with(0.08f) as Edit.Frame).variation)
    }

    // --- pintor de cobertura ---

    private val NEGRO = 0xFF000000.toInt()

    /** Rasteriza el marco sobre una imagen pequena, en gris por cobertura. */
    private fun rasterize(style: String, variation: Int): IntArray {
        val shapes = FrameGeometry.shapes(style, variation, w.toFloat(), h.toFloat(), t)
        val out = IntArray(w * h)
        val ss = 4
        for (y in 0 until h) {
            for (x in 0 until w) {
                var hits = 0
                for (sy in 0 until ss) {
                    for (sx in 0 until ss) {
                        val px = x + (sx + 0.5f) / ss
                        val py = y + (sy + 0.5f) / ss
                        if (covered(px, py, shapes)) hits++
                    }
                }
                val v = hits * 255 / (ss * ss)
                out[y * w + x] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
            }
        }
        return out
    }

    private fun covered(px: Float, py: Float, shapes: List<FrameShape>): Boolean {
        var on = false
        for (s in shapes) {
            when (s) {
                is FrameShape.RectFill -> if (inRect(px, py, s.l, s.t, s.r, s.b)) on = true
                is FrameShape.RectStroke -> if (inStrokeRect(px, py, s.l, s.t, s.r, s.b, s.width)) on = true
                is FrameShape.RoundRectStroke -> if (inStrokeRoundRect(px, py, s)) on = true
                is FrameShape.RoundRectClear -> if (inRoundRect(px, py, s.l, s.t, s.r, s.b, s.rx, s.ry)) on = false
                is FrameShape.Line -> if (inLine(px, py, s.x0, s.y0, s.x1, s.y1, s.width)) on = true
            }
        }
        return on
    }

    private fun inRect(px: Float, py: Float, l: Float, t: Float, r: Float, b: Float): Boolean =
        px >= l && px <= r && py >= t && py <= b

    private fun inStrokeRect(
        px: Float, py: Float, l: Float, t: Float, r: Float, b: Float, width: Float
    ): Boolean {
        val w2 = width / 2f
        return inRect(px, py, l - w2, t - w2, r + w2, b + w2) &&
            !inRect(px, py, l + w2, t + w2, r - w2, b - w2)
    }

    private fun inRoundRect(
        px: Float, py: Float, l: Float, t: Float, r: Float, b: Float, rx: Float, ry: Float
    ): Boolean {
        // SDF de rectangulo redondeado que aguanta radios mayores que la mitad de la caja
        // (un radio de 8x el grosor puede dar una pastilla entera). El clamp simple
        // `coerceIn(l + rx, r - rx)` revienta ahi con un rango vacio.
        val halfW = (r - l) / 2f
        val halfH = (b - t) / 2f
        val cx = (l + r) / 2f
        val cy = (t + b) / 2f
        val qx = abs(px - cx) - (halfW - rx)
        val qy = abs(py - cy) - (halfH - ry)
        val dx = maxOf(0f, qx)
        val dy = maxOf(0f, qy)
        return dx * dx + dy * dy <= rx * ry
    }

    private fun inStrokeRoundRect(px: Float, py: Float, s: FrameShape.RoundRectStroke): Boolean {
        val w2 = s.width / 2f
        val outer = inRoundRect(
            px, py, s.l - w2, s.t - w2, s.r + w2, s.b + w2,
            (s.rx + w2).coerceAtLeast(0f), (s.ry + w2).coerceAtLeast(0f)
        )
        val inner = inRoundRect(
            px, py, s.l + w2, s.t + w2, s.r - w2, s.b - w2,
            (s.rx - w2).coerceAtLeast(0f), (s.ry - w2).coerceAtLeast(0f)
        )
        return outer && !inner
    }

    private fun inLine(
        px: Float, py: Float, x0: Float, y0: Float, x1: Float, y1: Float, width: Float
    ): Boolean {
        val dx = x1 - x0
        val dy = y1 - y0
        val lenSq = dx * dx + dy * dy
        val tt = if (lenSq <= 0f) 0f else ((px - x0) * dx + (py - y0) * dy) / lenSq
        val k = tt.coerceIn(0f, 1f)
        val cx = x0 + k * dx
        val cy = y0 + k * dy
        val ddx = px - cx
        val ddy = py - cy
        val half = width / 2f
        return sqrt(ddx * ddx + ddy * ddy) <= half
    }

    private fun crc(images: List<IntArray>): Long {
        val total = images.sumOf { it.size }
        val buf = ByteBuffer.allocate(total * 4)
        images.forEach { px -> px.forEach { buf.putInt(it) } }
        return CRC32().apply { update(buf.array()) }.value
    }

    private companion object {
        const val GOLDEN_CRC = 1563757133L
    }
}

package app.revela.core

import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * El tinte que ensena lo ya pintado con el pincel (#271).
 */
class BrushMaskPreviewTest {

    private val w = 300
    private val h = 200

    private fun trazo(x: Float, y: Float, r: Float = 0.1f) =
        HealStroke(radiusNorm = r, xs = listOf(x), ys = listOf(y))

    private fun capa(vararg pares: Pair<HealStroke, Float>): Edit.Brush {
        var e: Edit.Brush? = null
        for ((st, amt) in pares) e = BrushStrokes.with(e, BrushMath.EXPOSURE, st, amt)
        return e ?: Edit.Brush(BrushMath.EXPOSURE)
    }

    private fun tinte(e: Edit.Brush?) = BrushMaskPreview.argb(e, w, h, BrushMaskPreview.TINT)

    private fun alfa(px: IntArray, fx: Float, fy: Float): Int {
        val (tw, th) = BrushMaskPreview.size(w, h)
        return (px[(fy * th).toInt() * tw + (fx * tw).toInt()] ushr 24) and 0xFF
    }

    @Test
    fun `el tamano conserva la proporcion y no pasa del tope`() {
        val (tw, th) = BrushMaskPreview.size(1200, 800)
        assertEquals(BrushMaskPreview.MAX_SIDE, tw)
        assertEquals((BrushMaskPreview.MAX_SIDE * 800f / 1200f).roundToInt(), th)
    }

    @Test
    fun `un lienzo ya pequeno se deja como esta`() {
        assertEquals(Pair(200, 120), BrushMaskPreview.size(200, 120))
    }

    @Test
    fun `un lienzo en vertical se recorta por el lado largo`() {
        val (tw, th) = BrushMaskPreview.size(800, 1200)
        assertEquals(BrushMaskPreview.MAX_SIDE, th)
        assertTrue(tw < th, "se ha perdido la orientacion: ${tw}x$th")
    }

    @Test
    fun `sin capa el tinte es transparente entero`() {
        assertTrue(tinte(null).all { it == 0 }, "hay tinte sin haber pintado nada")
    }

    @Test
    fun `una capa sin pinceladas tampoco tine`() {
        assertTrue(tinte(Edit.Brush(BrushMath.EXPOSURE, 0.9f)).all { it == 0 })
    }

    @Test
    fun `lo pintado se ve y lo demas no`() {
        val px = tinte(capa(trazo(0.3f, 0.5f) to 1f))
        assertTrue(alfa(px, 0.3f, 0.5f) > 100, "la zona pintada casi no se ve")
        assertEquals(0, alfa(px, 0.85f, 0.15f), "hay tinte donde no se pinto")
    }

    @Test
    fun `cuanto mas fuerte esta pintado mas se ve`() {
        val px = tinte(capa(trazo(0.25f, 0.5f) to 1f, trazo(0.75f, 0.5f) to 0.3f))
        val fuerte = alfa(px, 0.25f, 0.5f)
        val flojo = alfa(px, 0.75f, 0.5f)
        assertTrue(fuerte > flojo + 40, "fuerte $fuerte y flojo $flojo se ven casi igual")
        assertTrue(flojo > 0, "la zona floja no se ve nada")
    }

    @Test
    fun `lo borrado vuelve a salir transparente`() {
        // Es lo que separa esto de repintar los circulos de los trazos: una pincelada a
        // cero es un borrador, y si el tinte la pintara igual estaria ensenando efecto
        // donde ya no hay ninguno.
        val ancha = trazo(0.5f, 0.5f, r = 0.4f)
        val pintada = tinte(capa(ancha to 1f))
        val borrada = tinte(capa(ancha to 1f, trazo(0.42f, 0.5f, r = 0.08f) to 0f))
        assertTrue(alfa(pintada, 0.42f, 0.5f) > 100, "la zona a borrar no estaba pintada")
        // Cero no del todo: el pixel que se mira no es exactamente el centro del borrador,
        // y a un pixel del centro la caida gaussiana ya no vale 1, asi que queda medio por
        // ciento sin borrar. Lo que importa es que de verse se pasa a no verse.
        assertTrue(alfa(borrada, 0.42f, 0.5f) <= 2, "lo borrado se sigue viendo")
        assertEquals(
            alfa(pintada, 0.65f, 0.5f), alfa(borrada, 0.65f, 0.5f),
            "lo que el borrador no toco ha cambiado de aspecto"
        )
    }

    @Test
    fun `lo que no se pinto queda a cero, no solo transparente`() {
        // Transparente del todo quiere decir el pixel entero a cero, no solo el alfa: quien
        // dibuja esto decide con `all { it == 0 }` si llega a montar la capa, asi que un
        // pixel con alfa 0 pero con el color dentro le haria pintar un tinte invisible
        // encima de la foto en vez de no pintar nada.
        val px = tinte(capa(trazo(0.3f, 0.5f) to 1f))
        val (tw, th) = BrushMaskPreview.size(w, h)
        assertEquals(0, px[(0.15f * th).toInt() * tw + (0.85f * tw).toInt()])
        assertTrue(px.any { it != 0 }, "no se pinto nada en absoluto")
    }

    @Test
    fun `oscurecer se ve igual de pintado que aclarar`() {
        // El tinte responde al CUANTO, no al signo: de si el mando sube o baja ya informa
        // el propio mando.
        val mas = tinte(capa(trazo(0.5f, 0.5f) to 0.8f))
        val menos = tinte(capa(trazo(0.5f, 0.5f) to -0.8f))
        assertTrue(mas.contentEquals(menos), "aclarar y oscurecer no se ven igual de pintados")
    }

    @Test
    fun `el tinte usa el color que se le pide y nunca tapa del todo`() {
        val px = BrushMaskPreview.argb(capa(trazo(0.5f, 0.5f) to 1f), w, h, 0x00FF00)
        val pintado = px.filter { it != 0 }
        assertTrue(pintado.isNotEmpty())
        assertTrue(pintado.all { (it and 0xFFFFFF) == 0x00FF00 }, "el color no es el pedido")
        val tope = (BrushMaskPreview.MAX_ALPHA * 255f).roundToInt()
        assertTrue(
            pintado.all { ((it ushr 24) and 0xFF) <= tope },
            "el tinte tapa la foto mas de lo permitido"
        )
    }

    @Test
    fun `el tinte sale del mismo calculo que el render`() {
        // Si se dibujara con otra cuenta, el tinte y la foto podrian discrepar: lo que se
        // ve pintado tiene que ser exactamente lo que se aplica.
        val e = capa(trazo(0.3f, 0.5f) to 0.7f, trazo(0.7f, 0.5f) to -0.2f)
        val (tw, th) = BrushMaskPreview.size(w, h)
        val valor = BrushMath.buildValue(BrushStrokes.dabs(e), tw, th)
        val px = tinte(e)
        for (i in px.indices) {
            val esperado = (
                minOf(1f, kotlin.math.abs(valor[i])) * BrushMaskPreview.MAX_ALPHA * 255f
                ).roundToInt().coerceIn(0, 255)
            val visto = (px[i] ushr 24) and 0xFF
            assertEquals(if (esperado == 0) 0 else esperado, visto, "el pixel $i no coincide")
        }
    }
}

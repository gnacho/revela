package app.revela.core

import java.nio.ByteBuffer
import java.util.zip.CRC32
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * Texto y marco en su sitio de la pila (#420).
 *
 * El marco de verdad se dibuja con un Canvas de android, que no corre en la JVM, asi que
 * aqui lo pinta un pintor de mentira: una banda opaca del color del marco dentro de la
 * ventana. Lo que se comprueba es el ORDEN, que es core: cuando se pinta cada capa, sobre
 * que lienzo y con que ventana. El render de cada capa ya lo cubren sus propios tests.
 *
 * El golden se congelo sobre `main` ANTES del cambio, con el marco encima de todo: es lo
 * que demuestra que una sesion vieja sigue pintando exactamente lo mismo.
 */
class OverlayOrderTest {

    private val w = 24
    private val h = 18

    /** Sesion en el formato de antes: el marco no trae el campo `positional`. */
    private val legacySession = """
        {"edits":[
          {"type":"frame","colorInt":4294901760,"widthPct":0.2},
          {"type":"lensBlur","strength":0.9,"radius":0.1,"transition":0.5},
          {"type":"grain","strength":0.6,"size":0.4}
        ]}
    """.trimIndent()

    private val rojo = 0xFFFF0000.toInt()

    private fun base(): IntArray = IntArray(w * h) { i ->
        val x = i % w
        val y = i / w
        (0xFF shl 24) or ((30 + x * 9) shl 16) or ((50 + y * 11) shl 8) or (210 - x * 5)
    }

    private fun band(win: FrameWindow, e: Edit.Frame): Int =
        (minOf(win.width, win.height) * e.widthPct).toInt().coerceAtLeast(1)

    private fun paintFrame(px: IntArray, pw: Int, win: FrameWindow, e: Edit.Frame) {
        val t = band(win, e)
        for (y in win.top until win.bottom) for (x in win.left until win.right) {
            val dentro = x - win.left >= t && y - win.top >= t &&
                win.right - 1 - x >= t && win.bottom - 1 - y >= t
            if (!dentro) px[y * pw + x] = e.colorInt.toInt()
        }
    }

    private val painter = OverlayPainter { px, pw, _, e, win -> if (e is Edit.Frame) paintFrame(px, pw, win, e) }

    /** Render como lo hace la app: pase de marco con el pintor y, al final, lo de encima. */
    private fun render(stack: EditStack, geometry: GeometryModel? = null): Triple<IntArray, Int, Int> {
        val win = geometry?.let { FrameWindow.of(it, w, h) }
        val r = FramePipeline.apply(
            base(), w, h, stack, window = win, geometry = geometry, overlayPainter = painter
        )
        val (px, pw, ph) = r
        val fin = geometry?.let { FrameWindow.of(it, pw, ph) } ?: FrameWindow.whole(pw, ph)
        for (e in OverlayOrder.onTop(stack.edits)) if (e is Edit.Frame) paintFrame(px, pw, fin, e)
        return r
    }

    private fun crc(px: IntArray): Long {
        val buf = ByteBuffer.allocate(px.size * 4)
        px.forEach { buf.putInt(it) }
        return CRC32().apply { update(buf.array()) }.value
    }

    private fun positionalSession(): EditStack =
        EditStack.fromJson(legacySession.replace("\"widthPct\":0.2}", "\"widthPct\":0.2,\"positional\":true}"))

    // --- modelo ---

    @Test
    fun `una sesion vieja abre con el texto y el marco encima de todo`() {
        val stack = EditStack.fromJson(legacySession)
        assertFalse((stack.edits[0] as Edit.Frame).positional)
        assertFalse(EditStack.fromJson("""{"edits":[{"type":"textOverlay","content":"a"}]}""")
            .edits.single().let { OverlayOrder.isPositional(it) })
    }

    @Test
    fun `el campo se omite en false y viaja en true`() {
        val viejo = EditStack.editsJson(listOf(Edit.Frame(), Edit.TextOverlay(content = "a")))
        assertFalse("positional" in viejo, viejo)
        val nuevo = EditStack.editsJson(listOf(Edit.Frame(positional = true), Edit.TextOverlay(positional = true)))
        val leido = EditStack.fromJson(nuevo).edits
        assertTrue(leido.all { OverlayOrder.isPositional(it) }, nuevo)
    }

    @Test
    fun `encima de todo van solo los que no van en su sitio y en el orden de la pila`() {
        val a = Edit.TextOverlay(content = "a")
        val b = Edit.Frame(positional = true)
        val c = Edit.Frame(widthPct = 0.1f)
        val edits = listOf(a, Edit.Exposure(1f), b, c)
        assertEquals(listOf<Edit>(a, c), OverlayOrder.onTop(edits))
        assertFalse(OverlayOrder.isPositional(Edit.Exposure(1f)))
        assertFalse(OverlayOrder.isOverlay(Edit.Exposure(1f)))
    }

    @Test
    fun `la capa nueva de la herramienta va en su sitio y no cambia nada mas`() {
        assertTrue(OpeningLook.frame().positional)
        assertEquals(Edit.Frame(), OpeningLook.frame().copy(positional = false))
        assertTrue(OpeningLook.text().positional)
        assertEquals(Edit.TextOverlay(), OpeningLook.text().copy(positional = false))
        // Retocar y los preajustes copian la capa, asi que conservan lo que tuviera.
        val vieja = Edit.TextOverlay(content = "x")
        assertFalse(TextPreset.applyTo(vieja, TextPreset.HEADLINE).positional)
        assertTrue(TextPreset.applyTo(OpeningLook.text(), TextPreset.HEADLINE).positional)
    }

    @Test
    fun `copiar y pegar conserva donde se compone cada capa`() {
        val stack = EditStack(listOf(Edit.Frame(positional = true), Edit.TextOverlay(content = "a")))
        val pegada = EditStack.fromJson(stack.toJson()).edits
        assertTrue(OverlayOrder.isPositional(pegada[0]))
        assertFalse(OverlayOrder.isPositional(pegada[1]))
    }

    // --- render ---

    @Test
    fun `una sesion vieja con marco y desenfoque pinta lo mismo que en main`() {
        assertEquals(GOLDEN_ON_TOP, crc(render(EditStack.fromJson(legacySession)).first))
    }

    @Test
    fun `en su sitio el desenfoque y el grano le afectan al marco`() {
        val encima = render(EditStack.fromJson(legacySession)).first
        val enSuSitio = render(positionalSession()).first
        assertNotEquals(crc(encima), crc(enSuSitio))
        // Encima de todo el borde interior de la banda es el rojo puro, en su sitio el
        // desenfoque lo mezcla con la foto. La esquina se queda roja en los dos: alrededor
        // solo hay marco.
        val borde = (h / 2) * w + 2
        assertEquals(rojo, encima[borde])
        assertNotEquals(rojo, enSuSitio[borde])
        assertEquals(GOLDEN_POSITIONAL, crc(enSuSitio))
    }

    @Test
    fun `lo de delante no le afecta y lo de detras si`() {
        val marco = Edit.Frame(colorInt = 0xFFFF0000L, widthPct = 0.2f, positional = true)
        // Delante: la saturacion a -1 deja la foto gris pero no toca el marco.
        val delante = render(EditStack(listOf(Edit.Saturation(-1f), marco))).first
        assertEquals(rojo, delante[0])
        // Detras: el marco tambien pasa a gris. El color pendiente se vuelca antes del marco,
        // asi que no se pliega con lo de delante.
        val detras = render(EditStack(listOf(Edit.Exposure(0.5f), marco, Edit.Saturation(-1f)))).first
        val p = detras[0]
        assertEquals((p ushr 16) and 0xFF, (p ushr 8) and 0xFF, "el marco no se ha desaturado")
        assertEquals((p ushr 16) and 0xFF, p and 0xFF, "el marco no se ha desaturado")
        // Y la exposicion de delante no se le ha aplicado: sin ella sale igual.
        val sinExposicion = render(EditStack(listOf(marco, Edit.Saturation(-1f)))).first
        assertEquals(sinExposicion[0], p)
    }

    @Test
    fun `el ultimo de la pila en su sitio sale igual que encima de todo`() {
        val g = GeometryModel(cropLeft = 0.1f, cropTop = 0.05f, cropRight = 0.85f, cropBottom = 0.9f)
        val viejo = EditStack(listOf(Edit.Exposure(0.3f), Edit.Frame(widthPct = 0.15f)))
        val nuevo = EditStack(listOf(Edit.Exposure(0.3f), Edit.Frame(widthPct = 0.15f, positional = true)))
        assertEquals(crc(render(viejo, g).first), crc(render(nuevo, g).first))
    }

    @Test
    fun `el pintor recibe el lienzo y la ventana que hay en ese punto de la pila`() {
        val g = GeometryModel()
        val expand = Edit.Expand(ExpandEdges(left = 0.25f, right = 0.25f))
        val vistos = ArrayList<Pair<Int, FrameWindow>>()
        val espia = OverlayPainter { _, pw, _, _, win -> vistos.add(pw to win) }
        fun pasar(edits: List<Edit>) = FramePipeline.apply(
            base(), w, h, EditStack(edits), window = FrameWindow.of(g, w, h), geometry = g,
            overlayPainter = espia
        )
        val marco = Edit.Frame(positional = true)
        // Antes de ampliar: el lienzo de siempre.
        val (_, anchoTrasAmpliar, altoTrasAmpliar) = pasar(listOf(marco, expand))
        assertEquals(w, vistos.single().first)
        assertEquals(FrameWindow.of(g, w, h), vistos.single().second)
        assertTrue(anchoTrasAmpliar > w)
        // Despues de ampliar: el lienzo nuevo y su ventana.
        vistos.clear()
        pasar(listOf(expand, marco))
        assertEquals(anchoTrasAmpliar, vistos.single().first)
        assertEquals(FrameWindow.of(g, anchoTrasAmpliar, altoTrasAmpliar), vistos.single().second)
    }

    @Test
    fun `una mascara colgada del marco no se aplica`() {
        val stack = EditStack(listOf(Edit.Frame(positional = true), Edit.Grain(0.5f, 0.3f)))
        val id = stack.layerIds[0]
        val mascara = LayerMask(strokes = listOf(HealStroke(0.2f, listOf(0.5f), listOf(0.5f))))
        val conMascara = EditStack(stack.edits, mapOf(id to mascara), stack.layerIds)
        assertEquals(crc(render(stack).first), crc(render(conMascara).first))
    }

    @Test
    fun `sin pintor la capa en su sitio no pinta ni rompe nada`() {
        val px = base()
        val (out, _, _) = FramePipeline.apply(px, w, h, EditStack(listOf(Edit.Frame(positional = true))))
        assertTrue(out.contentEquals(base()))
    }

    private companion object {
        /** Congelado sobre `main` antes de #420: marco encima, desenfoque y grano debajo. */
        const val GOLDEN_ON_TOP = 4046505037L
        /** El mismo marco en su sitio: el desenfoque y el grano le pasan por encima. */
        const val GOLDEN_POSITIONAL = 739212219L
    }
}

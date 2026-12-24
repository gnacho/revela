package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Looks con capas (#159).
 *
 * Los siete de siempre eran cuatro floats: exposicion, contraste, saturacion y temperatura.
 * Con eso se llega a "mas calido" y se acaba. Los nuevos traen capas de verdad, y las dos
 * cosas que hay que demostrar son que las capas se aplican y que las recetas viejas no se
 * han movido ni un pixel, porque una sesion guardada con `calido` no lleva version y tiene
 * que abrirse como se guardo.
 */
class LookExpansionTest {

    private val viejos = listOf("none", "calido", "frio", "vibrante", "byn", "suave", "pelicula")

    private fun pixel(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    /** Degradado con cuadros, para que haya luces, sombras y detalle donde morder. */
    private fun foto(w: Int, h: Int) = IntArray(w * h) { i ->
        val x = i % w
        val y = i / w
        val v = x * 255 / (w - 1)
        val t = if ((x / 5 + y / 5) % 2 == 0) 25 else -25
        pixel(
            (v + t).coerceIn(0, 255),
            ((v * 0.88f).toInt() + t).coerceIn(0, 255),
            ((v * 0.72f).toInt() - t).coerceIn(0, 255)
        )
    }

    private fun render(px: IntArray, w: Int, h: Int, edits: List<Edit>): IntArray {
        val out = px.copyOf()
        FramePipeline.apply(out, w, h, EditStack(), edits)
        return out
    }

    @Test
    fun `las siete recetas de siempre no se han movido`() {
        // Sin capas, `expand` devuelve LA MISMA lista, no una copia: es la prueba de que el
        // camino de una sesion guardada es el de antes, byte a byte.
        viejos.forEach { id ->
            val look = Look.byId(id)
            assertTrue(look.layers.isEmpty(), "$id ha ganado capas: eso cambia lo ya guardado")
            val edits = listOf<Edit>(Edit.Details(structure = 0.2f), Edit.Look(id))
            assertSame(edits, LookExpansion.expand(edits), "$id no debe tocar la lista de edits")
        }
    }

    @Test
    fun `un look con capas las mete justo detras de el`() {
        val edits = listOf<Edit>(Edit.Look("structure"), Edit.Grain(strength = 0.1f))
        val out = LookExpansion.expand(edits)
        assertTrue(out[0] is Edit.Look, "el look se queda en la lista, con sus cuatro deltas")
        assertEquals(
            Look.STRUCTURE.layers,
            out.subList(1, 1 + Look.STRUCTURE.layers.size),
            "las capas del look van pegadas detras"
        )
        assertTrue(out.last() is Edit.Grain, "lo que venia despues sigue despues")
        assertEquals(edits.size + Look.STRUCTURE.layers.size, out.size)
    }

    @Test
    fun `los looks nuevos hacen algo que cuatro numeros no pueden hacer`() {
        val w = 120
        val h = 120
        val px = foto(w, h)
        Look.entries.filter { it.layers.isNotEmpty() }.forEach { look ->
            // Las capas solas, sin los deltas de color: si no cambian nada, el look no
            // aporta nada que no se pudiera hacer con los cuatro floats de siempre. La
            // lista no lleva ningun `Edit.Look`, asi que el pipeline no vuelve a expandir.
            val soloCapas = render(px, w, h, look.layers)
            val tocados = px.indices.count { px[it] != soloCapas[it] }
            assertTrue(tocados > 0, "${look.id}: sus capas no cambian ni un pixel")
            // Y tienen que aportar algo MAS que color global, que es lo que ya habia: al
            // menos una de sus capas es un efecto con forma (estructura, glow, vineta...).
            assertTrue(
                look.layers.any { !FramePipeline.isGlobalColour(it) },
                "${look.id}: todas sus capas son color global, no hacia falta una capa"
            )
        }
    }

    @Test
    fun `ningun look nuevo es igual que otro`() {
        val w = 90
        val h = 90
        val px = foto(w, h)
        val vistos = HashMap<String, String>()
        Look.entries.filter { it.id != "none" }.forEach { look ->
            val out = render(px, w, h, listOf(Edit.Look(look.id)))
            val firma = out.joinToString(",") { it.toString() }.hashCode().toString()
            val previo = vistos.put(firma, look.id)
            assertTrue(
                previo == null,
                "${look.id} y $previo pintan exactamente lo mismo: uno de los dos sobra"
            )
        }
    }

    @Test
    fun `el pipeline aplica las capas, no solo los cuatro deltas`() {
        // Sobre una foto de un solo gris, CUALQUIER ajuste de color global deja la foto de
        // un solo gris: el centro y la esquina acaban iguales. La vineta de `accentuate` no,
        // y por eso esta medida distingue que el pipeline expande el look de que se limite a
        // sumar sus cuatro numeros.
        val w = 101
        val h = 101
        val plano = IntArray(w * h) { pixel(140, 140, 140) }
        val out = render(plano, w, h, listOf(Edit.Look("accentuate")))
        val centro = out[(h / 2) * w + w / 2] and 0xFF
        val esquina = out[0] and 0xFF
        assertTrue(
            esquina < centro - 5,
            "la vineta del look no llego al render: centro $centro, esquina $esquina"
        )
        // Y con un look sin capas la foto sigue siendo de un solo gris.
        val viejo = render(plano, w, h, listOf(Edit.Look("calido")))
        assertEquals(
            viejo[0] and 0xFF, viejo[(h / 2) * w + w / 2] and 0xFF,
            "un look de los de siempre no puede dar forma a nada"
        )
    }

    @Test
    fun `aplicar un look sigue siendo una sola capa en la pila`() {
        // Lo que se guarda y lo que se ve en Ver ediciones es el identificador, no sus
        // capas: ese es el motivo de que la expansion viva en el pipeline.
        val stack = EditStack()
        stack.apply(Edit.Look("push"))
        assertEquals(1, stack.edits.size, "el look no debe volcar sus capas en la pila")
        assertEquals(Tool.LOOK, stack.edits.first().toolId)
        val json = EditState(stack.edits, stack.layerMasks)
        assertEquals(1, json.edits.size, "lo que va a disco es una capa")
    }
}

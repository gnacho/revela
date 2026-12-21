package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * El look de Retrato alisa la cara que hay, no un ovalo fijo (#172).
 *
 * La receta de Retrato lleva una capa `Edit.Portrait`, y esa capa no puede traer la cara
 * escrita: un look es un identificador de catorce bytes y [LookExpansion.expand] es una
 * funcion pura que no sabe que foto se esta pintando. Como `faceFound` no se consulta en el
 * render, la capa no se quedaba quieta esperando: alisaba, aclaraba ojos y ponia un foco
 * sobre el ovalo del centro del encuadre hubiera una cara ahi o no. En un primer plano
 * centrado casi acierta, que es por lo que en el carrusel se veia bien; en cualquier otra
 * foto el alisado caia en un hombro o en la pared.
 */
class LookFaceTest {

    private val cara = PortraitMath.Face(x = 0.25f, y = 0.3f, radius = 0.12f, eyeDistance = 0.08f, found = true)

    private fun capaRetrato(edits: List<Edit>) = edits.filterIsInstance<Edit.Portrait>().firstOrNull()

    @Test
    fun `la capa de Retrato del look recibe la cara detectada`() {
        val out = LookExpansion.expand(listOf(Edit.Look("portrait")), cara)
        val capa = assertNotNull(capaRetrato(out), "el look de Retrato ya no trae capa de Retrato")
        assertTrue(capa.faceFound, "la capa sigue diciendo que no hay cara")
        assertEquals(cara.x, capa.faceX, "la cara no llego a la capa")
        assertEquals(cara.y, capa.faceY)
        assertEquals(cara.radius, capa.faceRadius)
        assertEquals(cara.eyeDistance, capa.eyeDistance)
        // Y lo que la receta dice sobre la FUERZA del efecto no se toca: la cara dice donde,
        // no cuanto.
        val receta = assertNotNull(capaRetrato(Look.PORTRAIT.layers))
        assertEquals(receta.smoothing, capa.smoothing, "la receta ha cambiado de fuerza")
        assertEquals(receta.eyes, capa.eyes)
        assertEquals(receta.spotlight, capa.spotlight)
    }

    @Test
    fun `sin cara se pinta exactamente lo de antes`() {
        // El default tiene que reproducir el render anterior: una foto sin cara, o una en la
        // que el detector no encuentra nada, sigue con el ovalo de fabrica.
        val receta = assertNotNull(capaRetrato(Look.PORTRAIT.layers))
        listOf(null, PortraitMath.Face(), PortraitMath.Face(x = 0.1f, y = 0.1f, found = false))
            .forEach { sin ->
                val capa = assertNotNull(capaRetrato(LookExpansion.expand(listOf(Edit.Look("portrait")), sin)))
                assertEquals(receta, capa, "con $sin la capa no es la de fabrica")
            }
    }

    @Test
    fun `las demas capas de la receta no se tocan`() {
        // La cara solo dice algo de Retrato. Estructura, resplandor, vineta y grano se pintan
        // igual en cualquier foto, y si la expansion las tocara seria un error silencioso.
        Look.entries.filter { it.layers.isNotEmpty() }.forEach { look ->
            val out = LookExpansion.expand(listOf(Edit.Look(look.id)), cara)
            val capas = out.drop(1)
            assertEquals(look.layers.size, capas.size, "${look.id}: ha cambiado el numero de capas")
            look.layers.zip(capas).forEach { (receta, pintada) ->
                if (receta is Edit.Portrait) {
                    assertTrue(pintada is Edit.Portrait, "${look.id}: la capa ha cambiado de tipo")
                } else {
                    assertEquals(receta, pintada, "${look.id}: una capa que no es Retrato se ha movido")
                }
            }
        }
    }

    @Test
    fun `needsFace dice que si cuando hay alguna capa de Retrato`() {
        assertTrue(
            LookExpansion.needsFace(listOf(Edit.Look("portrait"))),
            "el look de Retrato necesita la cara"
        )
        assertTrue(
            LookExpansion.needsFace(listOf(Edit.Details(structure = 0.2f), Edit.Look("portrait"))),
            "da igual que haya mas capas delante"
        )
        assertFalse(LookExpansion.needsFace(emptyList()), "una pila vacia no necesita detector")
        assertFalse(
            LookExpansion.needsFace(listOf(Edit.Look("calido"), Edit.Grain(strength = 0.3f))),
            "un look sin capas no necesita detector"
        )
        // La capa suelta TAMBIEN cuenta, desde #194. Antes no: se daba por hecho que la
        // escribia la herramienta con la cara de esta foto. Pero una capa de Retrato viaja
        // en un estilo personal, y entonces llega con la cara de la foto de otro; sin
        // arrancar el detector, `expand` no tiene con que re-anclarla y el foco se queda en
        // la coordenada ajena. De este `needsFace` cuelgan tambien la miniatura y la
        // exportacion, asi que los tres ensenan lo mismo.
        assertTrue(
            LookExpansion.needsFace(listOf(Edit.Portrait(strength = 0.5f))),
            "una capa de Retrato suelta puede venir de un estilo, con la cara de otra foto"
        )
        assertFalse(
            LookExpansion.needsFace(listOf(Edit.Exposure(1f), Edit.Vignette(strength = 0.4f))),
            "una pila sin Retrato no arranca el detector"
        )
        // Y el resto de looks con capas: solo los que lleven Retrato.
        Look.entries.forEach { look ->
            val esperado = look.layers.any { it is Edit.Portrait }
            assertEquals(
                esperado, LookExpansion.needsFace(listOf(Edit.Look(look.id))),
                "${look.id}: needsFace no cuadra con su receta"
            )
        }
    }

    @Test
    fun `el render mueve el foco a donde esta la cara`() {
        // La prueba de que la cara llega hasta los pixeles y no se queda en la lista de
        // capas. Sobre un gris plano, el foco de Retrato aclara alrededor de la cara: la
        // columna mas clara tiene que caer donde se dijo que estaba.
        val w = 121
        val h = 121
        val plano = IntArray(w * h) { (0xFF shl 24) or (140 shl 16) or (140 shl 8) or 140 }

        fun columnaMasClara(face: PortraitMath.Face?): Int {
            val px = plano.copyOf()
            FramePipeline.apply(px, w, h, EditStack(), listOf(Edit.Look("portrait")), face = face)
            // La fila del centro de la cara, que es donde el foco pega mas fuerte.
            val fila = (((face?.takeIf { it.found }?.y ?: 0.45f)) * h).toInt().coerceIn(0, h - 1)
            return (0 until w).maxBy { px[fila * w + it] and 0xFF }
        }

        val sinCara = columnaMasClara(null)
        val izquierda = columnaMasClara(PortraitMath.Face(x = 0.2f, y = 0.3f, radius = 0.12f, found = true))
        val derecha = columnaMasClara(PortraitMath.Face(x = 0.8f, y = 0.3f, radius = 0.12f, found = true))

        assertTrue(
            izquierda < sinCara && sinCara < derecha,
            "el foco no sigue a la cara: izquierda $izquierda, sin cara $sinCara, derecha $derecha"
        )
        // Y cerca de donde se dijo, no solo "a ese lado".
        assertTrue(
            kotlin.math.abs(izquierda - (0.2f * w).toInt()) < w / 8,
            "la cara estaba en la columna ${(0.2f * w).toInt()} y el foco salio en $izquierda"
        )
    }
}

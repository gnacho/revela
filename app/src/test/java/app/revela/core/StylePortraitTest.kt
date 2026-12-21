package app.revela.core

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Una capa de Retrato que viene de un estilo se re-ancla a la cara de ESTA foto (#194).
 *
 * #192 saco de los estilos las capas que son una posicion, pero Retrato no es una de ellas y
 * tambien lleva una: `faceX`, `faceY`, `faceRadius` y `eyeDistance`, escritos cuando el
 * usuario abrio la herramienta sobre OTRA foto. [LookExpansion.expand] solo re-anclaba las
 * capas que desempaqueta de un look de fabrica; una capa suelta en la pila pasaba de largo.
 *
 * Medido en el emulador, con un estilo anclado en 0.75 / 0.25 sobre una foto cuya cara esta
 * en 0.142 / 0.263:
 *
 *     el ovalo del estilo, 0.75 / 0.25    brillo 130.0 -> 181.0   ratio 1.392
 *     la cara de verdad,  0.142 / 0.263   brillo 104.8 ->  33.2   ratio 0.317
 *     centro del 0.5% menos oscurecido:   0.747 / 0.263
 *
 * O sea: la cara de la persona salia a un tercio de su brillo, de lo mas oscuro del
 * encuadre, mientras un trozo vacio de fondo se alisaba e iluminaba como si fuera ella. Es
 * #172 otra vez, por la otra puerta.
 */
class StylePortraitTest {

    /** Lo que trae un estilo guardado en otra foto: la cara arriba a la derecha. */
    private fun deOtraFoto() = Edit.Portrait(
        strength = 1f,
        smoothing = 1f,
        spotlight = 1f,
        faceX = 0.75f,
        faceY = 0.25f,
        faceRadius = 0.22f,
        eyeDistance = 0.12f,
        faceFound = true
    )

    /** La cara que el detector encuentra en la foto nueva, en la esquina de enfrente. */
    private val caraDeEstaFoto =
        PortraitMath.Face(x = 0.2f, y = 0.3f, radius = 0.12f, eyeDistance = 0.08f, found = true)

    private fun retratoDe(edits: List<Edit>) = edits.filterIsInstance<Edit.Portrait>().firstOrNull()

    @Test
    fun `la capa suelta que trae un estilo se re-ancla a la cara detectada`() {
        val out = LookExpansion.expand(listOf(deOtraFoto()), caraDeEstaFoto)
        val capa = assertNotNull(retratoDe(out), "la capa de Retrato ha desaparecido de la pila")
        assertEquals(caraDeEstaFoto.x, capa.faceX, "el ovalo sigue en la X de la otra foto")
        assertEquals(caraDeEstaFoto.y, capa.faceY, "el ovalo sigue en la Y de la otra foto")
        assertEquals(caraDeEstaFoto.radius, capa.faceRadius, "el radio sigue siendo el de la otra cara")
    }

    @Test
    fun `los ajustes del estilo se respetan enteros`() {
        // Re-anclar no es rehacer: lo que el autor del estilo eligio (cuanto alisa, cuanto
        // foco, el estilo de retrato) es justo lo que se queria reutilizar.
        val original = deOtraFoto().copy(style = PortraitStyle.DEFAULT, eyes = 0.4f)
        val capa = assertNotNull(retratoDe(LookExpansion.expand(listOf(original), caraDeEstaFoto)))
        assertEquals(original.strength, capa.strength, "la fuerza del estilo ha cambiado")
        assertEquals(original.smoothing, capa.smoothing, "el alisado del estilo ha cambiado")
        assertEquals(original.spotlight, capa.spotlight, "el foco del estilo ha cambiado")
        assertEquals(original.eyes, capa.eyes, "los ojos del estilo han cambiado")
        assertEquals(original.style, capa.style, "el estilo de retrato ha cambiado")
    }

    @Test
    fun `sin cara detectada la capa se queda exactamente como estaba`() {
        // La decision: una foto sin cara tiene que renderizar hoy como renderizaba ayer. Es
        // el mismo criterio que el apano de #176 con found = false.
        val original = deOtraFoto()
        assertEquals(
            original, retratoDe(LookExpansion.expand(listOf(original), null)),
            "sin cara no habria que tocar nada"
        )
        assertEquals(
            original,
            retratoDe(LookExpansion.expand(listOf(original), PortraitMath.Face(found = false))),
            "una cara con found = false tampoco es una cara"
        )
    }

    @Test
    fun `una pila sin nada que re-anclar se devuelve tal cual`() {
        // Sin esto se copiaria la lista en cada pasada de render de cualquier foto.
        val edits = listOf<Edit>(Edit.Exposure(1f), Edit.Vignette(strength = 0.4f))
        assertTrue(
            LookExpansion.expand(edits, caraDeEstaFoto) === edits,
            "la lista tendria que ser la MISMA, no una copia"
        )
        val conRetrato = listOf<Edit>(deOtraFoto())
        assertTrue(
            LookExpansion.expand(conRetrato, null) === conRetrato,
            "sin cara tampoco hay nada que hacer, asi que tampoco se copia"
        )
        // Y una cara con `found = false` es tan poca cara como ninguna. Importa porque es
        // justo el caso de las fotos en las que el detector arranca y no encuentra nada: ahi
        // `withFace` devuelve la misma capa, asi que copiar la lista en cada pasada de render
        // seria trabajo tirado.
        assertTrue(
            LookExpansion.expand(conRetrato, PortraitMath.Face(found = false)) === conRetrato,
            "una cara con found = false tampoco obliga a copiar la lista"
        )
    }

    @Test
    fun `el detector arranca por una capa de Retrato suelta`() {
        // Sin esto, el arreglo de arriba no se ejecuta nunca: `face` llega null porque nadie
        // ha buscado la cara. De este mismo `needsFace` cuelgan la miniatura y el export.
        assertTrue(
            LookExpansion.needsFace(listOf(deOtraFoto())),
            "una capa de Retrato suelta necesita el detector"
        )
    }

    @Test
    fun `el foco acaba sobre la cara de esta foto y no sobre la del estilo`() {
        // LA medida, rehecha en la JVM. El foco aclara alrededor de la cara y oscurece el
        // resto, asi que la zona iluminada dice donde cree la app que esta la cara.
        //
        // Se mira el CENTRO de esa zona y no el pixel mas claro: con `faceRadius 0.22` el
        // foco satura en una meseta ancha (medido: 191 constante de la columna 66 a la 120),
        // asi que `maxBy` devolvia el primer empate, o sea un borde, y daba la columna 65
        // para un ovalo centrado en la 90. El centroide es ademas lo mismo que se midio por
        // UI, donde el 0.5% menos oscurecido salio en 0.747.
        val w = 121
        val h = 121

        fun centroDeLoIluminado(face: PortraitMath.Face?, fila: Float): Float {
            val px = IntArray(w * h) { (0xFF shl 24) or (140 shl 16) or (140 shl 8) or 140 }
            FramePipeline.apply(px, w, h, EditStack(), listOf(deOtraFoto()), face = face)
            val y = (fila * h).toInt().coerceIn(0, h - 1)
            val fila0 = (0 until w).map { px[y * w + it] and 0xFF }
            val umbral = fila0.max() * 0.97f
            val cols = fila0.withIndex().filter { it.value >= umbral }.map { it.index }
            return cols.average().toFloat()
        }

        val viejo = centroDeLoIluminado(null, 0.25f)
        val nuevo = centroDeLoIluminado(caraDeEstaFoto, caraDeEstaFoto.y)

        assertTrue(
            abs(viejo / w - 0.75f) < 0.1f,
            "sin cara el foco tiene que quedarse donde dice el estilo (0.75), y salio en ${viejo / w}"
        )
        assertTrue(
            abs(nuevo / w - caraDeEstaFoto.x) < 0.1f,
            "con cara el foco tiene que irse a ${caraDeEstaFoto.x}, y salio en ${nuevo / w}"
        )
        assertTrue(nuevo < viejo, "el foco no se ha movido: antes $viejo, ahora $nuevo")
    }

    @Test
    fun `la cara de la persona deja de ser lo mas oscuro del encuadre`() {
        // La otra mitad de la medida: no basta con que el foco se mueva, hay que mirar que
        // la cara ya no se queda a la sombra. Se comparan los dos ovalos entre si.
        val w = 121
        val h = 121

        fun brilloEn(face: PortraitMath.Face?, cx: Float, cy: Float): Double {
            val px = IntArray(w * h) { (0xFF shl 24) or (140 shl 16) or (140 shl 8) or 140 }
            FramePipeline.apply(px, w, h, EditStack(), listOf(deOtraFoto()), face = face)
            var suma = 0.0
            var n = 0
            val r = 0.1f
            for (y in 0 until h) for (x in 0 until w) {
                val dx = (x + 0.5f) / w - cx
                val dy = (y + 0.5f) / h - cy
                if (dx * dx + dy * dy <= r * r) {
                    suma += (px[y * w + x] and 0xFF); n++
                }
            }
            return suma / n
        }

        val caraReal = caraDeEstaFoto.x to caraDeEstaFoto.y
        val ovaloAjeno = 0.75f to 0.25f

        val viejoEnLaCara = brilloEn(null, caraReal.first, caraReal.second)
        val viejoEnElOvalo = brilloEn(null, ovaloAjeno.first, ovaloAjeno.second)
        assertTrue(
            viejoEnLaCara < viejoEnElOvalo,
            "la prueba no vale: sin re-anclar, la cara tendria que salir mas oscura que el ovalo ajeno " +
                "($viejoEnLaCara vs $viejoEnElOvalo)"
        )

        val nuevoEnLaCara = brilloEn(caraDeEstaFoto, caraReal.first, caraReal.second)
        val nuevoEnElOvalo = brilloEn(caraDeEstaFoto, ovaloAjeno.first, ovaloAjeno.second)
        assertTrue(
            nuevoEnLaCara > nuevoEnElOvalo,
            "la cara de la persona tiene que ser lo iluminado, no el fondo " +
                "(cara $nuevoEnLaCara vs fondo $nuevoEnElOvalo)"
        )
        assertTrue(
            nuevoEnLaCara > viejoEnLaCara,
            "la cara tendria que salir mas clara que antes del arreglo ($nuevoEnLaCara vs $viejoEnLaCara)"
        )
    }

    @Test
    fun `una capa suelta y la de un look se re-anclan las dos a la vez`() {
        // La pila de alguien que aplica un estilo de retrato sobre una foto que ya llevaba el
        // look de Retrato. Ninguna de las dos puede quedarse con la cara equivocada.
        val out = LookExpansion.expand(listOf(deOtraFoto(), Edit.Look("portrait")), caraDeEstaFoto)
        val retratos = out.filterIsInstance<Edit.Portrait>()
        assertEquals(2, retratos.size, "tendria que haber dos capas de Retrato: la suelta y la del look")
        for (capa in retratos) {
            assertEquals(caraDeEstaFoto.x, capa.faceX, "una de las dos sigue con la X ajena")
            assertEquals(caraDeEstaFoto.y, capa.faceY, "una de las dos sigue con la Y ajena")
        }
    }

    @Test
    fun `el orden de la pila no cambia`() {
        val edits = listOf(Edit.Exposure(1f), deOtraFoto(), Edit.Vignette(strength = 0.4f))
        assertEquals(
            edits.map { it.toolId },
            LookExpansion.expand(edits, caraDeEstaFoto).map { it.toolId },
            "re-anclar no puede mover ni duplicar capas"
        )
    }
}

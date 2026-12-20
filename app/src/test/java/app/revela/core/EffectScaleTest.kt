package app.revela.core

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Lo que se ve es lo que se guarda, tambien cuando el efecto tiene un tamano propio.
 *
 * La misma foto se renderiza a tres tamanos (miniatura 220, vista previa 1440, fichero
 * al tamano de la foto) y hay efectos que se miden en pixeles: el grumo del grano (#123) y el radio
 * del enfoque (#124). Medidos en pixeles pelados, el mismo ajuste salia distinto en cada
 * uno. Estas pruebas fijan que el tamano sea una fraccion de la foto.
 */
class EffectScaleTest {

    private val previewW = FrameMath.REFERENCE_SIDE.toInt()
    private val exportW = 4096

    /** Barras verticales cuyo ancho es una fraccion del ancho: el mismo detalle a dos tamanos. */
    private fun bars(w: Int, h: Int, periodFraction: Float): IntArray {
        val period = (w * periodFraction).toInt().coerceAtLeast(2)
        return IntArray(w * h) { i ->
            val v = if (((i % w) / (period / 2)) % 2 == 0) 90 else 165
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
    }

    /** Cuanto cambia la imagen entera, de media, en el canal rojo. */
    private fun meanChange(before: IntArray, after: IntArray): Double {
        var sum = 0L
        for (i in before.indices) {
            sum += abs(((before[i] shr 16) and 0xFF) - ((after[i] shr 16) and 0xFF))
        }
        return sum.toDouble() / before.size
    }

    private fun sharpened(w: Int, h: Int, fraction: Float): Double {
        val before = bars(w, h, fraction)
        val after = before.copyOf()
        FrameMath.applyDetails(after, w, h, structure = 0f, sharpening = 1f)
        return meanChange(before, after)
    }

    // --- Grano --------------------------------------------------------------

    @Test
    fun `el grumo del grano ocupa lo mismo en la vista previa y en el fichero`() {
        for (size in listOf(0f, 0.5f, 1f)) {
            val enPantalla = FrameMath.grainBlock(size, previewW, previewW * 3 / 4)
            val enFichero = FrameMath.grainBlock(size, exportW, exportW * 3 / 4)
            val fraccionPantalla = enPantalla.toDouble() / previewW
            val fraccionFichero = enFichero.toDouble() / exportW
            assertTrue(
                abs(fraccionFichero - fraccionPantalla) / fraccionPantalla < 0.1,
                "tamano $size: el grumo es el $fraccionPantalla del ancho en pantalla y el " +
                    "$fraccionFichero en el fichero, que es otro grano"
            )
        }
    }

    @Test
    fun `a la resolucion de referencia el grumo es el de siempre`() {
        // La vista previa no cambia de aspecto con el arreglo: el valor que el usuario
        // eligio mirandola sigue dando lo mismo, y es el fichero el que se le acerca.
        assertEquals(1, FrameMath.grainBlock(0f, previewW, 900))
        assertEquals(3, FrameMath.grainBlock(0.5f, previewW, 900))
        assertEquals(6, FrameMath.grainBlock(1f, previewW, 900))
    }

    @Test
    fun `una foto mas grande lleva grumos mas grandes`() {
        assertTrue(
            FrameMath.grainBlock(1f, exportW, 3072) > FrameMath.grainBlock(1f, previewW, 1080),
            "si el grumo no crece con la foto, el fichero sale mas fino que la pantalla"
        )
    }

    @Test
    fun `el lado largo manda, no el orden de los lados`() {
        // Una foto vertical y la misma tumbada son la misma foto: mismo grano.
        assertEquals(
            FrameMath.grainBlock(1f, 4096, 3072),
            FrameMath.grainBlock(1f, 3072, 4096)
        )
    }

    @Test
    fun `el grano nunca pide una rejilla menor que un pixel`() {
        // Una miniatura de 220 no tiene donde meter un grumo subpixel, y mas vale un grano
        // de un pixel que una division por cero mas abajo.
        for (size in listOf(0f, 0.5f, 1f)) {
            assertTrue(FrameMath.grainBlock(size, 220, 165) >= 1, "tamano $size en miniatura")
            assertTrue(FrameMath.grainBlock(size, 1, 1) >= 1, "tamano $size en un pixel")
        }
    }

    // --- Enfoque ------------------------------------------------------------

    @Test
    fun `el radio del enfoque crece con la imagen`() {
        assertEquals(1, FrameMath.scaledToImage(previewW, 1080, 1f), "la referencia es un pixel")
        assertTrue(
            FrameMath.scaledToImage(exportW, 3072, 1f) > 1,
            "con radio fijo de un pixel el fichero sale blando frente a la pantalla"
        )
    }

    @Test
    fun `el enfoque alcanza la misma parte de la foto en pantalla y en el fichero`() {
        val enPantalla = sharpened(previewW, 48, 0.02f)
        val enFichero = sharpened(exportW, 48, 0.02f)
        assertTrue(enPantalla > 1.0, "la prueba no mide nada si no se enfoca: $enPantalla")
        assertTrue(
            enFichero / enPantalla > 0.6,
            "el mismo detalle recibe $enPantalla en pantalla y $enFichero en el fichero: " +
                "lo que se juzga enfocado no es lo que se guarda"
        )
    }

    @Test
    fun `el enfoque no se queda sin radio en una imagen diminuta`() {
        val px = bars(8, 8, 0.25f)
        FrameMath.applyDetails(px, 8, 8, structure = 0f, sharpening = 1f)
        assertTrue(px.isNotEmpty(), "no debe reventar con un radio por debajo del pixel")
    }
}

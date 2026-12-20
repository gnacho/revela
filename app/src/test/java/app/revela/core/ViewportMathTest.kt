package app.revela.core

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Encaje de la foto bajo el panel de la herramienta y traduccion de un toque a
 * coordenada de imagen (#46).
 */
class ViewportMathTest {

    // --- Encaje -------------------------------------------------------------

    @Test
    fun `una foto que ya cabe no se encoge`() {
        assertEquals(1f, ViewportMath.fitScale(visibleH = 600f, bandH = 900f), 1e-6f)
        assertEquals(1f, ViewportMath.fitScale(visibleH = 900f, bandH = 900f), 1e-6f, "justa")
    }

    @Test
    fun `una foto que no cabe se encoge hasta la banda`() {
        val s = ViewportMath.fitScale(visibleH = 1494f, bandH = 586f)
        assertEquals(586f, 1494f * s, 0.5f, "el alto resultante tiene que ser el de la banda")
    }

    @Test
    fun `el encogido tiene suelo`() {
        // Un panel que se come casi todo no puede dejar la vista previa en un sello.
        assertEquals(
            ViewportMath.MIN_FIT_SCALE,
            ViewportMath.fitScale(visibleH = 1494f, bandH = 20f),
            1e-6f
        )
    }

    @Test
    fun `una banda invalida deja la foto quieta`() {
        assertEquals(1f, ViewportMath.fitScale(1494f, 0f), 1e-6f)
        assertEquals(1f, ViewportMath.fitScale(1494f, -50f), 1e-6f)
        assertEquals(1f, ViewportMath.fitScale(0f, 600f), 1e-6f, "sin medida todavia")
    }

    @Test
    fun `el desplazamiento devuelve el borde superior a su sitio`() {
        val visible = 1494f
        val scale = ViewportMath.fitScale(visible, 586f)
        val shift = ViewportMath.fitShift(visible, scale)
        // La capa escala respecto al centro: tras escalar, el borde de arriba esta en
        // centro - visible*scale/2, y subirlo "shift" tiene que devolverlo al original.
        val centro = 1000f
        val topOriginal = centro - visible / 2f
        val topEscalado = centro - visible * scale / 2f
        assertEquals(topOriginal, topEscalado - shift, 0.01f)
    }

    @Test
    fun `sin encogido no hay desplazamiento`() {
        assertEquals(0f, ViewportMath.fitShift(1494f, 1f), 1e-6f)
    }

    // --- Toque --------------------------------------------------------------

    @Test
    fun `el toque se normaliza contra la caja de la foto`() {
        // El caso medido en el emulador: caja de 391x587, toque 55 px a la derecha y
        // 69 px por debajo de su esquina.
        val (x, y) = ViewportMath.normalized(55f, 69f, boxW = 391f, boxH = 587f)
        assertEquals(0.1407f, x, 1e-3f)
        assertEquals(0.1175f, y, 1e-3f)
    }

    @Test
    fun `normalizar contra el area disponible es lo que fallaba`() {
        // Prueba de regresion del bug: la caja medía 1494 de alto y el area 1924. Con
        // el divisor equivocado el mismo toque se guardaba 30 px de imagen mas arriba.
        val bueno = ViewportMath.normalized(0f, 175.7f, boxW = 996f, boxH = 1494f).second
        val malo = 175.7f / 1924f
        assertEquals(0.1176f, bueno, 1e-3f)
        assertTrue(
            abs(bueno - malo) > 0.02f,
            "si los dos divisores dieran lo mismo este test no protegeria nada"
        )
    }

    @Test
    fun `las esquinas de la caja son las esquinas de la imagen`() {
        assertEquals(Pair(0f, 0f), ViewportMath.normalized(0f, 0f, 996f, 1494f))
        val (x, y) = ViewportMath.normalized(996f, 1494f, 996f, 1494f)
        assertEquals(1f, x, 1e-6f)
        assertEquals(1f, y, 1e-6f)
    }

    @Test
    fun `un toque fuera de la caja se queda en el borde`() {
        val (x, y) = ViewportMath.normalized(-40f, 3000f, 996f, 1494f)
        assertEquals(0f, x, 1e-6f)
        assertEquals(1f, y, 1e-6f)
    }

    @Test
    fun `con encuadre el toque cae dentro del trozo recortado`() {
        // La caja ensena el cuarto central de la imagen: su centro es el centro de la
        // imagen, y su esquina superior izquierda es el 25% de la imagen.
        val (x0, y0) = ViewportMath.normalized(
            0f, 0f, 400f, 400f,
            cropLeft = 0.25f, cropTop = 0.25f, cropWidthNorm = 0.5f, cropHeightNorm = 0.5f
        )
        assertEquals(0.25f, x0, 1e-6f)
        assertEquals(0.25f, y0, 1e-6f)
        val (xc, yc) = ViewportMath.normalized(
            200f, 200f, 400f, 400f,
            cropLeft = 0.25f, cropTop = 0.25f, cropWidthNorm = 0.5f, cropHeightNorm = 0.5f
        )
        assertEquals(0.5f, xc, 1e-6f)
        assertEquals(0.5f, yc, 1e-6f)
    }

    @Test
    fun `una caja sin medir no revienta`() {
        val (x, y) = ViewportMath.normalized(10f, 10f, 0f, 0f, cropLeft = 0.3f, cropTop = 0.4f)
        assertEquals(0.3f, x, 1e-6f)
        assertEquals(0.4f, y, 1e-6f)
    }

    @Test
    fun `la foto se centra en la banda libre, no se pega al panel`() {
        // #79: la banda va de 100 a 500, su centro es 300. Una foto centrada en 400
        // tiene que subir 100 para quedarse centrada en la banda.
        assertEquals(100f, ViewportMath.fitShiftCentered(400f, 100f, 500f), 0.001f)
    }

    @Test
    fun `una foto ya centrada en la banda no se mueve`() {
        assertEquals(0f, ViewportMath.fitShiftCentered(300f, 100f, 500f), 0.001f)
    }

    @Test
    fun `si la banda esta por debajo la foto baja`() {
        // Signo: positivo sube. Con la banda mas abajo que la foto, el resultado es
        // negativo, que es bajar.
        assertTrue(ViewportMath.fitShiftCentered(200f, 400f, 800f) < 0f)
    }

    @Test
    fun `una banda mas alta deja mas foto a la vista`() {
        // La razon de ser de #79: ganar banda es ganar vista previa. Con un panel que
        // acaba en 500 y una foto de 400, empezar la banda en 100 en vez de en 250
        // pasa de encoger a la mitad a no encoger casi.
        val estrecha = ViewportMath.fitScale(400f, 500f - 250f)
        val ancha = ViewportMath.fitScale(400f, 500f - 100f)
        assertTrue(ancha > estrecha, "ancha=$ancha estrecha=$estrecha")
        assertEquals(1f, ancha, 0.001f)
    }

    @Test
    fun `centrar en la banda coincide con el metodo viejo cuando la banda empieza en la foto`() {
        // MUTACION: fija la equivalencia que justifica el cambio. Si la banda empieza
        // justo en el borde de arriba de la foto, centrarla en la banda es exactamente
        // devolverle el borde superior, que es lo que se hacia antes.
        val alto = 400f
        val centro = 500f
        val bandaTop = centro - alto / 2f
        val bandaBottom = bandaTop + alto * 0.6f
        val escala = ViewportMath.fitScale(alto, bandaBottom - bandaTop)
        assertEquals(
            ViewportMath.fitShift(alto, escala),
            ViewportMath.fitShiftCentered(centro, bandaTop, bandaBottom),
            0.001f
        )
    }

    // --- La ventana del editor es la que se exporta (#129) --------------------

    /** Trozo del lienzo que acaba viendose, dado el desplazamiento que se aplique. */
    private fun ventana(frameSide: Float, visor: Float, offset: Float): Pair<Float, Float> {
        // `requiredSize` centra lo que desborda; el offset se suma a ese centrado.
        val izq = (visor - frameSide) / 2f + offset
        return Pair(-izq, -izq + visor)
    }

    @Test
    fun `un recorte 1 a 1 de una foto 4 a 3 ensena el trozo que se exporta`() {
        // La medida del emulador: lienzo de 3000 px, recorte centrado de 2250.
        val lienzo = 3000f
        val cropSize = 0.75f
        val cropLeft = 0.125f
        val visor = lienzo * cropSize

        val (desde, hasta) = ventana(
            lienzo, visor, ViewportMath.cropOffset(lienzo, cropLeft, cropSize)
        )

        assertEquals(375f, desde, 0.5f, "el exportado empieza en 375 px")
        assertEquals(2625f, hasta, 0.5f, "y acaba en 2625 px")
    }

    @Test
    fun `un recorte centrado no necesita desplazamiento`() {
        // Lo que se hacia antes (-cropLeft * lado) desplazaba justo aqui, que es el caso
        // mas comun de todos: cualquier preset de proporcion sale centrado.
        assertEquals(0f, ViewportMath.cropOffset(3000f, 0.125f, 0.75f), 0.001f)
        assertEquals(0f, ViewportMath.cropOffset(2250f, 0.2f, 0.6f), 0.001f)
    }

    @Test
    fun `un recorte pegado a un borde ensena ese borde`() {
        val lienzo = 1000f
        val cropSize = 0.5f

        val pegadoIzq = ventana(lienzo, lienzo * cropSize, ViewportMath.cropOffset(lienzo, 0f, cropSize))
        val pegadoDer = ventana(lienzo, lienzo * cropSize, ViewportMath.cropOffset(lienzo, 0.5f, cropSize))

        assertEquals(0f, pegadoIzq.first, 0.001f, "pegado a la izquierda se ve desde el 0")
        assertEquals(500f, pegadoIzq.second, 0.001f)
        assertEquals(500f, pegadoDer.first, 0.001f, "pegado a la derecha se ve hasta el final")
        assertEquals(1000f, pegadoDer.second, 0.001f)
    }

    @Test
    fun `sin recorte no hay desplazamiento`() {
        assertEquals(0f, ViewportMath.cropOffset(1440f, 0f, 1f), 0.001f)
    }

    @Test
    fun `la ventana dibujada y la que leen los toques son la misma`() {
        // El toque se normaliza con cropLeft; si lo dibujado no empieza ahi, el dedo y
        // los pixeles senalan sitios distintos. Esto los ata.
        val lienzo = 3000f
        for ((cropLeft, cropSize) in listOf(0f to 0.5f, 0.125f to 0.75f, 0.4f to 0.6f, 0.5f to 0.5f)) {
            val visor = lienzo * cropSize
            val (desde, _) = ventana(lienzo, visor, ViewportMath.cropOffset(lienzo, cropLeft, cropSize))
            val toqueEnElBordeIzq = ViewportMath.normalized(
                0f, 0f, visor, visor, cropLeft, cropLeft, cropSize, cropSize
            ).first
            assertEquals(
                toqueEnElBordeIzq * lienzo, desde, 0.5f,
                "recorte $cropLeft/$cropSize: el borde izquierdo dibujado y el del toque"
            )
        }
    }

    // --- Forma del lienzo (#143) ---

    @Test
    fun el_lienzo_lo_mide_el_bitmap_y_no_la_foto_base() {
        // Una foto 4:3 con el lienzo ampliado un 24% por arriba: el bitmap es 1200x1117 y
        // esa es la forma que hay que dibujar. Deducirla de la base daba 1,333 y la foto
        // salia estirada un 24% a lo ancho en el editor mientras el fichero salia bien.
        assertEquals(1200f / 1117f, ViewportMath.canvasAspect(1200, 1117, 0), 1e-4f)
        assertEquals(1200f / 900f, ViewportMath.canvasAspect(1200, 900, 0), 1e-4f)
    }

    @Test
    fun un_cuarto_de_vuelta_sin_hornear_traspone_la_caja() {
        // Dentro de Crop el giro todavia no ha llegado al render: el bitmap sigue siendo
        // 4:3 y la caja tiene que pedirse 3:4 para que el giro del visor la encaje.
        assertEquals(900f / 1200f, ViewportMath.canvasAspect(1200, 900, 1), 1e-4f)
        assertEquals(900f / 1200f, ViewportMath.canvasAspect(1200, 900, 3), 1e-4f)
        // Media vuelta no cambia la forma.
        assertEquals(1200f / 900f, ViewportMath.canvasAspect(1200, 900, 2), 1e-4f)
    }

    @Test
    fun los_cuartos_pendientes_son_los_que_al_bitmap_le_faltan() {
        assertEquals(0, ViewportMath.pendingTurns(2, 2))
        assertEquals(1, ViewportMath.pendingTurns(3, 2))
        // Al pasar de 3 a 0 la cuenta da -3, que es un cuarto a la derecha, no tres.
        assertEquals(1, ViewportMath.pendingTurns(0, 3))
        assertEquals(3, ViewportMath.pendingTurns(0, 1))
        // La original no lleva ninguno horneado: le faltan todos.
        assertEquals(1, ViewportMath.pendingTurns(1, 0))
    }

    @Test
    fun un_bitmap_sin_tamano_no_revienta_el_encaje() {
        assertEquals(1f, ViewportMath.canvasAspect(0, 0, 0), 1e-4f)
        assertEquals(1f, ViewportMath.canvasAspect(1200, 0, 1), 1e-4f)
    }
}

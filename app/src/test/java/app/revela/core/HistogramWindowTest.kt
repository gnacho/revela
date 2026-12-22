package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * El histograma mide lo que se VE, no el lienzo entero (#297).
 *
 * La referencia es la medida del emulador: con la foto de cuatro cuadrantes recortada al
 * calido, el histograma pintaba CUATRO barras de la misma altura, en los tramos 28, 30, 31
 * y 32, cuando tenia que pintar una sola en el 30. Las pruebas cuentan barras y tramos, no
 * la aritmetica del recorrido.
 */
class HistogramWindowTest {

    // Los cuatro colores de la foto de pruebas, con el tramo en el que cae cada uno.
    private val CALIDO = 0xFFBEA082.toInt()   // (190,160,130) luminancia 165 -> tramo 30
    private val FRIO = 0xFF82A0BE.toInt()     // (130,160,190) luminancia 154 -> tramo 28
    private val VERDE = 0xFFA0BAA0.toInt()    // (160,186,160) luminancia 175 -> tramo 32
    private val MAGENTA = 0xFFBAA0BA.toInt()  // (186,160,186) luminancia 170 -> tramo 31

    private val W = 1200
    private val H = 800

    /** La foto de pruebas: calido arriba-izq, frio arriba-der, verde abajo-izq, magenta abajo-der. */
    private fun cuadrantes(): IntArray {
        val px = IntArray(W * H)
        for (y in 0 until H) {
            for (x in 0 until W) {
                px[y * W + x] = when {
                    y < H / 2 && x < W / 2 -> CALIDO
                    y < H / 2 -> FRIO
                    x < W / 2 -> VERDE
                    else -> MAGENTA
                }
            }
        }
        return px
    }

    /** Los tramos con cuentas, que es lo que se ve como barra. */
    private fun barras(bins: IntArray): List<Int> =
        bins.indices.filter { bins[it] > 0 }

    @Test
    fun `sin ventana cuenta el lienzo entero, que es lo que hacia antes`() {
        // El recorrido viejo, copiado del codigo que habia en MainActivity, muestra a
        // muestra: lineal sobre el array con un salto de total/60000. Sin ventana tiene que
        // dar EXACTAMENTE lo mismo, no algo parecido, porque es el camino por defecto.
        val px = cuadrantes()
        val total = W * H
        val stride = maxOf(1, total / 60000)
        val esperado = IntArray(48)
        var i = 0
        while (i < total) {
            val p = px[i]
            val l = (((p shr 16) and 0xFF) * 299 + ((p shr 8) and 0xFF) * 587 + (p and 0xFF) * 114) / 1000
            esperado[l * 48 / 256]++
            i += stride
        }

        val bins = Histogram.of(px, W, H, null)
        assertEquals(esperado.toList(), bins.toList(), "el camino por defecto ha cambiado de medida")
    }

    @Test
    fun `la medida del emulador, cuatro barras donde tenia que haber una`() {
        // Lo que el issue midio en pantalla, reproducido aqui: el lienzo entero da los cuatro
        // tramos, y la ventana del cuadrante calido da solo el suyo.
        val px = cuadrantes()
        val g = GeometryModel(cropLeft = 0f, cropTop = 0f, cropRight = 0.5f, cropBottom = 0.5f)

        assertEquals(listOf(28, 30, 31, 32), barras(Histogram.of(px, W, H, null)), "sin ventana")
        assertEquals(listOf(30), barras(Histogram.of(px, W, H, FrameWindow.of(g, W, H))), "con ventana")
    }

    @Test
    fun `las cuatro barras del lienzo entero pesan lo mismo`() {
        // Lo que hacia la medida tan concluyente: cuadrantes iguales, barras iguales. Si
        // salieran distintas, la de mas peso podria pasar por el recorte respetado.
        val bins = Histogram.of(cuadrantes(), W, H, null)
        val pesos = listOf(28, 30, 31, 32).map { bins[it] }
        val maximo = pesos.max()
        val minimo = pesos.min()
        assertTrue(
            maximo - minimo <= maximo / 10,
            "los cuatro cuadrantes tendrian que pesar igual, y pesan $pesos"
        )
    }

    @Test
    fun `cada cuadrante se mide por separado`() {
        // Los cuatro, y no solo uno: un recorrido que ignorase el desplazamiento de la
        // ventana acertaria con el de arriba a la izquierda y fallaria con los otros tres,
        // que es justo lo que pasaba en #294 con los recortes centrados.
        val px = cuadrantes()
        val casos = listOf(
            Triple("arriba-izq", GeometryModel(cropRight = 0.5f, cropBottom = 0.5f), 30),
            Triple("arriba-der", GeometryModel(cropLeft = 0.5f, cropBottom = 0.5f), 28),
            Triple("abajo-izq", GeometryModel(cropTop = 0.5f, cropRight = 0.5f), 32),
            Triple("abajo-der", GeometryModel(cropLeft = 0.5f, cropTop = 0.5f), 31)
        )
        for ((etq, g, tramo) in casos) {
            assertEquals(
                listOf(tramo), barras(Histogram.of(px, W, H, FrameWindow.of(g, W, H))),
                "el cuadrante $etq no se esta midiendo solo"
            )
        }
    }

    @Test
    fun `un recorte que cruza la mitad cuenta los dos lados en proporcion`() {
        // Un encuadre descentrado con tres cuartos de un cuadrante y un cuarto del de al
        // lado: las dos barras tienen que salir en esa proporcion, no a medias.
        val px = cuadrantes()
        val g = GeometryModel(cropLeft = 0.25f, cropTop = 0f, cropRight = 0.75f, cropBottom = 0.5f)
        val bins = Histogram.of(px, W, H, FrameWindow.of(g, W, H))
        assertEquals(listOf(28, 30), barras(bins), "tendria que haber calido y frio, nada mas")
        val razon = bins[30].toFloat() / bins[28]
        assertTrue(razon > 0.9f && razon < 1.1f, "mitad y mitad, y la razon es $razon")
    }

    @Test
    fun `un recorte pequeno sigue dando muestras de sobra`() {
        // El 4% del lienzo, que es donde un submuestreo pensado para la foto entera se
        // quedaria sin nada que contar.
        val px = cuadrantes()
        val g = GeometryModel(cropLeft = 0.1f, cropTop = 0.1f, cropRight = 0.3f, cropBottom = 0.3f)
        val bins = Histogram.of(px, W, H, FrameWindow.of(g, W, H))
        assertEquals(listOf(30), barras(bins))
        assertTrue(bins.sum() > 1000, "con ${bins.sum()} muestras el histograma saldria a saltos")
    }

    @Test
    fun `no se pasa de las muestras que se habia marcado`() {
        // El tope es lo que sostiene que esto corra en cada render sin que se note.
        val bins = Histogram.of(cuadrantes(), W, H, null)
        assertTrue(
            bins.sum() <= Histogram.MAX_SAMPLES + 1,
            "${bins.sum()} muestras para un tope de ${Histogram.MAX_SAMPLES}"
        )
    }

    @Test
    fun `los extremos caen en el primer y el ultimo tramo`() {
        val negro = IntArray(100) { 0xFF000000.toInt() }
        val blanco = IntArray(100) { 0xFFFFFFFF.toInt() }
        assertEquals(listOf(0), barras(Histogram.of(negro, 10, 10, null)), "el negro no esta abajo")
        assertEquals(
            listOf(Histogram.BINS - 1), barras(Histogram.of(blanco, 10, 10, null)),
            "el blanco no esta arriba"
        )
    }

    @Test
    fun `una ventana imposible no revienta`() {
        // La ventana la calcula quien pinto el bitmap, y puede no ser el bitmap que llega:
        // mientras el render va por detras, las dos medidas no tienen por que casar.
        val px = cuadrantes()
        val grande = FrameWindow(left = 1100, top = 700, width = 4000, height = 4000, canvasLeft = 0, canvasTop = 0, canvasWidth = 4000, canvasHeight = 4000)
        assertTrue(Histogram.of(px, W, H, grande).sum() > 0, "no ha medido nada")
        val fuera = FrameWindow(left = 5000, top = 5000, width = 10, height = 10, canvasLeft = 0, canvasTop = 0, canvasWidth = W, canvasHeight = H)
        assertTrue(Histogram.of(px, W, H, fuera).sum() > 0, "no ha medido nada")
        assertEquals(0, Histogram.of(IntArray(0), 0, 0, null).sum(), "un lienzo vacio no se mide")
    }

    @Test
    fun `con el mismo lienzo se mide el encuadre de ahora`() {
        // El caso que obliga a volver a medir sin que el bitmap cambie: confirmar un recorte
        // no mueve un pixel del render si ningun edit es sensible a la ventana.
        val horneada = GeometryModel(cropRight = 1f, cropBottom = 1f)
        val ahora = horneada.copy(cropRight = 0.5f, cropBottom = 0.5f)
        assertEquals(ahora, Histogram.measured(ahora, horneada), "el recorte nuevo no se esta midiendo")
    }

    @Test
    fun `con el lienzo cambiado se mide el encuadre de la previa`() {
        // Un cuarto de vuelta recien pulsado: la previa todavia es la de antes, y el unico
        // encuadre coherente con ese bitmap es el que se horneo con el.
        val horneada = GeometryModel(cropRight = 0.5f, cropBottom = 0.5f)
        val girada = horneada.turned(1)
        assertEquals(horneada, Histogram.measured(girada, horneada), "se esta midiendo el bitmap viejo con el encuadre girado")

        val enderezada = horneada.copy(straightenDeg = 7f)
        assertEquals(horneada, Histogram.measured(enderezada, horneada), "lo mismo con el enderezado")
    }

    @Test
    fun `el encuadre girado mide otro trozo de foto, que es por lo que hay que esperar`() {
        // Por que `measured` no es una comodidad: con el bitmap sin girar, el recorte ya
        // girado señala un cuadrante distinto del que el usuario tenia elegido.
        val px = cuadrantes()
        val horneada = GeometryModel(cropRight = 0.5f, cropBottom = 0.5f)
        val girada = horneada.turned(1)
        assertEquals(listOf(30), barras(Histogram.of(px, W, H, FrameWindow.of(horneada, W, H))))
        assertEquals(listOf(28), barras(Histogram.of(px, W, H, FrameWindow.of(girada, W, H))), "el giro apunta a otro cuadrante, como se esperaba")
    }
}

package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** El alcance de una marca de Selective (#263). */
class SelectiveRadiusTest {

    // Las cifras son las del aparato donde se probo: caja de 996x664 px.
    private val bw = 996f
    private val bh = 664f

    @Test
    fun `separar los dedos agranda la marca en la misma proporcion`() {
        assertEquals(0.5f, SelectiveRadius.scaled(0.25f, 2f), 1e-6f)
        assertEquals(0.125f, SelectiveRadius.scaled(0.25f, 0.5f), 1e-6f)
    }

    @Test
    fun `un pellizco que no mueve nada deja el radio igual`() {
        assertEquals(0.25f, SelectiveRadius.scaled(0.25f, 1f), 1e-6f)
    }

    @Test
    fun `el radio no se sale de sus topes`() {
        assertEquals(SelectiveRadius.MAX, SelectiveRadius.scaled(0.9f, 100f))
        assertEquals(SelectiveRadius.MIN, SelectiveRadius.scaled(0.05f, 0.0001f))
    }

    @Test
    fun `desde el tope de abajo todavia se puede crecer`() {
        // Si el minimo fuese absorbente, una marca encogida del todo se quedaria asi para
        // siempre y habria que borrarla y rehacerla.
        val r = SelectiveRadius.scaled(SelectiveRadius.MIN, 4f)
        assertTrue(r > SelectiveRadius.MIN, "se ha quedado pegada al minimo: $r")
        assertEquals(SelectiveRadius.MIN * 4f, r, 1e-6f)
    }

    @Test
    fun `un factor imposible no toca el radio`() {
        // Pasa en el primer fotograma del pellizco, cuando las dos distancias son cero.
        for (z in listOf(Float.NaN, 0f, -2f, Float.POSITIVE_INFINITY)) {
            assertEquals(0.25f, SelectiveRadius.scaled(0.25f, z), "con zoom=$z")
        }
    }

    @Test
    fun `el anillo mide lo que el lado menor de la foto en pantalla`() {
        // Sin encuadre, la caja ES la foto: el lado menor son los 664 px de alto.
        assertEquals(0.25f * 664f, SelectiveRadius.ringPx(0.25f, bw, bh, 1f, 1f), 1e-3f)
    }

    @Test
    fun `con un encuadre el anillo crece como crece la foto`() {
        // Se ve media foto a lo ancho y a lo alto, o sea el doble de aumento: el mismo
        // radio ocupa el doble de pantalla.
        val r = SelectiveRadius.ringPx(0.25f, bw, bh, 0.5f, 0.5f)
        assertEquals(0.25f * 1328f, r, 1e-3f)
    }

    @Test
    fun `el lado menor se mide sobre la foto entera, no sobre la caja`() {
        // Caja apaisada pero encuadre que ensena una tira estrecha: la foto completa es
        // mas alta que ancha aunque la caja no lo parezca.
        val r = SelectiveRadius.ringPx(0.1f, 1000f, 500f, 1f, 0.25f)
        assertEquals(0.1f * 1000f, r, 1e-3f) // fullW=1000, fullH=2000 -> manda 1000
    }

    @Test
    fun `una caja sin medir no dibuja anillo`() {
        assertEquals(0f, SelectiveRadius.ringPx(0.25f, 0f, 0f, 1f, 1f))
        assertEquals(0f, SelectiveRadius.ringPx(0.25f, bw, bh, 0f, 0f))
    }

    @Test
    fun `el pellizco va a la marca seleccionada`() {
        val pts = listOf(
            ControlPoint(0.1f, 0.1f),
            ControlPoint(0.9f, 0.9f)
        )
        // Aunque los dedos esten encima de la otra: manda la seleccion.
        assertEquals(0, SelectiveRadius.target(pts, active = 0, cx = 0.9f, cy = 0.9f))
    }

    @Test
    fun `sin seleccion manda la marca mas cercana a los dedos`() {
        val pts = listOf(
            ControlPoint(0.1f, 0.1f),
            ControlPoint(0.9f, 0.9f)
        )
        assertEquals(1, SelectiveRadius.target(pts, active = -1, cx = 0.8f, cy = 0.8f))
        assertEquals(0, SelectiveRadius.target(pts, active = -1, cx = 0.2f, cy = 0.2f))
    }

    @Test
    fun `la cercania mira el eje horizontal`() {
        // Dos marcas en la misma fila: con la y sola empatarian y ganaria la primera.
        val pts = listOf(
            ControlPoint(0.1f, 0.5f),
            ControlPoint(0.9f, 0.5f)
        )
        assertEquals(1, SelectiveRadius.target(pts, active = -1, cx = 0.8f, cy = 0.5f))
        assertEquals(0, SelectiveRadius.target(pts, active = -1, cx = 0.2f, cy = 0.5f))
    }

    @Test
    fun `la cercania tambien mira el eje vertical`() {
        // Dos marcas en la misma columna: si solo contase la x, las dos estarian
        // igual de cerca y siempre ganaria la primera.
        val pts = listOf(
            ControlPoint(0.5f, 0.1f),
            ControlPoint(0.5f, 0.9f)
        )
        assertEquals(1, SelectiveRadius.target(pts, active = -1, cx = 0.5f, cy = 0.8f))
        assertEquals(0, SelectiveRadius.target(pts, active = -1, cx = 0.5f, cy = 0.2f))
    }

    @Test
    fun `una seleccion que ya no existe no rompe el pellizco`() {
        // Pasa al borrar la marca activa: el indice se queda apuntando a nada.
        val pts = listOf(ControlPoint(0.4f, 0.4f))
        assertEquals(0, SelectiveRadius.target(pts, active = 7, cx = 0.4f, cy = 0.4f))
    }

    @Test
    fun `sin marcas no hay nada que pellizcar`() {
        assertEquals(-1, SelectiveRadius.target(emptyList(), active = 0, cx = 0.5f, cy = 0.5f))
    }

    @Test
    fun `el valor de partida es el que tenian todas las marcas`() {
        // Si esto cambia, cada sesion guardada antes del pellizco se vería distinta.
        assertEquals(ControlPoint(0f, 0f).radius, SelectiveRadius.DEFAULT)
    }
}

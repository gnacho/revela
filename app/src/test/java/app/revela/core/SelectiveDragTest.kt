package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Mover una marca de Selective (#262).
 *
 * Las cifras son las del aparato donde se vio el fallo: caja de la foto de 996x664 px y
 * una marca en 0,359 / 0,303, que es donde cayo el toque en (400,900).
 */
class SelectiveDragTest {

    private val caja = 996f to 664f
    private val marca = ControlPoint(x = 0.35943776f, y = 0.30346385f)

    private fun mover(dx: Float, dy: Float, cw: Float = 1f, ch: Float = 1f) =
        SelectiveDrag.moved(marca, dx, dy, caja.first, caja.second, cw, ch)

    @Test
    fun `la marca se mueve lo que se ha movido el dedo`() {
        // El arrastre del informe: de (400,900) a (700,1200), o sea +300 y +300.
        val m = mover(300f, 300f)
        assertEquals(0.35943776f + 300f / 996f, m.x, 1e-6f)
        assertEquals(0.30346385f + 300f / 664f, m.y, 1e-6f)
    }

    @Test
    fun `sin movimiento la marca se queda donde estaba`() {
        val m = mover(0f, 0f)
        assertEquals(marca.x, m.x)
        assertEquals(marca.y, m.y)
    }

    @Test
    fun `los ajustes de la marca viajan con ella`() {
        val tocada = marca.copy(brightness = 0.35f, structure = -0.2f, radius = 0.4f)
        val m = SelectiveDrag.moved(tocada, 50f, 0f, caja.first, caja.second, 1f, 1f)
        assertEquals(0.35f, m.brightness, "mover una marca no puede reiniciar lo que vale")
        assertEquals(-0.2f, m.structure)
        assertEquals(0.4f, m.radius)
    }

    @Test
    fun `con un encuadre aplicado el dedo recorre menos foto`() {
        // Media foto a la vista: cruzar la caja entera mueve la marca media foto.
        val m = mover(996f, 0f, cw = 0.5f)
        assertEquals(0.35943776f + 0.5f, m.x, 1e-6f)
    }

    @Test
    fun `el encuadre vertical se cuenta aparte del horizontal`() {
        // Con un recorte alto y ancho distintos, cada eje usa el suyo. Si se mezclan, la
        // marca sigue al dedo en un eje y se le adelanta en el otro.
        val m = mover(498f, 332f, cw = 0.5f, ch = 0.25f)
        assertEquals(marca.x + 0.25f, m.x, 1e-6f)   // medio recorte, medio ancho
        assertEquals(marca.y + 0.125f, m.y, 1e-6f)  // cuarto de recorte, medio alto
    }

    @Test
    fun `la marca no se sale de la foto`() {
        val derecha = mover(10_000f, 10_000f)
        assertEquals(1f, derecha.x)
        assertEquals(1f, derecha.y)
        val izquierda = mover(-10_000f, -10_000f)
        assertEquals(0f, izquierda.x)
        assertEquals(0f, izquierda.y)
    }

    @Test
    fun `una caja sin tamano no deja la marca en NaN`() {
        // Pasa en el primer fotograma, antes de que se mida nada. Dejar NaN aqui no es
        // que no se mueva: es que la marca deja de dibujarse.
        val m = SelectiveDrag.moved(marca, 120f, 120f, 0f, 0f, 1f, 1f)
        assertEquals(marca.x, m.x)
        assertEquals(marca.y, m.y)
        assertTrue(m.x.isFinite() && m.y.isFinite())
    }

    @Test
    fun `un desplazamiento invalido tampoco`() {
        val m = SelectiveDrag.moved(marca, Float.NaN, 5f, caja.first, caja.second, 1f, 1f)
        assertEquals(marca.x, m.x)
        assertEquals(marca.y, m.y)
    }

    @Test
    fun `tampoco si lo invalido es el eje vertical`() {
        // El eje bueno no salva al malo: con un solo eje en NaN la marca desaparece igual,
        // asi que los dos se miran antes de tocar nada.
        val m = SelectiveDrag.moved(marca, 5f, Float.NaN, caja.first, caja.second, 1f, 1f)
        assertEquals(marca.x, m.x)
        assertEquals(marca.y, m.y)
        assertTrue(m.x.isFinite() && m.y.isFinite())
    }

    @Test
    fun `una caja sin alto tampoco deja la marca en NaN`() {
        val m = SelectiveDrag.moved(marca, 0f, 120f, caja.first, 0f, 1f, 1f)
        assertEquals(marca.x, m.x)
        assertEquals(marca.y, m.y)
    }

    @Test
    fun `mover dos veces seguidas acumula, no salta`() {
        val uno = mover(100f, 0f)
        val dos = SelectiveDrag.moved(uno, 100f, 0f, caja.first, caja.second, 1f, 1f)
        assertEquals(marca.x + 200f / 996f, dos.x, 1e-6f)
    }
}

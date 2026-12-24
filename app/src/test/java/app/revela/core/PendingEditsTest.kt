package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Lo que el preview ensena mientras un panel esta abierto. El caso que importa es el
 * borrado en curso: antes "Color" en Blanco y negro borraba de la pila al tocarlo y
 * cerrar la herramienta no lo deshacia (#81).
 */
class PendingEditsTest {

    private val bnw = Edit.Bnw(filter = "orange")
    private val grain = Edit.Grain(0.4f)

    private fun pila(vararg edits: Edit) = EditStack(edits.toList())

    @Test
    fun `sin nada en curso la pila sale tal cual`() {
        assertEquals(listOf(bnw, grain), PendingEdits.resolve(pila(bnw, grain), null, null).edits)
    }

    @Test
    fun `el borrado en curso quita solo su herramienta`() {
        val out = PendingEdits.resolve(pila(bnw, grain), Tool.BNW, null)
        assertEquals(listOf(grain), out.edits)
    }

    @Test
    fun `el borrado en curso no toca la pila guardada`() {
        // MUTACION: resolve devuelve una pila nueva. Si tocara la de entrada, cerrar
        // la herramienta no podria devolver el blanco y negro.
        val pila = pila(bnw, grain)
        PendingEdits.resolve(pila, Tool.BNW, null)
        assertEquals(listOf(bnw, grain), pila.edits)
    }

    @Test
    fun `el edit en curso reemplaza al de su herramienta y pasa al final`() {
        val tocando = Edit.Bnw(filter = "red")
        val out = PendingEdits.resolve(pila(bnw, grain), null, tocando)
        assertEquals(listOf(grain, tocando), out.edits)
    }

    @Test
    fun `tocar un filtro despues de Color vuelve a ensenar blanco y negro`() {
        // Secuencia real: pulsas Color, te arrepientes y pulsas Rojo. Manda lo ultimo.
        val tocando = Edit.Bnw(filter = "red")
        val out = PendingEdits.resolve(pila(bnw, grain), Tool.BNW, tocando)
        assertEquals(listOf(grain, tocando), out.edits)
    }

    @Test
    fun `borrar una herramienta que no esta en la pila no cambia nada`() {
        val pila = pila(grain)
        assertEquals(listOf(grain), PendingEdits.resolve(pila, Tool.BNW, null).edits)
    }
}

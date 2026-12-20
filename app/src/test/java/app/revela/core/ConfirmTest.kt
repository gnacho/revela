package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Confirmar una herramienta no cambia lo que se ve (#164).
 *
 * El preview es `PendingEdits.resolve(pila, borrado, enCurso)`. Si al pulsar el tick la
 * pila no acaba siendo esa misma lista, la foto cambia sola al confirmar, que es
 * exactamente lo que pasaba: el tick descartaba y Noir se iba por el desague.
 */
class ConfirmTest {

    private fun pilaCon(vararg edits: Edit): EditStack {
        val s = EditStack()
        edits.forEach { s.apply(it) }
        return s
    }

    @Test
    fun confirmarDejaLaPilaIgualQueElPreview() {
        val base = Edit.Details(structure = 0.3f)
        val enCurso = Edit.Noir(strength = 0.5f)
        val stack = pilaCon(base)
        val loQueSeVe = PendingEdits.resolve(stack.edits, null, enCurso)

        assertTrue(Confirm.applyTo(stack, null, enCurso), "meter una capa cambia la pila")
        assertEquals(loQueSeVe, stack.edits, "la pila confirmada es la lista que se estaba viendo")
    }

    @Test
    fun confirmarUnBorradoTambienCuenta() {
        // "Color" en Blanco y negro no es un ajuste: es deshacer la conversion, y tambien
        // se previsualiza antes de confirmarse.
        val stack = pilaCon(Edit.Bnw(), Edit.Details(structure = 0.2f))
        val loQueSeVe = PendingEdits.resolve(stack.edits, Tool.BNW, null)

        assertTrue(Confirm.applyTo(stack, Tool.BNW, null), "quitar una capa cambia la pila")
        assertEquals(loQueSeVe, stack.edits, "confirmar el borrado deja la pila sin esa capa")
        assertTrue(stack.edits.none { it is Edit.Bnw }, "el blanco y negro se ha ido")
    }

    @Test
    fun confirmarSinNadaEnCursoNoToca() {
        val stack = pilaCon(Edit.Noir(strength = 0.4f))
        val antes = stack.edits
        assertFalse(Confirm.applyTo(stack, null, null), "sin nada en curso no hay cambio")
        assertEquals(antes, stack.edits, "cerrar una herramienta sin tocarla no mueve la pila")
    }

    @Test
    fun confirmarDosVecesLaMismaHerramientaNoLaDuplica() {
        val stack = pilaCon(Edit.Noir(strength = 0.3f))
        Confirm.applyTo(stack, null, Edit.Noir(strength = 0.8f))
        assertEquals(1, stack.edits.count { it is Edit.Noir }, "una herramienta aparece una sola vez")
        assertEquals(0.8f, (stack.edits.first { it is Edit.Noir } as Edit.Noir).strength, "gana lo ultimo confirmado")
    }
}

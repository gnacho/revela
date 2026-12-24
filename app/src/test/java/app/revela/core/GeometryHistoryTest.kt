package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * El encuadre dentro del historial (#205).
 *
 * Hasta aqui el recorte y el giro vivian en una variable suelta de la pantalla, fuera de la
 * pila, asi que deshacer no los veia. Medido en la app: con el look "calido" puesto y un
 * recorte de 0,1 a 0,9 con 41,7 grados de enderezado encima, pulsar deshacer quitaba el LOOK
 * y dejaba el recorte - o sea revertia una operacion que no era la ultima - y la hoja de
 * ediciones decia "ninguna edicion todavia" sobre una foto visiblemente recortada y girada.
 */
class GeometryHistoryTest {

    private val recorte = GeometryModel(cropLeft = 0.1f, cropTop = 0.1f, cropRight = 0.9f, cropBottom = 0.9f)

    @Test
    fun `una pila recien hecha no tiene encuadre ni nada que deshacer`() {
        val stack = EditStack()
        assertEquals(GeometryModel(), stack.geometry, "el encuadre de partida es el marco entero")
        assertFalse(stack.canUndo, "sin tocar nada no hay nada que deshacer")
    }

    @Test
    fun `deshacer despues de recortar quita el RECORTE, no la edicion anterior`() {
        // El caso exacto que se midio en la app.
        val stack = EditStack()
        stack.apply(Edit.Look("calido"))
        stack.setGeometry(recorte.copy(straightenDeg = 41.7f))

        assertTrue(stack.undo(), "el recorte tiene que ser algo que deshacer")
        assertEquals(GeometryModel(), stack.geometry, "deshacer devuelve el marco entero")
        assertEquals(
            listOf<Edit>(Edit.Look("calido")), stack.edits,
            "y deja en paz el look, que es de antes"
        )
    }

    @Test
    fun `rehacer lo trae de vuelta`() {
        val stack = EditStack()
        stack.setGeometry(recorte)
        assertTrue(stack.undo(), "deberia haber algo que deshacer")
        assertTrue(stack.redo(), "deberia haber algo que rehacer")
        assertEquals(recorte, stack.geometry, "rehacer devuelve el recorte")
    }

    @Test
    fun `cerrar el recorte sin tocarlo no gasta un paso`() {
        // La herramienta confirma el encuadre al salir aunque el usuario no haya movido nada:
        // si eso apilase un paso, deshacer no haria NADA visible y el usuario lo pulsaria dos
        // veces, perdiendo la edicion de verdad que habia debajo.
        val stack = EditStack()
        stack.apply(Edit.Look("calido"))
        assertTrue(stack.setGeometry(recorte), "el primer recorte si cambia algo")
        assertFalse(stack.setGeometry(recorte), "el mismo encuadre otra vez no cambia nada")

        assertTrue(stack.undo(), "un solo paso")
        assertEquals(GeometryModel(), stack.geometry, "y deshace el recorte entero")
    }

    @Test
    fun `el encuadre que ya traia la sesion no enciende el deshacer`() {
        // Al abrir una foto con un recorte guardado no hay nada antes a lo que volver.
        val stack = EditStack(listOf(Edit.Look("calido")))
        stack.adoptGeometry(recorte)

        assertEquals(recorte, stack.geometry, "la sesion abre con su encuadre")
        assertFalse(stack.canUndo, "pero abrir una foto no es una edicion")
    }

    @Test
    fun `quitar todo se lleva el encuadre y se deshace entero`() {
        val stack = EditStack()
        stack.apply(Edit.Look("calido"))
        stack.setGeometry(recorte)

        stack.reset(emptyList(), GeometryModel())
        assertEquals(GeometryModel(), stack.geometry, "quitar todo devuelve el marco entero")
        assertTrue(stack.edits.isEmpty(), "y vacia la pila")

        assertTrue(stack.undo(), "y es UN paso, no dos")
        assertEquals(recorte, stack.geometry, "deshacerlo devuelve el recorte")
        assertEquals(listOf<Edit>(Edit.Look("calido")), stack.edits, "y el look con el")
    }

    @Test
    fun `cada edicion posterior conserva el encuadre`() {
        // Lo que no debe pasar: que apilar una capa cualquiera se cargue el recorte porque su
        // instantanea lo lleva dentro.
        val stack = EditStack()
        stack.setGeometry(recorte)
        stack.apply(Edit.Vignette(strength = 0.5f))
        stack.setMask(Tool.VIGNETTE, LayerMask(strokes = listOf(HealStroke(0.1f, listOf(0.2f), listOf(0.3f)))))
        stack.removeTool(Tool.VIGNETTE)

        assertEquals(recorte, stack.geometry, "el recorte sigue puesto tras tres operaciones mas")
        repeat(3) { assertTrue(stack.undo(), "deshacer paso a paso") }
        assertEquals(recorte, stack.geometry, "y sigue puesto al volver al momento de recortar")
        assertTrue(stack.undo(), "el ultimo paso es el recorte")
        assertEquals(GeometryModel(), stack.geometry, "que si lo quita")
    }

    @Test
    fun `el tope de deshacer tambien acota el encuadre`() {
        val stack = EditStack()
        repeat(EditStack.MAX_UNDO + 10) { i ->
            stack.setGeometry(GeometryModel(cropLeft = i * 0.001f))
        }
        assertEquals(EditStack.MAX_UNDO, stack.undoDepth, "el tope manda igual que para las capas")
    }

    @Test
    fun `la hoja de ediciones ensena el encuadre solo cuando se ha tocado`() {
        val sinNada = LayerList.rows(
            EditStack(), emptySet(), geometry = GeometryModel(), geometryLabel = "Recortar"
        ) { "" }
        assertTrue(sinNada.isEmpty(), "sin tocar el marco no hay fila de encuadre")

        val conRecorte = LayerList.rows(
            EditStack(listOf(Edit.Look("calido"))), emptySet(), geometry = recorte, geometryLabel = "Recortar"
        ) { "Looks" }
        assertEquals(
            listOf("Recortar", "Looks"), conRecorte.map { it.label },
            "el encuadre va delante: es el marco en cuyas fracciones estan escritas las demas"
        )
        val fila = conRecorte.first()
        assertFalse(fila.hideable, "el encuadre no se oculta con el ojo")
        assertFalse(fila.maskable, "ni se pinta con el pincel")
        assertEquals(Tool.CROP, fila.tool, "y al tocarla se abre la herramienta de recorte")
    }

    @Test
    fun `sin etiqueta no se pone la fila`() {
        // Las llamadas que no tienen de donde sacar el texto traducido no deben inventarselo.
        val filas = LayerList.rows(EditStack(), emptySet(), geometry = recorte) { "" }
        assertTrue(filas.isEmpty(), "sin etiqueta, no hay fila de encuadre")
    }
}

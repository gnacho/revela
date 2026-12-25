package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Un estilo personal se pone ENCIMA de lo que la foto ya tiene (#190).
 *
 * Lo que habia era `stack = otro`: tocar un estilo en el carrusel borraba toda la edicion de
 * la foto, sin aviso, y el deshacer no la recuperaba porque el reemplazo cambiaba el objeto
 * entero y el nuevo venia sin historial. Medido en el emulador: una vineta de 0,9 se quedaba
 * en nada al tocar un estilo de una sola exposicion, y dos deshaceres seguidos la dejaban
 * igual.
 *
 * Lo que fijan estos tests no es la forma de la lista sino lo que el usuario nota: que su
 * trabajo sigue ahi, que el estilo se deshace de un toque y que el pincel de una capa no
 * acaba recortando otra.
 */
class ApplyStyleTest {

    private fun trazo(x: Float = 0.5f) =
        HealStroke(radiusNorm = 0.3f, xs = listOf(x), ys = listOf(0.5f))

    @Test
    fun `lo que la foto ya tenia sigue ahi`() {
        // El caso de la issue, tal cual se midio.
        val stack = EditStack(listOf(Edit.Vignette(strength = 0.9f)))
        assertTrue(stack.applyStyle(listOf(Edit.Exposure(stops = 1.2f))), "el estilo tenia una capa")

        val vineta = stack.edits.filterIsInstance<Edit.Vignette>().singleOrNull()
        assertEquals(0.9f, vineta?.strength, "la vineta que ya estaba se ha perdido")
        assertEquals(
            1.2f, stack.edits.filterIsInstance<Edit.Exposure>().single().stops,
            "la exposicion del estilo no ha entrado"
        )
    }

    @Test
    fun `el pincel y el curado de media hora sobreviven`() {
        // Lo que mas duele perder: lo que no se puede repetir con un deslizador.
        val pincel = Edit.Brush(
            amount = 0.5f,
            strokes = listOf(HealStroke(radiusNorm = 0.2f, xs = listOf(0.2f), ys = listOf(0.3f)))
        )
        val puntos = Edit.Selective(points = listOf(ControlPoint(x = 0.4f, y = 0.6f)))
        val stack = EditStack(listOf(pincel, puntos))

        stack.applyStyle(listOf(Edit.Exposure(stops = 0.5f), Edit.Contrast(amount = 0.3f)))

        assertEquals(pincel, stack.edits.firstOrNull { it is Edit.Brush }, "los trazos del pincel")
        assertEquals(puntos, stack.edits.firstOrNull { it is Edit.Selective }, "los puntos selectivos")
        assertEquals(4, stack.edits.size, "tendrian que ser las dos de antes mas las dos del estilo")
    }

    @Test
    fun `una capa del estilo sustituye solo a la suya`() {
        // Si se apilaran sin sustituir, dos exposiciones se sumarian al pintar y el estilo
        // saldria del doble de fuerte en una foto ya tocada que en una recien abierta.
        val stack = EditStack(listOf(Edit.Exposure(stops = -1f), Edit.Contrast(amount = 0.2f)))
        stack.applyStyle(listOf(Edit.Exposure(stops = 1.2f)))

        assertEquals(
            1.2f, stack.edits.filterIsInstance<Edit.Exposure>().single().stops,
            "tendria que quedar UNA exposicion, la del estilo"
        )
        assertEquals(
            0.2f, stack.edits.filterIsInstance<Edit.Contrast>().single().amount,
            "el contraste no lo trae el estilo, no se toca"
        )
    }

    @Test
    fun `las capas del estilo quedan al final, como las que entran por apply`() {
        val stack = EditStack(listOf(Edit.Exposure(stops = -1f), Edit.Contrast(amount = 0.2f)))
        stack.applyStyle(listOf(Edit.Exposure(stops = 1.2f), Edit.Saturation(amount = 0.4f)))

        assertEquals(
            listOf(Tool.CONTRAST, Tool.EXPOSURE, Tool.SATURATION),
            stack.edits.map { it.toolId },
            "el orden de la pila tras apilar el estilo"
        )
    }

    @Test
    fun `un toque de deshacer devuelve la foto como estaba`() {
        // La parte que fallaba del todo: antes el deshacer salia habilitado y no hacia nada.
        val antes = listOf<Edit>(Edit.Vignette(strength = 0.9f), Edit.Contrast(amount = 0.2f))
        val stack = EditStack(antes)
        stack.applyStyle(listOf(Edit.Exposure(stops = 1.2f), Edit.Saturation(amount = 0.4f)))

        assertTrue(stack.canUndo, "tendria que haber algo que deshacer")
        assertTrue(stack.undo(), "el deshacer tendria que hacer algo")
        assertEquals(antes, stack.edits, "un solo deshacer tiene que dejar la foto como estaba")
    }

    @Test
    fun `el estilo entero es UN paso de deshacer, no uno por capa`() {
        // Un toque, un deshacer. Con un pushUndo por capa, deshacer un estilo de cinco
        // capas serian cinco toques y por el camino se verian mezclas que nadie pidio.
        val stack = EditStack(listOf(Edit.Vignette(strength = 0.9f)))
        val antes = stack.undoDepth
        stack.applyStyle(
            listOf(
                Edit.Exposure(stops = 1.2f),
                Edit.Contrast(amount = 0.3f),
                Edit.Saturation(amount = 0.4f),
                Edit.Highlights(amount = 0.2f)
            )
        )
        assertEquals(antes + 1, stack.undoDepth, "cuatro capas tendrian que ser un solo paso")
    }

    @Test
    fun `y se puede rehacer`() {
        val stack = EditStack(listOf(Edit.Vignette(strength = 0.9f)))
        stack.applyStyle(listOf(Edit.Exposure(stops = 1.2f)))
        stack.undo()
        assertTrue(stack.redo(), "el rehacer tendria que volver a poner el estilo")
        assertEquals(
            1.2f, stack.edits.filterIsInstance<Edit.Exposure>().single().stops,
            "la exposicion del estilo tras rehacer"
        )
        assertEquals(
            0.9f, stack.edits.filterIsInstance<Edit.Vignette>().single().strength,
            "y la vineta de la foto sigue debajo"
        )
    }

    @Test
    fun `un estilo vacio no gasta un paso de deshacer`() {
        val stack = EditStack(listOf(Edit.Vignette(strength = 0.9f)))
        val antes = stack.undoDepth
        assertFalse(stack.applyStyle(emptyList()), "un estilo sin capas no aplica nada")
        assertEquals(antes, stack.undoDepth, "y no tendria que gastar un paso de deshacer")
        assertEquals(1, stack.edits.size, "ni tocar la pila")
    }

    @Test
    fun `la mascara de una capa que el estilo trae se va con ella`() {
        // Si se quedara, el pincel que el usuario pinto para SU exposicion acabaria
        // recortando la del estilo, en un sitio que ya no recuerda haber pintado.
        val stack = EditStack(
            listOf(Edit.Exposure(stops = -1f), Edit.Contrast(amount = 0.2f)),
            mapOf(
                Tool.EXPOSURE to LayerMask(listOf(trazo(0.2f))),
                Tool.CONTRAST to LayerMask(listOf(trazo(0.8f)))
            )
        )
        stack.applyStyle(listOf(Edit.Exposure(stops = 1.2f)))

        assertNull(stack.maskFor(Tool.EXPOSURE), "la mascara de la capa sustituida tendria que irse")
        assertEquals(
            listOf(trazo(0.8f)), stack.maskFor(Tool.CONTRAST)?.strokes,
            "la de una capa que el estilo no trae no se toca"
        )
    }

    @Test
    fun `si el estilo trae mascara, es la suya la que manda`() {
        val stack = EditStack(
            listOf(Edit.Exposure(stops = -1f)),
            mapOf(Tool.EXPOSURE to LayerMask(listOf(trazo(0.2f))))
        )
        stack.applyStyle(
            listOf(Edit.Exposure(stops = 1.2f)),
            mapOf(Tool.EXPOSURE to LayerMask(listOf(trazo(0.9f))))
        )
        assertEquals(
            listOf(trazo(0.9f)), stack.maskFor(Tool.EXPOSURE)?.strokes,
            "la mascara del estilo"
        )
    }

    @Test
    fun `una mascara vacia del estilo no se guarda`() {
        // Una mascara sin trazos quiere decir "la capa entera", que es lo mismo que no tener
        // mascara. Guardarla la arrastraria a la sesion y a los estilos que se guarden
        // despues, y en "Ver ediciones" la capa saldria recortada sin estarlo. El
        // constructor de la pila ya las filtra; esto no puede ser la excepcion.
        val stack = EditStack(listOf(Edit.Exposure(stops = -1f)))
        stack.applyStyle(listOf(Edit.Exposure(stops = 1.2f)), mapOf(Tool.EXPOSURE to LayerMask()))
        assertNull(stack.maskFor(Tool.EXPOSURE), "una mascara vacia no tendria que guardarse")
    }

    @Test
    fun `las mascaras tambien vuelven con el deshacer`() {
        val stack = EditStack(
            listOf(Edit.Exposure(stops = -1f)),
            mapOf(Tool.EXPOSURE to LayerMask(listOf(trazo(0.2f))))
        )
        stack.applyStyle(listOf(Edit.Exposure(stops = 1.2f)))
        stack.undo()
        assertEquals(
            listOf(trazo(0.2f)), stack.maskFor(Tool.EXPOSURE)?.strokes,
            "la mascara que habia antes del estilo"
        )
    }

    @Test
    fun `dos estilos seguidos no se borran entre ellos salvo donde se pisan`() {
        val stack = EditStack(listOf(Edit.Vignette(strength = 0.9f)))
        stack.applyStyle(listOf(Edit.Exposure(stops = 1.2f), Edit.Contrast(amount = 0.3f)))
        stack.applyStyle(listOf(Edit.Exposure(stops = -0.5f), Edit.Saturation(amount = 0.4f)))

        assertEquals(
            -0.5f, stack.edits.filterIsInstance<Edit.Exposure>().single().stops,
            "la exposicion la manda el ultimo estilo"
        )
        assertEquals(
            0.3f, stack.edits.filterIsInstance<Edit.Contrast>().single().amount,
            "el contraste del primero sigue, el segundo no lo trae"
        )
        assertEquals(
            0.9f, stack.edits.filterIsInstance<Edit.Vignette>().single().strength,
            "y la vineta de la foto sigue debajo de los dos"
        )
    }

    @Test
    fun `aplicar un estilo a una foto sin tocar da la pila del estilo`() {
        // El caso de siempre, el que ya funcionaba: una foto recien abierta tiene que quedar
        // EXACTAMENTE como el estilo, o las miniaturas del carrusel mentirian.
        val receta = listOf<Edit>(Edit.Exposure(stops = 1.2f), Edit.Saturation(amount = 0.4f))
        val stack = EditStack()
        stack.applyStyle(receta)
        assertEquals(receta, stack.edits, "sin nada debajo, la pila es la del estilo")
    }

    @Test
    fun `un estilo con una herramienta repetida mete todas sus capas`() {
        val receta = listOf<Edit>(Edit.Exposure(stops = 1.2f), Edit.Contrast(amount = 0.3f), Edit.Exposure(stops = -0.4f))
        val stack = EditStack(listOf(Edit.Vignette(strength = 0.9f), Edit.Exposure(stops = 2f)))
        stack.applyStyle(receta)
        assertEquals(listOf<Edit>(Edit.Vignette(strength = 0.9f)) + receta, stack.edits, "las tres capas del estilo, en orden")
        stack.undo()
        assertEquals(listOf<Edit>(Edit.Vignette(strength = 0.9f), Edit.Exposure(stops = 2f)), stack.edits, "un toque, un deshacer")
    }

    @Test
    fun `pasar por el carrusel no acumula repeticiones`() {
        val a = listOf<Edit>(Edit.Exposure(stops = 1.2f), Edit.Exposure(stops = -0.4f))
        val b = listOf<Edit>(Edit.Saturation(amount = 0.4f))
        val stack = EditStack()
        stack.applyStyle(a)
        stack.applyStyle(a)
        assertEquals(a, stack.edits, "tocar el mismo estilo dos veces es tocarlo una")
        stack.applyStyle(b)
        stack.applyStyle(a)
        assertEquals(2, stack.edits.filterIsInstance<Edit.Exposure>().size, "A, B y A otra vez: dos exposiciones, no tres")
    }

    @Test
    fun `las repeticiones de un estilo ya editado se quedan`() {
        val a = listOf<Edit>(Edit.Exposure(stops = 1.2f), Edit.Exposure(stops = -0.4f))
        val stack = EditStack()
        stack.applyStyle(a)
        stack.apply(Edit.Vignette(strength = 0.5f))
        stack.applyStyle(listOf(Edit.Saturation(amount = 0.4f)))
        assertEquals(2, stack.edits.filterIsInstance<Edit.Exposure>().size, "tras editar, la capa repetida ya es de la foto")
    }
}

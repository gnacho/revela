package app.revela.core

/**
 * El estado seleccionado/deseleccionado del punto sobre la foto, como en Snapseed (#447).
 *
 * La ayuda de zoom de Snapseed dice que el pellizco solo redimensiona el punto cuando el
 * punto esta azul; para deseleccionarlo y que el pellizco amplie la foto, se toca en
 * cualquier otro sitio y el punto se pone gris. En revela las tres herramientas con punto
 * (Selectivo, Vineta y Desenfoque de lente) se quedaban SIEMPRE el pellizco, asi que la
 * foto no se podia mirar de cerca.
 *
 * Aqui vive la decision pura de que hace un toque con ese estado, para que las tres
 * herramientas compartan UNA regla y la regla se pueda probar sin dispositivo. El pellizco
 * no cambia el estado: lo que decide es [ZoomNavigator.allowsViewportPinch], que ahora
 * recibe el estado y reparte el gesto entre el punto (seleccionado) o el visor
 * (deseleccionado).
 */
object DotSelection {

    /** Lo que la vista tiene que hacer despues de un toque. */
    sealed interface Action {
        /** El punto pasa a seleccionado (azul). */
        data object Select : Action

        /** El punto pasa a deseleccionado (gris). */
        data object Deselect : Action

        /** Anadir un punto nuevo en el toque (solo Selectivo, sin nada seleccionado). */
        data object Add : Action

        /** Nada que hacer: el toque se queda para el zoom, o no hay sitio para otro punto. */
        data object Nothing : Action
    }

    /** El estado nuevo y lo que hay que hacer. */
    data class Result(val selected: Boolean, val action: Action)

    /**
     * Selectivo: tocar un punto lo selecciona; tocar un hueco CON un punto seleccionado lo
     * deselecciona; tocar un hueco SIN nada seleccionado anade un punto.
     *
     * [hit] dice si el toque cayo sobre un punto y [canAdd] si todavia cabe uno mas
     * ([SelectivePointMenu.MAX_POINTS]). Snapseed anade puntos con un boton "+" y luego un
     * toque; revela conserva el anadir-con-toque cuando no hay nada seleccionado, para que
     * la herramienta siga siendo usable sin ese boton.
     */
    fun selective(selected: Boolean, hit: Boolean, canAdd: Boolean): Result = when {
        hit -> Result(selected = true, action = Action.Select)
        selected -> Result(selected = false, action = Action.Deselect)
        canAdd -> Result(selected = true, action = Action.Add)
        else -> Result(selected = false, action = Action.Nothing)
    }

    /**
     * Vineta y Desenfoque de lente: tocar el centro lo selecciona; tocar fuera CON el
     * centro seleccionado lo deselecciona; tocar fuera SIN seleccionar no hace nada.
     *
     * Ese toque se queda libre a proposito: con el punto gris el visor es del zoom, y si el
     * primer toque de un doble toque moviera el centro (medido en el emulador), el punto
     * volveria a azul y el doble toque no ampliaria nunca. Snapseed mueve el centro
     * arrastrandolo, y arrastrar sigue funcionando en los dos estados.
     */
    fun center(selected: Boolean, hit: Boolean): Result = when {
        hit -> Result(selected = true, action = Action.Select)
        selected -> Result(selected = false, action = Action.Deselect)
        else -> Result(selected = false, action = Action.Nothing)
    }
}

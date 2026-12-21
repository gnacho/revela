package app.revela.core

/**
 * Un valor que se entrega una sola vez (#207).
 *
 * Nace de las lecturas de un codigo en una imagen: leer es un suceso, no un dato. Si lo
 * leido se guarda como texto a secas, leer dos veces el mismo codigo no cambia nada y la
 * segunda lectura se pierde en silencio; y lo contrario tambien molesta, que un codigo
 * leido hace rato vuelva a aparecer solo al abrir el dialogo otra vez.
 *
 * Cada suceso es una instancia nueva, asi que dos lecturas iguales siguen siendo dos
 * sucesos distintos, y [take] lo saca de aqui: quien llega despues no encuentra nada.
 */
class OneShot<T : Any>(value: T) {

    private var value: T? = value

    /** Lo que traia, la primera vez que se pide; null a partir de la segunda. */
    fun take(): T? {
        val v = value
        value = null
        return v
    }

    /** Si queda algo por recoger. */
    val pending: Boolean get() = value != null
}

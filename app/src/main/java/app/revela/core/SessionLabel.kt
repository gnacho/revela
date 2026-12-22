package app.revela.core

import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Texto de la tarjeta de la biblioteca (#221).
 *
 * El nombre de la foto, si lo hay, y si no la fecha, formateada AQUI y no al guardar: la
 * biblioteca se leia con dos formatos mezclados porque cada tarjeta se habia escrito con
 * el idioma que hubiera el dia que se abrio esa foto, y cambiar de idioma no reescribia
 * ninguna. Formatear al pintar hace que todas hablen el idioma de la pantalla.
 */
object SessionLabel {

    fun of(entry: SessionEntry, locale: Locale): String {
        if (entry.displayName.isNotBlank()) return entry.displayName
        if (entry.labelDateAt > 0) return clamp(format(entry.labelDateAt, locale))
        // Indice a medio escribir: antes que una tarjeta en blanco, el ultimo tramo del URI.
        return clamp(SessionIndexCodec.displayNameFromUri(entry.uri))
    }

    /** Fecha y hora cortas, que es lo que cabe en una tarjeta. */
    fun format(millis: Long, locale: Locale): String =
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, locale)
            .format(Date(millis))

    /**
     * Lee una fecha de las que quedaron escritas como texto antes de #221 (#243).
     *
     * Devuelve null si el texto no es una fecha corta: no vale con que el parseo no
     * reviente, tiene que volver a salir el mismo texto al formatearlo. Sin esa vuelta, un
     * nombre de foto que empiece por numeros colaria como fecha, y el parseo tambien se
     * queda tan ancho con lo que sobra por detras.
     *
     * Se prueban los idiomas en los que la app pudo escribirla: los dos que traduce y el
     * del aparato, que es el que uso quien guardo esa entrada.
     *
     * La puntuacion se compara [suelto]: el mismo formato corto en ingles sale
     * "12/21/26 9:24 PM" en el ICU del movil y "12/11/26, 3:40 PM" en el JDK, y una coma de
     * diferencia no puede decidir si una fecha se recupera o se pierde.
     */
    fun parseFrozen(text: String): Long? {
        val objetivo = suelto(text)
        if (objetivo.isBlank()) return null
        val candidatos = linkedSetOf(Locale.ENGLISH, Locale("es"), Locale.getDefault())
        for (locale in candidatos) {
            val corto = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, locale)
            val patron = (corto as? SimpleDateFormat)?.toPattern() ?: continue
            val fmt = runCatching { SimpleDateFormat(suelto(patron), locale) }.getOrNull() ?: continue
            fmt.isLenient = false
            val fecha = runCatching { fmt.parse(objetivo) }.getOrNull() ?: continue
            if (suelto(fmt.format(fecha)) == objetivo) return fecha.time
        }
        return null
    }

    /** El mismo texto sin comas ni espacios de los finos, para compararlo sin manias. */
    private fun suelto(s: String): String = s
        .replace(',', ' ')
        .replace('\u00a0', ' ')
        .replace('\u202f', ' ')
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun clamp(name: String): String =
        if (name.length > 42) name.take(39) + "..." else name
}

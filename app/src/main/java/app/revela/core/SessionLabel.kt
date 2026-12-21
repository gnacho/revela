package app.revela.core

import java.text.DateFormat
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

    private fun clamp(name: String): String =
        if (name.length > 42) name.take(39) + "..." else name
}

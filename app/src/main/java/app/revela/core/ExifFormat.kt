package app.revela.core

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pone en cristiano los valores crudos de EXIF (#167).
 *
 * EXIF guarda racionales ("85/1") y segundos decimales (0.004), que es lo que la
 * especificacion pide y lo que nadie dice en voz alta: esos dos son 85 mm y 1/250 s.
 * Vive en core y no en el dialogo para poder fijar las conversiones con tests, que es
 * donde estan los casos raros (el racional con denominador cero, la exposicion larga,
 * la fecha que no viene en el formato de la norma).
 */
object ExifFormat {

    /** Racional EXIF ("85/1", "5 6/10") o decimal a numero, o null si no se deja leer. */
    fun rational(raw: String?): Double? {
        val s = raw?.trim().orEmpty()
        if (s.isEmpty()) return null
        val barra = s.indexOf('/')
        if (barra < 0) return s.toDoubleOrNull()
        val num = s.substring(0, barra).trim().toDoubleOrNull() ?: return null
        val den = s.substring(barra + 1).trim().toDoubleOrNull() ?: return null
        // Un denominador cero es EXIF roto, no un infinito que ensenar.
        if (den == 0.0) return null
        return num / den
    }

    /**
     * Velocidad de obturacion como la dice una camara: `1/250 s` cuando es corta,
     * `2,5 s` cuando es larga.
     *
     * El corte esta en el segundo entero porque por debajo de 1 s toda camara rotula la
     * fraccion y por encima rotula los segundos.
     */
    fun exposure(raw: String?): String? {
        val v = rational(raw) ?: return null
        if (v <= 0.0) return null
        if (v >= 1.0) {
            // 2.0 s se escribe "2 s", no "2.0 s"; 2.5 s conserva el decimal.
            val redondo = v.roundToInt()
            return if (abs(v - redondo) < 0.05) "$redondo s" else String.format("%.1f s", v)
        }
        return "1/${(1.0 / v).roundToInt()} s"
    }

    /** Apertura como `f/2.8`, sin decimal sobrante en `f/8`. */
    fun aperture(raw: String?): String? {
        val v = rational(raw) ?: return null
        if (v <= 0.0) return null
        val redondo = v.roundToInt()
        return if (abs(v - redondo) < 0.05) "f/$redondo" else "f/" + String.format("%.1f", v)
    }

    /** Distancia focal como `85 mm`. */
    fun focal(raw: String?): String? {
        val v = rational(raw) ?: return null
        if (v <= 0.0) return null
        val redondo = v.roundToInt()
        return if (abs(v - redondo) < 0.05) "$redondo mm" else String.format("%.1f mm", v)
    }

    /**
     * Fecha EXIF (`2026:07:14 19:32:10`) a `2026-07-14 19:32`.
     *
     * No se formatea con el locale aqui: esto es core y no ve recursos. Lo que hace es
     * dejar de ensenar los dos puntos de la norma, que no son separador de fecha en
     * ningun idioma. Si la cadena no viene en el formato esperado se devuelve tal cual,
     * porque una fecha rara es mejor que ninguna.
     */
    fun date(raw: String?): String? {
        val s = raw?.trim().orEmpty()
        if (s.isEmpty()) return null
        val m = Regex("^(\\d{4}):(\\d{2}):(\\d{2})[ T](\\d{2}):(\\d{2})(?::(\\d{2}))?").find(s)
            ?: return s
        val (a, mes, dia, hh, mm) = m.destructured.toList().take(5)
        return "$a-$mes-$dia $hh:$mm"
    }

    /** Tamano de fichero legible: `2,4 MB`. */
    fun fileSize(bytes: Long): String? {
        if (bytes <= 0L) return null
        val kb = 1024.0
        return when {
            bytes < kb -> "$bytes B"
            bytes < kb * kb -> String.format("%.0f kB", bytes / kb)
            else -> String.format("%.1f MB", bytes / (kb * kb))
        }
    }

    /**
     * Coordenadas en grados con cuatro decimales y hemisferio, que es como las ensena
     * cualquier visor y lo unico que se puede hacer sin red (el sabor de F-Droid no la
     * tiene, asi que de geocodificacion inversa nada).
     */
    fun latLong(lat: Double, lon: Double): String {
        val ns = if (lat >= 0) "N" else "S"
        val ew = if (lon >= 0) "E" else "W"
        return String.format("%.4f\u00b0 %s, %.4f\u00b0 %s", abs(lat), ns, abs(lon), ew)
    }
}

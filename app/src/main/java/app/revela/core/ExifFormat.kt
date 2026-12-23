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
 *
 * ## Por que hay seis `String.format` sin `Locale`
 *
 * Lint canta los seis como `DefaultLocale` y estan dentro de los 46 avisos que la compilacion
 * acepta. Leyendolos de corrido parece que el numero sale en el idioma del TELEFONO mientras
 * la interfaz habla otro, que es justo lo que se abrio en #363. No pasa, y lo MEDIDO, misma
 * foto, mismo dialogo de Detalles de la imagen, fue esto:
 *
 * | `persist.sys.locale` | idioma de la app | interfaz | lo que salio |
 * | --- | --- | --- | --- |
 * | `es-ES` | `en` | ingles | `Size: 7.0 MB`, con punto |
 * | `de-DE` | `system` | ingles de reserva | `Size: 7.0 MB`, con punto |
 * | `ar-EG` | `system` | ingles de reserva | `Size: 821 kB`, con digitos latinos |
 *
 * La primera fila es la que cierra el asunto: telefono en espanol y app en ingles dan punto,
 * no coma, porque [LocaleHelper] hace `Locale.setDefault` en `attachBaseContext`, antes de que
 * se componga nada. Y cuando el idioma es "system", que es el de salida, el framework resuelve
 * la configuracion de la app a un idioma del que SI hay recursos, asi que `Locale.getDefault()`
 * nunca es uno que la interfaz no hable.
 *
 * La fila de `ar-EG` tambien avisa de otra cosa: en un JDK de escritorio ese locale escribe
 * `٨٢١`, y en Android escribio `821`. Medir esto fuera del telefono no vale, que es como #363
 * llego a publicar una tabla de siete locales que no describia esta aplicacion.
 *
 * No se les pone el `Locale` explicito a proposito: seria exactamente el mismo que llega solo,
 * asi que se cambiaria codigo para bajar un contador de lint que ya es una linea base conocida.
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
     *
     * Con la interfaz en espanol sale `40,4168° N, 3,7038° W`, con coma de decimales al lado
     * de la coma que separa: hecho a proposito, que es lo que ensena Google Maps en espanol.
     * Poner aqui `Locale.ROOT` para forzar el punto pondria la cifra en un idioma distinto al
     * de la etiqueta que lleva al lado.
     */
    fun latLong(lat: Double, lon: Double): String {
        val ns = if (lat >= 0) "N" else "S"
        val ew = if (lon >= 0) "E" else "W"
        return String.format("%.4f\u00b0 %s, %.4f\u00b0 %s", abs(lat), ns, abs(lon), ew)
    }
}

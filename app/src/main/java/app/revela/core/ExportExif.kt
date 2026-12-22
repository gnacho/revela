package app.revela.core

/**
 * Que metadatos viajan de la foto de origen a la copia exportada (#247).
 *
 * La lista estaba suelta dentro de `ExportProcessor.copyExif`, descrita por un comentario
 * como "metadatos basicos", y lo que de verdad decidia era que Artist y Copyright no
 * llegaban al exportado: quien los pone los pone a proposito, y un editor que los quita
 * en silencio devuelve un fichero que ya no dice quien hizo la foto.
 *
 * Aqui estan los nombres de etiqueta en crudo y no las constantes de `ExifInterface` para
 * poder probar la politica sin Android delante. Que cada nombre sea el mismo que la
 * constante lo comprueba `ExportExifInstrumentedTest`, que si que tiene la clase a mano.
 *
 * Fuera de la lista, a proposito:
 * - **Software**: la copia ya no la escribio el programa de la camara. Se escribe el de la
 *   app ([software]), que es lo que hace cualquier editor; copiar el de origen seria lo
 *   unico de este grupo que estaria directamente mal.
 * - **Orientacion**: el pase de geometria ya horneo el giro en los pixeles, asi que la
 *   salida va siempre en NORMAL. Copiar la del origen giraria la imagen dos veces.
 * - **GPS**: va aparte, todo o nada, porque el sistema entrega las fotos ajenas con la
 *   ubicacion REDACTADA y copiarla etiqueta a etiqueta hacia que la copia afirmara otra
 *   (#246).
 * - El bloque EXIF entero: arrastraria miniaturas y notas del fabricante que ya no
 *   describen los pixeles del fichero.
 */
object ExportExif {

    /** Camara y ajustes de disparo: de donde salio la foto. */
    val CAMERA_TAGS: List<String> = listOf(
        "Make",
        "Model",
        "DateTimeOriginal",
        "DateTime",
        "FNumber",
        "ExposureTime",
        "PhotographicSensitivity",
        "FocalLength",
        // Informativa, y el dialogo de la app no la ensena, pero es del mismo grupo y se
        // pierde igual: la copia deja de saber con que optica se hizo.
        "LensModel"
    )

    /**
     * Lo que escribio una persona: autoria y descripcion. Es el grupo que [#247] venia a
     * arreglar, y el unico cuya perdida tiene coste real.
     */
    val AUTHORSHIP_TAGS: List<String> = listOf(
        "Artist",
        "Copyright",
        "ImageDescription"
    )

    /** Todo lo que se copia tal cual de la foto de origen. */
    val COPIED_TAGS: List<String> = CAMERA_TAGS + AUTHORSHIP_TAGS

    /** Nombre de la etiqueta que dice que programa escribio el fichero. */
    const val SOFTWARE_TAG = "Software"

    /**
     * Lo que va en `Software`: el nombre de la app y su version, al estilo `revela 0.1.11`.
     *
     * Con la version en blanco se queda solo el nombre, sin el espacio colgando: en una
     * compilacion sin `versionName` la etiqueta sigue siendo legible.
     */
    fun software(version: String): String {
        val limpia = version.trim()
        return if (limpia.isEmpty()) "revela" else "revela $limpia"
    }
}

package app.revela.render

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.provider.MediaStore
import android.os.Environment
import androidx.core.net.toUri
import androidx.exifinterface.media.ExifInterface
import app.revela.core.ColorMath
import app.revela.core.Edit
import app.revela.core.EditStack
import app.revela.core.FramePipeline
import app.revela.core.GeometryMath
import app.revela.core.GeometryModel
import app.revela.core.writeImage
import androidx.core.graphics.scale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ExportOptions(
    val png: Boolean = false,
    val quality: Int = 92,          // solo JPEG (60..100)
    // Lado mayor del fichero; 0 = el de la foto. Lo elige el usuario en el dialogo (#160).
    // Antes valia 4096 fijo y nadie podia tocarlo, asi que una foto de 6000 px salia a 3000.
    val maxSide: Int = app.revela.core.ExportSize.DEFAULT
)

object ExportProcessor {

    /**
     * Renderiza a resolucion completa y guarda en MediaStore (Carpeta Imagenes/revela).
     * Geometria (giro + enderezado + recorte) y color comparten la misma matematica que la preview.
     */
    /**
     * Exporta, y si la memoria no da para el tamano pedido, reintenta con la mitad de lado
     * antes de rendirse (#160).
     *
     * El tope de 4096 px que habia antes existia justo para esto: el pase de marco tiene la
     * foto entera en un `IntArray`, asi que 50 MP son 200 MB de un tiron. Pero cobrarselo a
     * TODAS las exportaciones, recortando ademas a la potencia de dos de debajo, era pagar
     * por adelantado un problema que casi nunca llega. Se intenta a tamano real y se baja
     * solo si hace falta de verdad.
     */
    suspend fun export(
        context: Context,
        sourceUri: Uri,
        fullStack: EditStack,
        geometry: GeometryModel,
        options: ExportOptions,
        hidden: Set<String>,
        // Segundas fotos de doble exposicion por uri de capa (#416). La exportacion
        // redecodifica cada una a resolucion de fichero; estas son el respaldo del editor
        // por si alguna ya no se puede abrir.
        overlays: Map<String, BaseImage> = emptyMap(),
        // La MISMA cara que uso la previa, no una que se busque aqui: buscarla otra vez
        // sobre el fichero a tamano completo da un radio un 3% distinto, y el editor y el
        // fichero tienen que contar lo mismo (#172).
        face: app.revela.core.PortraitMath.Face? = null,
        // El fichero no tiene previa usable y se abrio por el revelado: exportar sin capa
        // Develop usa el revelado neutro, como la pantalla (#429).
        previewlessRaw: Boolean = false,
        // Guardar en Imagenes/revela, o solo preparar una copia para compartir que no
        // entra en la galeria (#475). En Snapseed Guardar y Compartir son cosas distintas.
        toGallery: Boolean = true
    ): Result<Uri> {
        var ultimo: Throwable? = null
        repeat(MAX_RENDER_ATTEMPTS) { intento ->
            val r = exportOnce(
                context, sourceUri, fullStack, geometry, options, hidden, overlays, intento, face,
                previewlessRaw, toGallery
            )
            val fallo = r.exceptionOrNull()
            if (fallo is OutOfMemoryError) {
                ultimo = fallo
                android.util.Log.w("revela", "export: sin memoria en el intento $intento, bajo el lado a la mitad")
            } else {
                return r
            }
        }
        return Result.failure(ultimo ?: IllegalStateException("export agotado"))
    }

    private suspend fun exportOnce(
        context: Context,
        sourceUri: Uri,
        fullStack: EditStack,
        geometry: GeometryModel,
        options: ExportOptions,
        /**
         * Capas ocultas. Sin default a proposito: el fichero tiene que ser la foto que se
         * estaba mirando, y quien exporta es quien sabe que hay oculto.
         */
        hidden: Set<String>,
        overlays: Map<String, BaseImage>,
        /** 0 es el tamano pedido; cada incremento parte el lado por dos. */
        intento: Int,
        face: app.revela.core.PortraitMath.Face?,
        previewlessRaw: Boolean,
        toGallery: Boolean
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val stack = app.revela.core.LayerList.visibleStack(fullStack, hidden)
            val t0 = android.os.SystemClock.elapsedRealtime()
            android.util.Log.i("revela", "export: inicio")
            val resolver = context.contentResolver

            // 1. Decodificar fuente acotada
            android.util.Log.i("revela", "export: uri=$sourceUri")
            // Con una capa Develop (o un raw sin previa) la base es el raw revelado, y sin
            // ello, la de siempre, que no cambia (#429).
            val developLayer = stack.edits.firstOrNull { it is Edit.Develop } as? Edit.Develop
            val useDevelop = app.revela.core.DevelopBaseSelector.choose(
                developLayer != null, previewlessRaw
            ) != app.revela.core.DevelopBaseChoice.TODAY

            var exifTransform = app.revela.core.ExifOrientation.transformOf(
                app.revela.core.ExifOrientation.NORMAL
            )
            val src: Bitmap
            if (useDevelop) {
                val info = app.revela.core.DngRaw.inspect(
                    RawPreview.source(resolver, sourceUri) ?: error("no se pudo abrir el raw")
                ) ?: error("no se pudo revelar el raw")
                val devBase = DevelopBase(info) { RawPreview.source(resolver, sourceUri) }
                val desarrollada = devBase.exportBase(
                    developLayer ?: Edit.Develop(), halfRetry = intento > 0
                ) ?: error("no se pudo revelar el raw")
                val srcMax = maxOf(desarrollada.width, desarrollada.height)
                val pedido = if (options.maxSide > 0) options.maxSide else srcMax
                val techo = maxOf(1, pedido shr intento)
                val (destinoW, destinoH) = app.revela.core.ExportSize.fit(
                    desarrollada.width, desarrollada.height, techo
                )
                val bmp = desarrollada.toBitmap()
                src = if (destinoW != desarrollada.width || destinoH != desarrollada.height) {
                    bmp.scale(destinoW, destinoH).also { if (it != bmp) bmp.recycle() }
                } else bmp
                android.util.Log.i(
                    "revela",
                    "export: revelado ${desarrollada.width}x${desarrollada.height} -> ${src.width}x${src.height}"
                )
                // La orientacion del TIFF ya viene horneada en el revelado.
            } else {
                // Un DNG se abre por su previa incrustada (#67), que es lo unico del fichero
                // que `BitmapFactory` sabe decodificar. Se mira ANTES de traerse el fichero a
                // memoria: un DNG pasa de 50 MB y la previa es una fraccion de eso.
                var rawOrientation = 0
                var bytes = RawPreview.open(resolver, sourceUri)?.let {
                    rawOrientation = it.orientation
                    android.util.Log.i("revela", "export: previa de raw ${it.jpeg.size} bytes")
                    it.jpeg
                } ?: resolver.openInputStream(sourceUri)?.use { it.readBytes() }
                    ?: error("no se pudo abrir la imagen de origen")
                android.util.Log.i("revela", "export: bytes leidos=${bytes.size}")
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                    error("no se pudieron leer las dimensiones de la imagen de origen")
                }
                android.util.Log.i("revela", "export: fuente ${bounds.outWidth}x${bounds.outHeight}")
                val srcMax = maxOf(bounds.outWidth, bounds.outHeight)
                // Por ENCIMA del techo, no por debajo: `inSampleSize` solo da potencias de dos
                // y redondear a la de abajo era lo que tiraba los pixeles (#160). Lo que sobre
                // se quita escalando, justo despues de decodificar.
                // "Original" es un techo tambien: el de la propia foto. Asi el reintento por
                // memoria tiene algo que partir por dos.
                val pedido = if (options.maxSide > 0) options.maxSide else srcMax
                val techo = maxOf(1, pedido shr intento)
                val sample = app.revela.core.SampleSize.forAtLeast(srcMax, techo)

                // El EXIF se lee antes de decodificar para poder soltar los bytes del origen
                // en cuanto exista el bitmap.
                // En un raw manda la orientacion del TIFF: la previa extraida a pelo puede no
                // llevar EXIF propio, y entonces saldria tumbada.
                val exif = if (rawOrientation > 0) {
                    rawOrientation
                } else {
                    runCatching {
                        ExifInterface(java.io.ByteArrayInputStream(bytes)).getAttributeInt(
                            ExifInterface.TAG_ORIENTATION, app.revela.core.ExifOrientation.NORMAL
                        )
                    }.getOrDefault(app.revela.core.ExifOrientation.NORMAL)
                }
                exifTransform = app.revela.core.ExifOrientation.transformOf(exif)
                android.util.Log.i(
                    "revela",
                    "export: exif tag=$exif turns=${exifTransform.quarterTurns} mirror=${exifTransform.mirrorX}"
                )

                // Si la memoria no da, se reintenta con la mitad de lado antes de rendirse.
                val decodificada = decodeWithFallback(bytes, sample)
                    ?: error("no se pudo decodificar la imagen de origen")
                android.util.Log.i(
                    "revela",
                    "export: decodificada ${decodificada.width}x${decodificada.height} sample=$sample"
                )
                // Ajuste al techo EXACTO (#160). Si el reintento por memoria ya dejo el bitmap
                // por debajo, aqui no se toca nada: encoger mas seria volver al problema.
                val (destinoW, destinoH) = app.revela.core.ExportSize.fit(
                    decodificada.width, decodificada.height, techo
                )
                src = if (destinoW != decodificada.width || destinoH != decodificada.height) {
                    decodificada.scale(destinoW, destinoH).also {
                        if (it != decodificada) decodificada.recycle()
                        android.util.Log.i("revela", "export: escalada al tope ${destinoW}x$destinoH")
                    }
                } else {
                    decodificada
                }
                bytes = ByteArray(0)   // el origen ya no hace falta: fuera de la cuenta de memoria
            }

            // 2. Geometria: orientacion EXIF + rotacion total + enderezado + recorte.
            //    El EXIF va PRIMERO para que el lienzo coincida con el de la preview.
            val rotation = Matrix().apply {
                if (exifTransform.quarterTurns != 0) postRotate(exifTransform.quarterTurns * 90f)
                if (exifTransform.mirrorX) postScale(-1f, 1f)
                // Los cuartos de vuelta y el enderezado van por separado, con el espejo del
                // usuario EN MEDIO: es el mismo orden que hornea la previa, y es el que hace
                // que el enderezado se mida sobre el lienzo ya volteado igual que alli
                // (#302). Sin espejo las dos rotaciones se suman y da lo mismo que antes.
                postRotate((geometry.quarterTurns % 4) * 90f)
                if (geometry.mirrorX) postScale(-1f, 1f)
                postRotate(geometry.straightenDeg)
            }
            // Lienzo RECTO, con los cuartos de vuelta aplicados y el enderezado todavia no:
            // es el rectangulo que gira, y es lo que hay que pasarle a largestInscribed.
            val turns = ((exifTransform.quarterTurns + geometry.quarterTurns) % 4 + 4) % 4
            val uprightW = if (turns % 2 == 0) src.width else src.height
            val uprightH = if (turns % 2 == 0) src.height else src.width
            val rotated = Bitmap.createBitmap(src, 0, 0, src.width, src.height, rotation, true)
            if (rotated != src) src.recycle()

            // El recorte al rectangulo inscrito del enderezado, el MISMO que hornea la previa
            // (#139, #140): con el lienzo ya girado, que es la caja envolvente y a 15 grados
            // mide un 16% mas, medir sobre ella dejaba las esquinas vacias en negro (#135).
            var current = StraightenBake.trim(rotated, uprightW, uprightH, geometry.straightenDeg)
            if (current != rotated) rotated.recycle()

            // 3. Pases de marco sobre el encuadre girado completo (mismo orden que la preview):
            //    sanar -> color global -> selectivo -> vineta.
            //    Los pases trabajan sobre el IntArray, asi que el bitmap se libera en cuanto
            //    se han copiado los pixeles: en fotos grandes eso son decenas de MB menos.
            val frameW = current.width
            val frameH = current.height
            val framePixels = IntArray(frameW * frameH)
            current.getPixels(framePixels, 0, frameW, 0, 0, frameW, frameH)
            current.recycle()
            // La 2a foto se vuelve a decodificar aqui, al tamano del marco, igual que la
            // foto que se esta editando: la que trae el editor viene acotada a
            // PREVIEW_MAX_SIDE, y mezclarla tal cual metia en el fichero una imagen
            // ampliada desde 1440 px. Medido en un damero, el detalle de 2 px del fichero
            // desaparecia entero y el de 4 px se quedaba en un tercio (#128). Cada capa
            // decodifica la SUYA, y la misma uri se decodifica una sola vez (#416).
            val overlayFrames = HashMap<String, app.revela.core.OverlayFrame>()
            for (expo in stack.edits.filterIsInstance<Edit.DoubleExpo>()) {
                val uri = expo.uri ?: continue
                if (overlayFrames.containsKey(uri)) continue
                val frame = decodeOverlay(resolver, uri, maxOf(frameW, frameH))
                    // Si la 2a foto ya no se puede abrir, mejor la que tenga cargada el
                    // editor que perder la capa en silencio.
                    ?: overlays[uri]?.let { app.revela.core.OverlayFrame(it.pixels, it.width, it.height) }
                if (frame != null) overlayFrames[uri] = frame
            }
            // El lienzo ya viene con los cuartos de vuelta y el enderezado horneados, igual
            // que en la previa, asi que la ventana es solo el recorte (#137).
            val (gFrame, gW, gH) = FramePipeline.apply(
                framePixels, frameW, frameH, stack, overlays = overlayFrames,
                window = app.revela.core.FrameWindow.of(geometry, frameW, frameH), face = face,
                // Solo los cuartos de vuelta de la GEOMETRIA, no los del EXIF: la cara se
                // midio sobre el base del editor, que ya venia con la orientacion EXIF
                // aplicada, asi que contarla otra vez aqui la mandaria al lado contrario
                // justo en las fotos de movil, que son las que traen EXIF (#176).
                //
                // El enderezado no tiene version del EXIF: es el de la geometria y ya esta
                // horneado aqui tambien, recorte al rectangulo inscrito incluido (#179).
                quarterTurns = geometry.quarterTurns,
                mirror = geometry.mirrorX,
                straightenDeg = geometry.straightenDeg,
                geometry = geometry,
                overlayPainter = TextCompositor.painter
            )
            // El lienzo sale del propio pase: Expand lo agranda en su sitio de la pila
            // (#275), asi que el que entra y el que sale no tienen por que medir lo mismo.
            current = mutableBitmap(gFrame, gW, gH)
            TextCompositor.apply(
                current, stack.edits,
                app.revela.core.FrameWindow.of(geometry, gW, gH)
            )

            // El MISMO rectangulo que han usado la vineta, el marco y el texto: si se
            // calculase aparte, bastaria un redondeo distinto para que el borde del marco
            // quedase medio pixel fuera del recorte.
            val win = app.revela.core.FrameWindow.of(geometry, current.width, current.height)

            val cropped = Bitmap.createBitmap(current, win.left, win.top, win.width, win.height)
            if (cropped != current) current.recycle()

            // 4. Guardar: fichero temporal -> EXIF -> MediaStore

            // 4. Guardar: fichero temporal -> EXIF -> MediaStore
            android.util.Log.i(
                "revela",
                "export: salida ${cropped.width}x${cropped.height} png=${options.png}"
            )
            val mime = if (options.png) "image/png" else "image/jpeg"
            val ext = if (options.png) "png" else "jpg"
            val stamp = System.currentTimeMillis()
            val temp = java.io.File(context.cacheDir, "revela_export_$stamp.$ext")
            // Un editor de fotos no produce un pixel transparente: nada del pipeline baja
            // el alfa de 255. El bitmap es ARGB_8888 de todas formas, asi que el PNG
            // salia con un plano de alfa entero a 255 que costaba ~12% del fichero en
            // contenido fotografico y un 34% en imagenes planas (#229). Marcarlo opaco
            // hace que Skia elija el tipo de color sin alfa al codificar. El bitmap es de
            // usar y tirar - se recicla tres lineas mas abajo - asi que el aviso no viaja
            // a ningun sitio.
            if (options.png) cropped.setHasAlpha(false)
            temp.writeImage { fos ->
                if (options.png) {
                    cropped.compress(Bitmap.CompressFormat.PNG, 100, fos)
                } else {
                    cropped.compress(Bitmap.CompressFormat.JPEG, options.quality.coerceIn(60, 100), fos)
                }
            }
            cropped.recycle()

            copyExif(resolver, sourceUri, temp)

            val displayName = "revela_$stamp.$ext"
            if (!toGallery) return@runCatching shareCopy(context, temp, displayName)
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Images.Media.MIME_TYPE, mime)
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/revela")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val target = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("MediaStore rechazo la insercion")
            android.util.Log.i(
                "revela",
                "perf export=${android.os.SystemClock.elapsedRealtime() - t0}ms total"
            )
            android.util.Log.i("revela", "export: insert ok -> $target")
            try {
                resolver.openOutputStream(target)?.use { os ->
                    temp.inputStream().use { it.copyTo(os) }
                } ?: error("no se pudo escribir en MediaStore")
            } catch (e: Exception) {
                resolver.delete(target, null, null)
                throw e
            } finally {
                temp.delete()
            }
            val done = ContentValues().apply {
                put(MediaStore.Images.Media.IS_PENDING, 0)
            }
            resolver.update(target, done, null, null)
            target
        }
    }

    /**
     * Deja [temp] en `cache/shared` y devuelve su uri del FileProvider, para compartir sin
     * pasar por la galeria (#475). Antes de dejarla se borran las copias de comparticiones
     * anteriores: el destino ya ha tenido tiempo de leerlas y la cache no tiene que crecer.
     */
    private fun shareCopy(context: Context, temp: java.io.File, displayName: String): Uri {
        val dir = java.io.File(context.cacheDir, "shared").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val out = java.io.File(dir, displayName)
        if (!temp.renameTo(out)) {
            temp.copyTo(out, overwrite = true)
            temp.delete()
        }
        return androidx.core.content.FileProvider.getUriForFile(
            context, context.packageName + ".share", out
        )
    }

    /**
     * La 2a foto de la doble exposicion, decodificada al tamano con el que se va a mezclar.
     *
     * [maxSide] es el lado mayor del marco: la misma resolucion que la foto en la que se
     * mezcla, que es lo que hace falta para que el fichero conserve su detalle. Devuelve
     * null si no hay URI (sesiones viejas) o si la foto ya no se puede abrir, y entonces
     * decide quien llama.
     */
    private fun decodeOverlay(
        resolver: ContentResolver,
        uri: String?,
        maxSide: Int
    ): app.revela.core.OverlayFrame? {
        if (uri.isNullOrBlank()) return null
        val bytes = runCatching {
            resolver.openInputStream(uri.toUri())?.use { it.readBytes() }
        }.getOrNull() ?: run {
            android.util.Log.w("revela", "export: la 2a foto no se pudo abrir")
            return null
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            android.util.Log.w("revela", "export: la 2a foto no es una imagen decodificable")
            return null
        }
        val sample = app.revela.core.SampleSize.forMaxSide(
            maxOf(bounds.outWidth, bounds.outHeight), maxSide
        )
        val bmp = decodeWithFallback(bytes, sample) ?: return null
        val px = IntArray(bmp.width * bmp.height)
        bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        android.util.Log.i("revela", "export: 2a foto ${bmp.width}x${bmp.height} sample=$sample")
        val frame = app.revela.core.OverlayFrame(px, bmp.width, bmp.height)
        bmp.recycle()
        return frame
    }

    /**
     * Decodifica con [sample] y, si el dispositivo se queda sin memoria, vuelve a intentarlo
     * duplicando el submuestreo. Mejor una exportacion algo menor que ninguna.
     */
    private fun decodeWithFallback(bytes: ByteArray, sample: Int): Bitmap? {
        var current = sample
        var lastError: Throwable? = null
        repeat(MAX_DECODE_ATTEMPTS) {
            try {
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = current
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                if (bmp != null) return bmp
            } catch (e: OutOfMemoryError) {
                lastError = e
                android.util.Log.w("revela", "export: sin memoria con sample=$current, reintento")
            }
            current *= 2
        }
        lastError?.let { android.util.Log.e("revela", "export: decode agotado (${it.message})") }
        return null
    }

    private const val MAX_DECODE_ATTEMPTS = 4

    /** Intentos de render completo: el tamano pedido y dos reducciones a la mitad. */
    private const val MAX_RENDER_ATTEMPTS = 3

    /**
     * Copia metadatos de la fuente. Que etiquetas y por que, en [app.revela.core.ExportExif];
     * aqui solo se leen y se escriben.
     *
     * La orientacion de la salida es siempre NORMAL porque el pase de geometria ya horneo
     * la orientacion EXIF del origen en los pixeles; copiar la etiqueta original giraria
     * la imagen dos veces.
     */
    private fun copyExif(resolver: android.content.ContentResolver, source: Uri, targetFile: java.io.File) {
        runCatching {
            val src = resolver.openInputStream(source)?.use { ExifInterface(it) } ?: return
            val dst = ExifInterface(targetFile.absolutePath)
            for (tag in app.revela.core.ExportExif.COPIED_TAGS) {
                val value = src.getAttribute(tag)
                if (value != null) dst.setAttribute(tag, value)
            }
            copyLocation(src, dst)
            // Quien escribio ESTE fichero es la app, no la camara (#247).
            dst.setAttribute(
                app.revela.core.ExportExif.SOFTWARE_TAG,
                app.revela.core.ExportExif.software(app.revela.BuildConfig.VERSION_NAME)
            )
            dst.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
            dst.saveAttributes()
        }
    }

    /**
     * Copia la ubicacion solo si se puede leer entera (#246).
     *
     * El bloque GPS va junto o no va. Copiando etiqueta a etiqueta, una foto de otra app
     * salia con 0 0' 0" y las letras de referencia vacias: el sistema entrega las fotos
     * ajenas con la ubicacion REDACTADA cuando la app no pide ACCESS_MEDIA_LOCATION, y
     * redactada no es ausente, son las cuatro etiquetas puestas a cero. Copiarlas tal cual
     * hacia que la copia afirmara haberse tomado en el golfo de Guinea.
     *
     * [ExifInterface.getLatLong] es justo la comprobacion que hace falta: devuelve null si
     * los grados o las letras no forman una ubicacion. Si no la hay, no se escribe nada;
     * perder la ubicacion es lo que ya pasaba, afirmar otra no.
     */
    private fun copyLocation(src: ExifInterface, dst: ExifInterface) {
        if (src.latLong == null) return
        val tags = arrayOf(
            ExifInterface.TAG_GPS_LATITUDE,
            ExifInterface.TAG_GPS_LATITUDE_REF,
            ExifInterface.TAG_GPS_LONGITUDE,
            ExifInterface.TAG_GPS_LONGITUDE_REF
        )
        // Se leen las cuatro antes de escribir ninguna: media ubicacion tambien miente.
        val values = tags.map { src.getAttribute(it) ?: return }
        tags.forEachIndexed { i, tag -> dst.setAttribute(tag, values[i]) }
    }
}

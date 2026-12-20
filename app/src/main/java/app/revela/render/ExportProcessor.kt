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
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ExportOptions(
    val png: Boolean = false,
    val quality: Int = 92,          // solo JPEG (60..100)
    val maxSide: Int = 4096         // acota memoria; 0 = sin limite
)

object ExportProcessor {

    /**
     * Renderiza a resolucion completa y guarda en MediaStore (Carpeta Imagenes/revela).
     * Geometria (giro + enderezado + recorte) y color comparten la misma matematica que la preview.
     */
    suspend fun export(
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
        overlay: BaseImage? = null
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val stack = app.revela.core.LayerList.visibleStack(fullStack, hidden)
            val t0 = android.os.SystemClock.elapsedRealtime()
            android.util.Log.i("revela", "export: inicio")
            val resolver = context.contentResolver

            // 1. Decodificar fuente acotada
            android.util.Log.i("revela", "export: uri=$sourceUri")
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
            val sample = app.revela.core.SampleSize.forMaxSide(srcMax, options.maxSide)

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
            val exifTransform = app.revela.core.ExifOrientation.transformOf(exif)
            android.util.Log.i(
                "revela",
                "export: exif tag=$exif turns=${exifTransform.quarterTurns} mirror=${exifTransform.mirrorX}"
            )

            // Si la memoria no da, se reintenta con la mitad de lado antes de rendirse.
            val src = decodeWithFallback(bytes, sample)
                ?: error("no se pudo decodificar la imagen de origen")
            android.util.Log.i("revela", "export: decodificada ${src.width}x${src.height} sample=$sample")
            bytes = ByteArray(0)   // el origen ya no hace falta: fuera de la cuenta de memoria

            // 2. Geometria: orientacion EXIF + rotacion total + enderezado + recorte.
            //    El EXIF va PRIMERO para que el lienzo coincida con el de la preview.
            val rotation = Matrix().apply {
                if (exifTransform.quarterTurns != 0) postRotate(exifTransform.quarterTurns * 90f)
                if (exifTransform.mirrorX) postScale(-1f, 1f)
                postRotate(geometry.totalRotationDeg)
            }
            // Lienzo RECTO, con los cuartos de vuelta aplicados y el enderezado todavia no:
            // es el rectangulo que gira, y es lo que hay que pasarle a largestInscribed.
            val turns = ((exifTransform.quarterTurns + geometry.quarterTurns) % 4 + 4) % 4
            val uprightW = if (turns % 2 == 0) src.width else src.height
            val uprightH = if (turns % 2 == 0) src.height else src.width
            val rotated = Bitmap.createBitmap(src, 0, 0, src.width, src.height, rotation, true)
            if (rotated != src) src.recycle()

            var current = rotated
            if (geometry.straightenDeg != 0f) {
                val rad = Math.toRadians(geometry.straightenDeg.toDouble()).toFloat()
                // Con el lienzo YA girado (que es la caja envolvente, un 16% mas grande a
                // 15 grados) el recorte salia igual de generoso y el fichero conservaba las
                // esquinas vacias del giro, en negro. Tampoco era ya 4:3 (#135).
                val (iw, ih) = GeometryMath.largestInscribed(
                    uprightW.toFloat(), uprightH.toFloat(), rad,
                    uprightW.toFloat() / uprightH.toFloat()
                )
                val left = ((rotated.width - iw) / 2f).roundToInt()
                val top = ((rotated.height - ih) / 2f).roundToInt()
                val trimmed = Bitmap.createBitmap(
                    rotated, left, top, iw.roundToInt().coerceAtMost(rotated.width - left),
                    ih.roundToInt().coerceAtMost(rotated.height - top)
                )
                if (trimmed != rotated) rotated.recycle()
                current = trimmed
            }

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
            // desaparecia entero y el de 4 px se quedaba en un tercio (#128).
            val expo = stack.edits.filterIsInstance<Edit.DoubleExpo>().firstOrNull()
            val overlayFrame = if (expo != null) {
                decodeOverlay(resolver, expo.uri, maxOf(frameW, frameH))
                    // Si la 2a foto ya no se puede abrir, mejor la que tenga cargada el
                    // editor que perder la capa en silencio.
                    ?: overlay?.let { app.revela.core.OverlayFrame(it.pixels, it.width, it.height) }
            } else null
            // El lienzo ya viene recortado al rectangulo inscrito del enderezado, asi que
            // aqui la ventana es solo el recorte (#137).
            FramePipeline.apply(
                framePixels, frameW, frameH, stack, overlay = overlayFrame,
                window = app.revela.core.FrameWindow.of(
                    geometry, frameW, frameH, straightenTrimmed = true
                )
            )
            // Pase geometrico (Expand/Perspective/HeadPose) sobre el frame compuesto;
            // puede cambiar el tamano del lienzo
            val (gFrame, gW, gH) = app.revela.core.GeometryPass.apply(framePixels, frameW, frameH, stack.edits)
            current = mutableBitmap(gFrame, gW, gH)
            TextCompositor.apply(
                current, stack.edits,
                app.revela.core.FrameWindow.of(geometry, gW, gH, straightenTrimmed = true)
            )

            // El MISMO rectangulo que han usado la vineta, el marco y el texto: si se
            // calculase aparte, bastaria un redondeo distinto para que el borde del marco
            // quedase medio pixel fuera del recorte.
            val win = app.revela.core.FrameWindow.of(
                geometry, current.width, current.height, straightenTrimmed = true
            )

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
            temp.outputStream().use { fos ->
                if (options.png) {
                    cropped.compress(Bitmap.CompressFormat.PNG, 100, fos)
                } else {
                    cropped.compress(Bitmap.CompressFormat.JPEG, options.quality.coerceIn(60, 100), fos)
                }
            }
            cropped.recycle()

            copyExif(resolver, sourceUri, temp)

            val displayName = "revela_$stamp.$ext"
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
            resolver.openOutputStream(target)?.use { os ->
                temp.inputStream().use { it.copyTo(os) }
            } ?: error("no se pudo escribir en MediaStore")
            temp.delete()
            val done = ContentValues().apply {
                put(MediaStore.Images.Media.IS_PENDING, 0)
            }
            resolver.update(target, done, null, null)
            target
        }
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

    /**
     * Copia metadatos basicos de la fuente. La orientacion de la salida es siempre NORMAL
     * porque el pase de geometria ya horneo la orientacion EXIF del origen en los pixeles;
     * copiar la etiqueta original giraria la imagen dos veces.
     */
    private fun copyExif(resolver: android.content.ContentResolver, source: Uri, targetFile: java.io.File) {
        runCatching {
            val src = resolver.openInputStream(source)?.use { ExifInterface(it) } ?: return
            val dst = ExifInterface(targetFile.absolutePath)
            for (tag in arrayOf(
                ExifInterface.TAG_MAKE,
                ExifInterface.TAG_MODEL,
                ExifInterface.TAG_DATETIME_ORIGINAL,
                ExifInterface.TAG_DATETIME,
                ExifInterface.TAG_F_NUMBER,
                ExifInterface.TAG_EXPOSURE_TIME,
                ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
                ExifInterface.TAG_FOCAL_LENGTH,
                ExifInterface.TAG_GPS_LATITUDE,
                ExifInterface.TAG_GPS_LATITUDE_REF,
                ExifInterface.TAG_GPS_LONGITUDE,
                ExifInterface.TAG_GPS_LONGITUDE_REF
            )) {
                val value = src.getAttribute(tag)
                if (value != null) dst.setAttribute(tag, value)
            }
            dst.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
            dst.saveAttributes()
        }
    }
}

package app.revela.render

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import app.revela.core.Edit
import app.revela.core.EditStack
import app.revela.core.FrameMath
import app.revela.core.FramePipeline
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Imagen base de preview: pixeles ARGB originales (sin ajustes) + dimensiones. */
class BaseImage(val pixels: IntArray, val width: Int, val height: Int) {
    fun toBitmap(): Bitmap =
        Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)

    fun clonePixels(): IntArray = pixels.copyOf()
}

object PreviewRender {
    const val PREVIEW_MAX_SIDE = 1440

    /**
     * Decodifica la imagen a tamano de preview (lado mayor acotado).
     *
     * El [maxSide] se puede bajar para lo que no se mira a tamano completo: la segunda foto
     * de una miniatura del carrusel se mezcla sobre 220 px, y a 1440 serian 42 veces mas
     * pixeles de los que caben (#198). El default deja la previa del editor como estaba.
     */
    suspend fun decode(
        resolver: ContentResolver,
        uri: Uri,
        maxSide: Int = PREVIEW_MAX_SIDE
    ): BaseImage? = withContext(Dispatchers.IO) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val boundsStream = try {
            resolver.openInputStream(uri)
        } catch (e: Exception) {
            android.util.Log.e("revela", "decode: uri no abrible (${e.javaClass.simpleName}: ${e.message})")
            return@withContext null
        }
        if (boundsStream == null) {
            android.util.Log.e("revela", "decode: openInputStream null (bounds)")
            return@withContext null
        }
        boundsStream.use { BitmapFactory.decodeStream(it, null, bounds) }
        // Un DNG no lo decodifica nadie aqui: lo que se abre es su previa incrustada.
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return@withContext decodeRaw(resolver, uri, maxSide)
        }
        android.util.Log.i(
            "revela",
            "decode bounds=${bounds.outWidth}x${bounds.outHeight} mime=${bounds.outMimeType}"
        )
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

        val maxOfBoth = maxOf(bounds.outWidth, bounds.outHeight)
        val sample = app.revela.core.SampleSize.forMaxSide(maxOfBoth, maxSide)

        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decodeStream = try {
            resolver.openInputStream(uri)
        } catch (e: Exception) {
            android.util.Log.e("revela", "decode: uri no abrible 2a lectura (${e.javaClass.simpleName}: ${e.message})")
            return@withContext null
        }
        if (decodeStream == null) {
            android.util.Log.e("revela", "decode: openInputStream null (decode)")
            return@withContext null
        }
        val bmp = decodeStream.use { BitmapFactory.decodeStream(it, null, opts) }
        if (bmp == null) {
            android.util.Log.e("revela", "decode: bitmap null")
            return@withContext null
        }
        val pixels = IntArray(bmp.width * bmp.height)
        bmp.getPixels(pixels, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        val w = bmp.width
        val h = bmp.height
        bmp.recycle()

        // La orientacion EXIF se endereza aqui: a partir de este punto el resto de la
        // app (recorte, vineta, perspectiva, texto) trabaja sobre el lienzo ya correcto.
        val transform = readExifTransform(resolver, uri)
        if (transform.isIdentity) return@withContext BaseImage(pixels, w, h)
        val (ox, ow, oh) = app.revela.core.ExifOrientation.apply(pixels, w, h, transform)
        android.util.Log.i(
            "revela",
            "decode exif turns=${transform.quarterTurns} mirror=${transform.mirrorX} -> ${ow}x$oh"
        )
        BaseImage(ox, ow, oh)
    }

    /**
     * Abre un DNG por su previa (#67).
     *
     * La orientacion viene de la etiqueta del TIFF, no de un EXIF que la previa puede no
     * llevar: una previa extraida a pelo sale tumbada si se ignora.
     */
    private fun decodeRaw(resolver: ContentResolver, uri: Uri, maxSide: Int = PREVIEW_MAX_SIDE): BaseImage? {
        val found = RawPreview.open(resolver, uri) ?: run {
            android.util.Log.w("revela", "decode: ni imagen conocida ni previa de raw")
            return null
        }
        // Una previa minuscula (lado menor que 1/4 del recorte por defecto) cuenta como no
        // haber previa: el fichero se abre por el revelado neutro, no por un sello. Solo
        // cuando el raw es revelable, que es lo que da el recorte por defecto.
        val info = rawInfo(resolver, uri)
        if (info != null) {
            val cropLong = maxOf(info.cropWidth, info.cropHeight)
            if (maxOf(found.width, found.height) < cropLong / 4) {
                android.util.Log.i("revela", "decode: previa minuscula, se trata como sin previa")
                return null
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(found.jpeg, 0, found.jpeg.size, bounds)
        if (bounds.outWidth <= 0) return null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = app.revela.core.SampleSize.forMaxSide(
                maxOf(bounds.outWidth, bounds.outHeight), maxSide
            )
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bmp = BitmapFactory.decodeByteArray(found.jpeg, 0, found.jpeg.size, opts)
            ?: return null
        val pixels = IntArray(bmp.width * bmp.height)
        bmp.getPixels(pixels, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        val w = bmp.width
        val h = bmp.height
        bmp.recycle()
        android.util.Log.i("revela", "decode raw previa ${w}x$h orientacion=${found.orientation}")
        val transform = app.revela.core.ExifOrientation.transformOf(found.orientation)
        if (transform.isIdentity) return BaseImage(pixels, w, h)
        val (ox, ow, oh) = app.revela.core.ExifOrientation.apply(pixels, w, h, transform)
        return BaseImage(ox, ow, oh)
    }

    /**
     * Que decirle al usuario cuando no se ha podido abrir.
     *
     * Un DNG sin previa usable no es lo mismo que un fichero roto, y merece que se diga
     * en vez de soltar el error generico de siempre.
     */
    /**
     * True cuando la foto no se abre porque la app ya no la alcanza: o el permiso de lectura
     * ya no esta, o el fichero se ha ido. Se distingue de "no se decodifica" (un RAW sin previa,
     * un JPEG roto) porque en ese caso senalar otra foto no arregla nada.
     *
     * Android no deja exportar los permisos de una URI, asi que esto es exactamente lo que pasa
     * con las sesiones restauradas de una copia, o despues de un cambio de applicationId.
     */
    fun isUnreachable(resolver: ContentResolver, uri: Uri): Boolean = try {
        resolver.openInputStream(uri).use { it == null }
    } catch (e: SecurityException) {
        android.util.Log.w("revela", "sin acceso a $uri (${e.javaClass.simpleName})")
        true
    } catch (e: java.io.FileNotFoundException) {
        android.util.Log.w("revela", "ya no esta $uri (${e.javaClass.simpleName})")
        true
    } catch (e: Exception) {
        android.util.Log.w("revela", "no se puede comprobar $uri (${e.javaClass.simpleName})")
        false
    }

    fun cannotOpenMessage(resolver: ContentResolver, uri: Uri): Int =
        if (RawPreview.isRaw(resolver, uri)) {
            app.revela.R.string.raw_no_preview
        } else {
            app.revela.R.string.cannot_open_photo
        }

    /**
     * El [DngRaw.Info] del fichero si es un DNG revelable, o null.
     *
     * Es lo que decide si un raw tiene herramienta Revelar y si se abre por el revelado
     * cuando no trae previa usable. Nunca lanza.
     */
    internal fun rawInfo(resolver: ContentResolver, uri: Uri): app.revela.core.DngRaw.Info? {
        RawPreview.source(resolver, uri)?.use { src ->
            return app.revela.core.DngRaw.inspect(src)
        }
        return null
    }

    /** Lee la etiqueta EXIF Orientation del origen; identidad si no se puede leer. */
    fun readExifTransform(resolver: ContentResolver, uri: Uri): app.revela.core.ExifTransform {
        val tag = runCatching {
            resolver.openInputStream(uri)?.use {
                androidx.exifinterface.media.ExifInterface(it).getAttributeInt(
                    androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION,
                    app.revela.core.ExifOrientation.NORMAL
                )
            }
        }.getOrNull() ?: app.revela.core.ExifOrientation.NORMAL
        return app.revela.core.ExifOrientation.transformOf(tag)
    }

    /** Renderiza el marco con TODA la pila (sanar->color->selectivo->vineta) o la original. */
    suspend fun render(
        base: BaseImage,
        stack: EditStack,
        quarterTurns: Int,
        identity: Boolean,
        // SIN valor por defecto a proposito: quien renderiza tiene que decir con que
        // encuadre, porque de eso dependen el enderezado horneado, la vineta, el marco y el
        // texto (#137, #140). El recorte NO se hornea: la ventana es lo que dice que trozo
        // del lienzo va a sobrevivir.
        geometry: app.revela.core.GeometryModel,
        // Segundas fotos de doble exposicion por uri de capa (#416). Cada capa mezcla la
        // suya, asi que llegan todas, no una sola para la pila.
        overlays: Map<String, BaseImage> = emptyMap(),
        // La cara de ESTA foto, para las capas de Retrato que traiga un look (#172). La
        // busca el editor una sola vez y la pasa; null deja el ovalo de fabrica.
        face: app.revela.core.PortraitMath.Face? = null
    ): Bitmap = withContext(Dispatchers.Default) {
        if (identity) return@withContext base.toBitmap()
        val t0 = android.os.SystemClock.elapsedRealtime()
        val (upright, upW, upH) = FrameMath.rotateQuarter(
            base.pixels, base.width, base.height, quarterTurns
        )
        // El espejo, DESPUES del giro y ANTES del enderezado, que es el orden que fija
        // GeometryModel.mirrorX y el que ya usaba ExifOrientation para la orientacion del
        // fichero. Aqui, no en el Composable: si se dejara al `scaleX` de la vista, los pases
        // con forma o centro propios (vineta, marco, texto, mascaras) correrian sobre un
        // lienzo distinto del que acaba en el fichero, que es justo lo que #139 arreglo para
        // el enderezado (#302).
        if (geometry.mirrorX) FrameMath.mirrorHorizontalInPlace(upright, upW, upH)
        // El enderezado se hornea AQUI, antes de los pases, igual que en la exportacion
        // (#139, #140). Antes la previa no lo horneaba y dejaba el giro al `rotationZ` del
        // Composable, asi que los pases con forma o centro propios (marco, texto, mascaras,
        // vineta) corrian sobre un lienzo distinto del que acaba en el fichero.
        val (frame, fw, fh) = if (geometry.straightenDeg == 0f) {
            Triple(upright, upW, upH)
        } else {
            val up = mutableBitmap(upright, upW, upH)
            val baked = StraightenBake.apply(up, geometry.straightenDeg)
            if (baked != up) up.recycle()
            val px = IntArray(baked.width * baked.height)
            baked.getPixels(px, 0, baked.width, 0, 0, baked.width, baked.height)
            val t = Triple(px, baked.width, baked.height)
            baked.recycle()
            t
        }
        val overlayFrames = if (stack.edits.any { it is Edit.DoubleExpo }) {
            overlays.mapValues { (_, img) -> app.revela.core.OverlayFrame(img.pixels, img.width, img.height) }
        } else emptyMap()
        // El pase devuelve el lienzo porque Expand lo puede agrandar a mitad de la pila
        // (#275); sin Expand sale el mismo que entro.
        val (gFrame, gW, gH) = FramePipeline.apply(
            frame, fw, fh, stack, stack.edits, overlays = overlayFrames,
            window = app.revela.core.FrameWindow.of(geometry, fw, fh), face = face,
            // El giro ya esta horneado unas lineas mas arriba y las caras hablan del lienzo
            // de antes, asi que el pase necesita saber cuanto se ha girado (#176) y cuanto se
            // ha enderezado (#179), en ese mismo orden, que es el que se hornea aqui.
            quarterTurns = quarterTurns, mirror = geometry.mirrorX,
            straightenDeg = geometry.straightenDeg,
            geometry = geometry,
            overlayPainter = TextCompositor.painter
        )
        val bmp = mutableBitmap(gFrame, gW, gH)
        // Expand puede haber cambiado el lienzo, asi que la ventana se vuelve a medir sobre
        // el que de verdad llega al marco y al texto.
        TextCompositor.apply(
            bmp, stack.edits,
            app.revela.core.FrameWindow.of(geometry, gW, gH)
        )
        android.util.Log.i(
            "revela",
            "perf render=${android.os.SystemClock.elapsedRealtime() - t0}ms ${fw}x$fh"
        )
        bmp
    }
}

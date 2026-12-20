package app.revela.render

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import app.revela.core.QrScan
import app.revela.core.SampleSize

/**
 * El texto del QR que haya en una imagen del telefono (#170).
 *
 * La imagen la elige el usuario con el selector de fotos del sistema, que no pide ningun
 * permiso: la app sigue sin declarar ninguno, y eso cubre el caso que mas se da, que es un
 * codigo que llego por mensaje o una captura de la pantalla del otro. Lo que no cubre es el
 * movil levantado delante de ti, y para eso hara falta la camara y su permiso, que es una
 * decision aparte.
 */
object QrFromUri {

    /**
     * Lado mayor al que se decodifica la imagen antes de buscar el codigo.
     *
     * Un QR en una captura de 1080x2400 ocupa unos 700 px de lado, y a la mitad sigue
     * teniendo de sobra. El tope esta para no meter 24 millones de pixeles en memoria por
     * si alguien elige una foto de la camara en vez de una captura.
     */
    const val MAX_SIDE = 2400

    /** El texto del codigo, o null si la imagen no se puede abrir o no lleva ninguno. */
    fun read(context: Context, uri: Uri): String? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val mayor = maxOf(bounds.outWidth, bounds.outHeight)
        if (mayor <= 0) return@runCatching null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = SampleSize.forMaxSide(mayor, MAX_SIDE)
        }
        val bmp = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: return@runCatching null
        try {
            val px = IntArray(bmp.width * bmp.height)
            bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
            QrScan.decode(px, bmp.width, bmp.height)
        } finally {
            bmp.recycle()
        }
    }.getOrNull()
}

package app.revela.render

import android.graphics.Bitmap

/**
 * Crea un bitmap MUTABLE con los pixeles dados.
 *
 * `Bitmap.createBitmap(IntArray, ...)` devuelve uno inmutable, y sobre un bitmap
 * inmutable no se puede abrir un Canvas: el constructor lanza IllegalStateException.
 * Como el texto y el marco son las dos unicas herramientas que dibujan con Canvas,
 * eran tambien las dos unicas que tiraban la aplicacion (#51).
 *
 * Reservar y volcar con setPixels cuesta lo mismo que la otra forma: en los dos casos
 * se copia el array entero al bitmap.
 */
fun mutableBitmap(pixels: IntArray, w: Int, h: Int): Bitmap {
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    bmp.setPixels(pixels, 0, w, 0, 0, w, h)
    return bmp
}

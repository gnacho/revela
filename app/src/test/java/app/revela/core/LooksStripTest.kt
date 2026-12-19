package app.revela.core

import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * La franja de Estilos tiene alto fijo y recorta lo que sobra por abajo, que son los
 * nombres. Cuando dejo de caber nadie avisa: se ve media letra (#83). Esta cuenta es
 * el aviso.
 */
class LooksStripTest {

    @Test
    fun `el contenido de la franja cabe en la banda`() {
        assertTrue(
            LooksStrip.fits(),
            "pide ${LooksStrip.contentHeightDp()}dp y la banda son ${LooksStrip.BAND_DP}dp"
        )
    }

    @Test
    fun `queda holgura para una fuente mas grande que la de casa`() {
        // El nombre se mide con la fuente del sistema, que el usuario puede agrandar.
        // Con un 40 por ciento mas de linea tiene que seguir cabiendo.
        assertTrue(
            LooksStrip.fits(LooksStrip.LABEL_LINE_DP * 1.4f),
            "con la fuente agrandada pide ${LooksStrip.contentHeightDp(LooksStrip.LABEL_LINE_DP * 1.4f)}dp"
        )
    }

    @Test
    fun `la cuenta detecta un contenido que no cabe`() {
        // MUTACION: si fits devolviera siempre true no servia de nada. Un nombre de dos
        // lineas no cabe, y la cuenta tiene que decirlo.
        assertTrue(!LooksStrip.fits(LooksStrip.LABEL_LINE_DP * 3f))
    }

    @Test
    fun `la miniatura es lo que mas ocupa de la franja`() {
        // Fija de donde sale el alto: si alguien agranda la miniatura, la franja deja
        // de cuadrar y este test lo cuenta antes que la pantalla.
        val resto = LooksStrip.contentHeightDp() - LooksStrip.THUMB_DP
        assertTrue(resto < LooksStrip.THUMB_DP, "resto=$resto thumb=${LooksStrip.THUMB_DP}")
    }
}

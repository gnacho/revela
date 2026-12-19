package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals

class IncomingImageTest {

    @Test
    fun `editar una imagen llega por data`() {
        assertEquals(
            ImageSource.DATA,
            IncomingImage.sourceOf(IncomingImage.ACTION_EDIT, "image/jpeg")
        )
        assertEquals(
            ImageSource.DATA,
            IncomingImage.sourceOf(IncomingImage.ACTION_VIEW, "image/png")
        )
        assertEquals(
            ImageSource.DATA,
            IncomingImage.sourceOf(IncomingImage.ACTION_ATTACH_DATA, "image/webp")
        )
    }

    @Test
    fun `compartir una imagen llega por el extra stream`() {
        assertEquals(
            ImageSource.STREAM,
            IncomingImage.sourceOf(IncomingImage.ACTION_SEND, "image/jpeg")
        )
    }

    @Test
    fun `un gestor de archivos sin tipo sigue valiendo para editar`() {
        assertEquals(ImageSource.DATA, IncomingImage.sourceOf(IncomingImage.ACTION_EDIT, null))
    }

    @Test
    fun `compartir sin tipo no se acepta`() {
        assertEquals(ImageSource.NONE, IncomingImage.sourceOf(IncomingImage.ACTION_SEND, null))
    }

    @Test
    fun `se rechaza lo que no sea una imagen`() {
        assertEquals(ImageSource.NONE, IncomingImage.sourceOf(IncomingImage.ACTION_SEND, "text/plain"))
        assertEquals(ImageSource.NONE, IncomingImage.sourceOf(IncomingImage.ACTION_EDIT, "video/mp4"))
        assertEquals(ImageSource.NONE, IncomingImage.sourceOf(IncomingImage.ACTION_VIEW, "application/pdf"))
    }

    @Test
    fun `el arranque normal no trae imagen`() {
        assertEquals(ImageSource.NONE, IncomingImage.sourceOf("android.intent.action.MAIN", null))
        assertEquals(ImageSource.NONE, IncomingImage.sourceOf(null, "image/jpeg"))
    }
}

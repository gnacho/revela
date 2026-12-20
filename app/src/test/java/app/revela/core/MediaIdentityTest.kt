package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MediaIdentityTest {

    @Test
    fun aMediaStoreUriCarriesItsId() {
        assertEquals(143L, MediaIdentity.mediaStoreId("content://media/external/images/media/143"))
    }

    @Test
    fun thePickerCarriesTheSameId() {
        assertEquals(
            143L,
            MediaIdentity.mediaStoreId(
                "content://media/picker/0/com.android.providers.media.photopicker/media/143"
            )
        )
    }

    @Test
    fun pickerGetContentIsTheSameThingWithAnotherPrefix() {
        assertEquals(
            143L,
            MediaIdentity.mediaStoreId(
                "content://media/picker_get_content/0/com.android.providers.media.photopicker/media/143"
            )
        )
    }

    @Test
    fun theTwoWaysIntoThePhotoAreTheSamePhoto() {
        assertTrue(
            MediaIdentity.samePhoto(
                "content://media/picker_get_content/0/com.android.providers.media.photopicker/media/143",
                "content://media/external/images/media/143"
            )
        )
    }

    @Test
    fun aCloudProviderInThePickerIsNotMediaStore() {
        // Ese 143 es del proveedor, no de MediaStore: seria otra foto. Mejor dos tarjetas
        // que fusionar dos fotos distintas.
        assertNull(
            MediaIdentity.mediaStoreId(
                "content://media/picker/0/com.google.android.apps.photos.cloudpicker/media/143"
            )
        )
    }

    @Test
    fun aCloudPhotoIsNotTheMediaStorePhotoWithTheSameNumber() {
        assertFalse(
            MediaIdentity.samePhoto(
                "content://media/picker/0/com.google.android.apps.photos.cloudpicker/media/143",
                "content://media/external/images/media/143"
            )
        )
    }

    @Test
    fun aFileFromAnyOtherProviderHasNoMediaStoreId() {
        assertNull(MediaIdentity.mediaStoreId("content://com.android.providers.downloads.documents/document/143"))
        assertNull(MediaIdentity.mediaStoreId("file:///sdcard/Pictures/143"))
        assertNull(MediaIdentity.mediaStoreId("content://media/external/video/media/143"))
    }

    @Test
    fun anIdThatIsNotANumberIsNotAnId() {
        assertNull(MediaIdentity.mediaStoreId("content://media/external/images/media/abc"))
    }

    @Test
    fun differentPhotosStayDifferent() {
        assertFalse(
            MediaIdentity.samePhoto(
                "content://media/external/images/media/143",
                "content://media/external/images/media/144"
            )
        )
    }

    @Test
    fun aUriWeCannotIdentifyIsNeverTheSameAsAnything() {
        // Ni siquiera que ella misma: sin id no hay nada que comparar, y responder que si
        // fusionaria todo lo que no se reconoce en una sola sesion.
        val raro = "content://com.example/foto"
        assertFalse(MediaIdentity.samePhoto(raro, raro))
    }
}

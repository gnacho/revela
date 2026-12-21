package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Las dos formas del URI del selector y la fila que hay detras (#212).
 *
 * El filtro viejo (`authority` con "photopicker" o `path` con "/picker/") dejaba pasar la
 * forma de `GetContent`, que es justo la que usa la app para abrir fotos, asi que borrar
 * la original fallaba siempre con el mensaje generico.
 */
class PickerUriTest {

    private val getContent =
        "content://media/picker_get_content/0/com.android.providers.media.photopicker/media/1083"
    private val pickVisual =
        "content://media/picker/0/com.android.providers.media.photopicker/media/143"

    @Test
    fun laFormaDeGetContentEsDelSelector() {
        assertTrue(PickerUri.isPicker(getContent), "es la forma que da el Abrir foto de la app")
    }

    @Test
    fun laFormaDePickVisualMediaTambien() {
        assertTrue(PickerUri.isPicker(pickVisual), "la otra forma ya se reconocia")
    }

    @Test
    fun laAutoridadDeAndroid13Tambien() {
        assertTrue(
            PickerUri.isPicker("content://com.android.providers.media.photopicker/media/9"),
            "Android 13 servia el selector desde su propia autoridad"
        )
    }

    @Test
    fun unUriNormalDeMediaStoreNoEsDelSelector() {
        assertFalse(
            PickerUri.isPicker("content://media/external/images/media/915"),
            "el que llega de otra app se borra por el camino de siempre"
        )
    }

    @Test
    fun unDocumentoDeSafNoEsDelSelector() {
        assertFalse(
            PickerUri.isPicker("content://com.android.externalstorage.documents/document/primary%3AFotos%2Fa.jpg"),
            "los documentos van por su propio camino"
        )
    }

    @Test
    fun loQueNiSiquieraEsUnUriNoRevienta() {
        assertFalse(PickerUri.isPicker(""), "la cadena vacia no es del selector")
        assertFalse(PickerUri.isPicker("picker/0/x/media/1"), "sin esquema no hay nada que mirar")
        assertNull(PickerUri.mediaStoreId(""), "ni id")
    }

    @Test
    fun elUltimoSegmentoEsLaFilaDeMediaStore() {
        assertEquals(1083L, PickerUri.mediaStoreId(getContent), "la foto de la medicion")
        assertEquals(143L, PickerUri.mediaStoreId(pickVisual), "y la otra forma igual")
    }

    @Test
    fun deUnProveedorDeNubeNoSeDeduceNingunaFila() {
        // Las fotos de nube las sirve otro proveedor y pueden no tener fila local: borrar
        // "la 1083" de MediaStore por un id que no es suyo seria borrar otra foto.
        assertNull(
            PickerUri.mediaStoreId(
                "content://media/picker/0/com.google.android.apps.photos.cloudpicker/media/1083"
            ),
            "solo el proveedor local da ids de MediaStore"
        )
    }

    @Test
    fun unUriDeMediaStoreNoPasaPorAqui() {
        assertNull(
            PickerUri.mediaStoreId("content://media/external/images/media/915"),
            "ese ya es el URI bueno, no hay nada que resolver"
        )
    }

    @Test
    fun sinIdNumericoNoHayFila() {
        assertNull(
            PickerUri.mediaStoreId(
                "content://media/picker/0/com.android.providers.media.photopicker/media/abc"
            ),
            "un id que no es un numero no es una fila"
        )
        assertNull(
            PickerUri.mediaStoreId(
                "content://media/picker/0/com.android.providers.media.photopicker/album/1083"
            ),
            "y lo que no es una foto tampoco"
        )
        assertNull(
            PickerUri.mediaStoreId("content://media/picker/0/media/1083"),
            "faltando el proveedor no se adivina"
        )
    }

    @Test
    fun unIdConSignoNoEsUnaFila() {
        // `toLongOrNull` se traga el signo, y "-1" o "+1083" acabarian pidiendole a
        // MediaStore una fila que no existe o, peor, otra distinta de la abierta.
        assertNull(
            PickerUri.mediaStoreId(
                "content://media/picker/0/com.android.providers.media.photopicker/media/-1"
            ),
            "una fila no tiene id negativo"
        )
        assertNull(
            PickerUri.mediaStoreId(
                "content://media/picker/0/com.android.providers.media.photopicker/media/+1083"
            ),
            "ni id con signo delante"
        )
    }

    @Test
    fun laConsultaYElFragmentoNoEstorban() {
        assertEquals(
            1083L,
            PickerUri.mediaStoreId("$getContent?foo=bar"),
            "lo que venga detras del interrogante no es parte de la ruta"
        )
        assertTrue(PickerUri.isPicker("$getContent#algo"), "ni lo que venga detras de la almohadilla")
    }
}

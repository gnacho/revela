package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SessionDisplayNameTest {

    private val date = "2026-12-19 10:30"

    @Test
    fun `manda el nombre que da el proveedor`() {
        assertEquals(
            "IMG_20261219_103000.jpg",
            SessionIndexCodec.displayName(
                resolved = "IMG_20261219_103000.jpg",
                uri = "content://media/external/images/media/267",
                fallbackDate = date
            )
        )
    }

    @Test
    fun `un id de MediaStore no vale como nombre`() {
        assertEquals(
            date,
            SessionIndexCodec.displayName(
                resolved = null,
                uri = "content://media/external/images/media/267",
                fallbackDate = date
            )
        )
    }

    @Test
    fun `un proveedor que devuelve el id tampoco vale`() {
        assertEquals(
            date,
            SessionIndexCodec.displayName(
                resolved = "267",
                uri = "content://media/external/images/media/267",
                fallbackDate = date
            )
        )
    }

    @Test
    fun `un fichero local conserva su nombre`() {
        assertEquals(
            "vacaciones.jpg",
            SessionIndexCodec.displayName(
                resolved = null,
                uri = "file:///sdcard/Pictures/vacaciones.jpg",
                fallbackDate = date
            )
        )
    }

    @Test
    fun `se decodifica el nombre con espacios`() {
        assertEquals(
            "foto de playa.jpg",
            SessionIndexCodec.displayName(
                resolved = null,
                uri = "file:///sdcard/Pictures/foto%20de%20playa.jpg",
                fallbackDate = date
            )
        )
    }

    @Test
    fun `los nombres largos se recortan`() {
        val long = "a".repeat(80) + ".jpg"
        val got = SessionIndexCodec.displayName(long, "file:///x/$long", date)
        assertEquals(42, got.length)
        assertTrue(got.endsWith("..."))
    }

    @Test
    fun `ids opacos reconocidos`() {
        assertTrue(SessionIndexCodec.isOpaqueId("267"))
        assertTrue(SessionIndexCodec.isOpaqueId("msf:1000000033"))
        assertTrue(SessionIndexCodec.isOpaqueId("image:42"))
        assertTrue(SessionIndexCodec.isOpaqueId(""))
        assertFalse(SessionIndexCodec.isOpaqueId("foto.jpg"))
        assertFalse(SessionIndexCodec.isOpaqueId("20261219.jpg"))
    }


    @Test
    fun `el id que el selector disfraza de nombre no se ensena`() {
        // Medido en el emulador: el selector devuelve "143.jpg" para .../media/143,
        // igual por GetContent que por PickVisualMedia.
        assertEquals(
            date,
            SessionIndexCodec.displayName(
                resolved = "143.jpg",
                uri = "content://media/picker_get_content/0/com.android.providers.media.photopicker/media/143",
                fallbackDate = date
            ),
            "mejor la fecha de la foto que un numero de fila"
        )
    }

    @Test
    fun `una foto que de verdad se llama con numeros conserva su nombre`() {
        assertEquals(
            "20261219.jpg",
            SessionIndexCodec.displayName(
                resolved = "20261219.jpg",
                uri = "content://media/picker/0/com.android.providers.media.photopicker/media/143",
                fallbackDate = date
            ),
            "el numero tiene que ser EL del URI, no cualquier numero"
        )
    }

    @Test
    fun `isUriIdWithExtension distingue el disfraz del nombre`() {
        val uri = "content://media/picker/0/com.android.providers.media.photopicker/media/143"
        assertTrue(SessionIndexCodec.isUriIdWithExtension("143.jpg", uri))
        assertTrue(SessionIndexCodec.isUriIdWithExtension("143.png", uri))
        assertFalse(SessionIndexCodec.isUriIdWithExtension("143", uri), "sin extension lo coge isOpaqueId")
        assertFalse(SessionIndexCodec.isUriIdWithExtension("144.jpg", uri), "otro numero es un nombre")
        assertFalse(SessionIndexCodec.isUriIdWithExtension("playa.jpg", uri))
        assertFalse(
            SessionIndexCodec.isUriIdWithExtension("143.jpg", "content://com.drive/doc/143.jpg"),
            "si el URI ya acaba en ese nombre, el proveedor esta diciendo la verdad"
        )
    }

    @Test
    fun `realFileName calla cuando el proveedor no da un nombre`() {
        // Los detalles de la imagen ensenaban "1083.png" en la linea "Archivo", que es el id
        // de la fila con la extension pegada y no el nombre de ninguna foto (#210).
        val picker = "content://media/picker_get_content/0/com.android.providers.media.photopicker/media/1083"
        assertNull(SessionIndexCodec.realFileName("1083.png", picker), "eso es el id, no un nombre")
        assertNull(SessionIndexCodec.realFileName("1083", picker), "ni con la extension quitada")
        assertNull(SessionIndexCodec.realFileName("msf:1000000033", picker), "ni los ids opacos")
        assertNull(SessionIndexCodec.realFileName(null, picker), "sin proveedor no hay nombre")
        assertNull(SessionIndexCodec.realFileName("   ", picker), "ni con espacios en blanco")
    }

    @Test
    fun `realFileName devuelve el nombre cuando lo hay`() {
        val media = "content://media/external/images/media/915"
        assertEquals(
            "revela_1797878405844.png",
            SessionIndexCodec.realFileName("revela_1797878405844.png", media),
            "el de la foto que entrega otra app es el de verdad"
        )
        assertEquals(
            "20261219.jpg",
            SessionIndexCodec.realFileName(
                "20261219.jpg",
                "content://media/picker/0/com.android.providers.media.photopicker/media/143"
            ),
            "un nombre numerico que no es EL id del URI se queda"
        )
        assertEquals(
            "playa.jpg",
            SessionIndexCodec.realFileName("  playa.jpg  ", media),
            "los espacios de los lados no cuentan"
        )
    }

    @Test
    fun `realFileName no acorta el nombre`() {
        // La biblioteca lo recorta a lo que cabe en la tarjeta; los detalles de la imagen
        // tienen sitio de sobra y ensenan el nombre entero.
        val largo = "u".repeat(60) + ".jpg"
        assertEquals(
            largo,
            SessionIndexCodec.realFileName(largo, "content://media/external/images/media/915"),
            "quien quiera recortarlo que lo recorte"
        )
    }
}

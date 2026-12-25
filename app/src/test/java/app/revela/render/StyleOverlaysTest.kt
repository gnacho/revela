package app.revela.render

import app.revela.core.Edit
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Las segundas fotos de las miniaturas del carrusel de estilos (#198, #416).
 *
 * Medido antes del arreglo, con un estilo cuyo unico efecto era una mezcla al 100%: la
 * miniatura marcaba 155,2 de brillo medio, la foto sin tocar 159,4 y la foto con el estilo
 * aplicado 122,7. O sea que la miniatura se quedaba con la foto limpia y lo que hacia el
 * toque estaba a 37 puntos de lo que ensenaba.
 */
class StyleOverlaysTest {

    private val FOTO = "content://media/picker/0/com.android.providers.media.photopicker/media/914"
    private val OTRA = "content://media/picker/0/com.android.providers.media.photopicker/media/915"

    private fun imagen() = BaseImage(IntArray(4) { 0xFF808080.toInt() }, 2, 2)

    private fun dobleExpo(uri: String?) = Edit.DoubleExpo(opacity = 1f, uri = uri)

    @Test
    fun `una pila con doble exposicion trae su foto`() = runTest {
        val abiertas = mutableListOf<String>()
        val cache = StyleOverlays { u -> abiertas.add(u); imagen() }
        val fotos = cache.forEdits(listOf(Edit.Exposure(0.3f), dobleExpo(FOTO)))
        assertEquals(
            setOf(FOTO), fotos.keys,
            "la miniatura tiene que poder pintar la mezcla, como ya hace la tarjeta de la biblioteca"
        )
        assertEquals(listOf(FOTO), abiertas, "y la foto que abre es la de la capa")
    }

    @Test
    fun `una pila sin doble exposicion no abre ninguna foto`() = runTest {
        var abiertas = 0
        val cache = StyleOverlays { abiertas++; imagen() }
        assertTrue(
            cache.forEdits(listOf(Edit.Exposure(0.3f), Edit.Vignette(strength = 0.4f))).isEmpty()
        )
        assertEquals(0, abiertas, "un estilo normal no puede pagar por abrir nada")
        assertEquals(0, cache.opened)
    }

    @Test
    fun `una capa sin foto tampoco abre nada`() = runTest {
        // Lo que son las sesiones anteriores a #126: una doble exposicion sin con que hacerla.
        var abiertas = 0
        val cache = StyleOverlays { abiertas++; imagen() }
        assertTrue(cache.forEdits(listOf(dobleExpo(null))).isEmpty())
        assertEquals(0, abiertas, "no hay uri que abrir")
    }

    @Test
    fun `la misma foto en varios estilos se abre una sola vez`() = runTest {
        // Esta es la razon de que haya una cache: la tira se repinta con CADA cambio de la
        // pila, asi que sin esto cada toque de un deslizador volveria a abrir las fotos.
        val cache = StyleOverlays { imagen() }
        repeat(5) { cache.forEdits(listOf(Edit.Exposure(0.1f), dobleExpo(FOTO))) }
        assertEquals(1, cache.opened, "cinco estilos con la misma foto, una apertura")
    }

    @Test
    fun `dos fotos distintas se abren una vez cada una`() = runTest {
        val cache = StyleOverlays { imagen() }
        repeat(3) {
            cache.forEdits(listOf(dobleExpo(FOTO)))
            cache.forEdits(listOf(dobleExpo(OTRA)))
        }
        assertEquals(2, cache.opened, "la cache es por uri, no una sola foto para todo")
    }

    @Test
    fun `una foto que ya no esta no se reintenta`() = runTest {
        // Si el fallo no se guardara, un estilo con una foto borrada volveria a intentar
        // abrirla en cada repintado de la tira, para siempre.
        var intentos = 0
        val cache = StyleOverlays { intentos++; null }
        repeat(4) { assertTrue(cache.forEdits(listOf(dobleExpo(FOTO))).isEmpty()) }
        assertEquals(1, intentos, "se intenta una vez y se recuerda que no esta")
    }

    @Test
    fun `cada capa de doble exposicion trae su propia foto`() = runTest {
        // #416: ya no hay una unica foto por pila, cada capa mezcla la suya.
        val abiertas = mutableListOf<String>()
        val cache = StyleOverlays { u -> abiertas.add(u); imagen() }
        val fotos = cache.forEdits(listOf(dobleExpo(FOTO), Edit.Exposure(0.2f), dobleExpo(OTRA)))
        assertEquals(setOf(FOTO, OTRA), fotos.keys, "dos capas, dos fotos")
        assertEquals(listOf(FOTO, OTRA), abiertas)
    }

    @Test
    fun `neededUris lista las fotos de cada capa`() {
        assertEquals(
            listOf(FOTO), Edit.DoubleExpo.neededUris(listOf(Edit.Exposure(0.1f), dobleExpo(FOTO)))
        )
        assertEquals(
            listOf(FOTO, OTRA), Edit.DoubleExpo.neededUris(listOf(dobleExpo(FOTO), dobleExpo(OTRA)))
        )
        assertTrue(
            Edit.DoubleExpo.neededUris(listOf(Edit.Exposure(0.1f))).isEmpty(), "sin capa no hay foto"
        )
        assertTrue(
            Edit.DoubleExpo.neededUris(listOf(dobleExpo(null))).isEmpty(), "una capa sin foto tampoco"
        )
    }

    @Test
    fun `la foto de la miniatura se pide mas pequena que la de la previa`() {
        // 220 contra 1440: por el camino hay 42 veces mas pixeles de los que caben en una
        // miniatura. El parametro nuevo de decode existe para esto.
        assertTrue(
            ThumbRender.MAX_SIDE < PreviewRender.PREVIEW_MAX_SIDE,
            "la miniatura no puede pagar una decodificacion de previa"
        )
        val grande = app.revela.core.SampleSize.forMaxSide(4000, PreviewRender.PREVIEW_MAX_SIDE)
        val chica = app.revela.core.SampleSize.forMaxSide(4000, ThumbRender.MAX_SIDE)
        assertTrue(chica > grande, "y el submuestreo lo tiene que notar: $chica contra $grande")
    }
}

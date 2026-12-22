package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Cual de las caras detectadas gana cuando hay un recorte de por medio (#300).
 *
 * La referencia es la medida del emulador: un selfie con dos caras, la de la izquierda mas
 * grande, recortado a la mitad derecha. Pose de cabeza seguia sembrando sobre la de la
 * izquierda, y en el encuadre no quedaba ni un pixel de los tres tiradores.
 */
class FaceChoiceTest {

    private val W = 1024
    private val H = 1024

    /** El hombre de la izquierda, la cara grande. */
    private val IZQUIERDA = PortraitMath.Face(x = 0.3f, y = 0.35f, radius = 0.22f, eyeDistance = 0.12f, found = true)

    /** La mujer de la derecha, algo mas pequena. */
    private val DERECHA = PortraitMath.Face(x = 0.62f, y = 0.42f, radius = 0.17f, eyeDistance = 0.09f, found = true)

    private val SIN_RECORTE = GeometryModel()

    @Test
    fun `sin recorte gana la mas grande, que es lo que se hacia antes`() {
        val elegida = FaceChoice.best(listOf(DERECHA, IZQUIERDA), W, H, SIN_RECORTE)
        assertEquals(IZQUIERDA, elegida, "sin encuadre que respetar tiene que ganar la mayor")
    }

    @Test
    fun `recortado a la derecha gana la de la derecha, aunque sea menor`() {
        // La medida del emulador: el recorte empieza en 0,55 y la cara grande se queda fuera.
        val g = GeometryModel(cropLeft = 0.55f, cropTop = 0f, cropRight = 1f, cropBottom = 1f)
        assertEquals(DERECHA, FaceChoice.best(listOf(DERECHA, IZQUIERDA), W, H, g))
        assertFalse(FaceChoice.inFrame(IZQUIERDA, W, H, g), "la cara grande no esta en el encuadre")
    }

    @Test
    fun `recortado a la izquierda sigue ganando la de la izquierda`() {
        val g = GeometryModel(cropLeft = 0f, cropTop = 0f, cropRight = 0.5f, cropBottom = 1f)
        assertEquals(IZQUIERDA, FaceChoice.best(listOf(DERECHA, IZQUIERDA), W, H, g))
    }

    @Test
    fun `recortado donde no hay nadie no se inventa una cara`() {
        // Lo que permite que Pose vuelva a pedir los tres toques en vez de poner tiradores
        // sobre alguien que no se ve.
        val g = GeometryModel(cropLeft = 0f, cropTop = 0.8f, cropRight = 0.3f, cropBottom = 1f)
        val elegida = FaceChoice.best(listOf(DERECHA, IZQUIERDA), W, H, g)
        assertFalse(elegida.found, "ha elegido una cara que no se ve")
    }

    @Test
    fun `sin caras detectadas tampoco`() {
        assertFalse(FaceChoice.best(emptyList(), W, H, SIN_RECORTE).found)
    }

    @Test
    fun `una cara sin encontrar no cuenta como candidata`() {
        // `PortraitMath.Face()` es el apano del centro, no una cara: si colase, ganaria a
        // cualquiera por estar siempre en el medio del encuadre.
        val apano = PortraitMath.Face(eyeDistance = 0.9f)
        assertFalse(FaceChoice.inFrame(apano, W, H, SIN_RECORTE))
        assertEquals(DERECHA, FaceChoice.best(listOf(apano, DERECHA), W, H, SIN_RECORTE))
    }

    @Test
    fun `una cara pegada al borde del recorte sigue dentro`() {
        // El centro y no la cara entera: un primer plano apretado perderia Retrato si se
        // exigiera que entrase completa.
        val g = GeometryModel(cropLeft = 0.62f, cropTop = 0f, cropRight = 1f, cropBottom = 1f)
        assertTrue(FaceChoice.inFrame(DERECHA, W, H, g), "el centro cae justo en el borde")
        val fuera = GeometryModel(cropLeft = 0.63f, cropTop = 0f, cropRight = 1f, cropBottom = 1f)
        assertFalse(FaceChoice.inFrame(DERECHA, W, H, fuera), "un pelo mas alla ya esta fuera")
    }

    @Test
    fun `con la foto girada se mira donde esta la cara AHORA`() {
        // Girar un cuarto a la derecha lleva lo que estaba a la izquierda a la parte de
        // arriba. Un recorte a la mitad superior tiene que quedarse con esa cara, y el de
        // abajo con la otra: comparar el x de la foto contra el encuadre del lienzo se
        // equivocaria en los dos casos.
        val arriba = GeometryModel(quarterTurns = 1, cropTop = 0f, cropBottom = 0.5f)
        val abajo = GeometryModel(quarterTurns = 1, cropTop = 0.5f, cropBottom = 1f)
        assertEquals(IZQUIERDA, FaceChoice.best(listOf(DERECHA, IZQUIERDA), W, H, arriba))
        assertEquals(DERECHA, FaceChoice.best(listOf(DERECHA, IZQUIERDA), W, H, abajo))
    }

    @Test
    fun `el giro de la cara es el mismo que usa la siembra de Pose`() {
        // Si las dos cuentas se separan, Pose sembraria en un sitio y la eleccion miraria
        // otro, que es el accidente que esto viene a evitar.
        val g = GeometryModel(quarterTurns = 1, straightenDeg = 7f)
        val mia = FaceChoice.onCanvas(IZQUIERDA, W, H, g)
        val suya = IZQUIERDA.turned(1, W, H).straightened(7f, H, W)
        assertEquals(suya, mia, "las dos conversiones han derivado")
    }

    @Test
    fun `el enderezado tambien mueve la cara`() {
        // El enderezado recorta al rectangulo inscrito, asi que una cara cerca del borde
        // puede salirse del lienzo util. Lo que se comprueba es que la cuenta entra, no un
        // numero concreto: a 20 grados la cara de la derecha se corre lo suficiente para
        // que un encuadre apretado deje de verla.
        val sin = GeometryModel(cropLeft = 0.7f, cropRight = 1f)
        val con = GeometryModel(cropLeft = 0.7f, cropRight = 1f, straightenDeg = 20f)
        assertTrue(
            FaceChoice.onCanvas(DERECHA, W, H, sin).x != FaceChoice.onCanvas(DERECHA, W, H, con).x,
            "el enderezado no esta entrando en la cuenta"
        )
    }

    @Test
    fun `entre dos que se ven gana la mayor`() {
        // El criterio de siempre, que solo se aplica despues de filtrar por el encuadre.
        val g = GeometryModel(cropLeft = 0.2f, cropRight = 0.8f)
        assertEquals(IZQUIERDA, FaceChoice.best(listOf(DERECHA, IZQUIERDA), W, H, g))
        assertEquals(IZQUIERDA, FaceChoice.best(listOf(IZQUIERDA, DERECHA), W, H, g), "el orden de la lista no puede decidir")
    }

    @Test
    fun `en una foto que no es cuadrada el lienzo girado cambia de forma`() {
        // Con una foto cuadrada trasponer el lienzo no se nota, y el enderezado sobre un
        // lienzo con los lados cambiados da otra cosa: este caso es el que lo obliga.
        val anchaW = 1200
        val anchaH = 800
        val cara = PortraitMath.Face(x = 0.3f, y = 0.35f, radius = 0.2f, eyeDistance = 0.12f, found = true)
        val g = GeometryModel(quarterTurns = 1, straightenDeg = 12f)

        val bien = FaceChoice.onCanvas(cara, anchaW, anchaH, g)
        // Lo que saldria con el lienzo sin trasponer, que es el error que se quiere evitar.
        val mal = cara.turned(1, anchaW, anchaH).straightened(12f, anchaW, anchaH)
        assertTrue(bien != mal, "el lienzo girado tiene que medir 800x1200, no 1200x800")

        // Y es el mismo lienzo que usa la siembra de Pose, que tambien lo traspone.
        val suya = cara.turned(1, anchaW, anchaH).straightened(12f, anchaH, anchaW)
        assertEquals(suya, bien)
    }
}

package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * El efecto con el que abre cada filtro (#156, #157).
 *
 * La prueba que importa no es que los numeros sean los que son, es que al abrir la
 * herramienta PASE algo: antes se entraba en Retrato, se subia el foco al tope y la foto no
 * se movia un pixel, porque la intensidad estaba a cero y multiplicaba por cero el resto
 * del panel.
 */
class OpeningLookTest {

    private fun pixel(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    /** Una foto con degradado y detalle, para que tengan algo donde morder. */
    private fun foto(w: Int = 48, h: Int = 48): IntArray = IntArray(w * h) { i ->
        val x = i % w
        val y = i / w
        val v = (x * 255 / (w - 1))
        val t = if ((x / 6 + y / 6) % 2 == 0) 20 else -20
        pixel(
            (v + t).coerceIn(0, 255),
            ((v * 0.85f).toInt() + t).coerceIn(0, 255),
            ((v * 0.7f).toInt() - t).coerceIn(0, 255)
        )
    }

    private fun render(px: IntArray, w: Int, h: Int, edits: List<Edit>): IntArray {
        val out = px.copyOf()
        FramePipeline.apply(out, w, h, EditStack(), edits)
        return out
    }

    @Test
    fun `ninguna herramienta abre sin hacer nada`() {
        val w = 48
        val h = 48
        val px = foto(w, h)
        OpeningLook.all().forEach { inicial ->
            val salida = render(px, w, h, listOf(inicial))
            val tocados = px.indices.count { px[it] != salida[it] }
            assertTrue(
                tocados > 0,
                "${inicial.toolId} abre y no cambia ni un pixel: el panel parece roto"
            )
        }
    }

    @Test
    fun `al abrir, los demas deslizadores del panel ya sirven para algo`() {
        // Este es el fallo de #156 exactamente: con la intensidad a cero, subir uno de los
        // controles con nombre no hacia nada, porque `applyPortrait` y companeros empiezan
        // con `if (strength <= 0f) return`.
        // El lado importa: el grumo del grano se escala a la resolucion (`grainBlock`),
        // y en 48 px todos los tamanos redondean a 1, asi que ese caso va en 600.
        val casos = listOf(
            Triple(OpeningLook.portrait(), OpeningLook.portrait().copy(spotlight = 0.9f), 48),
            Triple(OpeningLook.portrait(), OpeningLook.portrait().copy(smoothing = 0.9f), 48),
            Triple(OpeningLook.noir(), OpeningLook.noir().copy(wash = 0.9f), 48),
            Triple(OpeningLook.hdr(), OpeningLook.hdr().copy(smoothing = 0.9f), 48),
            Triple(OpeningLook.glow(), OpeningLook.glow().copy(warmth = 0.9f), 48),
            Triple(OpeningLook.grainyFilm(), OpeningLook.grainyFilm().copy(grain = 0.9f), 48),
            Triple(OpeningLook.vintage(), OpeningLook.vintage().copy(vignette = 0.9f), 48),
            Triple(OpeningLook.lensBlur(), OpeningLook.lensBlur().copy(radius = 0.9f), 48),
            Triple(OpeningLook.grain(), OpeningLook.grain().copy(size = 0.9f), 600)
        )
        casos.forEach { (abierto, movido, lado) ->
            val lienzo = foto(lado, lado)
            val a = render(lienzo, lado, lado, listOf(abierto))
            val b = render(lienzo, lado, lado, listOf(movido))
            assertFalse(
                a.contentEquals(b),
                "en ${abierto.toolId} el deslizador sigue sin servir de nada nada mas abrir"
            )
        }
    }

    @Test
    fun `una capa guardada a cero se sigue dibujando a cero`() {
        // Lo que NO puede pasar: que esto cambie el render de una edicion ya hecha. Los
        // valores por defecto de Edit son los que usa el lector del fichero cuando falta un
        // campo, y se quedan en cero.
        val w = 32
        val h = 32
        val px = foto(w, h)
        val aCero: List<Edit> = listOf(
            Edit.Portrait(), Edit.Noir(), Edit.Hdr(), Edit.Glow(), Edit.Grain(),
            Edit.GrainyFilm(), Edit.Drama(), Edit.Vintage(), Edit.Retrolux(),
            Edit.Grunge(), Edit.Vignette(), Edit.LensBlur()
        )
        aCero.forEach { e ->
            assertTrue(
                px.contentEquals(render(px, w, h, listOf(e))),
                "${e.toolId} ya no es transparente a cero: romperia las ediciones guardadas"
            )
        }
    }

    @Test
    fun `el look de apertura solo toca la intensidad, no el resto del panel`() {
        // Si manana se quiere mover alguno, que se vea en el diff: el look de apertura es
        // la capa por defecto con la intensidad a la mitad, y nada mas. La excepcion es el
        // desenfoque, que ya traia su zona nitida desde #118.
        assertEquals(Edit.Portrait(strength = 0.5f), OpeningLook.portrait())
        assertEquals(Edit.Noir(strength = 0.5f), OpeningLook.noir())
        assertEquals(Edit.Vignette(strength = 0.5f), OpeningLook.vignette())
        assertEquals(
            Edit.LensBlur(strength = 0.5f, radius = 0.35f, transition = 0.35f),
            OpeningLook.lensBlur()
        )
        // Las dos excepciones de #166: su caracter esta en la mugre, y la mugre tiene
        // deslizador propio.
        assertEquals(
            Edit.Grunge(strength = 0.5f, texture = 0.35f),
            OpeningLook.grunge()
        )
        assertEquals(
            Edit.Retrolux(strength = 0.5f, scratches = 0.35f, leaks = 0.35f),
            OpeningLook.retrolux()
        )
        assertEquals(12, OpeningLook.all().size)
        assertEquals(
            12, OpeningLook.all().map { it.toolId }.toSet().size,
            "dos herramientas comparten toolId en la lista de apertura"
        )
    }

    @Test
    fun `al abrir Grunge y Retrolux el boton de barajar ya tiene algo que barajar`() {
        // `Barajar` solo cambia la semilla, y la semilla solo mueve la textura, el
        // desenfoque, los rozones y las fugas (#166). Con esos cuatro a cero el boton era
        // decorativo: medido en el emulador, tres barajadas seguidas movian 0 de 435.864
        // pixeles. El lado es grande porque el grano y los rozones se escalan a la
        // resolucion y en 48 px redondean a nada.
        val w = 240
        val h = 240
        val px = foto(w, h)
        listOf(OpeningLook.grunge(), OpeningLook.retrolux()).forEach { inicial ->
            val barajado: Edit = when (inicial) {
                is Edit.Grunge -> inicial.copy(seed = inicial.seed * 31 + 11)
                is Edit.Retrolux -> inicial.copy(seed = inicial.seed * 31 + 11)
                else -> error("la lista solo lleva los dos filtros con semilla")
            }
            val antes = render(px, w, h, listOf(inicial))
            val despues = render(px, w, h, listOf(barajado))
            val tocados = antes.indices.count { antes[it] != despues[it] }
            assertTrue(
                tocados > 0,
                "${inicial.toolId} abre sin nada que barajar: el boton no hace nada"
            )
        }
    }

    @Test
    fun `Marcos abre con el marco que el panel dice que hay`() {
        // #314: el panel abria diciendo "Grosor: 2 %", con el estilo recto y el blanco
        // marcados, encima de una foto SIN marco. El marco solo aparecia al tocar algo, y
        // `Aplicar` sin tocar nada pintaba un marco que no se habia visto nunca.
        val apertura = OpeningLook.forTool(Tool.FRAME)
        assertTrue(apertura is Edit.Frame, "Marcos tiene que abrir con algo puesto: $apertura")
        apertura as Edit.Frame
        assertTrue(apertura.widthPct > 0f, "un marco de grosor cero no es un marco")
        assertEquals(
            0xFFL, apertura.colorInt ushr 24,
            "el color del marco tiene que ser opaco o no se vera"
        )
    }

    @Test
    fun `el marco de apertura es el mismo que ya ensenaba el panel`() {
        // El panel lee los valores por defecto de la clase cuando no hay nada en la pila,
        // asi que el look de apertura TIENE que coincidir con ellos: si se separan, el
        // deslizador volveria a decir un numero distinto del que se ve en la foto.
        // Lo unico que cambia es donde se compone (#420): la capa nueva va en su sitio, y los
        // valores que ensena el panel siguen siendo los de la clase.
        assertEquals(Edit.Frame(), OpeningLook.frame().copy(positional = false), "el panel y la apertura discrepan")
        assertTrue(OpeningLook.frame().positional, "el marco nuevo tiene que ir en su sitio")
    }

    @Test
    fun `ninguna herramienta abre con dos looks distintos`() {
        val ids = (OpeningLook.all() + OpeningLook.canvasOnly()).map { it.toolId }
        assertEquals(ids.size, ids.toSet().size, "hay una herramienta repetida: $ids")
    }

    @Test
    fun `todo look de apertura se encuentra por el id de su herramienta`() {
        (OpeningLook.all() + OpeningLook.canvasOnly()).forEach { inicial ->
            assertEquals(
                inicial, OpeningLook.forTool(inicial.toolId),
                "${inicial.toolId} esta en la lista pero forTool no lo encuentra, asi que " +
                    "`Reiniciar` lo dejaria en nulo y el panel mentiria otra vez"
            )
        }
    }

    @Test
    fun `una herramienta sin look de apertura sigue sin tenerlo`() {
        // Las geometricas y las de pintar abren con la foto como esta, y eso es correcto:
        // no hay ningun numero que ensenar.
        listOf(Tool.CROP, Tool.BRUSH, Tool.HEAL, Tool.TEXT, Tool.CURVES).forEach {
            assertEquals(null, OpeningLook.forTool(it), "$it no deberia abrir con nada puesto")
        }
    }
}

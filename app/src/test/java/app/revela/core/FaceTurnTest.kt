package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * La cara gira con el lienzo (#176).
 *
 * El detector mira la foto como se decodifico y devuelve fracciones de ESA imagen. Los tres
 * renderizadores hornean los cuartos de vuelta antes de pintar, asi que al pase de Retrato
 * le llegaba un lienzo con los ejes cambiados y una cara que seguia hablando de los de
 * antes: a un cuarto de vuelta el alisado y el foco caian a medio ancho de donde estaba la
 * cara, que en la practica es un hombro o la pared.
 *
 * Lo que se fija aqui no es la formula, es la correspondencia: la cara tiene que acabar
 * donde acaba el pixel que tenia debajo, y quien decide eso es [FrameMath.rotateQuarter].
 */
class FaceTurnTest {

    private val MARCA = 0xFFFF0000.toInt()

    /** Donde acaba el pixel (ix, iy) de un lienzo w x h tras girarlo, en fracciones. */
    private fun pixelGirado(ix: Int, iy: Int, w: Int, h: Int, turns: Int): Triple<Float, Float, Pair<Int, Int>> {
        val px = IntArray(w * h)
        px[iy * w + ix] = MARCA
        val (r, rw, rh) = FrameMath.rotateQuarter(px, w, h, turns)
        val i = r.indexOfFirst { it == MARCA }
        assertTrue(i >= 0, "la marca se perdio al girar $turns cuartos")
        return Triple((i % rw + 0.5f) / rw, (i / rw + 0.5f) / rh, rw to rh)
    }

    @Test
    fun `la cara acaba donde acaba el pixel que tenia debajo`() {
        val w = 40
        val h = 24
        for (turns in 0..3) {
            for ((ix, iy) in listOf(9 to 7, 32 to 2, 20 to 12, 0 to 23)) {
                val (destX, destY, _) = pixelGirado(ix, iy, w, h, turns)
                val cara = PortraitMath.Face(
                    x = (ix + 0.5f) / w, y = (iy + 0.5f) / h, radius = 0.2f, found = true
                ).turned(turns, w, h)
                assertEquals(destX, cara.x, 0.001f, "giro $turns, pixel ($ix, $iy): la x no cuadra")
                assertEquals(destY, cara.y, 0.001f, "giro $turns, pixel ($ix, $iy): la y no cuadra")
            }
        }
    }

    @Test
    fun `el radio no se toca y la separacion de ojos se mide igual en pixeles`() {
        val w = 120
        val h = 60
        val cara = PortraitMath.Face(x = 0.3f, y = 0.4f, radius = 0.2f, eyeDistance = 0.1f, found = true)
        val sepOriginal = cara.eyeDistance * w
        for (turns in 0..3) {
            val g = cara.turned(turns, w, h)
            // El radio va en fracciones del lado CORTO, y girar no cambia cual es el lado
            // corto: si se tocara, el ovalo cambiaria de tamano al girar la foto.
            assertEquals(cara.radius, g.radius, "giro $turns: el radio ha cambiado")
            val nuevoW = if (turns % 2 == 0) w else h
            assertEquals(
                sepOriginal, g.eyeDistance * nuevoW, 0.01f,
                "giro $turns: la separacion de ojos ya no mide lo mismo en pixeles"
            )
            assertEquals(cara.found, g.found, "giro $turns: se ha perdido si habia cara")
        }
    }

    @Test
    fun `sin giro no se toca nada`() {
        // El default tiene que reproducir el render anterior exactamente: es la unica forma
        // de que las sesiones guardadas se abran como se guardaron.
        val cara = PortraitMath.Face(x = 0.3f, y = 0.4f, radius = 0.2f, eyeDistance = 0.1f, found = true)
        assertSame(cara, cara.turned(0, 100, 50), "un giro de cero deberia devolver la misma cara")
        assertSame(cara, cara.turned(4, 100, 50), "cuatro cuartos son una vuelta entera")
        assertEquals(0, PortraitMath.Face().turns, "la cara de fabrica sale derecha")
        // Y el apano de cuando no se encontro cara se queda quieto en cualquier giro: no
        // describe nada de la foto, dice "el centro del encuadre", que sigue estando en el
        // centro despues de girar. Si girara, las sesiones ya guardadas en las que el
        // detector no vio nada cambiarian de ovalo al abrirlas.
        val apano = PortraitMath.Face(x = 0.5f, y = 0.45f, radius = 0.3f)
        for (turns in 0..3) {
            assertSame(apano, apano.turned(turns, 100, 50), "giro $turns: el apano no deberia moverse")
        }
        // Y los ojos de una cara derecha salen uno al lado del otro, por encima del centro,
        // que es lo que hacia la version de antes.
        val (izq, der) = PortraitMath.Face(x = 0.5f, y = 0.5f, radius = 0.2f, eyeDistance = 0.1f).eyes(100, 100)
        assertEquals(izq.second, der.second, 0.001f, "los ojos de una cara derecha van a la misma altura")
        assertEquals(45f, izq.first, 0.001f)
        assertEquals(55f, der.first, 0.001f)
        assertTrue(izq.second < 50f, "los ojos van por encima del centro de la cara")
    }

    @Test
    fun `los ojos giran con la cabeza`() {
        val w = 120
        val h = 60
        val cara = PortraitMath.Face(x = 0.3f, y = 0.4f, radius = 0.2f, eyeDistance = 0.1f, found = true)
        val original = cara.eyes(w, h)
        for (turns in 1..3) {
            val (nw, nh) = if (turns % 2 == 0) w to h else h to w
            val girada = cara.turned(turns, w, h)
            val ojos = girada.eyes(nw, nh)
            // A donde va cada ojo lo dice el mismo giro de pixeles que el resto de la foto.
            val esperados = original.map { (ox, oy) ->
                val fx = ox / w
                val fy = oy / h
                when (turns) {
                    1 -> (1f - fy) * nw to fx * nh
                    2 -> (1f - fx) * nw to (1f - fy) * nh
                    else -> fy * nw to (1f - fx) * nh
                }
            }
            esperados.zip(ojos).forEachIndexed { i, (esperado, real) ->
                assertEquals(esperado.first, real.first, 1f, "giro $turns, ojo $i: x fuera de sitio")
                assertEquals(esperado.second, real.second, 1f, "giro $turns, ojo $i: y fuera de sitio")
            }
            // Y a un cuarto de vuelta los ojos dejan de estar a la misma altura: estan uno
            // encima del otro. Si esto falla es que se giro el centro y se dejo el eje.
            if (turns % 2 == 1) {
                assertEquals(ojos[0].first, ojos[1].first, 1f, "giro $turns: los ojos deberian estar en vertical")
                assertTrue(
                    kotlin.math.abs(ojos[0].second - ojos[1].second) > 5f,
                    "giro $turns: los ojos han quedado en el mismo punto"
                )
            }
        }
    }

    private val GRIS = (0xFF shl 24) or (140 shl 16) or (140 shl 8) or 140

    /**
     * Centro de la meseta del foco, en fracciones del lienzo.
     *
     * El foco no tiene un pico: dentro del radio de la cara sube una cantidad fija y a
     * partir de ahi decae, asi que el pixel "mas claro" es el primero del disco y cae en su
     * borde de arriba. El centro del disco es el centroide de los pixeles que empatan en el
     * maximo.
     */
    private fun centroDelFoco(px: IntArray, w: Int, h: Int): Pair<Float, Float> {
        val maximo = px.maxOf { it and 0xFF }
        var sx = 0.0
        var sy = 0.0
        var n = 0
        for (y in 0 until h) for (x in 0 until w) {
            if ((px[y * w + x] and 0xFF) == maximo) { sx += x + 0.5; sy += y + 0.5; n++ }
        }
        assertTrue(n > 0, "el foco no ha aclarado nada")
        return (sx / n / w).toFloat() to (sy / n / h).toFloat()
    }

    @Test
    fun `el foco del pase sigue a la cara cuando el lienzo gira`() {
        // La prueba de que esto llega a los pixeles y no se queda en la aritmetica. El foco
        // esta centrado en la cara, asi que el centro de lo que aclara dice donde la creyo
        // el pase.
        val w = 160
        val h = 120
        val plano = IntArray(w * h) { GRIS }
        val cara = PortraitMath.Face(x = 0.22f, y = 0.30f, radius = 0.18f, found = true)
        val edits = listOf(Edit.Portrait(strength = 1f, spotlight = 1f).withFace(cara))

        for (turns in 0..3) {
            val (girado, gw, gh) = FrameMath.rotateQuarter(plano, w, h, turns)
            val px = girado.copyOf()
            FramePipeline.apply(px, gw, gh, EditStack(), edits, quarterTurns = turns)
            val (fx, fy) = centroDelFoco(px, gw, gh)
            val esperada = cara.turned(turns, w, h)
            assertEquals(esperada.x, fx, 0.02f, "giro $turns: el foco salio en x=$fx y la cara estaba en ${esperada.x}")
            assertEquals(esperada.y, fy, 0.02f, "giro $turns: el foco salio en y=$fy y la cara estaba en ${esperada.y}")
        }
    }

    @Test
    fun `sin decirle el giro el foco se queda donde ya no hay cara`() {
        // El mismo lienzo girado, pintado como se pintaba antes: la cara declarada en
        // fracciones de la foto sin girar y el pase sin saberlo. Esto fija el tamano del
        // fallo, que es lo que hacia que el alisado cayera en un hombro.
        val w = 160
        val h = 120
        val plano = IntArray(w * h) { GRIS }
        val cara = PortraitMath.Face(x = 0.22f, y = 0.30f, radius = 0.18f, found = true)
        val edits = listOf(Edit.Portrait(strength = 1f, spotlight = 1f).withFace(cara))

        val (girado, gw, gh) = FrameMath.rotateQuarter(plano, w, h, 1)
        val px = girado.copyOf()
        FramePipeline.apply(px, gw, gh, EditStack(), edits, quarterTurns = 0)
        val (fx, _) = centroDelFoco(px, gw, gh)
        val deVerdad = cara.turned(1, w, h).x
        assertTrue(
            deVerdad - fx > 0.4f,
            "el fallo que se arregla deberia ser de casi medio ancho: foco en $fx, cara en $deVerdad"
        )
    }

    @Test
    fun `el look de Retrato tambien gira`() {
        // La cara entra por otra puerta cuando viene de un look: el detector se la pasa al
        // pipeline y la expansion la mete en la capa al vuelo. Tiene que girar igual, porque
        // es la misma cara medida sobre la misma foto sin girar.
        val w = 160
        val h = 120
        val plano = IntArray(w * h) { GRIS }
        val cara = PortraitMath.Face(x = 0.2f, y = 0.25f, radius = 0.18f, found = true)

        fun brilloEn(px: IntArray, cw: Int, ch: Int, fx: Float, fy: Float): Int {
            val x = (fx * cw).toInt().coerceIn(0, cw - 1)
            val y = (fy * ch).toInt().coerceIn(0, ch - 1)
            return px[y * cw + x] and 0xFF
        }

        val (girado, gw, gh) = FrameMath.rotateQuarter(plano, w, h, 1)
        val px = girado.copyOf()
        FramePipeline.apply(
            px, gw, gh, EditStack(), listOf(Edit.Look("portrait")),
            face = cara, quarterTurns = 1
        )
        val girada = cara.turned(1, w, h)
        val enLaCara = brilloEn(px, gw, gh, girada.x, girada.y)
        // Donde estaba el ovalo antes de arreglarlo: las mismas fracciones, sin girar.
        val dondeEstaba = brilloEn(px, gw, gh, cara.x, cara.y)
        assertTrue(
            enLaCara > dondeEstaba,
            "el look aclara en ${cara.x}/${cara.y} ($dondeEstaba) en vez de en " +
                "${girada.x}/${girada.y} ($enLaCara)"
        )
    }
}

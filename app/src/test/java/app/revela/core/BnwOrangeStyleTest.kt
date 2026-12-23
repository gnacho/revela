package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Filtro naranja y preajustes de revelado del blanco y negro (#74). */
class BnwOrangeStyleTest {

    private fun px(r: Int, g: Int, b: Int): Int =
        0xFF000000.toInt() or (r shl 16) or (g shl 8) or b

    private fun grayOf(filter: String, r: Int, g: Int, b: Int): Int {
        val pixels = intArrayOf(px(r, g, b))
        applyBnw(pixels, filter)
        return (pixels[0] shr 16) and 0xFF
    }

    @Test
    fun `todos los filtros reparten el mismo total`() {
        // Si un filtro sumara mas de uno, un gris medio saldria mas claro con ese filtro
        // que con los demas, y la fila de chips dejaria de comparar lo mismo.
        for (id in listOf("neutral", "red", "orange", "yellow", "green", "blue")) {
            val w = BnwFilters.byName(id)
            assertEquals(1f, w[0] + w[1] + w[2], 0.001f, "suma de $id")
        }
    }

    @Test
    fun `el naranja cae entre el rojo y el amarillo con un cielo`() {
        // Un cielo azul: el rojo lo hunde del todo, el amarillo lo baja poco.
        val cielo = Triple(90, 150, 230)
        val rojo = grayOf("red", cielo.first, cielo.second, cielo.third)
        val naranja = grayOf("orange", cielo.first, cielo.second, cielo.third)
        val amarillo = grayOf("yellow", cielo.first, cielo.second, cielo.third)
        assertTrue(rojo < naranja, "rojo=$rojo naranja=$naranja")
        assertTrue(naranja < amarillo, "naranja=$naranja amarillo=$amarillo")
    }

    @Test
    fun `el naranja deja la piel menos de tiza que el rojo`() {
        // Esa es la razon de ser del filtro de retrato: hunde el cielo casi como el rojo
        // pero sin dejar la cara en blanco.
        val piel = Triple(222, 170, 140)
        val rojo = grayOf("red", piel.first, piel.second, piel.third)
        val naranja = grayOf("orange", piel.first, piel.second, piel.third)
        assertTrue(naranja < rojo, "naranja=$naranja rojo=$rojo")
    }

    @Test
    fun `un filtro que no existe no revienta, se queda en neutro`() {
        assertEquals(
            grayOf("neutral", 100, 150, 200),
            grayOf("purpura", 100, 150, 200)
        )
    }

    @Test
    fun `el preajuste llano deja los valores de fabrica`() {
        // MUTACION: si alguien cambia los numeros de NEUTRAL, este test cae. El preajuste
        // llano tiene que reproducir EXACTAMENTE el render anterior a #74.
        val fabrica = Edit.Bnw()
        val llano = BnwStyle.applyTo(Edit.Bnw(), BnwStyle.NEUTRAL)
        assertEquals(fabrica.brightness, llano.brightness)
        assertEquals(fabrica.contrast, llano.contrast)
        assertEquals(fabrica.grain, llano.grain)
    }

    @Test
    fun `un preajuste rellena todos sus campos, no hereda`() {
        // Pulsar el mismo boton tiene que dar lo mismo venga de donde venga; si heredase
        // parte de lo anterior, el mismo chip daria resultados distintos.
        val sucio = Edit.Bnw(filter = "red", brightness = 0.9f, contrast = -0.4f, grain = 0.8f)
        for (id in BnwStyle.ids) {
            val desdeSucio = BnwStyle.applyTo(sucio, id)
            val desdeLimpio = BnwStyle.applyTo(Edit.Bnw(filter = "red"), id)
            assertEquals(desdeLimpio.brightness, desdeSucio.brightness, "brillo de $id")
            assertEquals(desdeLimpio.contrast, desdeSucio.contrast, "contraste de $id")
            assertEquals(desdeLimpio.grain, desdeSucio.grain, "grano de $id")
        }
    }

    @Test
    fun `el preajuste no toca el filtro de color`() {
        // Son dos preguntas distintas: con que cristal se tomo y como se revelo. Cielo
        // oscuro es la excepcion a proposito, y tiene su propio test.
        for (id in BnwStyle.ids - BnwStyle.DARKEN_SKY) {
            assertEquals("orange", BnwStyle.applyTo(Edit.Bnw(filter = "orange"), id).filter, id)
        }
    }

    @Test
    fun `cielo oscuro pone el filtro rojo, venga del filtro que venga`() {
        // #383: el sexto estilo de Snapseed. Sin restar azul el cielo no se oscurece.
        for (f in listOf("neutral", "orange", "blue")) {
            val e = BnwStyle.applyTo(Edit.Bnw(filter = f), BnwStyle.DARKEN_SKY)
            assertEquals("red", e.filter, f)
            assertTrue(e.contrast > 0f, "y algo de contraste: ${e.contrast}")
        }
    }

    @Test
    fun `la fila de estilos es la de Snapseed, en su orden`() {
        assertEquals(
            listOf(
                BnwStyle.NEUTRAL, BnwStyle.CONTRAST, BnwStyle.BRIGHT,
                BnwStyle.DARK, BnwStyle.FILM, BnwStyle.DARKEN_SKY
            ),
            BnwStyle.ids
        )
    }

    @Test
    fun `cielo oscuro hunde un cielo azul frente al llano`() {
        val llano = BnwStyle.applyTo(Edit.Bnw(), BnwStyle.NEUTRAL)
        val cielo = BnwStyle.applyTo(Edit.Bnw(), BnwStyle.DARKEN_SKY)
        assertTrue(
            grayOf(cielo.filter, 90, 150, 230) < grayOf(llano.filter, 90, 150, 230) - 15,
            "el azul tiene que bajar claramente"
        )
    }

    @Test
    fun `pelicula trae grano y los demas no`() {
        assertTrue(BnwStyle.applyTo(Edit.Bnw(), BnwStyle.FILM).grain > 0f)
        for (id in listOf(BnwStyle.NEUTRAL, BnwStyle.CONTRAST, BnwStyle.BRIGHT, BnwStyle.DARK, BnwStyle.DARKEN_SKY)) {
            assertEquals(0f, BnwStyle.applyTo(Edit.Bnw(), id).grain, id)
        }
    }

    @Test
    fun `claro sube el nivel y oscuro lo baja`() {
        val medio = intArrayOf(px(128, 128, 128))
        val claroEdit = BnwStyle.applyTo(Edit.Bnw(), BnwStyle.BRIGHT)
        val oscuroEdit = BnwStyle.applyTo(Edit.Bnw(), BnwStyle.DARK)
        val claro = intArrayOf(medio[0])
        val oscuro = intArrayOf(medio[0])
        applyBnw(claro, claroEdit.filter, claroEdit.brightness, claroEdit.contrast)
        applyBnw(oscuro, oscuroEdit.filter, oscuroEdit.brightness, oscuroEdit.contrast)
        val vClaro = (claro[0] shr 16) and 0xFF
        val vOscuro = (oscuro[0] shr 16) and 0xFF
        assertTrue(vClaro > 128, "claro=$vClaro")
        assertTrue(vOscuro < 128, "oscuro=$vOscuro")
    }
}

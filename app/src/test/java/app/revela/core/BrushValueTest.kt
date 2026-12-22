package app.revela.core

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * El pincel sobre el pixel: varias pinceladas, cada una con su intensidad, y el borrador
 * (#270).
 */
class BrushValueTest {

    private val w = 200
    private val h = 200

    private fun trazo(x: Float, y: Float, r: Float = 0.1f) =
        HealStroke(radiusNorm = r, xs = listOf(x), ys = listOf(y))

    private fun gris(v: Int) = IntArray(w * h) { (0xFF shl 24) or (v shl 16) or (v shl 8) or v }

    private fun luz(px: IntArray, fx: Float, fy: Float): Int =
        px[(fy * h).toInt() * w + (fx * w).toInt()] and 0xFF

    private fun pinta(dabs: List<BrushStrokes.Dab>, param: String = BrushMath.EXPOSURE): IntArray {
        val px = gris(120)
        BrushMath.applyValue(px, w, h, param, BrushMath.buildValue(dabs, w, h))
        return px
    }

    @Test
    fun `dos pinceladas separadas pintan las dos`() {
        val px = pinta(
            listOf(
                BrushStrokes.Dab(trazo(0.25f, 0.5f), 0.9f),
                BrushStrokes.Dab(trazo(0.75f, 0.5f), 0.9f)
            )
        )
        assertTrue(luz(px, 0.25f, 0.5f) > 125, "la primera zona no se aclaro")
        assertTrue(luz(px, 0.75f, 0.5f) > 125, "la segunda zona no se aclaro")
        assertEquals(120, luz(px, 0.5f, 0.1f), "el resto de la foto no se toca")
    }

    @Test
    fun `el mismo parametro puede ir fuerte en un sitio y flojo en otro`() {
        val px = pinta(
            listOf(
                BrushStrokes.Dab(trazo(0.25f, 0.5f), 1f),
                BrushStrokes.Dab(trazo(0.75f, 0.5f), 0.15f)
            )
        )
        val fuerte = luz(px, 0.25f, 0.5f)
        val flojo = luz(px, 0.75f, 0.5f)
        assertTrue(fuerte > flojo + 20, "fuerte $fuerte, flojo $flojo: tendrian que separarse")
        assertTrue(flojo > 120, "la floja tambien tiene que aclarar algo: $flojo")
    }

    @Test
    fun `una pincelada a cero borra lo que toca y solo eso`() {
        val ancha = BrushStrokes.Dab(trazo(0.5f, 0.5f, r = 0.4f), 1f)
        val solo = pinta(listOf(ancha))
        val borrada = pinta(listOf(ancha, BrushStrokes.Dab(trazo(0.35f, 0.5f, r = 0.08f), 0f)))

        assertTrue(luz(solo, 0.35f, 0.5f) > 125, "la zona a borrar tenia que estar pintada")
        assertEquals(
            120, luz(borrada, 0.35f, 0.5f),
            "donde pasa el borrador tiene que volver al valor original"
        )
        assertEquals(
            luz(solo, 0.65f, 0.5f), luz(borrada, 0.65f, 0.5f),
            "lo que el borrador no toca se queda como estaba"
        )
    }

    @Test
    fun `el borde de lo borrado no es peor que el del propio pincel`() {
        // El borrador usa el mismo perfil que el pincel, asi que su limite tiene que ser
        // igual de duro o de suave que el de una pincelada normal, nunca peor. Que ese
        // borde sea de por si un escalon de 0,25 de densidad es otra cosa, y tiene su
        // propia issue (#272): aqui solo se fija que borrar no lo empeora.
        fun maxSalto(px: IntArray): Int {
            var m = 0
            for (x in 0 until w - 1) {
                val a = px[(0.5f * h).toInt() * w + x] and 0xFF
                val b = px[(0.5f * h).toInt() * w + x + 1] and 0xFF
                m = maxOf(m, abs(a - b))
            }
            return m
        }
        // La comparacion tiene que ser entre el MISMO radio: desde #272 el borde se
        // reparte entre los pixeles que haya, asi que una pincelada estrecha tiene el borde
        // mas duro que una ancha y comparar 0,15 con 0,4 no diria nada.
        val ancha = BrushStrokes.Dab(trazo(0.5f, 0.5f, r = 0.4f), 1f)
        val sola = pinta(listOf(BrushStrokes.Dab(trazo(0.5f, 0.5f, r = 0.15f), 1f)))
        val borrada = pinta(listOf(ancha, BrushStrokes.Dab(trazo(0.5f, 0.5f, r = 0.15f), 0f)))
        assertTrue(
            maxSalto(borrada) <= maxSalto(sola),
            "borrar deja un salto de ${maxSalto(borrada)} y pintar uno de ${maxSalto(sola)}"
        )
    }

    @Test
    fun `repasar una zona la deja en el valor de la ultima pasada`() {
        // Y no en la suma de las dos: si se sumaran, dos pasadas flojas se dispararian.
        val sitio = trazo(0.5f, 0.5f, r = 0.2f)
        val unaFuerte = pinta(listOf(BrushStrokes.Dab(sitio, 0.4f)))
        val dosIguales = pinta(
            listOf(BrushStrokes.Dab(sitio, 0.4f), BrushStrokes.Dab(sitio, 0.4f))
        )
        assertEquals(
            luz(unaFuerte, 0.5f, 0.5f), luz(dosIguales, 0.5f, 0.5f),
            "dos pasadas del mismo valor no pueden sumar"
        )
    }

    @Test
    fun `repasar con otro valor cambia la zona a ese valor`() {
        val sitio = trazo(0.5f, 0.5f, r = 0.2f)
        val px = pinta(listOf(BrushStrokes.Dab(sitio, 1f), BrushStrokes.Dab(sitio, -1f)))
        assertTrue(
            luz(px, 0.5f, 0.5f) < 120,
            "la segunda pasada oscurecia: deberia mandar ella, y quedo en ${luz(px, 0.5f, 0.5f)}"
        )
    }

    @Test
    fun `una pincelada sola sale igual que con la cuenta anterior`() {
        // Compatibilidad byte a byte con lo guardado: todas las sesiones de antes de #270
        // tienen exactamente una pincelada por capa, porque la segunda borraba la primera.
        val stroke = HealStroke(
            radiusNorm = 0.18f,
            xs = listOf(0.3f, 0.4f, 0.5f),
            ys = listOf(0.5f, 0.52f, 0.5f)
        )
        for (param in BrushMath.PARAMS.map { it.first }) {
            for (amount in listOf(1f, 0.37f, -0.62f, -1f)) {
                val antes = gris(120)
                BrushMath.apply(
                    antes, w, h, param, amount, BrushMath.buildDensity(listOf(stroke), w, h)
                )
                val ahora = gris(120)
                BrushMath.applyValue(
                    ahora, w, h, param,
                    BrushMath.buildValue(listOf(BrushStrokes.Dab(stroke, amount)), w, h)
                )
                assertTrue(
                    antes.contentEquals(ahora),
                    "param $param con intensidad $amount no sale igual que antes"
                )
            }
        }
    }

    @Test
    fun `aclarar un blanco no desborda el canal`() {
        // (250 * 1.5) son 375, que no cabe en un byte: sin acotar, el desplazamiento de bits
        // se lleva el exceso al canal de al lado y el blanco sale de color.
        val px = IntArray(w * h) { (0xFF shl 24) or (250 shl 16) or (250 shl 8) or 250 }
        BrushMath.applyValue(
            px, w, h, BrushMath.EXPOSURE,
            BrushMath.buildValue(listOf(BrushStrokes.Dab(trazo(0.5f, 0.5f, r = 0.2f), 1f), ), w, h)
        )
        val p = px[(0.5f * h).toInt() * w + (0.5f * w).toInt()]
        assertEquals(255, (p shr 16) and 0xFF, "el rojo se salio de rango")
        assertEquals(255, (p shr 8) and 0xFF, "el verde se salio de rango")
        assertEquals(255, p and 0xFF, "el azul se salio de rango")
        assertEquals(0xFF, (p shr 24) and 0xFF, "el alfa se contamino")
    }

    @Test
    fun `saturar un color ya puro no se sale de rango`() {
        // Un azul puro saturado al maximo pide 481 en el azul y -29 en el rojo: los dos
        // fuera del byte. Sin acotar, el negativo se lleva por delante los demas canales y
        // hasta el alfa.
        val px = IntArray(w * h) { (0xFF shl 24) or 255 }
        BrushMath.applyValue(
            px, w, h, BrushMath.SATURATION,
            BrushMath.buildValue(listOf(BrushStrokes.Dab(trazo(0.5f, 0.5f, r = 0.2f), 1f)), w, h)
        )
        val p = px[(0.5f * h).toInt() * w + (0.5f * w).toInt()]
        assertEquals(0, (p shr 16) and 0xFF, "el rojo se fue por debajo de cero")
        assertEquals(255, p and 0xFF, "el azul tenia que toparse en 255")
        assertEquals(0xFF, (p shr 24) and 0xFF, "el alfa se contamino")
    }

    @Test
    fun `desaturar del todo deja la luminancia percibida`() {
        // El gris de un azul puro NO es la media de los tres canales: el ojo ve el azul
        // mucho mas oscuro que el verde, y el gris tiene que salir donde lo ve el ojo
        // (Rec. 601), no en el promedio aritmetico.
        val px = IntArray(w * h) { (0xFF shl 24) or 255 }
        BrushMath.applyValue(
            px, w, h, BrushMath.SATURATION,
            BrushMath.buildValue(listOf(BrushStrokes.Dab(trazo(0.5f, 0.5f, r = 0.2f), -1f)), w, h)
        )
        val p = px[(0.5f * h).toInt() * w + (0.5f * w).toInt()]
        assertEquals(29, p and 0xFF, "el azul puro tiene que desaturar a 29, no a la media 85")
    }

    @Test
    fun `la exposicion no tine`() {
        // Sube los tres canales por igual: un gris subido de exposicion sigue siendo gris.
        // Si solo escalara uno, el pincel pintaria de color donde se pasa.
        val px = pinta(listOf(BrushStrokes.Dab(trazo(0.5f, 0.5f, r = 0.2f), 0.6f)))
        val p = px[(0.5f * h).toInt() * w + (0.5f * w).toInt()]
        val r = (p shr 16) and 0xFF
        val g = (p shr 8) and 0xFF
        val b = p and 0xFF
        assertTrue(r > 120, "tenia que haber aclarado: $r")
        assertEquals(r, g, "el verde se quedo atras")
        assertEquals(r, b, "el azul se quedo atras")
    }

    @Test
    fun `la temperatura calienta el rojo y enfria el azul a la vez`() {
        // Es un balance: si solo subiera el rojo seria una tintada, no una temperatura.
        val px = IntArray(w * h) { (0xFF shl 24) or (120 shl 16) or (120 shl 8) or 120 }
        BrushMath.applyValue(
            px, w, h, BrushMath.TEMPERATURE,
            BrushMath.buildValue(listOf(BrushStrokes.Dab(trazo(0.5f, 0.5f, r = 0.2f), 0.8f)), w, h)
        )
        val p = px[(0.5f * h).toInt() * w + (0.5f * w).toInt()]
        assertTrue(((p shr 16) and 0xFF) > 120, "el rojo no subio")
        assertTrue((p and 0xFF) < 120, "el azul no bajo")
        assertEquals(120, (p shr 8) and 0xFF, "el verde no se toca")

        // Y sobre algo casi blanco el rojo pide 298, que no cabe en el byte.
        val claro = IntArray(w * h) { (0xFF shl 24) or (250 shl 16) or (250 shl 8) or 250 }
        BrushMath.applyValue(
            claro, w, h, BrushMath.TEMPERATURE,
            BrushMath.buildValue(listOf(BrushStrokes.Dab(trazo(0.5f, 0.5f, r = 0.2f), 0.8f)), w, h)
        )
        val q = claro[(0.5f * h).toInt() * w + (0.5f * w).toInt()]
        assertEquals(255, (q shr 16) and 0xFF, "el rojo se salio de rango")
        assertEquals(0xFF, (q shr 24) and 0xFF, "el alfa se contamino")

        // Y sobre algo casi negro el azul pide -28, que por abajo rompe igual.
        val oscuro = IntArray(w * h) { (0xFF shl 24) or (20 shl 16) or (20 shl 8) or 20 }
        BrushMath.applyValue(
            oscuro, w, h, BrushMath.TEMPERATURE,
            BrushMath.buildValue(listOf(BrushStrokes.Dab(trazo(0.5f, 0.5f, r = 0.2f), 0.8f)), w, h)
        )
        val z = oscuro[(0.5f * h).toInt() * w + (0.5f * w).toInt()]
        assertEquals(0, z and 0xFF, "el azul se fue por debajo de cero")
        assertEquals(0xFF, (z shr 24) and 0xFF, "el alfa se contamino")
    }

    @Test
    fun `dodge and burn pega mas fuerte que exposicion`() {
        // Son dos mandos distintos a proposito: exposicion es el ajuste fino y dodge & burn
        // es el de quemar y reservar, que tiene que notarse mas con el mismo valor. Si los
        // dos usaran la misma ganancia, tener los dos no tendria sentido.
        val dab = listOf(BrushStrokes.Dab(trazo(0.5f, 0.5f, r = 0.2f), 0.5f))
        val expo = pinta(dab, BrushMath.EXPOSURE)
        val dodge = pinta(dab, BrushMath.DODGE_BURN)
        assertTrue(
            luz(dodge, 0.5f, 0.5f) > luz(expo, 0.5f, 0.5f),
            "dodge ${luz(dodge, 0.5f, 0.5f)} no supera a exposicion ${luz(expo, 0.5f, 0.5f)}"
        )
    }

    @Test
    fun `una capa entera a cero deja la foto intacta`() {
        val px = pinta(
            listOf(
                BrushStrokes.Dab(trazo(0.3f, 0.5f), 0f),
                BrushStrokes.Dab(trazo(0.7f, 0.5f), 0f)
            )
        )
        assertTrue(px.contentEquals(gris(120)), "una capa sin fuerza no puede tocar nada")
    }

    @Test
    fun `los cuatro parametros responden por pincelada`() {
        // Sobre un color, no sobre gris: en un gris puro la saturacion no tiene nada que
        // mover y el test pasaria por el motivo equivocado.
        for (param in BrushMath.PARAMS.map { it.first }) {
            val px = IntArray(w * h) { (0xFF shl 24) or (160 shl 16) or (90 shl 8) or 70 }
            BrushMath.applyValue(
                px, w, h, param,
                BrushMath.buildValue(
                    listOf(
                        BrushStrokes.Dab(trazo(0.25f, 0.5f), 1f),
                        BrushStrokes.Dab(trazo(0.75f, 0.5f), 1f)
                    ),
                    w, h
                )
            )
            val izq = px[(0.5f * h).toInt() * w + (0.25f * w).toInt()]
            val der = px[(0.5f * h).toInt() * w + (0.75f * w).toInt()]
            val fuera = px[(0.1f * h).toInt() * w + (0.5f * w).toInt()]
            assertTrue(izq != fuera, "$param no pinto la primera zona")
            assertTrue(der != fuera, "$param no pinto la segunda zona")
        }
    }
}

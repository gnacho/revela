package app.revela.core

import app.revela.render.BaseImage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Balance de blancos automatico y por cuentagotas (#73). */
class WhiteBalanceMathTest {

    private fun px(r: Int, g: Int, b: Int): Int =
        0xFF000000.toInt() or (r shl 16) or (g shl 8) or b

    private fun image(w: Int, h: Int, fill: (Int, Int) -> Int): BaseImage {
        val pixels = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) pixels[y * w + x] = fill(x, y)
        return BaseImage(pixels, w, h)
    }

    /** Lo que la herramienta hace de verdad con esos dos numeros. */
    private fun applied(n: WhiteBalanceMath.Neutral, p: Int): Int {
        val pixels = intArrayOf(p)
        FramePipeline.apply(
            pixels, 1, 1, EditStack(),
            listOf(Edit.WhiteBalance(n.temperature, n.tint))
        )
        return pixels[0]
    }

    private fun cast(p: Int): Float {
        val r = (p shr 16) and 0xFF
        val b = p and 0xFF
        return (r - b).toFloat()
    }

    @Test
    fun `una luz ya neutra no mueve nada`() {
        val n = WhiteBalanceMath.fromIlluminant(128f, 128f, 128f)
        assertEquals(0f, n.temperature, 0.001f)
        assertEquals(0f, n.tint, 0.001f)
    }

    @Test
    fun `una luz calida pide enfriar y una fria pide calentar`() {
        // Bombilla: el iluminante es rojizo, asi que la correccion tiene que ir a frio.
        val calida = WhiteBalanceMath.fromIlluminant(190f, 150f, 110f)
        assertTrue(calida.temperature < 0f, "temperatura=${calida.temperature}")
        // Sombra azulada: al reves.
        val fria = WhiteBalanceMath.fromIlluminant(110f, 150f, 190f)
        assertTrue(fria.temperature > 0f, "temperatura=${fria.temperature}")
    }

    @Test
    fun `aplicar lo que sale deja el gris mas neutro que antes`() {
        // La prueba que importa: no que los numeros tengan buena pinta, sino que al
        // pasarlos por el pipeline de verdad la dominante baje.
        val gris = px(190, 150, 110)
        val n = WhiteBalanceMath.fromIlluminant(190f, 150f, 110f)
        val antes = kotlin.math.abs(cast(gris))
        val despues = kotlin.math.abs(cast(applied(n, gris)))
        assertTrue(despues < antes, "antes=$antes despues=$despues")
    }

    @Test
    fun `una dominante verde pide magenta`() {
        val verde = WhiteBalanceMath.fromIlluminant(140f, 180f, 140f)
        assertTrue(verde.tint > 0f, "tinte=${verde.tint}")
        val magenta = WhiteBalanceMath.fromIlluminant(180f, 140f, 180f)
        assertTrue(magenta.tint < 0f, "tinte=${magenta.tint}")
    }

    @Test
    fun `una dominante brutal se queda en el tope, no se desborda`() {
        val n = WhiteBalanceMath.fromIlluminant(250f, 40f, 10f)
        assertTrue(n.temperature >= -1f && n.temperature <= 1f, "temperatura=${n.temperature}")
        assertTrue(n.tint >= -1f && n.tint <= 1f, "tinte=${n.tint}")
    }

    @Test
    fun `el automatico corrige una foto con dominante calida`() {
        // Pared gris bajo bombilla, con algo de variedad para que no sea un color plano.
        val img = image(64, 64) { x, y ->
            val v = 90 + ((x + y) % 40)
            px(
                (v * 1.35f).toInt().coerceAtMost(240),
                v,
                (v * 0.7f).toInt()
            )
        }
        val n = WhiteBalanceMath.auto(img)
        assertTrue(n.temperature < -0.1f, "temperatura=${n.temperature}")
    }

    @Test
    fun `el automatico no estropea una foto que ya esta bien`() {
        val img = image(64, 64) { x, y ->
            val v = 60 + ((x * 3 + y) % 150)
            px(v, v, v)
        }
        val n = WhiteBalanceMath.auto(img)
        assertTrue(kotlin.math.abs(n.temperature) < 0.05f, "temperatura=${n.temperature}")
        assertTrue(kotlin.math.abs(n.tint) < 0.05f, "tinte=${n.tint}")
    }

    @Test
    fun `mundo gris solo se equivocaria con un sujeto de un solo color`() {
        // Tres cuartos de la foto son un sujeto verdoso bajo luz neutra. Mundo gris a
        // secas leeria "la luz es verde" y le quitaria el verde al sujeto. Al meter el
        // punto blanco, que mira lo mas claro (la pared gris del cuarto restante), la
        // correccion de verde se queda chica.
        //
        // El verde es flojo a proposito: con un cesped de verdad las dos lecturas se van
        // al tope del tinte y la comparacion no diria nada.
        val img = image(64, 64) { _, y ->
            if (y < 48) px(145, 155, 143) else px(200, 200, 200)
        }
        val n = WhiteBalanceMath.auto(img)
        val soloGris = WhiteBalanceMath.fromIlluminant(158.75f, 166.25f, 157.25f)
        assertTrue(soloGris.tint > 0.2f, "el caso tiene que notarse: ${soloGris.tint}")
        assertTrue(
            kotlin.math.abs(n.tint) < kotlin.math.abs(soloGris.tint),
            "combinado=${n.tint} mundogris=${soloGris.tint}"
        )
    }

    @Test
    fun `el tinte tiene tope y una dominante verde fuerte no se corrige del todo`() {
        // No es un fallo del estimador: la herramienta multiplica el verde por
        // 1 - 0,15 * tinte, asi que por encima del 15 % de exceso de verde el tinte se
        // queda en 1. Queda escrito para que nadie lo busque en el sitio equivocado.
        val n = WhiteBalanceMath.fromIlluminant(100f, 160f, 100f)
        assertEquals(1f, n.tint)
    }

    @Test
    fun `una foto entera quemada no inventa correccion`() {
        val img = image(32, 32) { _, _ -> px(255, 255, 255) }
        val n = WhiteBalanceMath.auto(img)
        assertEquals(0f, n.temperature)
        assertEquals(0f, n.tint)
    }

    @Test
    fun `una foto entera negra tampoco`() {
        val img = image(32, 32) { _, _ -> px(0, 0, 0) }
        val n = WhiteBalanceMath.auto(img)
        assertEquals(0f, n.temperature)
        assertEquals(0f, n.tint)
    }

    @Test
    fun `el cuentagotas mide donde se le dice`() {
        // Mitad izquierda calida, mitad derecha fria: tocar en cada una tiene que dar
        // correcciones de signo contrario.
        val img = image(64, 64) { x, _ ->
            if (x < 32) px(190, 150, 110) else px(110, 150, 190)
        }
        val izq = assertIs<WhiteBalanceMath.Pick.Ok>(WhiteBalanceMath.pick(img, 0.15f, 0.5f))
        val der = assertIs<WhiteBalanceMath.Pick.Ok>(WhiteBalanceMath.pick(img, 0.85f, 0.5f))
        assertTrue(izq.neutral.temperature < 0f, "izquierda=${izq.neutral.temperature}")
        assertTrue(der.neutral.temperature > 0f, "derecha=${der.neutral.temperature}")
    }

    @Test
    fun `un punto quemado se rechaza diciendo que esta quemado`() {
        val img = image(64, 64) { _, _ -> px(255, 255, 255) }
        val r = assertIs<WhiteBalanceMath.Pick.Failed>(WhiteBalanceMath.pick(img, 0.5f, 0.5f))
        assertEquals(WhiteBalanceMath.Problem.CLIPPED, r.problem)
    }

    @Test
    fun `un punto negro se rechaza diciendo que esta oscuro`() {
        val img = image(64, 64) { _, _ -> px(2, 2, 3) }
        val r = assertIs<WhiteBalanceMath.Pick.Failed>(WhiteBalanceMath.pick(img, 0.5f, 0.5f))
        assertEquals(WhiteBalanceMath.Problem.TOO_DARK, r.problem)
    }

    @Test
    fun `tocar fuera del borde no se sale del array`() {
        val img = image(16, 16) { _, _ -> px(140, 140, 140) }
        assertIs<WhiteBalanceMath.Pick.Ok>(WhiteBalanceMath.pick(img, -3f, -3f))
        assertIs<WhiteBalanceMath.Pick.Ok>(WhiteBalanceMath.pick(img, 4f, 4f))
    }

    @Test
    fun `el cuentagotas promedia un cuadrado, no un pixel suelto`() {
        // Un pixel de ruido rojo en medio de una pared gris no puede arrastrar la medida.
        val img = image(64, 64) { x, y ->
            if (x == 32 && y == 32) px(240, 20, 20) else px(150, 150, 150)
        }
        val r = assertIs<WhiteBalanceMath.Pick.Ok>(WhiteBalanceMath.pick(img, 0.5f, 0.5f))
        assertTrue(kotlin.math.abs(r.neutral.temperature) < 0.1f, "temperatura=${r.neutral.temperature}")
    }
}

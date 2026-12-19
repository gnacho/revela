package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Codificador de QR (#68).
 *
 * Lo que de verdad prueba esto son los tres ficheros de `resources/qr`: codigos generados
 * con `qrencode`, que es una implementacion de referencia independiente, en nivel M y modo
 * byte. Si un solo modulo sale distinto, el test falla. Un test que solo mirase la forma
 * del codigo pasaria con una correccion de errores mal calculada, y entonces el movil del
 * otro no leeria nada.
 */
class QrTest {

    /** Un codigo de referencia: su texto, su mascara y su matriz. */
    private class Golden(val text: String, val mask: Int, val rows: List<String>)

    private fun golden(name: String): Golden {
        val raw = javaClass.getResourceAsStream("/qr/$name.txt")!!
            .bufferedReader().readLines().filter { it.isNotEmpty() }
        return Golden(raw.first(), raw[1].toInt(), raw.drop(2))
    }

    /**
     * Se compara con la mascara FIJADA a la del codigo de referencia.
     *
     * Asi se compara todo lo que esta determinado por la norma: los datos, su correccion,
     * como se reparten por la matriz, los patrones y los bits de formato y de version. La
     * eleccion de mascara no entra porque qrencode y las reglas de la norma no coinciden
     * en uno de los tres, y es una eleccion libre mientras quede escrita en el formato.
     */
    private fun assertMatches(name: String) {
        val g = golden(name)
        val code = assertNotNull(Qr.encode(g.text, g.mask), "no se codifico $name")
        assertEquals(g.rows.size, code.size, "$name: tamano distinto")
        val mine = (0 until code.size).map { y ->
            (0 until code.size).joinToString("") { x -> if (code[x, y]) "1" else "0" }
        }
        val bad = (0 until code.size).filter { mine[it] != g.rows[it] }
        assertTrue(
            bad.isEmpty(),
            "$name: ${bad.size} filas distintas, la primera es la ${bad.firstOrNull()}\n" +
                "esperada ${g.rows.getOrNull(bad.firstOrNull() ?: 0)}\n" +
                "salio    ${mine.getOrNull(bad.firstOrNull() ?: 0)}"
        )
    }

    @Test
    fun `coincide con qrencode en la version 1`() {
        assertMatches("corto")
    }

    @Test
    fun `coincide con qrencode en la version 5`() {
        // Aqui ya hay patrones de alineacion, que en la version 1 no existen.
        assertMatches("medio")
    }

    @Test
    fun `coincide con qrencode en la version 16`() {
        // Version 16: la longitud ocupa 16 bits en vez de 8, los datos van repartidos en
        // dos grupos de bloques de distinto tamano y el codigo lleva su version escrita.
        assertMatches("largo")
    }

    @Test
    fun `elige la mascara que menos estorba`() {
        // Si la eleccion se saltara la puntuacion, esto cantaria: la que sale sin fijar
        // nada tiene que ser una de las ocho y la de menos penalizacion de todas.
        val texto = golden("medio").text
        val elegida = assertNotNull(Qr.encode(texto))
        val puntuaciones = (0..7).map { m ->
            m to Qr.penaltyOf(assertNotNull(Qr.encode(texto, m)))
        }
        val mejor = puntuaciones.minByOrNull { it.second }!!
        assertEquals(
            Qr.penaltyOf(assertNotNull(Qr.encode(texto, mejor.first))),
            Qr.penaltyOf(elegida),
            "la elegida no es la de menos penalizacion: $puntuaciones"
        )
    }

    @Test
    fun `el tamano crece de cuatro en cuatro`() {
        val uno = assertNotNull(Qr.encode("REVELA1:ABC"))
        assertEquals(21, uno.size)
        val cinco = assertNotNull(Qr.encode(golden("medio").text))
        assertEquals(37, cinco.size)
    }

    @Test
    fun `lo que no cabe se dice en vez de salir mal`() {
        // Mejor compartir como texto que escupir un codigo imposible de leer.
        assertNull(Qr.encode("x".repeat(2000)))
    }

    @Test
    fun `fuera de la matriz no hay modulos oscuros`() {
        // El margen blanco lo pinta quien dibuja, pero leer fuera no debe reventar.
        val code = assertNotNull(Qr.encode("REVELA1:ABC"))
        assertTrue(!code[-1, 0] && !code[0, -1] && !code[code.size, 0] && !code[0, code.size])
    }

    @Test
    fun `un texto vacio sigue dando un codigo`() {
        assertNotNull(Qr.encode(""), "un QR vacio es valido, aunque no sirva de nada")
    }

    @Test
    fun `el estilo exportado entra en un codigo`() {
        val stack = EditStack().apply {
            apply(Edit.Exposure(0.3f))
            apply(Edit.Curves(points = listOf(CurvePoint(0f, 0.1f), CurvePoint(1f, 0.9f))))
        }
        val texto = LookCodec.encode(CustomStyle("x", "Para el QR", stack.toJson()))
        val code = assertNotNull(Qr.encode(texto))
        assertTrue(code.size <= 17 + Qr.MAX_VERSION * 4)
    }
}

package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Formato de intercambio de un estilo (#68). */
class LookCodecTest {

    private fun style(name: String = "Mi look"): CustomStyle {
        val stack = EditStack().apply {
            apply(Edit.Exposure(0.25f))
            apply(Edit.Contrast(-0.1f))
            apply(Edit.Saturation(0.4f))
        }
        return CustomStyle(id = "x", name = name, editsJson = EditStack.editsJson(stack.edits))
    }

    @Test
    fun `lo que sale vuelve a entrar igual`() {
        val original = style()
        val result = LookCodec.decode(LookCodec.encode(original))
        val ok = assertIs<LookCodec.Result.Ok>(result)
        assertEquals(original.name, ok.style.name)
        assertEquals(original.editsJson, ok.style.editsJson)
    }

    @Test
    fun `el estilo importado es otro, no el mismo`() {
        // Dos moviles pueden tener el mismo estilo con distinto id sin pisarse.
        val original = style()
        val ok = assertIs<LookCodec.Result.Ok>(LookCodec.decode(LookCodec.encode(original)))
        assertTrue(ok.style.id != original.id, "el id tiene que ser nuevo")
        assertTrue(ok.style.id.isNotEmpty())
    }

    @Test
    fun `una pila de verdad se queda en dos tercios`() {
        // La razon de comprimir. Con dos o tres ajustes el texto sale mas largo que el
        // JSON, porque no hay nada que comprimir y el base64 anade un tercio; con una pila
        // de las que se guardan de verdad la cosa cambia.
        val original = bigStyle()
        val texto = LookCodec.encode(original)
        assertTrue(
            texto.length < original.editsJson.length * 2 / 3,
            "comprimido ${texto.length} contra json ${original.editsJson.length}"
        )
    }

    @Test
    fun `un nombre con acentos y emoji sobrevive`() {
        val original = style("Veranillo cálido \uD83C\uDF1E")
        val ok = assertIs<LookCodec.Result.Ok>(LookCodec.decode(LookCodec.encode(original)))
        assertEquals(original.name, ok.style.name)
    }

    @Test
    fun `un nombre con salto de linea no parte el cuerpo`() {
        // El nombre va en la primera linea: si su salto no se escapa, se come el json.
        val original = style("dos\nlineas")
        val ok = assertIs<LookCodec.Result.Ok>(LookCodec.decode(LookCodec.encode(original)))
        assertEquals("dos\nlineas", ok.style.name)
        assertEquals(original.editsJson, ok.style.editsJson)
    }

    @Test
    fun `un texto cualquiera no es un estilo`() {
        val r = LookCodec.decode("hola que tal")
        assertEquals(LookCodec.Problem.NOT_A_LOOK, assertIs<LookCodec.Result.Failed>(r).problem)
    }

    @Test
    fun `otra version del formato se distingue de la basura`() {
        // Un estilo exportado por una version futura no es un texto roto, y se dice.
        val r = LookCodec.decode("REVELA9:AAAA")
        assertEquals(LookCodec.Problem.WRONG_VERSION, assertIs<LookCodec.Result.Failed>(r).problem)
    }

    @Test
    fun `un texto cortado a la mitad se nota`() {
        // Lo que pasa de verdad al copiar y pegar en un chat.
        val entero = LookCodec.encode(style())
        val cortado = entero.substring(0, entero.length / 2)
        val r = LookCodec.decode(cortado)
        assertIs<LookCodec.Result.Failed>(r, "un texto cortado colo como bueno")
    }

    @Test
    fun `cambiar un caracter rompe la comprobacion`() {
        val entero = LookCodec.encode(style())
        val pos = entero.length - 5
        val malo = entero.substring(0, pos) +
            (if (entero[pos] == 'A') 'B' else 'A') + entero.substring(pos + 1)
        assertIs<LookCodec.Result.Failed>(LookCodec.decode(malo), "un byte cambiado colo")
    }

    @Test
    fun `una pila vacia no es un estilo`() {
        // Nunca se aplica medio estilo: o entra entero o no entra.
        val vacio = CustomStyle(id = "x", name = "nada", editsJson = EditStack().toJson())
        val r = LookCodec.decode(LookCodec.encode(vacio))
        assertEquals(LookCodec.Problem.BAD_STACK, assertIs<LookCodec.Result.Failed>(r).problem)
    }

    @Test
    fun `los espacios de alrededor no estorban`() {
        // Pegar desde un chat se trae saltos de linea delante y detras.
        val texto = LookCodec.encode(style())
        assertIs<LookCodec.Result.Ok>(LookCodec.decode("\n  $texto \n"))
    }

    @Test
    fun `un texto partido en lineas se vuelve a juntar`() {
        // Muchos clientes de correo parten los textos largos.
        val texto = LookCodec.encode(style())
        val partido = texto.chunked(40).joinToString("\n")
        assertIs<LookCodec.Result.Ok>(LookCodec.decode(partido))
    }

    @Test
    fun `el texto no lleva caracteres que un chat estropee`() {
        // Base64 de la variante de URL: nada de mas, barra ni igual.
        val texto = LookCodec.encode(style())
        val cuerpo = texto.removePrefix(LookCodec.PREFIX)
        assertTrue(
            cuerpo.all { it.isLetterOrDigit() || it == '-' || it == '_' },
            "aparecio un caracter fuera del alfabeto: $cuerpo"
        )
    }

    @Test
    fun `una pila grande sigue cabiendo en un qr`() {
        val texto = LookCodec.encode(bigStyle())
        assertTrue(Qr.encode(texto) != null, "no cupo en un QR: ${texto.length} caracteres")
    }

    @Test
    fun `un estilo dentro de un mensaje se encuentra`() {
        // Como llega de verdad por un chat.
        val texto = LookCodec.encode(style())
        assertIs<LookCodec.Result.Ok>(LookCodec.decode("mira este estilo: $texto"))
    }

    @Test
    fun `lo que venga detras del codigo no estorba`() {
        val texto = LookCodec.encode(style())
        val ok = assertIs<LookCodec.Result.Ok>(LookCodec.decode("$texto que te parece"))
        assertEquals("Mi look", ok.style.name)
    }

    private fun bigStyle(): CustomStyle {
        // Una pila de las gordas: casi todas las herramientas con valores raros, que es
        // lo que peor se comprime.
        val stack = EditStack().apply {
            apply(Edit.Exposure(0.137f))
            apply(Edit.Contrast(-0.419f))
            apply(Edit.Saturation(0.733f))
            apply(Edit.Highlights(-0.281f))
            apply(Edit.Shadows(0.642f))
            apply(Edit.Ambiance(0.159f))
            apply(Edit.WhiteBalance(temperature = -0.372f, tint = 0.218f))
            apply(
                Edit.Curves(
                    points = listOf(CurvePoint(0f, 0.07f), CurvePoint(0.43f, 0.61f), CurvePoint(1f, 0.94f)),
                    red = listOf(CurvePoint(0f, 0.11f), CurvePoint(1f, 0.89f))
                )
            )
            apply(Edit.Details(structure = 0.471f, sharpening = 0.329f))
            apply(Edit.TonalContrast())
            apply(Edit.Vignette())
            apply(Edit.Glow(0.512f))
            apply(Edit.Grain(0.237f, size = 0.681f, colour = true))
            apply(Edit.Hdr())
            apply(Edit.Drama())
            apply(Edit.Vintage())
        }
        return CustomStyle("x", "pila larga", EditStack.editsJson(stack.edits))
    }
}

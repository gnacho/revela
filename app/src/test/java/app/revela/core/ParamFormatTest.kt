package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Como se escribe el valor que el dedo mueve sobre la foto (#324).
 *
 * Lo que se vigila es el pacto con el panel: el indicador y el deslizador ensenan el MISMO
 * numero y tienen que escribirlo igual. Los decimales se comprueban con una expresion regular
 * en vez de con una cadena fija porque el separador lo pone el idioma del telefono ("0.5" o
 * "0,5"), igual que en el deslizador, y un test atado a uno de los dos se caeria en el otro.
 */
class ParamFormatTest {

    private val unDecimal = Regex("""^[+-]\d+[.,]\d$""")

    @Test
    fun `el porcentaje es entero y se trunca, como el deslizador`() {
        assertEquals("50", ParamFormat.percent(0f, 0.5f))
        assertEquals("100", ParamFormat.percent(0f, 1f))
        assertEquals("0", ParamFormat.percent(0f, 0f))
        // 0.749 es 74, no 75: `ParamSlider` corta, no redondea, y el indicador tiene que
        // cortar igual o los dos numeros se separarian en el ultimo paso del dedo.
        assertEquals("74", ParamFormat.percent(0f, 0.749f))
    }

    @Test
    fun `el signo del porcentaje solo aparece si el parametro puede ser negativo`() {
        // De 0 a 1 no hay nada de lo que distinguir un positivo, y por eso el deslizador no
        // pone el "+".
        assertEquals("44", ParamFormat.percent(0f, 0.44f))
        assertEquals("+44", ParamFormat.percent(-1f, 0.44f))
        assertEquals("-30", ParamFormat.percent(-1f, -0.3f))
        // Cero no lleva signo ni siquiera pudiendo ser negativo: `pct > 0` es falso.
        assertEquals("0", ParamFormat.percent(-1f, 0f))
        assertEquals("0", ParamFormat.percent(-1f, 0.004f))
    }

    @Test
    fun `el decimal lleva signo siempre, incluido el cero`() {
        assertTrue(unDecimal.matches(ParamFormat.decimal(0.5f)), ParamFormat.decimal(0.5f))
        assertTrue(ParamFormat.decimal(0.5f).startsWith("+"))
        assertTrue(ParamFormat.decimal(-0.7f).startsWith("-"))
        // `TonalSlider` mira `value >= 0`, asi que el cero sale con "+". Si el indicador lo
        // escribiera sin signo, el panel y la foto dirian cosas distintas del mismo cero.
        assertTrue(ParamFormat.decimal(0f).startsWith("+"), ParamFormat.decimal(0f))
        assertTrue(unDecimal.matches(ParamFormat.decimal(0f)))
    }

    @Test
    fun `cada parametro usa el formato de SU deslizador`() {
        // Los sesgos tonales van en decimal...
        assertEquals(
            ParamFormat.Style.DECIMAL,
            ParamFormat.styleOf(Tool.TONAL, ToolParams.SHADOWS)
        )
        assertEquals(
            ParamFormat.Style.DECIMAL,
            ParamFormat.styleOf(Tool.WHITE_BALANCE, ToolParams.TEMPERATURE)
        )
        assertEquals(
            ParamFormat.Style.DECIMAL,
            ParamFormat.styleOf(Tool.DETAILS, ToolParams.STRUCTURE)
        )
        // ...pero las protecciones del mismo panel de Contraste tonal van en porcentaje,
        // porque ahi el panel usa el otro deslizador.
        assertEquals(
            ParamFormat.Style.PERCENT,
            ParamFormat.styleOf(Tool.TONAL, ToolParams.SHADOW_PROTECT)
        )
        assertEquals(
            ParamFormat.Style.PERCENT,
            ParamFormat.styleOf(Tool.GLOW, ToolParams.INTENSITY)
        )
    }

    @Test
    fun `el mismo nombre de parametro puede escribirse distinto en dos herramientas`() {
        // `structure` es un sesgo tonal en Detalles y un "cuanto" en Selectivo. Por eso el
        // formato va por pareja y no por nombre suelto: con el nombre a secas, uno de los dos
        // paneles acabaria contradiciendo al indicador.
        assertEquals(
            ParamFormat.Style.DECIMAL,
            ParamFormat.styleOf(Tool.DETAILS, ToolParams.STRUCTURE)
        )
        assertEquals(
            ParamFormat.Style.PERCENT,
            ParamFormat.styleOf(Tool.SELECTIVE, ToolParams.STRUCTURE)
        )
    }

    @Test
    fun `text usa el formato que dice styleOf`() {
        val tonal = ParamFormat.text(Tool.TONAL, ToolParams.SHADOWS, -1f, 0.5f)
        assertTrue(unDecimal.matches(tonal), tonal)
        assertEquals("50", ParamFormat.text(Tool.GLOW, ToolParams.INTENSITY, 0f, 0.5f))
        assertEquals("+30", ParamFormat.text(Tool.BNW, ToolParams.CONTRAST, -1f, 0.3f))
    }

    @Test
    fun `ningun parametro en decimal esta mal escrito`() {
        // Una errata en un id dejaria el parametro en porcentaje sin romper nada, asi que
        // cada pareja de la lista tiene que existir de verdad en la herramienta que dice.
        val deTonal = ToolParams.ofTone(ColorMath.Adjustments()).map { it.id }
        val deWb = ToolParams.ofWhiteBalance(ColorMath.Adjustments()).map { it.id }
        val deDetalles = ToolParams.of(Edit.Details(structure = 0.1f, sharpening = 0.2f))
            .map { it.id }
        for ((toolId, paramId) in ParamFormat.DECIMAL_PARAMS) {
            val lista = when (toolId) {
                Tool.TONAL -> deTonal
                Tool.WHITE_BALANCE -> deWb
                Tool.DETAILS -> deDetalles
                else -> error("herramienta sin comprobar en el test: $toolId")
            }
            assertTrue(paramId in lista, "$toolId no tiene el parametro $paramId")
        }
    }
}

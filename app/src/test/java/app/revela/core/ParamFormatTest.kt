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
    fun `el angulo del desenfoque se escribe en grados y no en porcentaje`() {
        // Medido en el emulador antes de #326: con 56,9 grados dentro, el panel decia "31",
        // que es ese angulo contado sobre 180. El valor guardado no cambia, lo que cambia es
        // como se escribe.
        assertEquals(
            ParamFormat.Style.DEGREES,
            ParamFormat.styleOf(Tool.LENS_BLUR, ToolParams.ANGLE)
        )
        assertEquals("56\u00B0", ParamFormat.text(Tool.LENS_BLUR, ToolParams.ANGLE, 0f, 0.31622f))
        assertEquals("0\u00B0", ParamFormat.degrees(0f))
        assertEquals("90\u00B0", ParamFormat.degrees(0.5f))
        assertEquals("180\u00B0", ParamFormat.degrees(1f))
    }

    @Test
    fun `los grados se truncan, como los del resto de la app`() {
        // Girar y perspectiva escriben `toInt()`. Redondear aqui dejaria el mismo angulo con
        // un grado de diferencia segun por donde se mire.
        assertEquals("56\u00B0", ParamFormat.degrees(56.9f / 180f))
        assertEquals("44\u00B0", ParamFormat.degrees(44.99f / 180f))
    }

    @Test
    fun `el enderezado se lee con su signo, que dice hacia que lado gira`() {
        assertEquals("+7\u00B0", ParamFormat.signedDegrees(7.4f))
        assertEquals("-7\u00B0", ParamFormat.signedDegrees(-7.4f))
        assertEquals("0\u00B0", ParamFormat.signedDegrees(0f))
        // Medio grado hacia un lado no es "medio grado hacia el otro": truncar hacia cero deja
        // los dos en 0, que es lo que corresponde a un deslizador que escribe enteros.
        assertEquals("0\u00B0", ParamFormat.signedDegrees(-0.4f))
        assertEquals("0\u00B0", ParamFormat.signedDegrees(0.4f))
        // Trunca, no redondea, como el resto de los grados de la app.
        assertEquals("+7\u00B0", ParamFormat.signedDegrees(7.6f))
        assertEquals("-7\u00B0", ParamFormat.signedDegrees(-7.6f))
        assertEquals("+45\u00B0", ParamFormat.signedDegrees(45f))
        assertEquals("-45\u00B0", ParamFormat.signedDegrees(-45f))
    }

    @Test
    fun `el angulo es el unico parametro en grados`() {
        // Si manana otro parametro se escribiera en grados sin ser un angulo, o el angulo
        // dejara de estar, este test lo dice. La lista existe para ser corta.
        assertEquals(setOf(Tool.LENS_BLUR to ToolParams.ANGLE), ParamFormat.DEGREE_PARAMS)
        val delDesenfoque = ToolParams.of(
            Edit.LensBlur(
                shape = BlurShape.LINEAR, strength = 0.4f, radius = 0.3f,
                transition = 0.5f, angleDeg = 45f, vignette = 0.6f
            )
        ).map { it.id }
        assertTrue(ToolParams.ANGLE in delDesenfoque)
    }

    @Test
    fun `ningun parametro en decimal esta mal escrito`() {
        // Una errata en un id dejaria el parametro en porcentaje sin romper nada, asi que
        // cada pareja de la lista tiene que existir de verdad en la herramienta que dice.
        val deTonal = ToolParams.ofTone(ColorMath.Adjustments()).map { it.id }
        val deWb = ToolParams.ofWhiteBalance(ColorMath.Adjustments()).map { it.id }
        val deDetalles = ToolParams.of(Edit.Details(structure = 0.1f, sharpening = 0.2f))
            .map { it.id }
        val deDevelop = ToolParams.of(Edit.Develop()).map { it.id }
        for ((toolId, paramId) in ParamFormat.DECIMAL_PARAMS) {
            val lista = when (toolId) {
                Tool.TONAL -> deTonal
                Tool.WHITE_BALANCE -> deWb
                Tool.DETAILS -> deDetalles
                Tool.DEVELOP -> deDevelop
                else -> error("herramienta sin comprobar en el test: $toolId")
            }
            assertTrue(paramId in lista, "$toolId no tiene el parametro $paramId")
        }
    }

    @Test
    fun `el valor suelto del lector lleva su unidad pegada`() {
        // Sin unidad el lector diria "Brocha, 60" y 60 de que: el nombre va aparte y la
        // unidad tiene que viajar con el numero (#334).
        assertEquals("60%", ParamFormat.percentValue(60))
        assertEquals("0%", ParamFormat.percentValue(0))
        assertEquals("-40%", ParamFormat.percentValue(-40))
        // Los angulos van por `signedDegrees`, el mismo formato que escribe el panel (#345).
        assertEquals("+21\u00B0", ParamFormat.signedDegrees(21f))
        assertEquals("0\u00B0", ParamFormat.signedDegrees(0f))
        assertEquals("-30\u00B0", ParamFormat.signedDegrees(-30f))
    }

    @Test
    fun `el valor suelto dice lo mismo que el panel`() {
        // El panel escribe el numero con `toInt()` dentro de su cadena ("Brocha: %d%%"), asi
        // que el del lector tiene que salir del mismo entero y no de un redondeo distinto:
        // 0,129 es 12% en los dos sitios, no 12 en uno y 13 en el otro.
        for (v in listOf(0.02f, 0.079f, 0.129f, 0.3f, 0.999f)) {
            val delPanel = (v * 100).toInt()
            assertEquals("$delPanel%", ParamFormat.percentValue((v * 100).toInt()))
        }
        // Y los angulos salen del mismo sitio que el panel desde #345: un solo formato, con
        // el signo delante cuando el angulo es positivo, porque dice hacia que lado va.
        for (deg in listOf(-44.9f, -30f, -0.4f, 0f, 29.6f, 45f)) {
            val entero = deg.toInt()
            val esperado = if (entero > 0) "+$entero\u00B0" else "$entero\u00B0"
            assertEquals(esperado, ParamFormat.signedDegrees(deg))
        }
    }
}

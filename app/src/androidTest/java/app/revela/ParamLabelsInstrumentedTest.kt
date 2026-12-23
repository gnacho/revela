package app.revela

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.revela.core.BlurShape
import app.revela.core.ColorMath
import app.revela.core.Edit
import app.revela.core.Tool
import app.revela.core.ToolParams
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Que cada parametro del gesto tenga SU nombre, y no el de otro (#318).
 *
 * [paramLabelRes] acaba en un `else` que devuelve "Intensidad", porque un `when` sobre
 * cadenas tiene que acabar en algo. Ese else es la trampa: anadir un parametro y olvidar su
 * etiqueta no rompe la compilacion, solo deja el menu diciendo "Intensidad" dos veces, y eso
 * no se ve en ningun test de JVM porque hace falta un `Context` para resolver un recurso.
 *
 * Asi que aqui se comprueba lo unico que delata al else: dentro de una herramienta, dos
 * parametros no pueden llamarse igual.
 */
@RunWith(AndroidJUnit4::class)
class ParamLabelsInstrumentedTest {

    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext

    private val capas: List<Edit> = listOf(
        Edit.Portrait(), Edit.Noir(), Edit.Hdr(), Edit.Glow(), Edit.Grain(),
        Edit.GrainyFilm(), Edit.Drama(), Edit.Vintage(), Edit.Retrolux(),
        Edit.Grunge(), Edit.Bnw(), Edit.Details(), Edit.Vignette(),
        Edit.LensBlur(shape = BlurShape.CIRCULAR),
        Edit.LensBlur(shape = BlurShape.LINEAR)
    )

    @Test
    fun cada_parametro_tiene_nombre_propio_dentro_de_su_herramienta() {
        for (capa in capas) {
            val ids = ToolParams.of(capa).map { it.id }
            val nombres = ids.map { ctx.getString(paramLabelRes(capa.toolId, it)) }
            assertEquals(
                nombres.size, nombres.toSet().size,
                "${capa.toolId} (${capa.javaClass.simpleName}) repite nombre en $nombres"
            )
            assertTrue(nombres.all { it.isNotBlank() }, "${capa.toolId} tiene una etiqueta vacia")
        }
    }

    @Test
    fun el_contraste_tonal_y_el_balance_de_blancos_tambien() {
        val tono = ToolParams.ofTone(ColorMath.Adjustments())
            .map { ctx.getString(paramLabelRes(Tool.TONAL, it.id)) }
        assertEquals(tono.size, tono.toSet().size, "contraste tonal repite nombre en $tono")

        val wb = ToolParams.ofWhiteBalance(ColorMath.Adjustments())
            .map { ctx.getString(paramLabelRes(Tool.WHITE_BALANCE, it.id)) }
        assertEquals(wb.size, wb.toSet().size, "balance de blancos repite nombre en $wb")
    }

    @Test
    fun el_retrato_llama_a_lo_suyo_como_su_panel() {
        // El mismo `smoothing` es "Suavizar piel" en Retrato y "Suavizado" en HDR: el menu
        // del gesto tiene que decir lo que dice el deslizador de al lado, no unificarlo.
        assertEquals(
            ctx.getString(R.string.skin_smoothing),
            ctx.getString(paramLabelRes(Tool.PORTRAIT, ToolParams.SMOOTHING))
        )
        assertEquals(
            ctx.getString(R.string.smoothing),
            ctx.getString(paramLabelRes(Tool.HDR, ToolParams.SMOOTHING))
        )
    }

    @Test
    fun la_vineta_distingue_el_brillo_de_fuera_del_de_dentro() {
        val v = ToolParams.ofVignette(Edit.Vignette())
            .map { ctx.getString(paramLabelRes(Tool.VIGNETTE, it.id)) }
        assertEquals(
            listOf(
                ctx.getString(R.string.outer_brightness),
                ctx.getString(R.string.inner_brightness)
            ),
            v
        )
    }
}

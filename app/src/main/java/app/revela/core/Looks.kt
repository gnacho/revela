package app.revela.core

import androidx.annotation.StringRes
import app.revela.R

/**
 * Estilos propios: recetas que se acumulan sobre la pila (#159).
 *
 * Un look tiene dos mitades. Los cuatro deltas de color se SUMAN a los ajustes globales que
 * ya haya, y los resuelve [EffectiveAdjustments] sin tocar la pila. Las [layers] son capas
 * de efecto completas (estructura, resplandor, vineta, grano, curvas) que [LookExpansion]
 * mete en la lista de edits justo detras del look.
 *
 * ## Por que las capas no se guardan en la pila
 *
 * Porque lo que se guarda es `{"type":"look","id":"calido"}`, un identificador, y asi tiene
 * que seguir siendo: ocupa catorce bytes, viaja en un QR y se puede reinterpretar. Si al
 * aplicar un look se volcasen sus capas en la pila, el usuario acabaria con ocho capas
 * sueltas que no sabria que vinieron juntas, no podria quitar el look de una vez, y el
 * codigo compartido pesaria lo que pesa una pila entera.
 *
 * ## Las recetas existentes no se tocan
 *
 * Los siete looks de siempre se quedan con sus cuatro floats y sin capas, a proposito: una
 * sesion guardada con `calido` tiene que abrirse exactamente como se guardo, y no hay
 * version de formato que permita distinguir una receta vieja de una nueva. Lo rico va en
 * ids nuevos.
 */
enum class Look(
    val id: String,
    @StringRes val labelRes: Int,
    val dExposure: Float,
    val dContrast: Float,
    val dSaturation: Float,
    val dTemperature: Float,
    /** Capas de efecto que aporta el look, en el orden en que se aplican. */
    val layers: List<Edit> = emptyList()
) {
    NONE("none", R.string.look_none, 0f, 0f, 0f, 0f),
    CALIDO("calido", R.string.look_warm, 0.05f, 0.05f, 0.1f, 0.35f),
    FRIO("frio", R.string.look_cool, 0f, 0.05f, 0.05f, -0.3f),
    VIBRANTE("vibrante", R.string.look_vibrant, 0.05f, 0.15f, 0.35f, 0f),
    BYN("byn", R.string.tool_bnw, 0f, 0.2f, -1f, 0f),
    SUAVE("suave", R.string.look_soft, 0.1f, -0.15f, -0.05f, 0.05f),
    PELICULA("pelicula", R.string.look_film, 0f, 0.1f, -0.15f, 0.15f),

    // Los once de Snapseed. Sus nombres se mantienen, como todos los de la app, y sus
    // recetas son capas de verdad y no cuatro numeros.
    PORTRAIT(
        "portrait", R.string.look_portrait, 0.1f, -0.05f, 0f, 0.08f,
        layers = listOf(
            Edit.Portrait(strength = 0.45f, smoothing = 0.4f, eyes = 0.3f, spotlight = 0.25f),
            Edit.Details(structure = -0.1f, sharpening = 0.15f)
        )
    ),
    SMOOTH(
        "smooth", R.string.look_smooth, 0.05f, -0.1f, -0.05f, 0.05f,
        layers = listOf(
            Edit.Glow(strength = 0.3f, saturation = -0.1f, warmth = 0.2f),
            Edit.Details(structure = -0.2f)
        )
    ),
    POP(
        "pop", R.string.look_pop, 0f, 0.2f, 0.3f, 0f,
        layers = listOf(
            Edit.Details(structure = 0.35f, sharpening = 0.2f),
            Edit.TonalContrast(shadows = 0.2f, midtones = 0.25f, highlights = 0.2f, shadowProtect = 0.2f)
        )
    ),
    ACCENTUATE(
        "accentuate", R.string.look_accentuate, 0.05f, 0.1f, 0.1f, 0.1f,
        layers = listOf(
            Edit.Details(structure = 0.2f),
            Edit.Vignette(strength = 0.3f)
        )
    ),
    FADED_GLOW(
        "faded_glow", R.string.look_faded_glow, 0.12f, -0.2f, -0.2f, 0.12f,
        layers = listOf(
            Edit.Glow(strength = 0.45f, saturation = -0.2f, warmth = 0.25f),
            // El negro levantado es lo que hace que un desvaido sea un desvaido.
            Edit.Curves(
                points = listOf(
                    CurvePoint(0f, 0.12f),
                    CurvePoint(0.5f, 0.55f),
                    CurvePoint(1f, 0.95f)
                )
            )
        )
    ),
    MORNING(
        "morning", R.string.look_morning, 0.15f, -0.1f, -0.1f, 0.25f,
        layers = listOf(
            Edit.Glow(strength = 0.25f, warmth = 0.4f),
            Edit.Curves(points = listOf(CurvePoint(0f, 0.08f), CurvePoint(0.55f, 0.6f), CurvePoint(1f, 1f)))
        )
    ),
    BRIGHT(
        "bright", R.string.look_bright, 0.3f, 0.05f, 0.1f, 0.05f,
        layers = listOf(
            Edit.TonalContrast(highlights = 0.15f, midtones = 0.2f, highlightProtect = 0.35f),
            Edit.Details(sharpening = 0.1f)
        )
    ),
    FINE_ART(
        "fine_art", R.string.look_fine_art, 0f, 0.25f, -1f, 0f,
        layers = listOf(
            Edit.Bnw(filter = "neutral", contrast = 0.25f),
            Edit.Details(structure = 0.3f),
            Edit.Vignette(strength = 0.25f)
        )
    ),
    PUSH(
        "push", R.string.look_push, -0.05f, 0.35f, 0.15f, -0.05f,
        layers = listOf(
            Edit.TonalContrast(shadows = 0.35f, midtones = 0.3f, highlights = 0.25f, shadowProtect = 0.15f),
            Edit.Details(structure = 0.25f),
            Edit.Grain(strength = 0.2f, size = 0.3f)
        )
    ),
    STRUCTURE(
        "structure", R.string.look_structure, 0f, 0.1f, -0.1f, 0f,
        layers = listOf(
            Edit.Details(structure = 0.6f, sharpening = 0.25f),
            Edit.TonalContrast(midtones = 0.2f, shadowProtect = 0.25f, highlightProtect = 0.25f)
        )
    ),
    SILHOUETTE(
        "silhouette", R.string.look_silhouette, -0.25f, 0.3f, 0.1f, 0f,
        layers = listOf(
            // Las sombras al suelo y las luces intactas: eso es una silueta.
            Edit.Curves(points = listOf(CurvePoint(0f, 0f), CurvePoint(0.45f, 0.2f), CurvePoint(1f, 1f))),
            Edit.Vignette(strength = 0.35f)
        )
    );

    companion object {
        fun byId(id: String): Look = entries.firstOrNull { it.id == id } ?: NONE
    }
}

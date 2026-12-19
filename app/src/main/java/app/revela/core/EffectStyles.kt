package app.revela.core

/**
 * Estilos de HDR, brillo glamuroso y formas de desenfoque (#40).
 *
 * Un estilo no es un atajo que rellena deslizadores: es un parametro mas del render.
 * Si solo precargase valores, guardar su nombre en la pila sobraria, porque los
 * propios valores ya lo dirian todo. Aqui lo que cambia es la ESCALA espacial y el
 * reparto entre contraste local y relleno, que ningun deslizador expone.
 */
object HdrStyle {
    const val NATURE = "nature"
    const val PEOPLE = "people"
    const val FINE = "fine"
    const val STRONG = "strong"

    /** El de fabrica reproduce el render anterior a #40 (los tres factores a 1). */
    const val DEFAULT = NATURE

    val ids = listOf(NATURE, PEOPLE, FINE, STRONG)

    /**
     * @param radiusScale escala del radio del desenfoque con el que se mide el contraste
     *   local: grande = trabaja sobre masas, pequeno = sobre el detalle.
     * @param gainScale cuanto se refuerza esa diferencia.
     * @param liftScale cuanto relleno de luz se mete en las sombras.
     */
    data class Spec(val radiusScale: Float, val gainScale: Float, val liftScale: Float)

    fun spec(id: String): Spec = when (id) {
        // Pieles: radio grande para que el refuerzo no coja el poro y no salgan halos
        // alrededor del pelo, con menos ganancia porque una cara aguanta poco HDR.
        PEOPLE -> Spec(radiusScale = 2.2f, gainScale = 0.70f, liftScale = 0.80f)
        // Detalle fino: radio corto, que es donde viven la textura y el grano.
        FINE -> Spec(radiusScale = 0.45f, gainScale = 1.25f, liftScale = 0.60f)
        // El de toda la vida, llevado lejos.
        STRONG -> Spec(radiusScale = 1f, gainScale = 1.80f, liftScale = 1.40f)
        // Paisaje: el equilibrio de partida.
        else -> Spec(radiusScale = 1f, gainScale = 1f, liftScale = 1f)
    }
}

/** Estilos del brillo glamuroso: cambian el tamano del halo y de que color es. */
object GlowStyle {
    const val SOFT = "soft"
    const val WIDE = "wide"
    const val FINE = "fine"
    const val WARM = "warm"
    const val COOL = "cool"

    /** El de fabrica reproduce el render anterior a #40. */
    const val DEFAULT = SOFT

    val ids = listOf(SOFT, WIDE, FINE, WARM, COOL)

    /**
     * @param radiusScale escala del halo.
     * @param tintR multiplicador del rojo de la capa difuminada ANTES de la mezcla.
     * @param tintB idem del azul. El verde se deja quieto: mover los tres equivaldria a
     *   subir la intensidad, no a tenir.
     */
    data class Spec(val radiusScale: Float, val tintR: Float, val tintB: Float)

    fun spec(id: String): Spec = when (id) {
        WIDE -> Spec(radiusScale = 2.5f, tintR = 1f, tintB = 1f)
        FINE -> Spec(radiusScale = 0.40f, tintR = 1f, tintB = 1f)
        WARM -> Spec(radiusScale = 1.40f, tintR = 1.12f, tintB = 0.88f)
        COOL -> Spec(radiusScale = 1.40f, tintR = 0.88f, tintB = 1.12f)
        else -> Spec(radiusScale = 1f, tintR = 1f, tintB = 1f)
    }
}

/** Forma de la zona nitida del desenfoque de lente. */
object BlurShape {
    const val CIRCULAR = "circular"
    const val ELLIPTICAL = "elliptical"
    const val LINEAR = "linear"

    val ids = listOf(CIRCULAR, ELLIPTICAL, LINEAR)

    /** Proporcion ancho/alto de la elipse; el circulo es el caso 1:1. */
    const val ELLIPSE_ASPECT = 2.2f
}

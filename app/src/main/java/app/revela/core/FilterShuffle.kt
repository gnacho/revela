package app.revela.core

import kotlin.random.Random

/**
 * Barajado completo de Grunge y Retrolux (#425).
 *
 * Snapseed: "toca el dado para obtener un efecto retro/grunge completamente aleatorio". Antes
 * el boton solo cambiaba la semilla, asi que el estilo y los deslizadores se quedaban como
 * estaban y dos barajadas de Grunge con la textura a cero no movian ni un pixel. Aqui el
 * barajado sortea el estilo, cada deslizador dentro de su tope y la semilla, todo de una vez,
 * y devuelve la capa completa: al aplicarla queda UN solo paso de deshacer y el resultado se
 * puede volver a leer de la pila.
 *
 * Es una funcion pura de [Random]: la misma secuencia de extracciones da la misma capa, que es
 * lo que el test de determinismo comprueba. La interfaz pasa un [Random] nuevo en cada toque.
 */
object FilterShuffle {

    /**
     * Tope de los deslizadores con signo al barajar. Sortear en todo el rango -1..1 daba
     * combinaciones quemadas (brillo y contraste a la vez cerca del tope) que nadie usaria:
     * el dado de Snapseed da looks aprovechables, asi que se sortea en una franja moderada.
     */
    const val MILD = 0.35f

    private fun span(random: Random, lo: Float, hi: Float): Float = lo + random.nextFloat() * (hi - lo)

    /**
     * Una capa de Grunge con estilo numerado, deslizadores y semilla sorteados (#425).
     *
     * El estilo sale SIEMPRE numerado (de 1 a [GrungeStyle.STYLE_COUNT]), que es el "efecto
     * grunge completamente aleatorio" del dado de Snapseed: el estilo con nombre no pinta
     * cuando hay numero, asi que se deja en el de fabrica.
     */
    @Suppress("MagicNumber")
    fun grunge(random: Random): Edit.Grunge = Edit.Grunge(
        strength = span(random, 0.3f, 0.8f),
        brightness = span(random, -MILD, MILD),
        contrast = span(random, -MILD, MILD),
        texture = span(random, 0.2f, 0.8f),
        saturation = span(random, -MILD, MILD),
        blur = span(random, 0f, 0.3f),
        seed = random.nextInt(),
        style = GrungeStyle.DEFAULT,
        styleNumber = random.nextInt(GrungeStyle.STYLE_COUNT) + 1
    )

    /**
     * Una capa de Retrolux con estilo con nombre, deslizadores y semilla sorteados (#425).
     *
     * Retrolux no tiene variacion numerada: su estilo es uno de los ocho con nombre, y eso es
     * lo que se sortea, junto a los seis deslizadores y la semilla.
     */
    @Suppress("MagicNumber")
    fun retrolux(random: Random): Edit.Retrolux = Edit.Retrolux(
        strength = span(random, 0.3f, 0.8f),
        brightness = span(random, -MILD, MILD),
        saturation = span(random, -MILD, MILD),
        contrast = span(random, -MILD, MILD),
        scratches = span(random, 0f, 0.7f),
        leaks = span(random, 0f, 0.7f),
        seed = random.nextInt(),
        style = RetroluxStyle.ids[random.nextInt(RetroluxStyle.ids.size)]
    )
}

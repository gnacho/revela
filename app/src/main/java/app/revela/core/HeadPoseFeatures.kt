package app.revela.core

import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Los tres retoques de la cara que faltaban en Head pose (#264): tamano de la pupila,
 * sonrisa y distancia focal.
 *
 * La herramienta solo giraba la cabeza. La referencia tiene cuatro mandos y aqui habia
 * uno, asi que los otros tres no estaban ni en el modelo. Los tres son campos de
 * desplazamiento sobre la MISMA malla que ya levanta [HeadPoseMath] para el giro, de modo
 * que lo unico nuevo es la cuenta de cuanto se mueve cada punto, y eso es lo que vive
 * aqui, fuera del bucle de pixeles, para poder fijarlo con pruebas.
 *
 * Convenio de TODO el fichero, el mismo que [HeadPoseMath]:
 *
 * - Las coordenadas van en ANCHOS: la x en fracciones del ancho tal cual y la y
 *   multiplicada por la proporcion del lienzo. Asi "distancia" y "perpendicular"
 *   significan lo mismo en los dos ejes aunque la foto no sea cuadrada.
 * - Lo que se devuelve es el movimiento del CONTENIDO, no el de la muestra: quien pinta
 *   hace `src(p - d)`, de modo que un `d` hacia fuera estira la imagen hacia fuera.
 * - Las cantidades van de -1 a 1 y el 0 es "no tocar". Cualquier sesion guardada antes de
 *   esto no las lleva, se leen como 0 y la foto sale igual que siempre.
 *
 * Las escalas estan todas atadas a la distancia entre los ojos, que es la unica medida
 * fiable de "como de grande es esta cara" que hay sin un detector: los tres efectos tenian
 * que funcionar igual en un retrato de cerca y en una cara pequena dentro de un grupo.
 */
object HeadPoseFeatures {

    /** Movimiento del contenido en un punto, en anchos. */
    data class Disp(val dx: Float, val dy: Float) {
        operator fun plus(o: Disp) = Disp(dx + o.dx, dy + o.dy)

        companion object {
            val ZERO = Disp(0f, 0f)
        }
    }

    /**
     * Hasta donde llega el retoque del ojo, en distancias interoculares.
     *
     * Un ojo entero mide alrededor de un tercio de lo que separa a los dos, asi que 0,38
     * coge el ojo y poco mas. Pasarse de aqui empieza a mover la ceja y el pomulo, que es
     * justo lo que delata el truco.
     */
    const val PUPIL_RADIUS = 0.38f

    /** Lo que se estira el ojo con el mando al maximo: un 35% de su tamano. */
    const val PUPIL_GAIN = 0.35f

    /** Hasta donde llega la sonrisa: la boca es ancha, mas que un ojo. */
    const val SMILE_RADIUS = 0.75f

    /** Cuanto suben las comisuras con el mando al maximo, en distancias interoculares. */
    const val SMILE_GAIN = 0.10f

    /**
     * Desde donde deja de contar el ancho de la boca para la sonrisa.
     *
     * La comisura esta mas o menos a un tercio del radio; de ahi para fuera ya no es boca
     * y no tiene sentido subir mas, solo que el efecto se mantenga y se apague por el
     * decaimiento radial.
     */
    const val SMILE_CORNER = 0.6f

    /** La cara entera, el mismo radio con el que [HeadPoseMath] reparte el giro. */
    const val FOCAL_RADIUS = 2.2f

    /** Cuanto se estira la cara con el mando al maximo. */
    const val FOCAL_GAIN = 0.35f

    /** Cuantas celdas de malla tiene que haber dentro del radio del efecto mas pequeno. */
    const val CELLS_PER_RADIUS = 6f

    /** La malla de siempre, la que basta para el giro. */
    const val MESH_MIN = 24

    /**
     * Tope de la malla.
     *
     * Protege del caso degenerado: una cara diminuta dentro de un grupo pide una malla
     * absurda y el coste va con el cuadrado. En 192 son 37.000 puntos, unos pocos
     * milisegundos, y es la ultima resolucion con la que todavia se ve un ojo de 1/700 del
     * ancho.
     */
    const val MESH_MAX = 192

    /**
     * Cuantas divisiones necesita la malla de desplazamiento para que no se coma el efecto
     * mas fino que haya activo.
     *
     * El giro reparte el movimiento por toda la cara, un radio de mas de dos distancias
     * interoculares, y con 24 divisiones sobraba. Un ojo es veinte veces mas pequeno: en un
     * retrato de grupo cabe dentro de UNA celda, y lo que la malla no resuelve se promedia
     * con los ceros de alrededor y desaparece. Por eso la malla ya no es fija.
     *
     * [smallestRadius] es el radio del efecto mas fino, en fracciones de ancho, y [aspect]
     * la proporcion del lienzo: la malla divide los dos ejes en el mismo numero de trozos,
     * asi que en una foto vertical la celda es mas alta que ancha y manda su lado mayor.
     */
    fun meshResolution(smallestRadius: Float, aspect: Float): Int {
        if (!smallestRadius.isFinite() || smallestRadius <= 0f) return MESH_MAX
        val lado = if (aspect.isFinite() && aspect > 1f) aspect else 1f
        val g = kotlin.math.ceil(CELLS_PER_RADIUS * lado / smallestRadius).toInt()
        return g.coerceIn(MESH_MIN, MESH_MAX)
    }

    /**
     * El radio del efecto mas fino que [edit] tiene encendido, en fracciones de ancho.
     *
     * Lo que no esta tocado no cuenta: subir la malla por un efecto que esta a cero seria
     * pagar el coste sin motivo.
     */
    fun smallestRadius(edit: Edit.HeadPose, eyeDist: Float): Float {
        var r = FOCAL_RADIUS * eyeDist
        if (edit.pupilSize != 0f) r = min(r, PUPIL_RADIUS * eyeDist)
        if (edit.smile != 0f) r = min(r, SMILE_RADIUS * eyeDist)
        return r
    }

    /**
     * El tamano del ojo centrado en ([eyeX], [eyeY]).
     *
     * Un escalado radial y nada mas: el contenido se aparta del centro del ojo (lo agranda)
     * o se acerca (lo encoge), con el empujon apagandose hacia el borde para que no quede
     * un escalon donde acaba el circulo.
     *
     * El perfil es `1 - t²`, que ademas de suave mantiene el mapa radial creciente: el
     * radio de salida vale `r · (1 - A(1 - t²))` y su derivada es `1 - A + 3At²`, positiva
     * para todo `A < 1`. Con [PUPIL_GAIN] en 0,35 queda lejos del valor en el que la imagen
     * se plegaria sobre si misma.
     */
    fun pupil(
        px: Float,
        py: Float,
        eyeX: Float,
        eyeY: Float,
        eyeDist: Float,
        amount: Float
    ): Disp {
        if (amount == 0f || eyeDist <= 0f) return Disp.ZERO
        val r = PUPIL_RADIUS * eyeDist
        val dx = px - eyeX
        val dy = py - eyeY
        val d = sqrt(dx * dx + dy * dy)
        if (d >= r) return Disp.ZERO
        val t = d / r
        val s = amount * PUPIL_GAIN * (1f - t * t)
        return Disp(dx * s, dy * s)
    }

    /**
     * La sonrisa, centrada en la boca.
     *
     * Lo que sube son las COMISURAS: el desplazamiento va hacia la frente y crece con lo
     * lejos que este el punto del centro de la boca medido a lo largo del eje de los ojos.
     * Subir la boca entera a plomo no es sonreir, es mover la boca.
     *
     * ([ojoX], [ojoY]) es el eje de los ojos y ([abajoX], [abajoY]) su perpendicular hacia
     * la barbilla, los dos unitarios: vienen dados en vez de deducirse aqui porque la
     * cabeza puede estar inclinada y "arriba" es arriba de la CARA, no del lienzo.
     */
    @Suppress("LongParameterList")
    fun smile(
        px: Float,
        py: Float,
        mouthX: Float,
        mouthY: Float,
        ojoX: Float,
        ojoY: Float,
        abajoX: Float,
        abajoY: Float,
        eyeDist: Float,
        amount: Float
    ): Disp {
        if (amount == 0f || eyeDist <= 0f) return Disp.ZERO
        val r = SMILE_RADIUS * eyeDist
        val dx = px - mouthX
        val dy = py - mouthY
        val d = sqrt(dx * dx + dy * dy)
        if (d >= r) return Disp.ZERO
        val t = d / r
        // Lo lejos que cae el punto del centro de la boca, a lo largo de la boca.
        val along = abs(dx * ojoX + dy * ojoY)
        val corner = min(1f, along / (r * SMILE_CORNER))
        val up = amount * SMILE_GAIN * eyeDist * corner * (1f - t * t)
        return Disp(-abajoX * up, -abajoY * up)
    }

    /**
     * La distancia focal: un retrato de cerca con un gran angular saca la nariz y encoge
     * las orejas, y uno de lejos con un tele aplana la cara. Eso es un escalado radial
     * alrededor de la nariz que crece con el cuadrado del radio, igual que la distorsion de
     * una lente de verdad.
     *
     * Positivo = acercarse, o sea nariz mas grande. Negativo = alejarse.
     *
     * El perfil `t²·(1 - t)` se anula en los dos extremos: en el centro porque el eje
     * optico no se mueve, y en el borde del circulo para que el efecto no llegue nunca al
     * resto de la foto con un corte. El mapa radial, `r · (1 + A t²(1 - t))`, es creciente
     * para cualquier `A` entre -1 y 3, asi que con [FOCAL_GAIN] no hay forma de plegar la
     * imagen por aqui.
     */
    @Suppress("LongParameterList")
    fun focal(
        px: Float,
        py: Float,
        noseX: Float,
        noseY: Float,
        eyeDist: Float,
        amount: Float
    ): Disp {
        if (amount == 0f || eyeDist <= 0f) return Disp.ZERO
        val r = FOCAL_RADIUS * eyeDist
        val dx = px - noseX
        val dy = py - noseY
        val d = sqrt(dx * dx + dy * dy)
        if (d >= r) return Disp.ZERO
        val t = d / r
        val s = amount * FOCAL_GAIN * t * t * (1f - t)
        return Disp(dx * s, dy * s)
    }
}

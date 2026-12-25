package app.revela.core

/**
 * Aritmetica de mirar la foto de cerca: cuanto se amplia, hasta donde se puede arrastrar
 * lo ampliado, y que trozo se esta viendo (#306, #307, #308).
 *
 * Vive en core porque el limite del arrastre estaba escrito dentro del Composable con los
 * dos extremos CRUZADOS, y nadie podia verlo sin un emulador delante: con los nombres al
 * reves la guarda `minT >= maxT` saltaba justo cuando la foto desbordaba el visor, que es
 * exactamente cuando hay algo que arrastrar, asi que todo arrastre se tiraba a la basura.
 * Medido antes del arreglo: con la foto a 2,6x, arrastrar 500 px dejaba la frontera entre
 * cuadrantes clavada en el mismo pixel (#308).
 */
object ZoomNavigator {

    /** Ajustada a la pantalla; por debajo no se encoge, para eso esta el propio encuadre. */
    const val MIN_SCALE = 1f

    /** Tope de ampliacion. Mas alla el pixel de la previa se ve como un ladrillo. */
    const val MAX_SCALE = 6f

    /**
     * A donde salta el doble toque.
     *
     * No es el tope: el doble toque es para echar un vistazo de cerca sin perder el sitio,
     * y desde 6x no se reconoce que parte de la foto se esta mirando. Desde aqui se sigue
     * pellizcando hasta donde haga falta.
     */
    const val CLOSE_SCALE = 2.5f

    /** Lado del navegador respecto al de la caja de la foto. */
    const val NAV_FRACTION = 0.22f

    /** Aire entre el navegador y el borde de la foto, en fraccion del lado de la caja. */
    const val NAV_MARGIN_FRACTION = 0.02f

    /**
     * Herramientas que dejan pellizcar el VISOR.
     *
     * Sin herramienta abierta se amplia siempre. Con una abierta, el pellizco solo se cede
     * cuando no significa ya otra cosa:
     *
     * - Selectivo pellizca el alcance de la marca (#263), Vineta el tamano del centro
     *   (#303) y Desenfoque de lente la zona nitida y su angulo (#422). Desde #447 el
     *   punto se puede deseleccionar (se pone gris): con [selected] falso el pellizco
     *   vuelve al visor, que es la unica forma de mirar de cerca en esas herramientas.
     * - Texto escala y gira el rotulo con su propio `detectTransformGestures`, que consume
     *   el gesto entero.
     * - Doble exposicion escala la capa de encima, que es lo que un pellizco significa en
     *   esa herramienta aunque hoy se haga con el deslizador: cederlo al visor dejaria el
     *   gesto ocupado por lo que no es.
     * - Recortar, Perspectiva y Expandir ensenan el LIENZO entero a proposito (#294) porque
     *   sus tiradores van pegados al borde. Ampliar los sacaria de la pantalla, que es el
     *   problema que #294 arreglo.
     *
     * El resto si: las que pintan a dedo sobre pixeles concretos (Sanacion, Pincel,
     * mascara de capa) son justo donde mirar de cerca hace falta. Medido: el pincel de
     * Sanacion arranca al 5% del encuadre, que a tamano ajustado es menos de lo que tapa
     * un dedo.
     *
     * [selected] solo importa para las tres herramientas con punto; para el resto no
     * cambia nada.
     */
    fun allowsViewportPinch(toolId: String?, selected: Boolean): Boolean = when (toolId) {
        null -> true
        Tool.SELECTIVE, Tool.VIGNETTE, Tool.LENS_BLUR -> !selected
        Tool.TEXT, Tool.DOUBLE_EXPO -> false
        else -> !ViewportMath.showsWholeCanvas(toolId)
    }

    /**
     * Radio guardado de una pincelada, en fraccion del lado menor, para un pincel de
     * [brushSize] visto a [scale] aumentos (#386).
     *
     * En Snapseed el pincel tiene un tamano fijo en PANTALLA: "Change the size of the brush
     * by zooming in and out of the image". Asi que al ampliar pinta mas fino. A 1x el radio
     * es el de siempre, y lo ya pintado guarda su propio radio, asi que nada cambia de lo
     * anterior.
     */
    fun strokeRadius(brushSize: Float, scale: Float): Float =
        brushSize / scale.coerceIn(MIN_SCALE, MAX_SCALE)

    /** Ampliacion acotada tras un pellizco de factor [zoom]. */
    fun scaled(current: Float, zoom: Float): Float {
        if (zoom <= 0f) return current.coerceIn(MIN_SCALE, MAX_SCALE)
        return (current * zoom).coerceIn(MIN_SCALE, MAX_SCALE)
    }

    /**
     * Un solo dedo arrastra la foto ampliada.
     *
     * Solo sin herramienta abierta: ahi el dedo no tiene otro cometido. Con una herramienta
     * delante el dedo es suyo (pinta, coloca la marca, mueve el tirador) y la foto se
     * mueve con los dos dedos. Y con la foto ajustada no hay nada que mover.
     */
    fun allowsOneFingerPan(toolId: String?, scale: Float): Boolean =
        toolId == null && scale > MIN_SCALE + 0.01f

    /**
     * Dos toques sueltos cuentan como doble toque.
     *
     * El reconocedor de Compose no sirve aqui: `detectTapGestures` se queda el `down` nada
     * mas verlo, y el visor tiene por DEBAJO los overlays de cada herramienta. Medido: con
     * el doble toque puesto en la caja del visor, un trazo de Sanacion dejaba de guardarse
     * (la pila se quedaba vacia donde antes aparecia `heal`). Asi que el doble toque se
     * cuenta a mano, sin consumir nada, y esta es la decision.
     *
     * @param gapMs tiempo entre el dedo que se levanta y el que vuelve a bajar.
     * @param distancePx separacion entre los dos toques.
     */
    fun isDoubleTap(gapMs: Long, distancePx: Float, timeoutMs: Long, slopPx: Float): Boolean =
        gapMs >= 0L && gapMs <= timeoutMs && distancePx <= slopPx

    /**
     * A donde lleva el doble toque: acerca si la foto esta ajustada y devuelve al ajuste
     * si ya esta ampliada, por poco que sea.
     */
    fun doubleTapScale(current: Float): Float =
        if (current > MIN_SCALE) MIN_SCALE else CLOSE_SCALE

    /**
     * Desplazamiento que deja el punto [pointPx] de la caja donde estaba tras pasar de la
     * escala 1 a [scale].
     *
     * La capa escala respecto al CENTRO de la caja, asi que un punto a distancia d del
     * centro se va a d * scale; para devolverlo a su sitio hace falta d * (1 - scale).
     * Sin esto el doble toque amplia por el centro y lo que el dedo senalaba se va de la
     * pantalla, que es justo lo que se queria mirar.
     */
    fun focusTranslation(pointPx: Float, boxPx: Float, scale: Float): Float =
        (pointPx - boxPx / 2f) * (1f - scale)

    /**
     * Desplazamiento permitido en un eje: la foto no puede despegarse de los bordes del
     * visor.
     *
     * [imgPx] es el lado de la caja del ENCUADRE sin escalar y [offPx] lo que esa caja ya
     * esta corrida para ensenar el recorte ([ViewportMath.cropOffset]); tienen que ser los
     * mismos que usa el layout, o la foto se saca del visor por un lado y no por el otro.
     *
     * Los dos extremos salen de poner cada borde de la foto fuera del visor, no dentro:
     * con el borde izquierdo en `c + (imgLeft - c) * scale + t <= 0` sale el extremo ALTO,
     * y con el derecho en `>= box` el BAJO. Tenerlos cambiados de nombre es lo que mataba
     * el arrastre entero (#308).
     *
     * Cuando la foto escalada no llega a llenar el visor no hay nada que elegir: el unico
     * sitio donde no se despega de ningun borde es el centrado, o sea 0.
     */
    fun clampTranslation(
        imgPx: Float,
        boxPx: Float,
        offPx: Float,
        current: Float,
        delta: Float,
        scale: Float
    ): Float {
        if (imgPx <= 0f || boxPx <= 0f) return 0f
        val c = boxPx / 2f
        val imgLeft = (boxPx - imgPx) / 2f + offPx
        val upper = -c - (imgLeft - c) * scale
        val lower = boxPx - c - (imgLeft + imgPx - c) * scale
        if (lower >= upper) return 0f
        return (current + delta).coerceIn(lower, upper)
    }

    /**
     * Arrastre medido por el detector -> arrastre que hay que sumarle al desplazamiento de
     * la capa.
     *
     * Los detectores cuelgan POR DENTRO del `graphicsLayer` que amplia la foto, asi que
     * Compose les entrega las posiciones ya divididas por la ampliacion, mientras que el
     * desplazamiento de la capa se aplica en pixeles de pantalla. Sin corregirlo la foto se
     * queda atras del dedo: medido a 2,5x, arrastrar 400 px movia la foto 160.
     */
    fun panToScreen(panLocal: Float, scale: Float): Float =
        if (scale <= 0f) panLocal else panLocal * scale

    /**
     * Trozo de la caja que se esta viendo, en fraccion de su lado: inicio y tamano.
     *
     * Es la cuenta de [clampTranslation] al reves. El punto x de la caja aparece en
     * `c + (x - c) * scale + t`, asi que lo que se ve entre 0 y box va de
     * `c - (c + t) / scale` a `c + (c - t) / scale`. Ajustada y sin correr da 0 y 1, que es
     * lo que apaga el navegador.
     */
    fun visibleSpan(boxPx: Float, translation: Float, scale: Float): Pair<Float, Float> {
        if (boxPx <= 0f || scale <= 0f) return Pair(0f, 1f)
        val c = boxPx / 2f
        val start = ((c - (c + translation) / scale) / boxPx).coerceIn(0f, 1f)
        val end = ((c + (c - translation) / scale) / boxPx).coerceIn(0f, 1f)
        return Pair(start, (end - start).coerceIn(0f, 1f))
    }

    /** Que el navegador se vea: solo estorba cuando no hay nada fuera de la pantalla. */
    fun showsNavigator(scale: Float): Boolean = scale > MIN_SCALE + 0.01f

    /**
     * Esquina superior derecha de la foto VISIBLE, medida desde el centro del area.
     *
     * El navegador no se escala con el zoom, asi que no puede colgar de la caja de la foto:
     * cuelga del area y hay que llevarlo a mano hasta la esquina. La caja se ve a
     * [fitScale] (lo que encoge al abrir un panel) y corrida [shiftPx] hacia arriba, y de
     * ahi hay que entrar media anchura del propio navegador mas el aire.
     */
    fun cornerOffset(
        boxWpx: Float,
        boxHpx: Float,
        fitScale: Float,
        navWpx: Float,
        navHpx: Float,
        marginPx: Float,
        shiftPx: Float
    ): Pair<Float, Float> {
        val halfW = boxWpx * fitScale / 2f
        val halfH = boxHpx * fitScale / 2f
        return Pair(
            halfW - navWpx / 2f - marginPx,
            -halfH + navHpx / 2f + marginPx - shiftPx
        )
    }
}

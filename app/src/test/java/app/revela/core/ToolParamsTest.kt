package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * La especificacion de parametros por herramienta (#318).
 *
 * Lo que de verdad se vigila aqui no es la lista en si, es que la lista y el panel digan lo
 * mismo: mismo orden, mismos topes y ningun parametro olvidado. Si el gesto pudiera escribir
 * un valor que el deslizador no sabe ensenar, el panel diria un numero y la foto ensenaria
 * otro, que es exactamente el defecto de #156.
 */
class ToolParamsTest {

    /**
     * Una instancia de cada capa con parametros, con valores a medio camino.
     *
     * A medias a proposito: con todo a cero, un `with` que devolviese la capa sin tocar
     * pasaria igual, y con todo al tope no se notaria un tope mal puesto.
     */
    private val capas: List<Edit> = listOf(
        Edit.Portrait(strength = 0.4f, smoothing = 0.3f, eyes = 0.2f, spotlight = 0.1f),
        Edit.Noir(strength = 0.4f, brightness = 0.2f, wash = 0.3f, grain = 0.5f),
        Edit.Hdr(strength = 0.4f, brightness = 0.2f, saturation = 0.3f, smoothing = 0.5f),
        Edit.Glow(strength = 0.4f, saturation = 0.2f, warmth = 0.3f),
        Edit.Grain(strength = 0.4f, size = 0.3f),
        Edit.GrainyFilm(strength = 0.4f, grain = 0.3f, grainAlone = true),
        Edit.Drama(strength = 0.4f, saturation = 0.2f),
        Edit.Vintage(strength = 0.4f, brightness = 0.2f, saturation = 0.3f, vignette = 0.5f),
        Edit.Retrolux(
            strength = 0.4f, brightness = 0.2f, saturation = 0.3f, contrast = 0.35f,
            scratches = 0.5f, leaks = 0.6f
        ),
        Edit.Grunge(
            strength = 0.4f, brightness = 0.2f, contrast = 0.3f,
            texture = 0.5f, saturation = 0.45f, blur = 0.6f
        ),
        Edit.Bnw(brightness = 0.2f, contrast = 0.3f, grain = 0.5f),
        Edit.Details(structure = 0.2f, sharpening = 0.3f),
        // Lineal y no circular: es la forma que ensena los cinco deslizadores, asi que es la
        // que sirve para comprobar que no falta ninguno. Que el circulo ofrezca cuatro tiene
        // su propio test.
        Edit.LensBlur(
            shape = BlurShape.LINEAR, strength = 0.4f, radius = 0.3f,
            transition = 0.5f, angleDeg = 45f, vignette = 0.6f
        ),
        Edit.Vignette(strength = 0.4f, inner = 0.2f)
    )

    /**
     * Campos que el gesto NO tiene que recorrer, y por que.
     *
     * Son posiciones sobre la foto, no cantidades: se ponen tocando o arrastrando encima de
     * la imagen, que es como se ponen en Snapseed, y no tienen deslizador en el panel. Meter
     * el centro de la vineta en el recorrido vertical dejaria al dedo moviendo el centro sin
     * verlo.
     */
    private val posicionales = mapOf(
        // El tamano de la vineta se pone pellizcando, que es lo que anuncia su propia ayuda
        // y lo que `allowsViewportPinch` le reserva. En el Grano, en cambio, `size` SI es un
        // deslizador, y por eso la lista va por clase y no por nombre de campo.
        "Vignette" to setOf("centerX", "centerY", "size"),
        "Portrait" to setOf("faceX", "faceY", "faceRadius", "eyeDistance"),
        "LensBlur" to setOf("centerX", "centerY"),
        "Vintage" to setOf("centerX", "centerY")
    )

    private fun fuera(e: Any): Set<String> = posicionales[e.javaClass.simpleName].orEmpty()

    private fun floats(e: Any): Map<String, Float> =
        e.javaClass.declaredFields
            .filter { it.type == java.lang.Float.TYPE }
            .associate { f -> f.isAccessible = true; f.name to (f.get(e) as Float) }

    private fun cambiados(antes: Any, despues: Any): Set<String> {
        val a = floats(antes)
        val b = floats(despues)
        return a.keys.filter { a[it] != b[it] }.toSet()
    }

    @Test
    fun `cada parametro escribe en su propio campo y en ninguno mas`() {
        for (capa in capas) {
            for (p in ToolParams.of(capa)) {
                val otro = if (p.value < 0.9f) p.value + 0.05f else p.value - 0.05f
                val tocados = cambiados(capa, p.with(otro))
                assertEquals(
                    1, tocados.size,
                    "${capa.javaClass.simpleName}.${p.id} toca $tocados"
                )
            }
        }
    }

    @Test
    fun `ningun parametro de las capas cubiertas se queda fuera del gesto`() {
        // La trampa que esto caza: anadir un deslizador al panel y olvidar la lista, con lo
        // que el gesto recorreria cuatro parametros de cinco y nadie se enteraria.
        for (capa in capas) {
            val alcanzables = ToolParams.of(capa).flatMap { p ->
                cambiados(capa, p.with(if (p.value < 0.9f) p.value + 0.05f else p.value - 0.05f))
            }.toSet()
            val declarados = floats(capa).keys - fuera(capa)
            assertEquals(
                declarados, alcanzables,
                "${capa.javaClass.simpleName}: el gesto no llega a ${declarados - alcanzables}"
            )
        }
    }

    @Test
    fun `el gesto sobre una pelicula vieja la pasa al grano independiente`() {
        // #399: el grano efectivo de antes (grano x intensidad) pasa a ser el del campo.
        val vieja = Edit.GrainyFilm(strength = 0.5f, grain = 0.6f)
        val tocada = ToolParams.of(vieja).first().with(0.7f) as Edit.GrainyFilm
        assertTrue(tocada.grainAlone)
        assertEquals(0.3f, tocada.grain, 1e-6f)
        assertEquals(0.7f, tocada.strength, 1e-6f)
    }

    @Test
    fun `los topes son los del deslizador, no otros`() {
        // Fijados a mano contra el panel: todo lo que es "cuanto" va de 0 a 1 y todo lo que
        // es un sesgo (mas o menos claro, mas o menos saturado) va de -1 a 1.
        val glow = ToolParams.of(Edit.Glow())
        assertEquals(listOf(0f, -1f, -1f), glow.map { it.min })
        assertEquals(listOf(1f, 1f, 1f), glow.map { it.max })

        // El brillo exterior tambien es un sesgo (#405): aclara u oscurece los bordes.
        val vineta = ToolParams.of(Edit.Vignette())
        assertEquals(listOf(-1f, -1f), vineta.map { it.min })
        assertEquals(listOf(1f, 1f), vineta.map { it.max })
    }

    @Test
    fun `el orden es el del panel, de arriba abajo`() {
        assertEquals(
            listOf(
                ToolParams.INTENSITY, ToolParams.BRIGHTNESS, ToolParams.CONTRAST,
                ToolParams.TEXTURE, ToolParams.SATURATION, ToolParams.BLUR
            ),
            ToolParams.of(Edit.Grunge()).map { it.id }
        )
        assertEquals(
            listOf(ToolParams.STRUCTURE, ToolParams.SHARPENING),
            ToolParams.of(Edit.Details()).map { it.id }
        )
    }

    @Test
    fun `el desenfoque circular no ofrece angulo, porque su panel tampoco`() {
        val circular = ToolParams.of(Edit.LensBlur(shape = BlurShape.CIRCULAR)).map { it.id }
        assertTrue(ToolParams.ANGLE !in circular, "un circulo girado es el mismo circulo")
        assertEquals(4, circular.size)
    }

    @Test
    fun `las formas con orientacion si ofrecen angulo, en el sitio del panel`() {
        for (forma in listOf(BlurShape.ELLIPTICAL, BlurShape.LINEAR)) {
            val ids = ToolParams.of(Edit.LensBlur(shape = forma)).map { it.id }
            assertEquals(
                listOf(
                    ToolParams.INTENSITY, ToolParams.RADIUS, ToolParams.TRANSITION,
                    ToolParams.ANGLE, ToolParams.VIGNETTE
                ),
                ids,
                "el angulo va antes de la vineta, como en el panel"
            )
        }
    }

    @Test
    fun `el angulo se mueve en la escala del panel, no en grados`() {
        // El deslizador ensena 0..1 y guarda 0..180 grados: el dedo tiene que recorrer la
        // escala del deslizador o el mismo gesto daria 180 veces mas.
        val base = Edit.LensBlur(shape = BlurShape.LINEAR, angleDeg = 90f)
        val ang = ToolParams.of(base).first { it.id == ToolParams.ANGLE }
        assertEquals(0.5f, ang.value, 1e-4f)
        assertEquals(180f, (ang.with(1f) as Edit.LensBlur).angleDeg, 1e-3f)
        assertEquals(0f, (ang.with(0f) as Edit.LensBlur).angleDeg, 1e-3f)
    }

    @Test
    fun `las capas que se tocan con los dedos no entran en el gesto`() {
        // Recorte, perspectiva, texto, pincel y companyia: ahi el dedo ya hace otra
        // cosa, y robarselo seria el choque que mas molestaria. El marco si entra (#426):
        // su unico parametro, el grosor, se mueve con el deslizamiento horizontal.
        for (e in listOf(
            Edit.Perspective(), Edit.TextOverlay(),
            Edit.DoubleExpo(), Edit.Expand(), Edit.Brush(), Edit.Heal(),
            Edit.Selective(), Edit.Curves(), Edit.HeadPose()
        )) {
            assertEquals(emptyList(), ToolParams.of(e), e.javaClass.simpleName)
            assertTrue(!ToolParams.hasParams(e))
        }
    }

    @Test
    fun `sin capa no hay parametros`() {
        assertTrue(!ToolParams.hasParams(null))
    }

    @Test
    fun `la capa del contraste tonal no entra por la puerta de las capas`() {
        // Existe `Edit.TonalContrast`, pero es lo que queda DESPUES de confirmar: mientras se
        // toca, el panel escribe en los ajustes efectivos. Por eso sus parametros salen por
        // `ofTone` y no por `of`, y pedirselos a la capa tiene que dar vacio en vez de una
        // segunda lista que se desincronizaria de la primera.
        assertEquals(emptyList(), ToolParams.of(Edit.TonalContrast(shadows = 0.5f)))
    }

    @Test
    fun `el contraste tonal trae sus cinco parametros en el orden del panel`() {
        val ids = ToolParams.ofTone(ColorMath.Adjustments()).map { it.id }
        assertEquals(
            listOf(
                ToolParams.SHADOWS, ToolParams.MIDTONES, ToolParams.HIGHLIGHTS,
                ToolParams.SHADOW_PROTECT, ToolParams.HIGHLIGHT_PROTECT
            ),
            ids
        )
    }

    @Test
    fun `las protecciones del contraste tonal no bajan de cero`() {
        // Los tres primeros son sesgos (-1..1) y las dos protecciones son "cuanto" (0..1),
        // igual que sus deslizadores: los tres primeros son TonalSlider y las dos ultimas
        // ParamSlider.
        val ps = ToolParams.ofTone(ColorMath.Adjustments())
        assertEquals(listOf(-1f, -1f, -1f, 0f, 0f), ps.map { it.min })
    }

    @Test
    fun `cada parametro del contraste tonal escribe solo en el suyo`() {
        val a = ColorMath.Adjustments(
            tonalShadows = 0.2f, tonalMidtones = 0.3f, tonalHighlights = 0.4f,
            tonalShadowProtect = 0.5f, tonalHighlightProtect = 0.6f
        )
        for (p in ToolParams.ofTone(a)) {
            assertEquals(setOf(1), setOf(cambiados(a, p.with(p.value + 0.05f)).size), p.id)
        }
    }

    @Test
    fun `el balance de blancos trae temperatura y tinte, y nada del contraste tonal`() {
        val a = ColorMath.Adjustments(temperature = 0.2f, tint = -0.3f, tonalShadows = 0.9f)
        val ps = ToolParams.ofWhiteBalance(a)
        assertEquals(listOf(ToolParams.TEMPERATURE, ToolParams.TINT), ps.map { it.id })
        assertEquals(0.2f, ps[0].value, 1e-4f)
        assertEquals(-0.3f, ps[1].value, 1e-4f)
        assertEquals(0.9f, ps[0].with(0.5f).tonalShadows, 1e-4f, "no toca lo que no es suyo")
    }

    @Test
    fun `cada parametro del balance de blancos escribe solo en el suyo`() {
        // Temperatura y tinte son vecinos y del mismo rango, asi que una errata que dejase
        // al tinte escribiendo en la temperatura no se veria en la lista: solo se veria
        // moviendo el dedo y viendo la foto irse de color por el lado que no era.
        val a = ColorMath.Adjustments(temperature = 0.2f, tint = -0.3f)
        for (p in ToolParams.ofWhiteBalance(a)) {
            val tocados = cambiados(a, p.with(p.value + 0.1f))
            assertEquals(1, tocados.size, "${p.id} toca $tocados")
        }
        assertEquals(0.4f, ToolParams.ofWhiteBalance(a)[1].with(0.4f).tint, 1e-4f)
    }

    @Test
    fun `el valor que trae cada parametro es el que tiene la capa ahora`() {
        // Si no leyese el valor actual, el gesto empezaria desde cero y daria un salto
        // visible en cuanto el dedo se moviera un pixel.
        val g = Edit.Glow(strength = 0.7f, saturation = -0.4f, warmth = 0.25f)
        assertEquals(listOf(0.7f, -0.4f, 0.25f), ToolParams.of(g).map { it.value })
        assertNotEquals(0f, ToolParams.of(g).first().value)
    }
}

package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Un estilo no se lleva las capas que son una posicion sobre SU foto (#192).
 *
 * Lo que habia: `Save style` guardaba la pila entera, trazos incluidos, y el QR viajaba con
 * el mismo JSON. Medido en el emulador, un estilo cuya receta era un solo trazo de curado,
 * aplicado a una foto plana con un disco negro, dejo la foto en cero pixeles oscuros, de 3087
 * que habia. El curado clona lo de al lado, el trazo cayo donde estaba el disco y el disco
 * desaparecio.
 *
 * El test de abajo es esa misma medida hecha en la JVM, con el disco contado pixel a pixel:
 * es lo unico que de verdad demuestra que un estilo ya no puede borrar nada.
 */
class StyleLayersTest {

    private val w = 64
    private val h = 64

    /** Trazo encima del disco, como el que se midio. */
    private fun trazo() = HealStroke(radiusNorm = 0.1f, xs = listOf(0.33f, 0.37f), ys = listOf(0.38f, 0.42f))

    /** Gris plano con un disco negro en 0.35 / 0.40, la foto de la medida. */
    private fun fotoConDisco(): IntArray {
        val px = IntArray(w * h) { 0xFFA0A0A0.toInt() }
        val cx = 0.35f * w
        val cy = 0.40f * h
        val r = 0.10f * w
        for (y in 0 until h) for (x in 0 until w) {
            val dx = x + 0.5f - cx
            val dy = y + 0.5f - cy
            if (dx * dx + dy * dy <= r * r) px[y * w + x] = 0xFF101010.toInt()
        }
        return px
    }

    private fun oscuros(px: IntArray) = px.count { (it and 0xFF) < 0x60 }

    private fun pintar(style: CustomStyle): IntArray {
        val px = fotoConDisco()
        val stack = EditStack.fromJson(style.editsJson)
        FramePipeline.apply(px, w, h, stack, stack.edits, masks = stack.masks)
        return px
    }

    @Test
    fun `un estilo guardado con curado ya no borra el disco de la foto siguiente`() {
        // LA medida, la que abrio la issue. El estilo se lee como lo lee la app, por el
        // codec del almacen, que es donde se filtra.
        val guardado = """[{"id":"c1","name":"ConCurado","editsJson":"${
            EditStack(listOf(Edit.Heal(strokes = listOf(trazo())))).toJson().replace("\"", "\\\"")
        }"}]"""

        val antes = oscuros(fotoConDisco())
        assertTrue(antes > 100, "la foto de prueba tendria que tener un disco: $antes pixeles")

        val estilo = CustomStylesCodec.fromJson(guardado).single()
        val despues = oscuros(pintar(estilo))
        assertEquals(antes, despues, "el disco de la foto tiene que seguir entero tras aplicar el estilo")
    }

    @Test
    fun `lo que se queda fuera`() {
        val edits = listOf<Edit>(
            Edit.Heal(strokes = listOf(trazo())),
            Edit.Brush(amount = 0.5f, strokes = listOf(trazo())),
            Edit.Selective(points = listOf(ControlPoint(x = 0.3f, y = 0.4f))),
            Edit.HeadPose(leftEye = ControlPoint(0.3f, 0.3f))
        )
        assertEquals(emptyList(), StyleLayers.reusable(edits), "ninguna de las cuatro viaja en un estilo")
        assertTrue(StyleLayers.hasPositionBound(edits), "y la pila tendria que avisar de que las lleva")
    }

    @Test
    fun `el pincel no viaja, sea del parametro que sea`() {
        // El pincel apila un edit por parametro y su id es `brush:exposure`,
        // `brush:saturation`... Comparando ids por igualdad se colaba entero, y es la capa
        // que PINTA. Paso de verdad: lo caz este test en el primer intento.
        val pinceles = listOf("exposure", "saturation", "temperature", "structure").map {
            Edit.Brush(param = it, amount = 0.5f, strokes = listOf(trazo()))
        }
        assertEquals(
            emptyList(), StyleLayers.reusable(pinceles),
            "ningun pincel viaja en un estilo: " + pinceles.map { it.toolId }
        )
        for (p in pinceles) {
            assertTrue(StyleLayers.isPositionBound(p.toolId), "${p.toolId} es una posicion de esta foto")
        }
    }

    @Test
    fun `lo que sigue dentro`() {
        // Un estilo sin ajustes no es un estilo: lo que vale en cualquier foto se queda.
        val edits = listOf<Edit>(
            Edit.Exposure(stops = 1.2f),
            Edit.Vignette(strength = 0.5f),
            Edit.Curves(),
            Edit.Bnw(),
            Edit.TextOverlay(content = "hola"),
            Edit.Grunge()
        )
        assertEquals(edits, StyleLayers.reusable(edits), "esto no depende de donde se pinto")
        assertFalse(StyleLayers.hasPositionBound(edits), "no hay nada que avisar")
    }

    @Test
    fun `lo bueno se queda cuando se va lo malo`() {
        val edits = listOf<Edit>(
            Edit.Exposure(stops = 1.2f),
            Edit.Heal(strokes = listOf(trazo())),
            Edit.Vignette(strength = 0.5f)
        )
        assertEquals(
            listOf(Tool.EXPOSURE, Tool.VIGNETTE),
            StyleLayers.reusable(edits).map { it.toolId },
            "se va el curado y se quedan los dos ajustes, en su orden"
        )
    }

    @Test
    fun `las mascaras no viajan en un estilo`() {
        // Una mascara es un pincel que recorta su capa a una zona de ESA foto: dejarla haria
        // que el estilo aclarase un trozo cualquiera de la foto nueva.
        val json = EditStack(
            listOf(Edit.Exposure(stops = 1f)),
            mapOf(Tool.EXPOSURE to LayerMask(listOf(trazo())))
        ).toJson()
        val limpio = EditStack.fromJson(StyleLayers.reusableJson(json))
        assertEquals(emptyMap(), limpio.masks, "el estilo no se lleva mascaras")
        assertEquals(
            1f, limpio.edits.filterIsInstance<Edit.Exposure>().single().stops,
            "pero si la capa que recortaban"
        )
    }

    @Test
    fun `un texto que no es una pila se devuelve tal cual`() {
        // No es aqui donde se decide que un estilo esta roto, y reventar al leer el almacen
        // se llevaria por delante los estilos buenos que vengan detras.
        val basura = "{no soy json"
        assertEquals(basura, StyleLayers.reusableJson(basura), "lo ilegible se deja como esta")
    }

    @Test
    fun `un estilo sin nada que filtrar queda igual`() {
        val json = EditStack(listOf(Edit.Exposure(stops = 1.2f), Edit.Vignette(strength = 0.5f))).toJson()
        assertEquals(
            EditStack.fromJson(json).edits,
            EditStack.fromJson(StyleLayers.reusableJson(json)).edits,
            "el caso normal no se toca"
        )
    }

    @Test
    fun `los estilos que ya estaban en el disco se limpian al leerlos`() {
        // El filtro al guardar no sirve de nada para los que ya estan guardados, y son
        // justo los que tienen el problema.
        val json = """[{"id":"c1","name":"viejo","editsJson":"${
            EditStack(
                listOf(Edit.Exposure(stops = 1f), Edit.Selective(points = listOf(ControlPoint(x = 0.5f, y = 0.5f))))
            ).toJson().replace("\"", "\\\"")
        }"}]"""
        val leido = CustomStylesCodec.fromJson(json).single()
        assertEquals(
            listOf(Tool.EXPOSURE), EditStack.fromJson(leido.editsJson).edits.map { it.toolId },
            "el punto selectivo no tendria que sobrevivir a la lectura"
        )
        assertEquals("viejo", leido.name, "y el estilo sigue siendo el mismo")
    }

    @Test
    fun `un look compartido llega sin los trazos de la foto de otro`() {
        // El caso peor: esto viene de la foto de otra persona.
        val original = CustomStyle(
            id = "x",
            name = "de otro",
            editsJson = EditStack(
                listOf(Edit.Exposure(stops = 0.8f), Edit.Heal(strokes = listOf(trazo())))
            ).toJson()
        )
        val leido = LookCodec.decode(LookCodec.encode(original))
        assertTrue(leido is LookCodec.Result.Ok, "el codigo tendria que leerse")
        val edits = EditStack.fromJson((leido as LookCodec.Result.Ok).style.editsJson).edits
        assertEquals(listOf(Tool.EXPOSURE), edits.map { it.toolId }, "el curado de su foto no entra")
        assertEquals("de otro", leido.style.name, "el nombre si")
    }

    @Test
    fun `un look que es SOLO trazos no trae ningun estilo`() {
        // Importarlo dejaria un estilo vacio en el carrusel que al tocarlo no hace nada.
        val solo = CustomStyle(
            id = "x",
            name = "solo curado",
            editsJson = EditStack(listOf(Edit.Heal(strokes = listOf(trazo())))).toJson()
        )
        val leido = LookCodec.decode(LookCodec.encode(solo))
        assertTrue(leido is LookCodec.Result.Failed, "tendria que fallar en vez de traer un estilo vacio")
        assertEquals(
            LookCodec.Problem.BAD_STACK, (leido as LookCodec.Result.Failed).problem,
            "y decir que dentro no hay una pila que valga"
        )
    }

    @Test
    fun `un look de una version mas nueva llega entero`() {
        // Por esto el JSON original se conserva cuando no hay nada que filtrar, en vez de
        // volver a serializarlo siempre: un codigo hecho por una version posterior trae
        // campos que esta no conoce, y `fromJson` los ignora. Reescribiendo el texto se
        // perderian por el camino, y el que lo recibe no sabria que le falta algo.
        val futuro = """{"edits":[{"type":"exposure","stops":0.8,"algoQueVendra":7}]}"""
        val leido = LookCodec.decode(LookCodec.encode(CustomStyle("x", "del futuro", futuro)))
        assertTrue(leido is LookCodec.Result.Ok, "una version nueva tendria que poder leerse")
        assertEquals(
            futuro, (leido as LookCodec.Result.Ok).style.editsJson,
            "el texto tendria que llegar tal cual, con lo que esta version no entiende incluido"
        )
    }

    /** Una doble exposicion como la que guarda la app: con el uri que da el selector. */
    private fun dobleExpo() = Edit.DoubleExpo(
        opacity = 0.5f,
        uri = "content://media/picker/0/com.android.providers.media.photopicker/media/914"
    )

    @Test
    fun `shareable es reusable menos la doble exposicion`() {
        val edits = listOf<Edit>(Edit.Exposure(0.3f), dobleExpo(), Edit.Vignette(strength = 0.4f))
        assertEquals(
            listOf(Tool.EXPOSURE, Tool.VIGNETTE), StyleLayers.shareable(edits).map { it.toolId },
            "la doble exposicion apunta a una foto del movil de quien comparte"
        )
        assertEquals(
            listOf(Tool.EXPOSURE, Tool.DOUBLE_EXPO, Tool.VIGNETTE), StyleLayers.reusable(edits).map { it.toolId },
            "pero en el movil de uno la capa se queda: ahi el uri resuelve"
        )
    }

    @Test
    fun `shareable tambien quita las capas de posicion`() {
        // No es un filtro aparte: es el de #192 y uno mas.
        val edits = listOf<Edit>(Edit.Heal(strokes = listOf(trazo())), dobleExpo(), Edit.Exposure(0.3f))
        assertEquals(
            listOf(Tool.EXPOSURE), StyleLayers.shareable(edits).map { it.toolId },
            "de otro movil no cruzan ni los trazos ni la segunda foto"
        )
    }

    @Test
    fun `un look compartido llega sin la doble exposicion de la galeria de otro`() {
        // Medido antes del arreglo: el uri llegaba intacto, al aplicar el look saltaba el
        // aviso "la 2a foto ya no esta" y quedaba una capa que no pintaba nada y que el
        // editor seguia ofreciendo enmascarar, ocultar y borrar. Eso es #126 otra vez: su
        // filtro solo tira el DoubleExpo con el uri NULO, y aqui el uri existe.
        val suyo = CustomStyle(
            id = "x",
            name = "de otro movil",
            editsJson = EditStack(listOf(Edit.Exposure(0.3f), dobleExpo())).toJson()
        )
        val leido = LookCodec.decode(LookCodec.encode(suyo))
        assertTrue(leido is LookCodec.Result.Ok, "el codigo tendria que leerse")
        val edits = EditStack.fromJson((leido as LookCodec.Result.Ok).style.editsJson).edits
        assertEquals(listOf(Tool.EXPOSURE), edits.map { it.toolId }, "la segunda foto de su galeria no entra")
    }

    @Test
    fun `un look que es SOLO doble exposicion no trae ningun estilo`() {
        // Mismo criterio que el codigo de solo trazos: importarlo dejaria en el carrusel un
        // estilo que al tocarlo no hace nada mas que quejarse.
        val solo = CustomStyle(
            id = "x",
            name = "solo doble",
            editsJson = EditStack(listOf(dobleExpo())).toJson()
        )
        val leido = LookCodec.decode(LookCodec.encode(solo))
        assertTrue(leido is LookCodec.Result.Failed, "tendria que fallar en vez de traer un estilo vacio")
        assertEquals(
            LookCodec.Problem.BAD_STACK, (leido as LookCodec.Result.Failed).problem,
            "y decir que dentro no hay una pila que valga"
        )
    }

    @Test
    fun `un estilo guardado en el movil de uno conserva su doble exposicion`() {
        // La otra mitad de la decision. Reutilizar la misma segunda foto (una textura, un
        // grano escaneado) es justo para lo que alguien guarda un estilo, y aqui el uri
        // resuelve porque la foto es suya.
        val json = """[{"id":"c1","name":"con textura","editsJson":"${
            EditStack(listOf(Edit.Exposure(0.3f), dobleExpo())).toJson().replace("\"", "\\\"")
        }"}]"""
        val leido = CustomStylesCodec.fromJson(json).single()
        assertEquals(
            listOf(Tool.EXPOSURE, Tool.DOUBLE_EXPO),
            EditStack.fromJson(leido.editsJson).edits.map { it.toolId },
            "en el propio movil la capa tiene que sobrevivir"
        )
    }

    @Test
    fun `un look normal sigue viajando intacto`() {
        // Lo de siempre, que es casi todo: ni se toca el texto del codigo.
        val style = CustomStyle(
            id = "x",
            name = "Tarde de agosto",
            editsJson = EditStack(listOf(Edit.Exposure(stops = 0.8f), Edit.Vignette(strength = 0.4f))).toJson()
        )
        val leido = LookCodec.decode(LookCodec.encode(style))
        assertTrue(leido is LookCodec.Result.Ok, "el codigo tendria que leerse")
        assertEquals(
            style.editsJson, (leido as LookCodec.Result.Ok).style.editsJson,
            "el JSON tendria que llegar tal cual, sin pasar por el filtro"
        )
    }
}

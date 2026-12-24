package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * El espejo horizontal, de punta a punta (#302).
 *
 * La app no tenia manera de voltear una foto: el panel Rotar daba los dos cuartos de vuelta y
 * se acababa ahi, y `mirrorX` solo existia para la orientacion que viene escrita en el EXIF.
 *
 * El espejo se hornea DESPUES del giro y ANTES del enderezado, que es el orden que ya usaba
 * [ExifOrientation]. Lo que se mide aqui es que ese orden lo respetan todos los que tienen
 * que recorrerlo - el encuadre, los puntos colocados, la cara del detector y el camino de
 * vuelta del dedo - porque si uno solo lo hace a su manera, lo que se ve y lo que se toca
 * dejan de coincidir.
 */
class MirrorTest {

    private val srcW = 1200
    private val srcH = 800

    // --- La geometria

    @Test
    fun `por defecto no hay espejo, que es como estaba todo antes`() {
        assertFalse(GeometryModel().mirrorX)
    }

    @Test
    fun `voltear dos veces deja la foto como estaba`() {
        val g = GeometryModel(
            quarterTurns = 1, straightenDeg = 7f,
            cropLeft = 0.2f, cropTop = 0.1f, cropRight = 0.7f, cropBottom = 0.9f
        )
        val ida = g.mirrored().mirrored()
        // Con tolerancia y no bit a bit: reflejar es `1 - x`, y `1f - (1f - 0,2f)` vale
        // 0,19999999. El error se queda en el ulp y no se acumula, que es lo mismo que ya
        // pasa con los giros y esta medido en PointTurnTest.
        assertEquals(g.quarterTurns, ida.quarterTurns)
        assertEquals(g.mirrorX, ida.mirrorX)
        assertEquals(g.straightenDeg, ida.straightenDeg, 1e-6f)
        assertEquals(g.cropLeft, ida.cropLeft, 1e-6f)
        assertEquals(g.cropTop, ida.cropTop, 1e-6f)
        assertEquals(g.cropRight, ida.cropRight, 1e-6f)
        assertEquals(g.cropBottom, ida.cropBottom, 1e-6f)
    }

    @Test
    fun `el recorte se refleja en x y no se mueve en y`() {
        // Sus cuatro numeros son fracciones del lienzo que se ve: el espejo cambia cual de
        // los dos bordes es el izquierdo. Sin esto, el encuadre elegido pasaba a encuadrar
        // otro trozo de la foto.
        val g = GeometryModel(cropLeft = 0.1f, cropTop = 0.25f, cropRight = 0.4f, cropBottom = 0.75f)
        val m = g.mirrored()
        assertEquals(0.6f, m.cropLeft, 1e-6f)
        assertEquals(0.9f, m.cropRight, 1e-6f)
        assertEquals(0.25f, m.cropTop, 1e-6f, "el espejo no toca el eje vertical")
        assertEquals(0.75f, m.cropBottom, 1e-6f)
    }

    @Test
    fun `el recorte reflejado mide lo mismo`() {
        val g = GeometryModel(cropLeft = 0.1f, cropRight = 0.4f)
        assertEquals(g.cropWidthNorm, g.mirrored().cropWidthNorm, 1e-6f)
    }

    @Test
    fun `el enderezado cambia de signo`() {
        // Una inclinacion vista en un espejo se inclina al otro lado. Sin esto, voltear una
        // foto enderezada 5 grados la dejaba torcida 10.
        assertEquals(-5f, GeometryModel(straightenDeg = 5f).mirrored().straightenDeg, 1e-6f)
    }

    @Test
    fun `el espejo no cambia los cuartos de vuelta`() {
        assertEquals(2, GeometryModel(quarterTurns = 2).mirrored().quarterTurns)
    }

    // --- Los puntos

    @Test
    fun `sin espejo la fraccion es la de siempre`() {
        // El default tiene que reproducir lo que hacia la version de antes, llamada a
        // llamada: es el unico modo de que nada que ya funcionaba cambie.
        for (t in 0..3) {
            assertEquals(
                PointTurn.fraction(0.3f, 0.7f, t),
                PointTurn.fraction(0.3f, 0.7f, t, mirror = false),
                "turns=$t"
            )
        }
    }

    @Test
    fun `el espejo va despues del giro, no antes`() {
        // Con el espejo antes del giro su eje dependeria de cuantos cuartos lleve la foto, y
        // un cuarto de vuelta lo convertiria en un espejo VERTICAL en pantalla. Medido sobre
        // un punto asimetrico: girar un cuarto lleva (0,3 , 0,7) a (0,3 , 0,3), y de ahi el
        // espejo lo cruza a (0,7 , 0,3).
        val (x, y) = PointTurn.fraction(0.3f, 0.7f, 1, mirror = true)
        assertEquals(0.7f, x, 1e-5f)
        assertEquals(0.3f, y, 1e-5f)
        // El otro orden habria dado (0,3 , 0,7), que es lo que hay que descartar.
        val alReves = PointTurn.fraction(1f - 0.3f, 0.7f, 1)
        assertNotEquals(alReves.first, x, "el espejo se esta aplicando antes del giro")
    }

    @Test
    fun `reflejar dos veces devuelve el mismo punto`() {
        val (x, y) = PointTurn.fraction(0.137f, 0.42f, 0, mirror = true)
        val (x2, y2) = PointTurn.fraction(x, y, 0, mirror = true)
        assertEquals(0.137f, x2, 1e-5f)
        assertEquals(0.42f, y2, 1e-5f)
    }

    @Test
    fun `los puntos de las herramientas se reflejan todos`() {
        // La lista entera de lo que lleva puntos: si uno se queda sin reflejar, esa
        // herramienta pasa a actuar al otro lado de la foto.
        val sel = Edit.Selective(points = listOf(ControlPoint(x = 0.2f, y = 0.6f)))
        assertEquals(
            0.8f,
            (PointTurn.edit(sel, 0, mirror = true) as Edit.Selective).points[0].x,
            1e-5f
        )

        val vin = Edit.Vignette(strength = 0.5f, centerX = 0.25f, centerY = 0.4f)
        val vinM = PointTurn.edit(vin, 0, mirror = true) as Edit.Vignette
        assertEquals(0.75f, vinM.centerX, 1e-5f)
        assertEquals(0.4f, vinM.centerY, 1e-5f)

        val blur = Edit.LensBlur(strength = 0.5f, centerX = 0.3f)
        assertEquals(0.7f, (PointTurn.edit(blur, 0, mirror = true) as Edit.LensBlur).centerX, 1e-5f)

        val vintage = Edit.Vintage(strength = 0.5f, centerX = 0.3f)
        assertEquals(0.7f, (PointTurn.edit(vintage, 0, mirror = true) as Edit.Vintage).centerX, 1e-5f)

        val heal = Edit.Heal(strokes = listOf(HealStroke(radiusNorm = 0.1f, xs = listOf(0.1f), ys = listOf(0.5f))))
        assertEquals(0.9f, (PointTurn.edit(heal, 0, mirror = true) as Edit.Heal).strokes[0].xs[0], 1e-5f)

        val brush = Edit.Brush(strokes = listOf(HealStroke(radiusNorm = 0.1f, xs = listOf(0.1f), ys = listOf(0.5f))))
        assertEquals(0.9f, (PointTurn.edit(brush, 0, mirror = true) as Edit.Brush).strokes[0].xs[0], 1e-5f)

        val pose = Edit.HeadPose(
            leftEye = ControlPoint(x = 0.4f, y = 0.3f),
            rightEye = ControlPoint(x = 0.6f, y = 0.3f),
            mouth = ControlPoint(x = 0.5f, y = 0.5f)
        )
        val poseM = PointTurn.edit(pose, 0, mirror = true) as Edit.HeadPose
        assertEquals(0.6f, poseM.leftEye!!.x, 1e-5f)
        assertEquals(0.4f, poseM.rightEye!!.x, 1e-5f)
        assertEquals(0.5f, poseM.mouth!!.x, 1e-5f)
    }

    @Test
    fun `el texto que nadie ha arrastrado no se mueve`() {
        // Se coloca por su gravedad, y la gravedad no es un punto: sigue valiendo despues de
        // voltear. Mismo criterio que con los giros.
        // `placed` es derivado: una posicion negativa significa "sin arrastrar".
        val suelto = Edit.TextOverlay(content = "hola")
        assertEquals(-1f, (PointTurn.edit(suelto, 0, mirror = true) as Edit.TextOverlay).posX, 1e-5f)
        val puesto = Edit.TextOverlay(content = "hola", posX = 0.2f, posY = 0.5f)
        assertEquals(0.8f, (PointTurn.edit(puesto, 0, mirror = true) as Edit.TextOverlay).posX, 1e-5f)
    }

    @Test
    fun `las mascaras se reflejan`() {
        val m = LayerMask(strokes = listOf(HealStroke(radiusNorm = 0.1f, xs = listOf(0.25f), ys = listOf(0.5f))))
        assertEquals(0.75f, PointTurn.mask(m, 0, mirror = true).strokes[0].xs[0], 1e-5f)
    }

    // --- La pila

    @Test
    fun `la pila voltea los puntos, las mascaras y el encuadre a la vez`() {
        // Si los puntos se reflejan y el encuadre no, un punto puesto dentro del encuadre
        // puede acabar fuera, que es peor que no reflejar ninguno de los dos.
        val stack = EditStack()
        stack.apply(Edit.Selective(points = listOf(ControlPoint(x = 0.2f, y = 0.6f))))
        stack.adoptGeometry(GeometryModel(cropLeft = 0.1f, cropRight = 0.5f))
        stack.mirror()
        val sel = stack.edits.filterIsInstance<Edit.Selective>().single()
        assertEquals(0.8f, sel.points[0].x, 1e-5f)
        assertEquals(0.5f, stack.geometry.cropLeft, 1e-5f)
        assertEquals(0.9f, stack.geometry.cropRight, 1e-5f)
        assertTrue(stack.geometry.mirrorX)
    }

    @Test
    fun `el espejo se puede deshacer`() {
        // Es lo que el usuario espera del boton, igual que con el giro desde #205.
        val stack = EditStack()
        stack.apply(Edit.Vignette(strength = 0.4f, centerX = 0.2f))
        stack.mirror()
        assertTrue(stack.undo(), "el espejo no ha dejado paso de deshacer")
        assertFalse(stack.geometry.mirrorX)
        assertEquals(0.2f, stack.edits.filterIsInstance<Edit.Vignette>().single().centerX, 1e-5f)
    }

    // --- La cara

    @Test
    fun `la cara se cruza de lado y su inclinacion cambia de signo`() {
        val cara = PortraitMath.Face(found = true, x = 0.3f, y = 0.4f, radius = 0.2f, tiltDeg = 10f)
        val m = cara.mirrored()
        assertEquals(0.7f, m.x, 1e-5f)
        assertEquals(0.4f, m.y, 1e-5f, "voltear no mueve nada en vertical")
        assertEquals(-10f, m.tiltDeg, 1e-5f)
        assertEquals(cara.radius, m.radius, 1e-5f, "reflejar no cambia ningun lado")
    }

    @Test
    fun `el apano de cuando no hay cara no se refleja`() {
        // No describe nada de la foto, dice "el centro del encuadre", y el centro sigue
        // siendo el centro. Mismo criterio que turned y straightened.
        val apano = PortraitMath.Face()
        assertEquals(apano, apano.mirrored())
    }

    @Test
    fun `la cara elegida cambia de lado con el espejo`() {
        // Lo que ata el espejo con #300: con un recorte a la derecha y la foto volteada, la
        // cara que queda dentro del encuadre es la OTRA.
        val izquierda = PortraitMath.Face(found = true, x = 0.3f, y = 0.4f, radius = 0.2f, eyeDistance = 0.12f)
        val derecha = PortraitMath.Face(found = true, x = 0.7f, y = 0.4f, radius = 0.15f, eyeDistance = 0.09f)
        val caras = listOf(izquierda, derecha)
        val recorteDerecho = GeometryModel(cropLeft = 0.55f, cropRight = 1f)
        assertEquals(derecha, FaceChoice.best(caras, srcW, srcH, recorteDerecho))
        assertEquals(
            izquierda,
            FaceChoice.best(caras, srcW, srcH, recorteDerecho.copy(mirrorX = true)),
            "con la foto volteada la cara de la derecha de la pantalla es la de la izquierda de la foto"
        )
    }

    @Test
    fun `la eleccion de cara y la siembra de Pose siguen el mismo camino con espejo`() {
        // Las dos cuentas tienen que ser la misma: si derivan, Pose sembraria en un sitio y
        // la eleccion miraria otro.
        val cara = PortraitMath.Face(found = true, x = 0.3f, y = 0.35f, radius = 0.2f, eyeDistance = 0.12f)
        val g = GeometryModel(quarterTurns = 1, straightenDeg = 9f, mirrorX = true)
        val mia = FaceChoice.onCanvas(cara, srcW, srcH, g)
        val suya = cara.turned(1, srcW, srcH).mirrored().straightened(9f, srcH, srcW)
        assertEquals(suya, mia)
    }

    // --- El camino de vuelta del dedo

    @Test
    fun `viaje redondo con espejo`() {
        // La ida con la matematica de la cara, ya validada, y la vuelta con SourcePoint: si
        // las dos no son la misma cuenta en sentidos contrarios, el cuentagotas del balance
        // de blancos lee el color del otro lado de la foto.
        for (turns in 0..3) {
            for (deg in listOf(0f, 11f)) {
                val t = ((turns % 4) + 4) % 4
                val giradoW = if (t % 2 == 1) srcH else srcW
                val giradoH = if (t % 2 == 1) srcW else srcH
                val ida = PortraitMath.Face(found = true, x = 0.28f, y = 0.66f, radius = 0.2f)
                    .turned(turns, srcW, srcH)
                    .mirrored()
                    .straightened(deg, giradoW, giradoH)
                val v = SourcePoint.of(
                    ida.x, ida.y, turns, deg, emptyList(), srcW, srcH, mirror = true
                )
                assertTrue(v != null, "la vuelta ha dicho que no hay foto (turns=$turns deg=$deg)")
                assertEquals(0.28f, v.first, 0.01f, "x con turns=$turns deg=$deg")
                assertEquals(0.66f, v.second, 0.01f, "y con turns=$turns deg=$deg")
            }
        }
    }

    @Test
    fun `sin espejo el camino de vuelta es el de siempre`() {
        for (turns in 0..3) {
            assertEquals(
                SourcePoint.of(0.3f, 0.7f, turns, 0f, emptyList(), srcW, srcH),
                SourcePoint.of(0.3f, 0.7f, turns, 0f, emptyList(), srcW, srcH, mirror = false),
                "turns=$turns"
            )
        }
    }

    @Test
    fun `con espejo el dedo lee el otro lado de la foto`() {
        // El fallo que esto evita, medido en fracciones: tocar a un cuarto del borde
        // izquierdo de la pantalla tiene que leer a un cuarto del borde DERECHO de la foto.
        val v = SourcePoint.of(0.25f, 0.5f, 0, 0f, emptyList(), srcW, srcH, mirror = true)
        assertEquals(0.75f, v!!.first, 1e-4f)
        assertEquals(0.5f, v.second, 1e-4f)
    }

    @Test
    fun `el espejo se deshace antes de desgirar, no despues`() {
        // Los dos pasos no conmutan con un giro impar de por medio: hacerlos al reves
        // devolveria un punto reflejado en el OTRO eje.
        // El punto va asimetrico en los dos ejes a proposito: en el centro de uno de ellos
        // los dos ordenes coinciden y el test no mediria nada.
        val v = SourcePoint.of(0.25f, 0.3f, 1, 0f, emptyList(), srcW, srcH, mirror = true)!!
        // Espejo y luego desgiro, que es lo correcto: (0,25 , 0,3) -> (0,75 , 0,3) -> (0,3 , 0,25).
        assertEquals(0.3f, v.first, 1e-4f)
        assertEquals(0.25f, v.second, 1e-4f)
        // Al reves habria dado (0,7 , 0,75).
        val alReves = PointTurn.fraction(0.25f, 0.3f, 3).let { (x, y) -> Pair(1f - x, y) }
        assertNotEquals(alReves.first, v.first, "el espejo se esta deshaciendo despues de desgirar")
    }

    @Test
    fun `la pila refleja tambien las mascaras de las capas`() {
        // Una mascara es un trazo del dedo como cualquier otro: si la capa se refleja y su
        // mascara no, el efecto se aplica a un lado y se enmascara por el otro.
        val stack = EditStack()
        stack.apply(Edit.Details(structure = 0.5f))
        stack.setMask(stack.layerIds.single(), LayerMask(strokes = listOf(
            HealStroke(radiusNorm = 0.1f, xs = listOf(0.2f), ys = listOf(0.5f))
        )))
        stack.mirror()
        val m = stack.maskFor(stack.layerIds.single())
        assertTrue(m != null, "la mascara ha desaparecido")
        assertEquals(0.8f, m.strokes[0].xs[0], 1e-5f, "la mascara no se ha reflejado")
    }

    @Test
    fun `la siembra de Pose refleja los tres puntos`() {
        val cara = PortraitMath.Face(found = true, x = 0.3f, y = 0.35f, radius = 0.2f, eyeDistance = 0.12f)
        val sin = HeadPoseSeed.fromFaceOnCanvas(cara, srcW, srcH, 0, 0f)!!
        val con = HeadPoseSeed.fromFaceOnCanvas(cara, srcW, srcH, 0, 0f, mirror = true)!!
        assertEquals(1f - sin.leftEye.x, con.rightEye.x, 1e-4f, "el ojo izquierdo pasa a ser el derecho")
        assertEquals(1f - sin.rightEye.x, con.leftEye.x, 1e-4f)
        assertEquals(1f - sin.mouth.x, con.mouth.x, 1e-4f)
        assertEquals(sin.mouth.y, con.mouth.y, 1e-4f, "voltear no mueve nada en vertical")
    }

    @Test
    fun `la siembra refleja despues de girar, no antes`() {
        // Con un giro impar los dos ordenes dan puntos distintos, y el que vale es el que
        // hornea el render: primero el giro, despues el espejo.
        val cara = PortraitMath.Face(found = true, x = 0.3f, y = 0.35f, radius = 0.2f, eyeDistance = 0.12f)
        val mia = HeadPoseSeed.fromFaceOnCanvas(cara, srcW, srcH, 1, 0f, mirror = true)!!
        val bien = HeadPoseSeed.fromFace(
            cara.turned(1, srcW, srcH).mirrored(), srcH, srcW
        )!!
        assertEquals(bien.leftEye.x, mia.leftEye.x, 1e-4f)
        assertEquals(bien.leftEye.y, mia.leftEye.y, 1e-4f)
        val alReves = HeadPoseSeed.fromFace(
            cara.mirrored().turned(1, srcW, srcH), srcH, srcW
        )!!
        assertTrue(
            kotlin.math.abs(alReves.leftEye.y - mia.leftEye.y) > 1e-3f,
            "reflejar antes de girar da el mismo resultado: el test no mide el orden"
        )
    }

    // --- La sesion guardada

    @Test
    fun `una sesion guardada antes del espejo se lee igual que siempre`() {
        // El campo es nuevo en el JSON de la sesion: una guardada por la version de antes no
        // lo lleva, y tiene que leerse sin espejo en vez de reventar. Es lo que hace que
        // actualizar la app no estropee las fotos a medio editar.
        val viejo = """{"quarterTurns":1,"straightenDeg":4.0,"cropLeft":0.1,"cropTop":0.2,"cropRight":0.8,"cropBottom":0.9}"""
        val g = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
            .decodeFromString(GeometryModel.serializer(), viejo)
        assertFalse(g.mirrorX, "una sesion sin el campo tiene que salir sin espejo")
        assertEquals(1, g.quarterTurns)
        assertEquals(4f, g.straightenDeg, 1e-6f)
        assertEquals(0.1f, g.cropLeft, 1e-6f)
    }

    @Test
    fun `el espejo sobrevive a guardar y volver a leer`() {
        val g = GeometryModel(quarterTurns = 2, mirrorX = true, cropLeft = 0.3f)
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        val ida = json.decodeFromString(
            GeometryModel.serializer(), json.encodeToString(GeometryModel.serializer(), g)
        )
        assertTrue(ida.mirrorX)
        assertEquals(0.3f, ida.cropLeft, 1e-6f)
    }
}

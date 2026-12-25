package app.revela.core

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mirar la foto de cerca: ampliacion, arrastre de lo ampliado y navegador (#306-#308). */
class ZoomNavigatorTest {

    // --- quien puede pellizcar el visor (#307) ---

    @Test
    fun `sin herramienta se amplia siempre`() {
        assertTrue(ZoomNavigator.allowsViewportPinch(null, false))
    }

    @Test
    fun `las herramientas que ya usan dos dedos conservan su pellizco`() {
        // Texto escala y gira el rotulo, Doble exposicion la capa de encima: ahi no hay
        // punto que deseleccionar, asi que el pellizco es siempre suyo.
        assertFalse(ZoomNavigator.allowsViewportPinch(Tool.TEXT, false))
        assertFalse(ZoomNavigator.allowsViewportPinch(Tool.DOUBLE_EXPO, false))
    }

    @Test
    fun `con el punto seleccionado el pellizco es de la herramienta`() {
        // Selectivo pellizca el alcance de la marca (#263), Vineta el tamano del
        // centro (#303) y Desenfoque de lente la zona nitida (#422): ceder el gesto al
        // visor pondria dos significados encima (#447).
        assertFalse(ZoomNavigator.allowsViewportPinch(Tool.SELECTIVE, true))
        assertFalse(ZoomNavigator.allowsViewportPinch(Tool.VIGNETTE, true))
        assertFalse(ZoomNavigator.allowsViewportPinch(Tool.LENS_BLUR, true))
    }

    @Test
    fun `con el punto deseleccionado el pellizco amplia el visor`() {
        // El punto gris deja libres los dos dedos para mirar de cerca (#447).
        assertTrue(ZoomNavigator.allowsViewportPinch(Tool.SELECTIVE, false))
        assertTrue(ZoomNavigator.allowsViewportPinch(Tool.VIGNETTE, false))
        assertTrue(ZoomNavigator.allowsViewportPinch(Tool.LENS_BLUR, false))
    }

    @Test
    fun `las que ensenan el lienzo entero no se amplian`() {
        // Sus tiradores van pegados al borde del lienzo: ampliar los sacaria de la
        // pantalla, que es el problema que arreglo #294.
        for (t in listOf(Tool.CROP, Tool.PERSPECTIVE, Tool.EXPAND)) {
            assertFalse(t, ZoomNavigator.allowsViewportPinch(t, false))
            assertTrue(t, ViewportMath.showsWholeCanvas(t))
        }
    }

    @Test
    fun `las que pintan a dedo si se amplian`() {
        // Son el motivo de la issue: el pincel de Sanacion arranca al 5% del encuadre.
        for (t in listOf(Tool.HEAL, Tool.BRUSH, "mask", Tool.HEAD_POSE, Tool.CURVES)) {
            assertTrue(t, ZoomNavigator.allowsViewportPinch(t, false))
        }
    }

    // --- la ampliacion ---

    @Test
    fun `el pellizco multiplica y se acota en los dos extremos`() {
        assertEquals(2f, ZoomNavigator.scaled(1f, 2f), 1e-5f)
        assertEquals(3f, ZoomNavigator.scaled(1.5f, 2f), 1e-5f)
        assertEquals(ZoomNavigator.MAX_SCALE, ZoomNavigator.scaled(5f, 4f), 1e-5f)
        assertEquals(ZoomNavigator.MIN_SCALE, ZoomNavigator.scaled(1.2f, 0.1f), 1e-5f)
    }

    @Test
    fun `un factor imposible deja la ampliacion como esta`() {
        assertEquals(2f, ZoomNavigator.scaled(2f, 0f), 1e-5f)
        assertEquals(2f, ZoomNavigator.scaled(2f, -1f), 1e-5f)
    }

    @Test
    fun `el doble toque va y vuelve`() {
        assertEquals(ZoomNavigator.CLOSE_SCALE, ZoomNavigator.doubleTapScale(1f), 1e-5f)
        assertEquals(ZoomNavigator.MIN_SCALE, ZoomNavigator.doubleTapScale(2.5f), 1e-5f)
        // Ampliada por poco que sea, el doble toque devuelve al ajuste.
        assertEquals(ZoomNavigator.MIN_SCALE, ZoomNavigator.doubleTapScale(1.3f), 1e-5f)
    }

    @Test
    fun `el doble toque no se pasa del tope`() {
        assertTrue(ZoomNavigator.CLOSE_SCALE < ZoomNavigator.MAX_SCALE)
        assertTrue(ZoomNavigator.CLOSE_SCALE > ZoomNavigator.MIN_SCALE)
    }

    @Test
    fun `el doble toque amplia por donde senala el dedo`() {
        // Centro: no hay nada que corregir.
        assertEquals(0f, ZoomNavigator.focusTranslation(500f, 1000f, 2.5f), 1e-4f)
        // A la derecha del centro: la capa escala desde el centro, asi que el punto se
        // iria mas a la derecha todavia y hay que traerlo de vuelta.
        val t = ZoomNavigator.focusTranslation(800f, 1000f, 2f)
        assertEquals(-300f, t, 1e-4f)
        // Y entonces ese punto acaba donde estaba.
        val c = 500f
        assertEquals(800f, c + (800f - c) * 2f + t, 1e-3f)
    }

    // --- el arrastre de lo ampliado (#308) ---

    @Test
    fun `el caso que mataba el arrastre entero`() {
        // box == img, ampliacion 2: el codigo viejo calculaba minT=500 y maxT=-500,
        // saltaba la guarda `minT >= maxT` y devolvia 0 para cualquier arrastre.
        // Medido en el emulador antes del arreglo: la frontera entre cuadrantes no se
        // movia ni un pixel tras arrastrar 500 px.
        val t = ZoomNavigator.clampTranslation(1000f, 1000f, 0f, 0f, 120f, 2f)
        assertEquals(120f, t, 1e-4f)
    }

    @Test
    fun `el arrastre llega hasta pegar la foto al borde y no mas`() {
        // Con box=img=1000 y escala 2 la foto escalada mide 2000: sobran 500 por cada lado.
        assertEquals(500f, ZoomNavigator.clampTranslation(1000f, 1000f, 0f, 0f, 9999f, 2f), 1e-4f)
        assertEquals(-500f, ZoomNavigator.clampTranslation(1000f, 1000f, 0f, 0f, -9999f, 2f), 1e-4f)
    }

    @Test
    fun `en el extremo la foto toca el borde del visor justo`() {
        val box = 1000f
        val scale = 3f
        val t = ZoomNavigator.clampTranslation(box, box, 0f, 0f, 9999f, scale)
        val c = box / 2f
        // Borde izquierdo de la foto escalada, en pixeles de pantalla: pegado al 0.
        assertEquals(0f, c + (0f - c) * scale + t, 1e-3f)
    }

    @Test
    fun `una foto que no llena el visor se queda centrada`() {
        // No hay nada que elegir: el unico sitio donde no se despega de los bordes es el
        // centro. Es ademas el caso que el codigo viejo SI dejaba mover, al reves.
        assertEquals(0f, ZoomNavigator.clampTranslation(400f, 1000f, 0f, 0f, 300f, 1f), 1e-4f)
        assertEquals(0f, ZoomNavigator.clampTranslation(1000f, 1000f, 0f, 0f, 300f, 1f), 1e-4f)
    }

    @Test
    fun `el arrastre parte de donde estaba`() {
        val t = ZoomNavigator.clampTranslation(1000f, 1000f, 0f, 200f, 50f, 2f)
        assertEquals(250f, t, 1e-4f)
    }

    @Test
    fun `el recorte corre el limite igual que corre el layout`() {
        // Con un recorte descentrado la caja del encuadre ya esta corrida: si el limite
        // no contara esa misma correccion, la foto se sacaria del visor por un lado.
        val img = 2000f
        val box = 1000f
        val off = 300f
        val scale = 1f
        val der = ZoomNavigator.clampTranslation(img, box, off, 0f, 9999f, scale)
        val izq = ZoomNavigator.clampTranslation(img, box, off, 0f, -9999f, scale)
        val c = box / 2f
        val imgLeft = (box - img) / 2f + off
        assertEquals(0f, c + (imgLeft - c) * scale + der, 1e-3f)
        assertEquals(box, c + (imgLeft + img - c) * scale + izq, 1e-3f)
        // Y el recorte desplaza el rango: sin el saldria simetrico.
        assertTrue("el recorte tiene que descentrar el rango", abs(der + izq) > 1f)
    }

    @Test
    fun `medidas degeneradas no explotan`() {
        assertEquals(0f, ZoomNavigator.clampTranslation(0f, 1000f, 0f, 0f, 100f, 2f), 1e-4f)
        assertEquals(0f, ZoomNavigator.clampTranslation(1000f, 0f, 0f, 0f, 100f, 2f), 1e-4f)
    }

    @Test
    fun `sin herramienta un dedo arrastra la foto ampliada`() {
        assertTrue(ZoomNavigator.allowsOneFingerPan(null, 2.5f))
    }

    @Test
    fun `con la foto ajustada un dedo no arrastra`() {
        assertFalse(ZoomNavigator.allowsOneFingerPan(null, 1f))
    }

    @Test
    fun `con una herramienta abierta el dedo es de la herramienta`() {
        // Aqui esta el trazo de Sanacion: si el visor se quedara el dedo, dejaria de
        // pintarse (medido: la pila se quedaba vacia donde salia `heal`).
        assertFalse(ZoomNavigator.allowsOneFingerPan(Tool.HEAL, 2.5f))
        assertFalse(ZoomNavigator.allowsOneFingerPan(Tool.BRUSH, 3f))
        assertFalse(ZoomNavigator.allowsOneFingerPan(Tool.CROP, 2f))
    }

    @Test
    fun `dos toques seguidos en el mismo sitio son doble toque`() {
        assertTrue(ZoomNavigator.isDoubleTap(120L, 8f, 300L, 24f))
    }

    @Test
    fun `dos toques lentos no son doble toque`() {
        assertFalse(ZoomNavigator.isDoubleTap(900L, 2f, 300L, 24f))
    }

    @Test
    fun `dos toques lejanos no son doble toque`() {
        // Tocar dos esquinas distintas es mirar dos sitios, no pedir un acercamiento.
        assertFalse(ZoomNavigator.isDoubleTap(100L, 300f, 300L, 24f))
    }

    @Test
    fun `un hueco imposible no cuenta`() {
        // Sin toque anterior el hueco sale negativo y no puede confundirse con un doble.
        assertFalse(ZoomNavigator.isDoubleTap(-50L, 0f, 300L, 24f))
    }

    @Test
    fun `el arrastre se mide en pixeles de pantalla`() {
        // El detector cuelga por dentro de la capa que amplia, asi que recibe el arrastre
        // ya dividido por la ampliacion. Medido a 2,5x antes de corregirlo: 400 px de dedo
        // movian la foto 160, que es justo 400 / 2,5.
        assertEquals(400f, ZoomNavigator.panToScreen(160f, 2.5f), 1e-4f)
        assertEquals(100f, ZoomNavigator.panToScreen(100f, 1f), 1e-4f)
        assertEquals(-250f, ZoomNavigator.panToScreen(-125f, 2f), 1e-4f)
    }

    @Test
    fun `una ampliacion imposible no anula el arrastre`() {
        assertEquals(50f, ZoomNavigator.panToScreen(50f, 0f), 1e-4f)
    }

    @Test
    fun `el dedo y la foto recorren lo mismo`() {
        // Punta a punta: el dedo recorre 300 px de pantalla a 3x y la foto tiene que
        // acabar 300 px mas alla, no 100.
        val scale = 3f
        val panLocal = 300f / scale
        val t = ZoomNavigator.clampTranslation(
            1000f, 1000f, 0f, 0f, ZoomNavigator.panToScreen(panLocal, scale), scale
        )
        assertEquals(300f, t, 1e-3f)
    }

    // --- el navegador (#306) ---

    @Test
    fun `ajustada se ve la caja entera`() {
        val (start, size) = ZoomNavigator.visibleSpan(1000f, 0f, 1f)
        assertEquals(0f, start, 1e-4f)
        assertEquals(1f, size, 1e-4f)
        assertFalse(ZoomNavigator.showsNavigator(1f))
    }

    @Test
    fun `al doble de cerca se ve la mitad del lado`() {
        val (start, size) = ZoomNavigator.visibleSpan(1000f, 0f, 2f)
        assertEquals(0.25f, start, 1e-4f)
        assertEquals(0.5f, size, 1e-4f)
        assertTrue(ZoomNavigator.showsNavigator(2f))
    }

    @Test
    fun `arrastrada al extremo el trozo visible se pega al borde`() {
        val box = 1000f
        val scale = 2f
        val t = ZoomNavigator.clampTranslation(box, box, 0f, 0f, 9999f, scale)
        val (start, size) = ZoomNavigator.visibleSpan(box, t, scale)
        assertEquals(0f, start, 1e-4f)
        assertEquals(0.5f, size, 1e-4f)
        val t2 = ZoomNavigator.clampTranslation(box, box, 0f, 0f, -9999f, scale)
        val (start2, size2) = ZoomNavigator.visibleSpan(box, t2, scale)
        assertEquals(1f, start2 + size2, 1e-4f)
    }

    @Test
    fun `el trozo visible nunca se sale de la caja`() {
        for (s in listOf(1f, 1.5f, 3f, 6f)) {
            for (t in listOf(-9999f, -300f, 0f, 300f, 9999f)) {
                val (start, size) = ZoomNavigator.visibleSpan(1000f, t, s)
                assertTrue("start $start", start >= 0f && start <= 1f)
                assertTrue("size $size", size >= 0f && start + size <= 1.0001f)
            }
        }
    }

    @Test
    fun `cuanto mas cerca menos se ve`() {
        var previo = 2f
        for (s in listOf(1f, 2f, 4f, 6f)) {
            val size = ZoomNavigator.visibleSpan(1000f, 0f, s).second
            assertTrue("a %fx se ve %f".format(s, size), size < previo)
            previo = size
        }
    }

    @Test
    fun `el navegador se va a la esquina de la foto visible`() {
        val (dx, dy) = ZoomNavigator.cornerOffset(
            boxWpx = 1000f, boxHpx = 600f, fitScale = 1f,
            navWpx = 220f, navHpx = 132f, marginPx = 20f, shiftPx = 0f
        )
        // Esquina derecha: el centro del navegador entra media anchura mas el aire.
        assertEquals(500f - 110f - 20f, dx, 1e-4f)
        assertEquals(-300f + 66f + 20f, dy, 1e-4f)
    }

    @Test
    fun `el navegador sigue a la foto cuando el panel la encoge y la sube`() {
        val sinPanel = ZoomNavigator.cornerOffset(1000f, 600f, 1f, 220f, 132f, 20f, 0f)
        val conPanel = ZoomNavigator.cornerOffset(1000f, 600f, 0.7f, 220f, 132f, 20f, 150f)
        // Encogida, la esquina derecha esta mas cerca del centro.
        assertTrue(conPanel.first < sinPanel.first)
        // Y subida, el navegador sube lo mismo.
        assertEquals(-150f, conPanel.second - (-600f * 0.7f / 2f + 66f + 20f), 1e-4f)
    }

    @Test
    fun `a 1x el pincel guarda el radio de siempre`() {
        // #386: lo pintado antes y lo pintado sin ampliar tiene que salir igual.
        assertEquals(0.05f, ZoomNavigator.strokeRadius(0.05f, 1f), 0f)
    }

    @Test
    fun `ampliar hace el pincel mas fino, como en Snapseed`() {
        // Tamano fijo en pantalla: a 2x cubre la mitad de foto, a 4x la cuarta parte.
        assertEquals(0.025f, ZoomNavigator.strokeRadius(0.05f, 2f), 1e-6f)
        assertEquals(0.0125f, ZoomNavigator.strokeRadius(0.05f, 4f), 1e-6f)
    }

    @Test
    fun `una escala fuera de rango no dispara el radio`() {
        // Ni dividir por cero ni un pincel mas gordo que el deslizador.
        assertEquals(0.05f, ZoomNavigator.strokeRadius(0.05f, 0f), 0f)
        assertEquals(0.05f / ZoomNavigator.MAX_SCALE, ZoomNavigator.strokeRadius(0.05f, 100f), 1e-7f)
    }
}

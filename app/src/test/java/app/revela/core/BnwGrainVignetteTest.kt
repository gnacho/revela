package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Parametros nuevos de Blanco y negro, Grano y Vineta (#38).
 *
 * Las tres herramientas tenian un solo control. Lo que se protege aqui es que los
 * valores por defecto dejen el render EXACTAMENTE como estaba (hay fotos guardadas
 * con estas capas) y que cada control nuevo haga lo suyo y solo lo suyo.
 */
class BnwGrainVignetteTest {

    private val w = 64
    private val h = 64

    private fun gris(v: Int): IntArray = IntArray(w * h) {
        (0xFF shl 24) or (v shl 16) or (v shl 8) or v
    }

    private fun rgb(r: Int, g: Int, b: Int): IntArray = IntArray(w * h) {
        (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun canal(p: Int, shift: Int) = (p ushr shift) and 0xFF

    private fun luma(p: Int): Float =
        0.2126f * canal(p, 16) + 0.7152f * canal(p, 8) + 0.0722f * canal(p, 0)

    private fun centro(px: IntArray) = px[(h / 2) * w + (w / 2)]

    private fun esquina(px: IntArray) = px[0]

    // --- Vineta -------------------------------------------------------------

    @Test
    fun `la vineta por defecto sigue oscureciendo solo el borde`() {
        val px = gris(200)
        FrameMath.applyVignette(px, w, h, 0.8f)
        assertEquals(200, canal(centro(px), 16), "el centro no se toca")
        assertTrue(canal(esquina(px), 16) < 120, "la esquina deberia oscurecerse")
    }

    @Test
    fun `el brillo interior aclara el centro sin tocar la esquina`() {
        val base = gris(120)
        val px = gris(120)
        FrameMath.applyVignette(px, w, h, 0f, inner = 1f)
        assertTrue(canal(centro(px), 16) > canal(centro(base), 16), "el centro deberia subir")
        assertEquals(canal(esquina(base), 16), canal(esquina(px), 16), "la esquina no")
    }

    @Test
    fun `el brillo interior negativo hunde el centro`() {
        val px = gris(120)
        FrameMath.applyVignette(px, w, h, 0f, inner = -1f)
        assertTrue(canal(centro(px), 16) < 120, "el centro deberia bajar")
    }

    @Test
    fun `mover el centro mueve la zona protegida`() {
        val px = gris(200)
        FrameMath.applyVignette(px, w, h, 0.9f, centerX = 0.0f, centerY = 0.0f)
        assertEquals(200, canal(esquina(px), 16), "la esquina es ahora el centro y no se toca")
        val opuesta = px[(h - 1) * w + (w - 1)]
        assertTrue(canal(opuesta, 16) < 120, "la esquina opuesta deberia oscurecerse")
    }

    @Test
    fun `con el centro movido la caida sigue llegando al borde`() {
        val px = gris(255)
        FrameMath.applyVignette(px, w, h, 1f, centerX = 0.2f, centerY = 0.2f)
        // la esquina mas lejana al centro es la de abajo a la derecha: tiene que
        // llegar a negro, que es lo que garantiza normalizar contra ella
        assertTrue(canal(px[(h - 1) * w + (w - 1)], 16) < 10, "el extremo deberia llegar a negro")
    }

    @Test
    fun `vineta neutra no toca nada`() {
        val base = gris(128)
        val px = gris(128)
        FrameMath.applyVignette(px, w, h, 0f, inner = 0f)
        for (i in px.indices) {
            assertEquals(base[i], px[i], "el pixel $i no deberia cambiar")
        }
    }

    @Test
    fun `la vineta no se sale del rango`() {
        val px = gris(250)
        FrameMath.applyVignette(px, w, h, 1f, inner = 1f)
        for (p in px) {
            for (shift in listOf(16, 8, 0)) {
                assertTrue(canal(p, shift) in 0..255, "canal fuera de rango")
            }
        }
    }

    @Test
    fun `la vineta guarda centro y brillo interior al serializar`() {
        val stack = EditStack().apply {
            apply(Edit.Vignette(0.5f, inner = -0.3f, centerX = 0.2f, centerY = 0.8f))
        }
        val v = EditStack.fromJson(stack.toJson()).edits.first() as Edit.Vignette
        assertEquals(-0.3f, v.inner, 1e-6f)
        assertEquals(0.2f, v.centerX, 1e-6f)
        assertEquals(0.8f, v.centerY, 1e-6f)
    }

    @Test
    fun `una vineta vieja se lee centrada y sin brillo interior`() {
        val json = """{"edits":[{"type":"vignette","strength":0.6}]}"""
        val v = EditStack.fromJson(json).edits.first() as Edit.Vignette
        assertEquals(0.6f, v.strength, 1e-6f)
        assertEquals(0f, v.inner, 1e-6f)
        assertEquals(0.5f, v.centerX, 1e-6f, "sin el campo tiene que quedar centrada")
        assertEquals(0.5f, v.centerY, 1e-6f)
    }

    // --- Grano --------------------------------------------------------------

    @Test
    fun `el grano por defecto da el mismo resultado que antes del cambio`() {
        // El hash del canal 0 tiene que ser identico al de la version de un solo
        // canal, o las fotos guardadas con grano cambiarian de aspecto.
        val a = gris(128)
        val b = gris(128)
        FrameMath.applyGrain(a, w, h, 0.8f)
        FrameMath.applyGrain(b, w, h, 0.8f, size = 0f, colour = false)
        for (i in a.indices) {
            assertEquals(a[i], b[i], "el pixel $i deberia coincidir")
        }
    }

    @Test
    fun `el tamano del grano agrupa el ruido en grumos`() {
        // A la resolucion de referencia, que es donde el tamano vale lo que dice (#123).
        val w = FrameMath.REFERENCE_SIDE.toInt()
        val h = 64
        assertEquals(1, FrameMath.grainBlock(0f, w, h), "el minimo es un pixel")
        assertTrue(FrameMath.grainBlock(1f, w, h) > 1, "al maximo tiene que agrupar")
        val px = IntArray(w * h) { (0xFF shl 24) or (128 shl 16) or (128 shl 8) or 128 }
        FrameMath.applyGrain(px, w, h, 0.8f, size = 1f)
        val block = FrameMath.grainBlock(1f, w, h)
        // dos pixeles vecinos dentro del mismo grumo tienen que salir iguales
        assertEquals(px[0], px[1], "vecinos del mismo grumo")
        assertEquals(px[0], px[w], "vecinos del mismo grumo en vertical")
        assertTrue(px[0] != px[block] || px[0] != px[block * w], "grumos distintos deberian diferir")
    }

    @Test
    fun `el grano monocromo no inventa color`() {
        val px = gris(128)
        FrameMath.applyGrain(px, w, h, 0.9f)
        for (p in px) {
            assertEquals(canal(p, 16), canal(p, 8), "r y g deberian ir juntos")
            assertEquals(canal(p, 8), canal(p, 0), "g y b deberian ir juntos")
        }
    }

    @Test
    fun `el grano de color separa los canales`() {
        val px = gris(128)
        FrameMath.applyGrain(px, w, h, 0.9f, colour = true)
        val distintos = px.count { canal(it, 16) != canal(it, 8) || canal(it, 8) != canal(it, 0) }
        assertTrue(distintos > px.size / 2, "la mayoria de pixeles deberia tener canales distintos, hubo $distintos")
    }

    @Test
    fun `el grano en cero no toca nada`() {
        val base = gris(128)
        val px = gris(128)
        FrameMath.applyGrain(px, w, h, 0f, size = 1f, colour = true)
        for (i in px.indices) {
            assertEquals(base[i], px[i], "el pixel $i no deberia cambiar")
        }
    }

    @Test
    fun `el grano guarda tamano y color al serializar`() {
        val stack = EditStack().apply { apply(Edit.Grain(0.4f, size = 0.7f, colour = true)) }
        val g = EditStack.fromJson(stack.toJson()).edits.first() as Edit.Grain
        assertEquals(0.7f, g.size, 1e-6f)
        assertTrue(g.colour, "el grano de color deberia sobrevivir")
    }

    @Test
    fun `un grano viejo se lee fino y monocromo`() {
        val json = """{"edits":[{"type":"grain","strength":0.5}]}"""
        val g = EditStack.fromJson(json).edits.first() as Edit.Grain
        assertEquals(0.5f, g.strength, 1e-6f)
        assertEquals(0f, g.size, 1e-6f)
        assertFalse(g.colour, "sin el campo tiene que quedar monocromo")
    }

    // --- Blanco y negro -----------------------------------------------------

    @Test
    fun `el blanco y negro por defecto solo convierte`() {
        val px = rgb(200, 100, 50)
        applyBnw(px, "neutral")
        val p = px[0]
        assertEquals(canal(p, 16), canal(p, 8), "tiene que salir gris")
        assertEquals(canal(p, 8), canal(p, 0), "tiene que salir gris")
    }

    @Test
    fun `el brillo del blanco y negro aclara el gris`() {
        val base = rgb(120, 120, 120)
        val px = rgb(120, 120, 120)
        applyBnw(base, "neutral")
        applyBnw(px, "neutral", brightness = 1f)
        assertTrue(canal(px[0], 16) > canal(base[0], 16), "deberia aclarar")
    }

    @Test
    fun `el contraste del blanco y negro separa los extremos`() {
        val oscuro = rgb(60, 60, 60)
        val claro = rgb(200, 200, 200)
        applyBnw(oscuro, "neutral", contrast = 1f)
        applyBnw(claro, "neutral", contrast = 1f)
        assertTrue(canal(oscuro[0], 16) < 60, "lo oscuro deberia bajar")
        assertTrue(canal(claro[0], 16) > 200, "lo claro deberia subir")
    }

    @Test
    fun `brillo y contraste van sobre el gris y no antes`() {
        // Rojo puro: el canal rojo ya esta en el techo, asi que un brillo aplicado
        // ANTES del filtro se perderia entero en el recorte. Si se nota, es que va
        // despues, que es donde tiene que ir.
        val plano = rgb(255, 0, 0)
        val claro = rgb(255, 0, 0)
        applyBnw(plano, "red")
        applyBnw(claro, "red", brightness = 0.5f)
        val esperado = (canal(plano[0], 16) + 0.5f * BNW_BRIGHTNESS_RANGE * 255f).toInt()
        assertEquals(esperado, canal(claro[0], 16), "el brillo tiene que sumarse al gris ya filtrado")
    }

    @Test
    fun `el grano del blanco y negro necesita el tamano del marco`() {
        val sinMarco = gris(128)
        val conMarco = gris(128)
        applyBnw(sinMarco, "neutral", grain = 0.8f)
        applyBnw(conMarco, "neutral", grain = 0.8f, w = w, h = h)
        val iguales = sinMarco.indices.count { sinMarco[it] == conMarco[it] }
        assertTrue(iguales < sinMarco.size, "con marco deberia granularse, con $iguales iguales de ${sinMarco.size}")
    }

    @Test
    fun `el grano del blanco y negro no mete color`() {
        val px = rgb(180, 120, 60)
        applyBnw(px, "neutral", grain = 1f, w = w, h = h)
        for (p in px) {
            assertEquals(canal(p, 16), canal(p, 8), "deberia seguir siendo gris")
            assertEquals(canal(p, 8), canal(p, 0), "deberia seguir siendo gris")
        }
    }

    @Test
    fun `el blanco y negro no se sale del rango`() {
        val px = rgb(250, 250, 250)
        applyBnw(px, "neutral", brightness = 1f, contrast = 1f, grain = 1f, w = w, h = h)
        for (p in px) {
            assertTrue(canal(p, 16) in 0..255, "canal fuera de rango")
        }
    }

    @Test
    fun `el blanco y negro guarda sus tres parametros al serializar`() {
        val stack = EditStack().apply {
            apply(Edit.Bnw("red", brightness = 0.4f, contrast = -0.2f, grain = 0.6f))
        }
        val b = EditStack.fromJson(stack.toJson()).edits.first() as Edit.Bnw
        assertEquals("red", b.filter)
        assertEquals(0.4f, b.brightness, 1e-6f)
        assertEquals(-0.2f, b.contrast, 1e-6f)
        assertEquals(0.6f, b.grain, 1e-6f)
    }

    @Test
    fun `un blanco y negro viejo se lee sin revelado`() {
        val json = """{"edits":[{"type":"bnw","filter":"yellow"}]}"""
        val b = EditStack.fromJson(json).edits.first() as Edit.Bnw
        assertEquals("yellow", b.filter)
        assertEquals(0f, b.brightness, 1e-6f)
        assertEquals(0f, b.contrast, 1e-6f)
        assertEquals(0f, b.grain, 1e-6f)
    }

    // --- Pipeline -----------------------------------------------------------

    @Test
    fun `el pipeline pasa los parametros nuevos de las tres herramientas`() {
        fun render(e: Edit): IntArray {
            val px = rgb(140, 130, 120)
            FramePipeline.apply(px, w, h, EditStack(), listOf(e))
            return px
        }
        val bnwPlano = render(Edit.Bnw("neutral"))
        val bnwClaro = render(Edit.Bnw("neutral", brightness = 0.8f))
        assertTrue(luma(bnwClaro[0]) > luma(bnwPlano[0]), "el brillo del b/n tiene que llegar al render")

        // El grumo se mide sobre la imagen (#123), asi que el tamano solo se distingue
        // donde cabe: en 64 px de lado todos los tamanos son subpixel y salen iguales.
        fun renderGrande(e: Edit): IntArray {
            val gw = FrameMath.REFERENCE_SIDE.toInt()
            val gh = 32
            val px = IntArray(gw * gh) { (0xFF shl 24) or (140 shl 16) or (130 shl 8) or 120 }
            FramePipeline.apply(px, gw, gh, EditStack(), listOf(e))
            return px
        }
        val granoFino = renderGrande(Edit.Grain(0.8f))
        val granoGrueso = renderGrande(Edit.Grain(0.8f, size = 1f))
        assertTrue(
            granoFino.indices.any { granoFino[it] != granoGrueso[it] },
            "el tamano del grano tiene que llegar al render"
        )

        val vinCentrada = render(Edit.Vignette(0.9f))
        val vinMovida = render(Edit.Vignette(0.9f, centerX = 0.1f, centerY = 0.1f))
        assertTrue(
            vinCentrada.indices.any { vinCentrada[it] != vinMovida[it] },
            "el centro de la vineta tiene que llegar al render"
        )
    }
}

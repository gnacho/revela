package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Retrato como capa propia, con la cara localizada (#66). */
class PortraitTest {

    private fun pixel(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    private fun luma(p: Int): Double =
        0.299 * ((p ushr 16) and 0xFF) + 0.587 * ((p ushr 8) and 0xFF) + 0.114 * (p and 0xFF)

    /**
     * Una foto con DETALLE, no un degradado.
     *
     * Sobre un degradado liso el desenfoque devuelve casi la misma foto, asi que la
     * estructura no tiene nada que hacer y cambiar su escala no se nota: el test de
     * equivalencia con la receta antigua pasaba igual con la constante alterada.
     */
    private fun foto(w: Int = 64, h: Int = 64): IntArray = IntArray(w * h) { i ->
        val x = i % w
        val y = i / w
        val v = ((x * 255 / (w - 1)) + if ((x / 3 + y / 2) % 2 == 0) 40 else -40).coerceIn(0, 255)
        pixel(v, (v * 0.85f).toInt(), (v * 0.7f).toInt())
    }

    private fun render(px: IntArray, w: Int, h: Int, edits: List<Edit>): IntArray {
        val out = px.copyOf()
        FramePipeline.apply(out, w, h, EditStack(), edits)
        return out
    }

    /** Una cara: un ovalo de piel con poros, sobre un fondo liso. */
    private fun cara(w: Int, h: Int, poros: Boolean = true): IntArray {
        val px = IntArray(w * h) { pixel(70, 80, 95) }
        val cx = w * 0.5f
        val cy = h * 0.45f
        val r = minOf(w, h) * 0.3f
        for (y in 0 until h) {
            for (x in 0 until w) {
                val dx = (x - cx) / r
                val dy = (y - cy) / (r * 1.25f)
                if (dx * dx + dy * dy > 1f) continue
                // Poros: unos pocos niveles arriba y abajo, que es lo que el alisado debe
                // llevarse sin tocar nada mas.
                val n = if (poros && (x + y) % 3 == 0) 7 else 0
                px[y * w + x] = pixel(205 + n, 155 + n, 135 + n)
            }
        }
        return px
    }

    private val CARA = PortraitMath.Face(x = 0.5f, y = 0.45f, radius = 0.3f, found = true)

    @Test
    fun `el estilo de fabrica reproduce la receta anterior pixel a pixel`() {
        // Retrato era estructura -0,3, saturacion -0,05 y brillo 0,15, escalados por la
        // intensidad, y nada mas: ni alisado, ni ojos, ni foco.
        val w = 64
        val h = 64
        val px = foto(w, h)
        for (t in listOf(0.25f, 0.5f, 1f)) {
            val receta = render(
                px, w, h,
                listOf(
                    Edit.Details(structure = -0.3f * t),
                    Edit.Saturation(-0.05f * t),
                    Edit.Glow(0.15f * t)
                )
            )
            val capa = render(px, w, h, listOf(Edit.Portrait(strength = t)))
            assertTrue(receta.contentEquals(capa), "la intensidad $t no da el render de antes")
        }
    }

    @Test
    fun `a intensidad cero no toca nada`() {
        val w = 32
        val h = 32
        val px = foto(w, h)
        assertTrue(px.contentEquals(render(px, w, h, listOf(Edit.Portrait()))))
    }

    @Test
    fun `los ocho estilos dan ocho renders distintos`() {
        val w = 48
        val h = 48
        val px = cara(w, h)
        val renders = PortraitStyle.ids.associateWith {
            render(
                px, w, h,
                listOf(
                    Edit.Portrait(
                        strength = 0.9f, smoothing = 0.5f, style = it,
                        faceX = 0.5f, faceY = 0.45f, faceRadius = 0.3f, faceFound = true
                    )
                )
            )
        }
        for (a in PortraitStyle.ids) {
            for (b in PortraitStyle.ids) {
                if (a >= b) continue
                assertTrue(
                    !renders.getValue(a).contentEquals(renders.getValue(b)),
                    "los estilos $a y $b pintan lo mismo"
                )
            }
        }
    }

    @Test
    fun `el alisado se lleva los poros`() {
        val w = 64
        val h = 64
        val px = cara(w, h)
        val out = px.copyOf()
        PortraitMath.smoothSkin(out, w, h, 1f, CARA)
        // Diferencia media con el vecino DENTRO de la cara: los poros son justo eso.
        fun detalle(arr: IntArray): Double {
            val cx = w / 2
            val cy = (h * 0.45f).toInt()
            var s = 0.0
            var n = 0
            for (y in cy - 8 until cy + 8) {
                for (x in cx - 8 until cx + 8) {
                    s += Math.abs(luma(arr[y * w + x]) - luma(arr[y * w + x - 1]))
                    n++
                }
            }
            return s / n
        }
        assertTrue(detalle(out) < detalle(px) / 2, "${detalle(out)} contra ${detalle(px)}")
    }

    @Test
    fun `el alisado respeta un borde fuerte`() {
        // Es lo que separa alisar de difuminar: un desenfoque a secas se lleva por delante
        // las pestanas y el borde de los labios y deja una cara de muneco.
        val w = 64
        val h = 64
        val px = cara(w, h, poros = false)
        val cy = (h * 0.45f).toInt()
        // Una raya oscura de lado a lado de la cara, como una pestana.
        for (x in w / 2 - 10 until w / 2 + 10) px[cy * w + x] = pixel(30, 25, 25)
        val out = px.copyOf()
        PortraitMath.smoothSkin(out, w, h, 1f, CARA)
        val antes = luma(px[cy * w + w / 2])
        val ahora = luma(out[cy * w + w / 2])
        assertTrue(ahora < antes + 12, "la raya se difumino: $antes -> $ahora")
    }

    @Test
    fun `el alisado no sale de la cara`() {
        val w = 64
        val h = 64
        val px = cara(w, h)
        val out = px.copyOf()
        PortraitMath.smoothSkin(out, w, h, 1f, CARA)
        // Una esquina, bien lejos de la cara.
        for (y in 0 until 6) {
            for (x in 0 until 6) {
                assertEquals(px[y * w + x], out[y * w + x], "toco el fondo en $x,$y")
            }
        }
    }

    @Test
    fun `la claridad de ojos solo toca los ojos`() {
        val w = 80
        val h = 80
        val px = cara(w, h)
        val face = PortraitMath.Face(0.5f, 0.45f, 0.3f, eyeDistance = 0.2f, found = true)
        val out = px.copyOf()
        PortraitMath.clarifyEyes(out, w, h, 1f, face)
        val (ojo, _) = face.eyes(w, h)
        val cambiados = px.indices.filter { px[it] != out[it] }
        assertTrue(cambiados.isNotEmpty(), "no toco nada")
        // La barbilla, a un radio largo por debajo de los ojos, se queda como estaba.
        val barbilla = ((0.45f * h) + 0.28f * h).toInt() * w + w / 2
        assertEquals(px[barbilla], out[barbilla], "toco la barbilla")
        // Y lo que cambia cae cerca de alguno de los dos ojos.
        val reach = face.radius * minOf(w, h) * 0.45f
        val lejos = cambiados.count { i ->
            val x = (i % w).toFloat()
            val y = (i / w).toFloat()
            face.eyes(w, h).none { (ex, ey) ->
                Math.hypot((x - ex).toDouble(), (y - ey).toDouble()) <= reach
            }
        }
        assertEquals(0, lejos, "cambio $lejos pixeles fuera de los ojos")
    }

    @Test
    fun `los ojos caen por encima del centro de la cara`() {
        // El detector devuelve el punto medio entre los OJOS, no el centro de la cara.
        // Tomando uno por el otro, el alisado se iba a la frente y dejaba las mejillas
        // intactas, que es justo donde estan los poros.
        val (izq, der) = CARA.eyes(100, 100)
        assertTrue(izq.second < CARA.y * 100, "los ojos no estan por encima del centro")
        assertEquals(izq.second, der.second, 1e-4f, "los dos ojos a la misma altura")
    }

    @Test
    fun `la cara se trata como un ovalo, mas alta que ancha`() {
        val w = 100
        val h = 100
        val px = IntArray(w * h) { pixel(150, 150, 150) }
        // Un punto a la altura de la barbilla y otro a la misma distancia hacia la oreja.
        val cx = (CARA.x * w).toInt()
        val cy = (CARA.y * h).toInt()
        val r = (CARA.radius * minOf(w, h)).toInt()
        val barbilla = (cy + (r * 1.05f).toInt()) * w + cx
        val oreja = cy * w + cx + (r * 1.05f).toInt()
        val out = px.copyOf()
        PortraitMath.tintSkin(out, w, h, 1f, CARA, PortraitStyle.spec(PortraitStyle.WARM).skin)
        assertTrue(out[barbilla] != px[barbilla], "no llega a la barbilla")
        assertEquals(px[oreja], out[oreja], "se sale por la oreja")
    }

    @Test
    fun `el foco aclara la cara y hunde lo demas`() {
        val w = 64
        val h = 64
        val px = IntArray(w * h) { pixel(120, 120, 120) }
        val out = px.copyOf()
        PortraitMath.spotlight(out, w, h, 1f, CARA)
        val centro = luma(out[(h * 0.45f).toInt() * w + w / 2])
        val esquina = luma(out[2 * w + 2])
        assertTrue(centro > 120, "no aclaro la cara: $centro")
        assertTrue(esquina < 120 - 20, "no hundio el fondo: $esquina")
    }

    @Test
    fun `el foco sigue a la cara y no al centro del encuadre`() {
        // Una vineta cae hacia las esquinas del encuadre, y una cara casi nunca esta en el
        // centro: con una vineta de siempre, un retrato descentrado se llevaba la sombra
        // justo en la cara.
        val w = 64
        val h = 64
        val px = IntArray(w * h) { pixel(120, 120, 120) }
        val arriba = PortraitMath.Face(x = 0.25f, y = 0.2f, radius = 0.18f, found = true)
        val out = px.copyOf()
        PortraitMath.spotlight(out, w, h, 1f, arriba)
        val enLaCara = luma(out[(h * 0.2f).toInt() * w + (w * 0.25f).toInt()])
        val enElCentro = luma(out[h / 2 * w + w / 2])
        assertTrue(enLaCara > enElCentro + 30, "$enLaCara contra $enElCentro")
    }

    @Test
    fun `el viraje de piel solo entra dentro de la cara`() {
        val w = 64
        val h = 64
        val px = IntArray(w * h) { pixel(150, 150, 150) }
        val calido = px.copyOf()
        PortraitMath.tintSkin(calido, w, h, 1f, CARA, PortraitStyle.spec(PortraitStyle.WARM).skin)
        val dentro = calido[(h * 0.45f).toInt() * w + w / 2]
        assertTrue(
            ((dentro ushr 16) and 0xFF) > (dentro and 0xFF) + 5,
            "el calido no vira la piel"
        )
        assertEquals(px[2 * w + 2], calido[2 * w + 2], "viro el fondo")
    }

    @Test
    fun `sin cara se trabaja desde el centro y se dice`() {
        val sin = PortraitMath.Face()
        assertTrue(!sin.found, "una cara de apano no puede decir que se encontro")
        assertEquals(0.5f, sin.x, 1e-6f)
        // Y aun asi hace algo: el apano es trabajar desde el centro, no no hacer nada.
        val w = 48
        val h = 48
        val px = cara(w, h)
        val out = render(px, w, h, listOf(Edit.Portrait(strength = 1f, smoothing = 1f)))
        assertTrue(!px.contentEquals(out))
    }

    @Test
    fun `la separacion de ojos se estima si el detector no la dio`() {
        val sinOjos = PortraitMath.Face(0.5f, 0.45f, 0.3f, eyeDistance = 0f, found = true)
        val (izq, der) = sinOjos.eyes(100, 100)
        assertTrue(izq.first < 50f && der.first > 50f, "los ojos no rodean el centro")
        assertTrue(der.first - izq.first > 5f, "la separacion estimada es ridicula")
    }

    @Test
    fun `todo sobrevive a guardar y cargar`() {
        val stack = EditStack().apply {
            apply(
                Edit.Portrait(
                    strength = 0.8f, smoothing = 0.6f, eyes = 0.4f, spotlight = 0.3f,
                    faceX = 0.31f, faceY = 0.22f, faceRadius = 0.17f, eyeDistance = 0.12f,
                    faceFound = true, style = PortraitStyle.STUDIO
                )
            )
        }
        val p = EditStack.fromJson(stack.toJson()).edits.first() as Edit.Portrait
        assertEquals(0.6f, p.smoothing, 1e-6f)
        assertEquals(0.31f, p.faceX, 1e-6f)
        assertEquals(0.17f, p.faceRadius, 1e-6f)
        assertTrue(p.faceFound)
        assertEquals(PortraitStyle.STUDIO, p.style)
    }

    @Test
    fun `un retrato guardado sin los campos nuevos se lee con los de fabrica`() {
        val json = """{"edits":[{"type":"portrait","strength":0.5}]}"""
        val p = EditStack.fromJson(json).edits.first() as Edit.Portrait
        assertEquals(0.5f, p.strength, 1e-6f)
        assertEquals(0f, p.smoothing, 1e-6f, "el alisado viene apagado, como en la receta")
        assertEquals(0f, p.spotlight, 1e-6f, "el foco viene apagado")
        assertTrue(!p.faceFound, "una pila vieja no sabia donde estaba la cara")
        assertEquals(PortraitStyle.DEFAULT, p.style)
    }

    @Test
    fun `un estilo desconocido cae en el de fabrica`() {
        val w = 32
        val h = 32
        val px = foto(w, h)
        val raro = render(px, w, h, listOf(Edit.Portrait(strength = 0.7f, style = "loquesea")))
        val fabrica = render(px, w, h, listOf(Edit.Portrait(strength = 0.7f)))
        assertTrue(raro.contentEquals(fabrica))
    }
}

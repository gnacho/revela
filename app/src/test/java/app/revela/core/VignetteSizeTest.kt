package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * El tamano del centro de la vineta (#303).
 *
 * La herramienta tenia los dos brillos y el centro se movia con un toque, pero hasta donde
 * llegaba ese centro era [FrameMath.VIGNETTE_START], una constante dura: el mismo circulo
 * para un retrato que para un paisaje. En Snapseed se pellizca.
 *
 * Lo que se mide aqui es que el tamano llega hasta los pixeles, que el valor por defecto
 * pinta exactamente lo que pintaba la version de antes, y que el anillo que se dibuja cae
 * donde el efecto de verdad cambia.
 */
class VignetteSizeTest {

    private val w = 200
    private val h = 200

    /** Un lienzo gris plano, para que el unico que mueva los numeros sea la vineta. */
    private fun lienzo() = IntArray(w * h) { 0xFF808080.toInt() }

    private fun lum(px: IntArray, x: Int, y: Int) = (px[y * w + x] ushr 16) and 0xFF

    // --- Las cuentas del pellizco

    @Test
    fun `el valor de fabrica es la constante de siempre`() {
        // Si estos dos se separan, una foto guardada antes del pellizco cambiaria de aspecto
        // al abrirla, que es lo unico que no se puede permitir.
        assertEquals(FrameMath.VIGNETTE_START, VignetteSize.DEFAULT)
        assertEquals(VignetteSize.DEFAULT, Edit.Vignette().size)
    }

    @Test
    fun `el pellizco es multiplicativo`() {
        // Separar los dedos el doble dobla el circulo mida lo que mida, que es como se
        // comporta un pellizco en cualquier otro sitio.
        assertEquals(0.6f, VignetteSize.scaled(0.3f, 2f), 1e-6f)
        assertEquals(0.2f, VignetteSize.scaled(0.4f, 0.5f), 1e-6f)
    }

    @Test
    fun `el pellizco no se sale de los topes`() {
        assertEquals(VignetteSize.MAX, VignetteSize.scaled(0.8f, 10f), 1e-6f)
        assertEquals(VignetteSize.MIN, VignetteSize.scaled(0.2f, 0.01f), 1e-6f)
    }

    @Test
    fun `un factor imposible deja el tamano como estaba`() {
        // Cero o negativo daria un tamano absurdo que el tope de abajo convertiria en "el
        // centro mas pequeno posible", que no lo ha pedido nadie.
        assertEquals(0.4f, VignetteSize.scaled(0.4f, 0f), 1e-6f)
        assertEquals(0.4f, VignetteSize.scaled(0.4f, -2f), 1e-6f)
        assertEquals(0.4f, VignetteSize.scaled(0.4f, Float.NaN), 1e-6f)
        assertEquals(0.4f, VignetteSize.scaled(0.4f, Float.POSITIVE_INFINITY), 1e-6f)
    }

    // --- El anillo que se dibuja

    @Test
    fun `el anillo se mide contra la esquina mas lejana`() {
        // Es contra lo que normaliza su caida el render: dibujarlo contra cualquier otra
        // cosa lo pondria donde el efecto no esta. Centrado en una caja de 100x100, la
        // esquina esta a hypot(50,50) = 70,71, y la mitad del camino son 35,36.
        assertEquals(35.355f, VignetteSize.ringPx(0.5f, 50f, 50f, 100f, 100f), 0.01f)
    }

    @Test
    fun `con el centro movido el anillo crece, que es donde queda la esquina`() {
        // Pegado a la izquierda, la esquina mas lejana es la derecha: hypot(100,50) = 111,8.
        assertEquals(55.90f, VignetteSize.ringPx(0.5f, 0f, 50f, 100f, 100f), 0.01f)
    }

    @Test
    fun `una caja sin tamano no dibuja anillo`() {
        assertEquals(0f, VignetteSize.ringPx(0.5f, 0f, 0f, 0f, 0f), 1e-6f)
    }

    // --- Los pixeles

    @Test
    fun `el tamano por defecto pinta lo mismo que la version de antes`() {
        // La prueba de que nada cambia para quien no toque el pellizco: el camino nuevo con
        // el valor de fabrica tiene que dar el MISMO bitmap que el viejo, que es el que se
        // obtiene sin pasar el parametro.
        val antes = lienzo()
        FrameMath.applyVignette(antes, w, h, strength = 0.8f)
        val ahora = lienzo()
        FrameMath.applyVignette(ahora, w, h, strength = 0.8f, start = VignetteSize.DEFAULT)
        assertTrue(antes.contentEquals(ahora), "el valor de fabrica ha cambiado el resultado")
    }

    @Test
    fun `un centro mas grande deja mas foto sin oscurecer`() {
        // Lo que el usuario pide al separar los dedos: que la zona clara llegue mas lejos.
        // Se mide a medio camino entre el centro y el borde, que es donde los dos tamanos
        // se diferencian.
        val chico = lienzo()
        FrameMath.applyVignette(chico, w, h, strength = 0.8f, start = 0.2f)
        val grande = lienzo()
        FrameMath.applyVignette(grande, w, h, strength = 0.8f, start = 0.8f)
        val x = 150
        val y = 100
        assertTrue(
            lum(grande, x, y) > lum(chico, x, y),
            "con el centro grande (${lum(grande, x, y)}) tendria que haber mas luz que con el chico (${lum(chico, x, y)})"
        )
    }

    @Test
    fun `el centro se queda intacto con cualquier tamano`() {
        // El punto donde esta el centro no lo toca la caida exterior, lo mida como lo mida:
        // si lo tocara, el tamano habria dejado de ser un tamano y seria una fuerza.
        for (s in listOf(VignetteSize.MIN, 0.35f, VignetteSize.MAX)) {
            val px = lienzo()
            FrameMath.applyVignette(px, w, h, strength = 1f, start = s)
            assertEquals(0x80, lum(px, 100, 100), "el centro ha cambiado con size=$s")
        }
    }

    @Test
    fun `la esquina se oscurece del todo con cualquier tamano`() {
        // El otro extremo: la caida acaba en 1 en la esquina pase lo que pase, que es lo que
        // hace que el encuadre quede cubierto.
        for (s in listOf(VignetteSize.MIN, 0.35f, VignetteSize.MAX)) {
            val px = lienzo()
            FrameMath.applyVignette(px, w, h, strength = 1f, start = s)
            // Casi negro y no exactamente cero: la caida vale 1 en la esquina EXACTA, y el
            // ultimo pixel del bitmap queda medio pixel por dentro.
            assertTrue(lum(px, w - 1, h - 1) <= 4, "la esquina no se ha oscurecido con size=$s: ${lum(px, w - 1, h - 1)}")
        }
    }

    @Test
    fun `el brillo interior manda dentro del centro y lo sigue al cambiar de tamano`() {
        // El interior es el complementario de la caida: al agrandar el centro, el punto que
        // antes quedaba fuera pasa a estar dentro y empieza a aclararse.
        val x = 140
        val y = 100
        val chico = lienzo()
        FrameMath.applyVignette(chico, w, h, strength = 0f, inner = 1f, start = 0.2f)
        val grande = lienzo()
        FrameMath.applyVignette(grande, w, h, strength = 0f, inner = 1f, start = 0.9f)
        assertTrue(
            lum(grande, x, y) > lum(chico, x, y),
            "el brillo interior no ha seguido al tamano: chico=${lum(chico, x, y)} grande=${lum(grande, x, y)}"
        )
    }

    @Test
    fun `el tamano llega al pipeline desde la pila`() {
        // La cadena entera: lo que el pellizco guarda en el edit tiene que ser lo que pinta
        // el render. Sin esto el campo existiria y no haria nada, que es como estaba
        // `ControlPoint.radius` antes de #263.
        val chico = lienzo()
        FramePipeline.apply(
            chico, w, h,
            EditStack(listOf(Edit.Vignette(strength = 0.8f, size = 0.2f)))
        )
        val grande = lienzo()
        FramePipeline.apply(
            grande, w, h,
            EditStack(listOf(Edit.Vignette(strength = 0.8f, size = 0.8f)))
        )
        assertTrue(
            lum(grande, 150, 100) > lum(chico, 150, 100),
            "el pipeline esta ignorando el tamano"
        )
    }

    // --- La sesion guardada

    @Test
    fun `una vineta guardada antes del tamano se lee con el de siempre`() {
        // El campo es nuevo en el JSON: una sesion de la version de antes no lo lleva y
        // tiene que salir con la constante dura, no con un cero que la dejaria sin centro.
        val stack = EditStack.fromJson(
            """{"edits":[{"type":"vignette","strength":0.5,"inner":0.2}]}"""
        )
        val v = stack.edits.filterIsInstance<Edit.Vignette>().single()
        assertEquals(VignetteSize.DEFAULT, v.size, 1e-6f)
        assertEquals(0.5f, v.strength, 1e-6f)
    }

    @Test
    fun `el tamano sobrevive a guardar y volver a leer`() {
        val stack = EditStack()
        stack.apply(Edit.Vignette(strength = 0.5f, size = 0.72f))
        val leido = EditStack.fromJson(stack.toJson())
        assertEquals(0.72f, leido.edits.filterIsInstance<Edit.Vignette>().single().size, 1e-6f)
    }
}

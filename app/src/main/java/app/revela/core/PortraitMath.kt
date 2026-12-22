package app.revela.core

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Retrato (#66): lo que se hace SOBRE la cara, una vez se sabe donde esta.
 *
 * Encontrar la cara es cosa de Android y vive aparte, en `render/FaceFinder`. Aqui solo
 * entran numeros: donde cae la cara y como de grande es, en fracciones del lado. De ese
 * modo todo esto se puede probar sin emulador, que es lo unico que permite comprobar
 * pixel a pixel que el alisado respeta un borde.
 */
object PortraitMath {

    /** Hasta donde llega el alisado de piel, en radios de cara. */
    private const val SKIN_REACH = 1.15f

    /** Cuanto mas ancha que alta es una cara. */
    private const val FACE_ASPECT = 0.78f

    /**
     * Cuanta diferencia de nivel sigue contando como piel.
     *
     * Por encima de esto el pixel se deja como estaba: un poro se separa de su vecino en
     * unos pocos niveles, una pestana o el borde de un labio se separan en decenas. Es lo
     * que diferencia alisar de difuminar: un desenfoque a secas se lleva por delante las
     * dos cosas y deja una cara de muneco.
     */
    private const val SKIN_THRESHOLD = 26f

    /** Cuanto puede aclarar el foco la cara, y cuanto hunde el resto. */
    private const val SPOT_LIFT = 42f
    private const val SPOT_DROP = 95f

    /** Radio de la zona de cada ojo, en radios de cara. */
    private const val EYE_REACH = 0.42f

    /**
     * A que altura de la cara estan los ojos, en radios, contando desde el centro.
     *
     * Los ojos no estan en el centro de una cara, estan por encima: a ojo de buen cubero,
     * a un tercio del alto. Importa porque el detector devuelve el punto medio entre los
     * OJOS, no el centro de la cara, y tomando uno por el otro el alisado se iba a la
     * frente y dejaba las mejillas intactas, que es justo donde estan los poros.
     */
    const val EYE_HEIGHT = 0.33f

    /**
     * Alisado de piel que conserva los bordes.
     *
     * Se difumina la zona de la cara y despues cada pixel se queda con el difuminado
     * SOLO si la diferencia con el original es pequena. Lo caro de un bilateral de
     * verdad es la ventana por pixel; esto reutiliza un unico desenfoque y decide
     * despues, que da el mismo efecto en una cara y cuesta una pasada.
     */
    fun smoothSkin(
        pixels: IntArray,
        w: Int,
        h: Int,
        amount: Float,
        face: Face
    ) {
        val a = amount.coerceIn(0f, 1f)
        if (a <= 0f) return
        val cx = face.x * w
        val cy = face.y * h
        val radius = face.radius * min(w, h)
        if (radius <= 1f) return
        val reach = radius * SKIN_REACH
        // Un poro es detalle FINO, de unos pocos pixeles. Con un desenfoque grueso la
        // referencia se aleja tanto del original que casi toda la piel supera el umbral y
        // el filtro se protege a si mismo: medido en el emulador, el deslizador al 97%
        // bajaba el detalle de la mejilla un 2%.
        val blurRadius = max(1, (radius / 24f).toInt())
        val blurred = FrameMath.boxBlur(pixels, w, h, blurRadius)
        val x0 = max(0, (cx - reach).toInt())
        val x1 = min(w, (cx + reach).toInt() + 1)
        val y0 = max(0, (cy - reach).toInt())
        val y1 = min(h, (cy + reach).toInt() + 1)
        for (y in y0 until y1) {
            for (x in x0 until x1) {
                // Una cara es un ovalo, mas alta que ancha: con un circulo, o se queda
                // corto en la barbilla o se sale por las orejas.
                val d = dist((x - cx) / FACE_ASPECT, y - cy)
                if (d > reach) continue
                // El efecto se apaga hacia el borde de la cara: un corte limpio dejaria
                // un disco liso pegado sobre una mejilla con poros.
                val edge = 1f - smoothstep(radius * 0.75f, reach, d)
                val i = y * w + x
                val p = pixels[i]
                val q = blurred[i]
                val diff = abs(luma(p) - luma(q))
                val keep = 1f - smoothstep(SKIN_THRESHOLD * 0.5f, SKIN_THRESHOLD, diff)
                val k = a * edge * keep
                if (k <= 0f) continue
                pixels[i] = mix(p, q, k)
            }
        }
    }

    /**
     * Claridad de los ojos: contraste local en la zona de los ojos y nada mas.
     *
     * El ojo es lo que mira quien ve un retrato, y es justo lo que el alisado de piel se
     * carga primero si se deja suelto por toda la cara.
     */
    fun clarifyEyes(pixels: IntArray, w: Int, h: Int, amount: Float, face: Face) {
        val a = amount.coerceIn(0f, 1f)
        if (a <= 0f) return
        val radius = face.radius * min(w, h)
        if (radius <= 2f) return
        val reach = radius * EYE_REACH
        val blurRadius = max(1, (reach / 4f).toInt())
        val blurred = FrameMath.boxBlur(pixels, w, h, blurRadius)
        for ((ex, ey) in face.eyes(w, h)) {
            val x0 = max(0, (ex - reach).toInt())
            val x1 = min(w, (ex + reach).toInt() + 1)
            val y0 = max(0, (ey - reach).toInt())
            val y1 = min(h, (ey + reach).toInt() + 1)
            for (y in y0 until y1) {
                for (x in x0 until x1) {
                    val d = dist(x - ex, y - ey)
                    if (d > reach) continue
                    val k = a * (1f - smoothstep(reach * 0.5f, reach, d))
                    if (k <= 0f) continue
                    val i = y * w + x
                    val p = pixels[i]
                    val q = blurred[i]
                    // v' = v + k * (v - blur), el mismo contraste local de Detalles pero
                    // acotado a un circulo de un ojo.
                    val r = canal(p, 16) + k * (canal(p, 16) - canal(q, 16))
                    val g = canal(p, 8) + k * (canal(p, 8) - canal(q, 8))
                    val b = canal(p, 0) + k * (canal(p, 0) - canal(q, 0))
                    pixels[i] = pack(p, r, g, b)
                }
            }
        }
    }

    /**
     * Foco de cara: levanta la cara y hunde lo demas.
     *
     * No es una vineta: una vineta cae hacia las esquinas del encuadre y una cara casi
     * nunca esta en el centro, asi que la vineta de siempre oscurecia precisamente la
     * cara cuando el retrato estaba descentrado.
     */
    fun spotlight(pixels: IntArray, w: Int, h: Int, amount: Float, face: Face) {
        val a = amount.coerceIn(0f, 1f)
        if (a <= 0f) return
        val cx = face.x * w
        val cy = face.y * h
        val radius = face.radius * min(w, h)
        if (radius <= 1f) return
        val falloff = radius * 3.2f
        for (y in 0 until h) {
            for (x in 0 until w) {
                val d = dist(x - cx, y - cy)
                val t = smoothstep(radius, falloff, d)
                val delta = (SPOT_LIFT * (1f - t) - SPOT_DROP * t) * a
                if (abs(delta) < 0.5f) continue
                val i = y * w + x
                val p = pixels[i]
                pixels[i] = pack(p, canal(p, 16) + delta, canal(p, 8) + delta, canal(p, 0) + delta)
            }
        }
    }

    /** Viraje de la piel: solo dentro de la cara, y como tinte relativo. */
    fun tintSkin(pixels: IntArray, w: Int, h: Int, amount: Float, face: Face, tint: Cast) {
        val a = amount.coerceIn(0f, 1f)
        val mean = (tint.r + tint.g + tint.b) / 3f
        if (a <= 0f || mean <= 0.0001f) return
        val dr = (tint.r / mean - 1f) * SPOT_LIFT * a
        val dg = (tint.g / mean - 1f) * SPOT_LIFT * a
        val db = (tint.b / mean - 1f) * SPOT_LIFT * a
        if (abs(dr) < 0.3f && abs(dg) < 0.3f && abs(db) < 0.3f) return
        val cx = face.x * w
        val cy = face.y * h
        val reach = face.radius * min(w, h) * SKIN_REACH
        val x0 = max(0, (cx - reach).toInt())
        val x1 = min(w, (cx + reach).toInt() + 1)
        val y0 = max(0, (cy - reach).toInt())
        val y1 = min(h, (cy + reach).toInt() + 1)
        for (y in y0 until y1) {
            for (x in x0 until x1) {
                val d = dist((x - cx) / FACE_ASPECT, y - cy)
                if (d > reach) continue
                val k = 1f - smoothstep(reach * 0.6f, reach, d)
                if (k <= 0f) continue
                val i = y * w + x
                val p = pixels[i]
                pixels[i] = pack(
                    p, canal(p, 16) + dr * k, canal(p, 8) + dg * k, canal(p, 0) + db * k
                )
            }
        }
    }

    /**
     * Donde esta la cara, en fracciones del lado.
     *
     * @param x centro entre los ojos.
     * @param radius mitad del alto de la cara, en fracciones del lado corto.
     * @param eyeDistance separacion entre ojos, en fracciones del ancho; cero si no se
     *   llego a saber, en cuyo caso se estima desde el radio.
     * @param found si esto salio de un detector o es el apano del centro del encuadre.
     * @param turns cuartos de vuelta que lleva la CABEZA respecto al lienzo, en el sentido
     *   de [FrameMath.rotateQuarter]. Cero es la cabeza derecha, que es como sale del
     *   detector; lo pone [turned] cuando el lienzo se gira debajo de la cara (#176).
     * @param tiltDeg grados que lleva la cabeza ADEMAS de los cuartos de [turns], del
     *   enderezado horneado en el lienzo; lo pone [straightened] (#179).
     */
    data class Face(
        val x: Float = 0.5f,
        val y: Float = 0.45f,
        val radius: Float = 0.3f,
        val eyeDistance: Float = 0f,
        val found: Boolean = false,
        val turns: Int = 0,
        val tiltDeg: Float = 0f
    ) {
        /**
         * Los dos ojos, en pixeles, en el orden en que los ve la cara: izquierdo primero.
         *
         * Con la cabeza tumbada los ojos dejan de estar uno al lado del otro: a un cuarto de
         * vuelta estan uno encima del otro, y la coronilla, que es hacia donde se corre el
         * centro de los ojos respecto al de la cara, apunta a un lado. Por eso los dos ejes
         * se sacan de [turns] y [tiltDeg] en vez de darlos por horizontal y vertical.
         */
        fun eyes(w: Int, h: Int): List<Pair<Float, Float>> {
            val d = if (eyeDistance > 0f) eyeDistance * w else radius * min(w, h) * 0.78f
            val alto = radius * min(w, h) * EYE_HEIGHT
            val t = ((turns % 4) + 4) % 4
            // Hacia donde mira el eje de los ojos (izquierda -> derecha de la cara) y hacia
            // donde esta la coronilla, en pixeles del lienzo. Los cuartos de vuelta salen de
            // una tabla y no de un seno, para que sigan siendo exactos: lo que hace el
            // enderezado es girar esos mismos dos ejes sus grados (#179).
            val (bdx, bdy) = when (t) {
                1 -> 0f to 1f
                2 -> -1f to 0f
                3 -> 0f to -1f
                else -> 1f to 0f
            }
            val (bux, buy) = when (t) {
                1 -> 1f to 0f
                2 -> 0f to 1f
                3 -> -1f to 0f
                else -> 0f to -1f
            }
            val (dx, dy) = giraVector(bdx, bdy, tiltDeg)
            val (ux, uy) = giraVector(bux, buy, tiltDeg)
            val cx = x * w + ux * alto
            val cy = y * h + uy * alto
            return listOf(
                (cx - dx * d / 2f) to (cy - dy * d / 2f),
                (cx + dx * d / 2f) to (cy + dy * d / 2f)
            )
        }

        /**
         * La misma cara despues de girar el lienzo [quarterTurns] cuartos de vuelta (#176).
         *
         * El detector mira la foto como se decodifico y devuelve fracciones de ESA imagen;
         * los renderizadores hornean el giro antes de pintar, asi que al pase le llega un
         * lienzo con los ejes cambiados y una cara que todavia habla de los de antes. A un
         * cuarto de vuelta eso dejaba el alisado y el foco a medio ancho de donde estaba la
         * cara.
         *
         * [srcW] y [srcH] son las del lienzo de ANTES del giro, que es a lo que se refieren
         * [x], [y] y [eyeDistance].
         *
         * El radio no se toca: va en fracciones del lado corto, y el lado corto es el mismo
         * antes y despues de girar. La separacion de ojos si, porque va en fracciones del
         * ancho y el ancho pasa a ser el alto en los giros impares.
         */
        fun turned(quarterTurns: Int, srcW: Int, srcH: Int): Face {
            val t = ((quarterTurns % 4) + 4) % 4
            // El apano de cuando no hay cara no gira: no describe nada de la foto, dice "el
            // centro del encuadre", y el centro del encuadre sigue siendo el centro despues
            // de girar. Girarlo moveria el ovalo de las sesiones que ya existen sin que
            // nadie haya encontrado una cara que seguir.
            if (t == 0 || !found) return this
            val anchoNuevo = if (t % 2 == 0) srcW else srcH
            val sep = if (anchoNuevo <= 0) eyeDistance else eyeDistance * srcW / anchoNuevo
            // La misma cuenta que gira los puntos que coloca el dedo (#182): si fueran dos,
            // la cara del detector y los puntos del usuario podrian acabar discrepando.
            val (nx, ny) = PointTurn.fraction(x, y, t)
            return copy(x = nx, y = ny, eyeDistance = sep, turns = turns + t)
        }

        /**
         * La misma cara en el lienzo volteado (#302).
         *
         * Hermana de [turned] y por el mismo motivo: el espejo se hornea antes de pintar, asi
         * que al pase le llega un lienzo volteado y una cara que todavia habla del de antes.
         * Sin esto, el alisado y el foco se quedaban al otro lado de la foto.
         *
         * Ni el radio ni la separacion de ojos cambian: reflejar no cambia ningun lado. Y
         * [tiltDeg] cambia de signo, porque una cabeza inclinada vista en un espejo se
         * inclina al otro lado.
         */
        fun mirrored(): Face {
            // El apano de cuando no hay cara no se refleja: dice "el centro del encuadre", y
            // el centro sigue siendo el centro despues de voltear.
            if (!found) return this
            return copy(x = 1f - x, tiltDeg = -tiltDeg)
        }

        /**
         * La misma cara despues de enderezar el lienzo [straightenDeg] grados (#179).
         *
         * Hermana de [turned], y por el mismo motivo: los renderizadores hornean el
         * enderezado antes de pintar, asi que al pase le llega un lienzo girado un angulo
         * cualquiera y RECORTADO al rectangulo inscrito, con una cara que todavia habla del
         * lienzo recto. A 20 grados eso dejaba el foco cerca de un sexto del alto por debajo
         * de la cara.
         *
         * [canvasW] x [canvasH] son las del lienzo que YA llega, el recortado, y no hacen
         * falta las del recto: el recorte conserva la proporcion (eso es lo que hace
         * `StraightenBake.apply`, y lo que permite que la caja del encuadre case con el
         * bitmap), y `largestInscribed` escala con el lienzo, asi que el factor del recorte
         * se saca midiendo el inscrito de CUALQUIER lienzo con esa proporcion. Pedir las dos
         * parejas seria pedirle al llamante que no se equivoque en una cuenta que se puede
         * hacer aqui.
         *
         * El giro es alrededor del centro y el recorte va centrado, asi que el centro sigue
         * siendo el centro: de ahi que el mapeo sea girar el vector desde el centro y
         * volverlo a medir contra el lado nuevo.
         */
        fun straightened(straightenDeg: Float, canvasW: Int, canvasH: Int): Face {
            // El apano de cuando no hay cara no se endereza, igual que no gira: dice "el
            // centro del encuadre", y el centro sigue siendo el centro despues de enderezar.
            if (straightenDeg == 0f || !found) return this
            if (canvasW <= 0 || canvasH <= 0) return this
            val rad = (straightenDeg * PI / 180f).toFloat()
            val (iw, ih) = GeometryMath.largestInscribed(
                canvasW.toFloat(), canvasH.toFloat(), rad, canvasW.toFloat() / canvasH
            )
            if (iw <= 0f || ih <= 0f) return this
            // Cuanto mas grande era el lienzo recto que el recorte. Los dos lados encogen en
            // la misma proporcion, que es lo que deja el radio (fracciones del lado corto) y
            // la separacion de ojos (fracciones del ancho) con el mismo factor.
            val k = canvasW / iw
            // El mismo giro que hornea `StraightenBake`: horario para grados positivos,
            // porque la y crece hacia abajo.
            val c = cos(rad)
            val s = sin(rad)
            val px = (x - 0.5f) * canvasW * k
            val py = (y - 0.5f) * canvasH * k
            val rx = px * c - py * s
            val ry = px * s + py * c
            return copy(
                x = rx / canvasW + 0.5f,
                y = ry / canvasH + 0.5f,
                radius = radius * k,
                eyeDistance = eyeDistance * k,
                tiltDeg = tiltDeg + straightenDeg
            )
        }

        /**
         * La misma cara despues de que Expand haya metido el lienzo dentro de uno mayor
         * (#275).
         *
         * Tercera hermana de [turned] y [straightened], y por el mismo motivo que las otras
         * dos: la cara habla en fracciones del lienzo en el que se midio, asi que cualquier
         * cosa que cambie el lienzo por debajo de ella la deja apuntando a otro sitio. Con
         * un margen del 20% a la izquierda, la cara se quedaba a un quinto del ancho a la
         * derecha de donde esta.
         *
         * [left] y [top] son donde empieza el lienzo viejo dentro del nuevo y [srcW] x
         * [srcH] lo que medía, todo en pixeles del lienzo nuevo de [canvasW] x [canvasH].
         */
        fun expanded(left: Int, top: Int, srcW: Int, srcH: Int, canvasW: Int, canvasH: Int): Face {
            // El apano de cuando no hay cara no se mueve, igual que no gira ni se endereza:
            // dice "el centro del encuadre", y el centro del encuadre nuevo es el nuevo.
            if (!found) return this
            if (left == 0 && top == 0 && srcW == canvasW && srcH == canvasH) return this
            if (canvasW <= 0 || canvasH <= 0 || srcW <= 0 || srcH <= 0) return this
            return copy(
                x = (left + x * srcW) / canvasW,
                y = (top + y * srcH) / canvasH,
                // El radio va en fracciones del lado CORTO y la separacion de los ojos en
                // fracciones del ANCHO, asi que cada uno se reescala contra el suyo. Al
                // reves que en [straightened], aqui los dos lados no tienen por que crecer
                // en la misma proporcion: se puede expandir solo por un lado.
                radius = radius * min(srcW, srcH) / min(canvasW, canvasH),
                eyeDistance = eyeDistance * srcW / canvasW
            )
        }
    }

    private fun giraVector(x: Float, y: Float, deg: Float): Pair<Float, Float> {
        if (deg == 0f) return x to y
        val rad = (deg * PI / 180f).toFloat()
        val c = cos(rad)
        val s = sin(rad)
        return (x * c - y * s) to (x * s + y * c)
    }

    private fun dist(dx: Float, dy: Float) = sqrt(dx * dx + dy * dy)

    private fun smoothstep(a: Float, b: Float, v: Float): Float {
        if (b <= a) return if (v >= b) 1f else 0f
        val t = ((v - a) / (b - a)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun canal(p: Int, shift: Int): Float = ((p ushr shift) and 0xFF).toFloat()

    private fun luma(p: Int): Float =
        0.299f * canal(p, 16) + 0.587f * canal(p, 8) + 0.114f * canal(p, 0)

    private fun pack(src: Int, r: Float, g: Float, b: Float): Int =
        (src and 0xFF000000.toInt()) or
            (r.toInt().coerceIn(0, 255) shl 16) or
            (g.toInt().coerceIn(0, 255) shl 8) or
            b.toInt().coerceIn(0, 255)

    private fun mix(a: Int, b: Int, k: Float): Int = pack(
        a,
        canal(a, 16) + (canal(b, 16) - canal(a, 16)) * k,
        canal(a, 8) + (canal(b, 8) - canal(a, 8)) * k,
        canal(a, 0) + (canal(b, 0) - canal(a, 0)) * k
    )
}

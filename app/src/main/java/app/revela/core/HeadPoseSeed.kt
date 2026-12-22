package app.revela.core

import kotlin.math.hypot

/**
 * De donde salen los tres puntos de Pose de cabeza cuando hay un detector de por medio (#162).
 *
 * La herramienta pedia marcar ojo izquierdo, ojo derecho y boca antes de mover un solo
 * deslizador. Snapseed no pide nada: se abre y la cara gira. Y el detector ya estaba en la
 * app, usado por Retrato: [app.revela.render.FaceFinder] devuelve el punto medio de los ojos
 * y su separacion, que es exactamente lo que hace falta para colocar los dos ojos.
 *
 * La boca no la da el detector, pero se deduce igual que [HeadPoseMath] deduce la nariz: a
 * una distancia conocida por debajo de la linea de los ojos, medida en separaciones de ojos.
 *
 * Esto NO sustituye los tres pasos manuales: los puntos sembrados se pueden arrastrar y
 * `Reiniciar puntos` devuelve el flujo de siempre, porque una deteccion puede caer en la
 * cara equivocada y el usuario tiene que poder corregirla.
 */
object HeadPoseSeed {

    /**
     * A cuantas separaciones de ojos por debajo de la linea de los ojos cae la boca.
     *
     * En una cara de frente la boca esta un poco mas abajo que la separacion entre pupilas.
     * El numero no tiene que ser exacto: solo tiene que caer dentro de la boca lo bastante
     * para que el giro sea creible y para que el punto se pueda agarrar y mover.
     */
    const val MOUTH_BELOW_EYES = 1.05f

    /** Los tres puntos, en fracciones del lienzo, como los guarda [Edit.HeadPose]. */
    data class Points(
        val leftEye: ControlPoint,
        val rightEye: ControlPoint,
        val mouth: ControlPoint
    )

    /**
     * Siembra sobre el lienzo que SE VE, a partir de una cara medida en la foto sin girar
     * (#178, #185).
     *
     * Los tres puntos se guardan en fracciones del lienzo mostrado, porque es ahi donde los
     * pone el dedo del usuario y de ahi los lee el pase. La cara viene del detector, que mira
     * la foto como se decodifico, asi que hay que llevarla al lienzo mostrado antes de
     * sembrar. Son los dos pasos que el lienzo lleva horneados:
     *
     * - los cuartos de vuelta. Sin ellos, con la foto girada un cuarto los tres puntos caen a
     *   un tercio de ancho de los ojos (#178).
     * - el enderezado, que ademas RECORTA al rectangulo inscrito. Sin el, medido a 10 grados,
     *   el ojo izquierdo se sembraba a 3,24 separaciones de ojos del ojo, y los tres puntos
     *   salian horizontales con la cabeza ya inclinada (#185).
     *
     * Vive aqui y no en la pantalla para que se pueda fijar con un test: una siembra que
     * apunta a la oreja no se nota hasta que alguien mueve el deslizador y mira de cerca.
     *
     * [baseW] y [baseH] son las de la foto ANTES de girar, que es a lo que se refiere la cara.
     *
     * Al enderezado se le pasan las dimensiones del lienzo GIRADO y no las del recortado, que
     * son las que de verdad se ven. Vale igual porque el recorte conserva la proporcion y
     * tanto [PortraitMath.Face.straightened] como [fromFace] dan el mismo resultado para
     * cualquier par de dimensiones con esa proporcion: todo lo que hacen con los pixeles
     * acaba dividido por el lado del que salio. Calcular aqui el recorte seria repetir una
     * cuenta para llegar al mismo numero, y hay un test que lo comprueba.
     */
    fun fromFaceOnCanvas(
        face: PortraitMath.Face,
        baseW: Int,
        baseH: Int,
        quarterTurns: Int,
        straightenDeg: Float = 0f,
        // El espejo, horneado DESPUES del giro y ANTES del enderezado, que es el orden que
        // fija GeometryModel.mirrorX (#302). False = el lienzo no se ha volteado.
        mirror: Boolean = false
    ): Points? {
        val giro = ((quarterTurns % 4) + 4) % 4
        val lienzoW = if (giro % 2 == 0) baseW else baseH
        val lienzoH = if (giro % 2 == 0) baseH else baseW
        val cara = face.turned(giro, baseW, baseH)
            .let { if (mirror) it.mirrored() else it }
            .straightened(straightenDeg, lienzoW, lienzoH)
        return fromFace(cara, lienzoW, lienzoH)
    }

    /**
     * Siembra los tres puntos a partir de una cara detectada, o devuelve null si no hay
     * cara: sin ella no se inventa nada y el panel sigue pidiendo los tres toques.
     *
     * [w] y [h] son el tamano del lienzo, que hace falta porque la cara llega con el radio
     * en fracciones del lado CORTO y los puntos salen en fracciones de cada eje.
     */
    fun fromFace(face: PortraitMath.Face, w: Int, h: Int): Points? {
        if (!face.found || w <= 0 || h <= 0) return null
        // Se reutiliza el mismo calculo que dibuja los ojos en Retrato, para que los dos
        // sitios no puedan discrepar sobre donde estan.
        val (izq, der) = face.eyes(w, h)
        val dx = der.first - izq.first
        val dy = der.second - izq.second
        // La separacion es la distancia de verdad entre los dos ojos, no la horizontal:
        // sobre una foto girada un cuarto de vuelta los ojos quedan uno ENCIMA del otro, y
        // medirla en horizontal daba cero y tiraba la siembra entera (#178).
        val separacion = hypot(dx, dy)
        // Una cara de un pixel de ancho no es una cara: mejor los tres pasos que tres puntos
        // amontonados que no se pueden ni agarrar.
        if (separacion < 2f) return null
        // "Por debajo de la cara" es la perpendicular al eje de los ojos, del lado contrario
        // a la coronilla. Con la cabeza derecha sale hacia abajo del lienzo, que es lo que
        // se hacia antes; con la cabeza tumbada sale hacia un lado.
        val abajoX = -dy / separacion
        val abajoY = dx / separacion
        val centroX = (izq.first + der.first) / 2f
        val centroY = (izq.second + der.second) / 2f
        return Points(
            leftEye = punto(izq.first, izq.second, w, h),
            rightEye = punto(der.first, der.second, w, h),
            mouth = punto(
                centroX + abajoX * separacion * MOUTH_BELOW_EYES,
                centroY + abajoY * separacion * MOUTH_BELOW_EYES,
                w, h
            )
        )
    }

    /**
     * Pixel a fraccion, recortado al lienzo.
     *
     * Una cara pegada al borde deja la boca fuera del encuadre, y un punto en 1.2 no se
     * puede arrastrar porque no hay sitio donde tocarlo.
     */
    private fun punto(x: Float, y: Float, w: Int, h: Int) = ControlPoint(
        x = (x / w).coerceIn(0f, 1f),
        y = (y / h).coerceIn(0f, 1f)
    )
}

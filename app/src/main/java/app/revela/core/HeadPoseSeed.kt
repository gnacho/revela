package app.revela.core

import kotlin.math.abs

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
        val separacion = abs(der.first - izq.first)
        // Una cara de un pixel de ancho no es una cara: mejor los tres pasos que tres puntos
        // amontonados que no se pueden ni agarrar.
        if (separacion < 2f) return null
        val lineaOjos = (izq.second + der.second) / 2f
        val bocaY = lineaOjos + separacion * MOUTH_BELOW_EYES
        return Points(
            leftEye = punto(izq.first, izq.second, w, h),
            rightEye = punto(der.first, der.second, w, h),
            mouth = punto((izq.first + der.first) / 2f, bocaY, w, h)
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

package app.revela.core

/**
 * Los puntos que el usuario ha colocado giran con la foto (#182).
 *
 * Todo lo que se marca con el dedo se guarda en fracciones del lienzo QUE SE VE, porque es
 * ahi donde lo pone el dedo y donde lo lee el pase. Girar la foto cambia ese lienzo, asi que
 * un centro de vineta puesto sobre una cara se quedaba en la misma fraccion mientras la cara
 * se iba al otro lado: medido, los tres puntos de Pose se quedaron en 0,765/0,113 y la cara
 * se fue a 0,858/0,737, casi el lienzo entero de distancia.
 *
 * El giro no es una edicion, es un CAMBIO DE SISTEMA DE COORDENADAS, y por eso se aplica
 * tambien a las instantaneas del historial: un deshacer posterior devolveria si no unas
 * coordenadas del marco de antes a un lienzo que ya esta girado, que es el mismo fallo al
 * reves.
 *
 * La cuenta vive aqui y en ningun otro sitio: [PortraitMath.Face.turned] usa esta misma, que
 * es lo que impide que la cara del detector y los puntos del dedo acaben discrepando.
 */
object PointTurn {

    /**
     * Donde cae la fraccion ([x], [y]) tras girar el lienzo [quarterTurns] cuartos, en el
     * sentido de [FrameMath.rotateQuarter].
     *
     * Girar y desgirar no devuelve el numero de partida bit a bit, porque reflejar es
     * `1 - x` y `1f - (1f - 0,137f)` vale 0,13699996. Si devuelve el mismo PIXEL con margen
     * de sobra: el error se queda en el ulp y no se acumula, asi que girar por error y
     * volver no deja los puntos corridos. Hay un test que lo mide en un lienzo de 100.000
     * px de ancho, que es mas de lo que cualquier foto trae.
     */
    fun fraction(x: Float, y: Float, quarterTurns: Int, mirror: Boolean = false): Pair<Float, Float> {
        val (gx, gy) = when (((quarterTurns % 4) + 4) % 4) {
            1 -> (1f - y) to x
            2 -> (1f - x) to (1f - y)
            3 -> y to (1f - x)
            else -> x to y
        }
        // El espejo DESPUES del giro, que es el orden que hornea el render y el que usa
        // [ExifOrientation]: asi su eje es el vertical del lienzo que se ve y no cambia con
        // los cuartos de vuelta (#302).
        return if (mirror) (1f - gx) to gy else gx to gy
    }

    fun point(p: ControlPoint, quarterTurns: Int, mirror: Boolean = false): ControlPoint {
        val (x, y) = fraction(p.x, p.y, quarterTurns, mirror)
        return p.copy(x = x, y = y)
    }

    /**
     * Un trazo girado. El radio no se toca: va en fracciones del lado CORTO, y girar no
     * cambia cual es el lado corto.
     */
    fun stroke(s: HealStroke, quarterTurns: Int, mirror: Boolean = false): HealStroke {
        if (((quarterTurns % 4) + 4) % 4 == 0 && !mirror) return s
        val xs = ArrayList<Float>(s.xs.size)
        val ys = ArrayList<Float>(s.ys.size)
        for (i in s.xs.indices) {
            val (x, y) = fraction(s.xs[i], s.ys.getOrElse(i) { 0f }, quarterTurns, mirror)
            xs.add(x)
            ys.add(y)
        }
        return s.copy(xs = xs, ys = ys)
    }

    fun mask(m: LayerMask, quarterTurns: Int, mirror: Boolean = false): LayerMask {
        if (((quarterTurns % 4) + 4) % 4 == 0 && !mirror) return m
        return m.copy(strokes = m.strokes.map { stroke(it, quarterTurns, mirror) })
    }

    /**
     * Un edit con sus puntos girados. Lo que no lleva puntos se devuelve TAL CUAL, por
     * identidad, no por copia.
     *
     * Lo que no se toca aqui, a proposito:
     *
     * - [Edit.Portrait], cuya cara se gira donde se usa desde #176. Tocarla aqui tambien la
     *   giraria dos veces.
     * - [Edit.Perspective], [Edit.Expand] y [Edit.DoubleExpo], que no son puntos sobre la
     *   foto sino marcos con ejes propios, y cada uno quiere su propia conversacion.
     * - La orientacion del texto, por lo mismo: aqui se mueve donde estaba puesto, y si
     *   ademas debe quedar tumbado en pantalla es otra pregunta.
     */
    fun edit(e: Edit, quarterTurns: Int, mirror: Boolean = false): Edit {
        if (((quarterTurns % 4) + 4) % 4 == 0 && !mirror) return e
        return when (e) {
            is Edit.Selective -> e.copy(points = e.points.map { point(it, quarterTurns, mirror) })
            is Edit.Vignette -> {
                val (x, y) = fraction(e.centerX, e.centerY, quarterTurns, mirror)
                e.copy(centerX = x, centerY = y)
            }
            is Edit.Vintage -> {
                val (x, y) = fraction(e.centerX, e.centerY, quarterTurns, mirror)
                e.copy(centerX = x, centerY = y)
            }
            is Edit.LensBlur -> {
                val (x, y) = fraction(e.centerX, e.centerY, quarterTurns, mirror)
                e.copy(centerX = x, centerY = y)
            }
            is Edit.Heal -> e.copy(strokes = e.strokes.map { stroke(it, quarterTurns, mirror) })
            is Edit.Brush -> e.copy(strokes = e.strokes.map { stroke(it, quarterTurns, mirror) })
            is Edit.HeadPose -> e.copy(
                leftEye = e.leftEye?.let { point(it, quarterTurns, mirror) },
                rightEye = e.rightEye?.let { point(it, quarterTurns, mirror) },
                mouth = e.mouth?.let { point(it, quarterTurns, mirror) }
            )
            // El texto que nadie ha arrastrado se coloca por su gravedad, y la gravedad no
            // es un punto: sigue valiendo despues de girar.
            is Edit.TextOverlay -> if (!e.placed) e else {
                val (x, y) = fraction(e.posX, e.posY, quarterTurns, mirror)
                e.copy(posX = x, posY = y)
            }
            else -> e
        }
    }
}

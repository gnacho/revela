package app.revela.core

/**
 * Cual de las caras detectadas es LA cara (#300).
 *
 * El detector devolvia la mas grande de la foto entera y ahi se acababa la decision. Pero
 * recortar a una persona de un grupo es de lo mas corriente, y despues de hacerlo Retrato,
 * Pose de cabeza y los looks con capa de Retrato seguian trabajando sobre alguien que ya no
 * esta en la foto: medido con un selfie de dos caras recortado a la de la derecha, los tres
 * tiradores de Pose se quedaron sobre la cara de la izquierda, fuera del encuadre, con el
 * panel diciendo que habia puntos que arrastrar y ni un pixel de ellos en pantalla.
 *
 * Sin recorte no cambia nada: todas las caras estan dentro del encuadre, asi que gana la
 * mas grande, que es lo de siempre.
 */
object FaceChoice {

    /**
     * La cara [face], medida sobre la foto sin girar, llevada al lienzo que se ve.
     *
     * Mismos dos pasos que la siembra de Pose ([HeadPoseSeed.fromFaceOnCanvas]): los cuartos
     * de vuelta y el enderezado, que ademas recorta al rectangulo inscrito. [baseW] y [baseH]
     * son las de la foto ANTES de girar, que es a lo que se refiere la cara.
     */
    fun onCanvas(face: PortraitMath.Face, baseW: Int, baseH: Int, g: GeometryModel): PortraitMath.Face {
        val giro = ((g.quarterTurns % 4) + 4) % 4
        val lienzoW = if (giro % 2 == 0) baseW else baseH
        val lienzoH = if (giro % 2 == 0) baseH else baseW
        return face.turned(giro, baseW, baseH)
            .let { if (g.mirrorX) it.mirrored() else it }
            .straightened(g.straightenDeg, lienzoW, lienzoH)
    }

    /**
     * True si el CENTRO de la cara cae dentro del encuadre.
     *
     * El centro y no la cara entera: una cara pegada al borde del recorte sigue siendo la
     * cara de la foto aunque le falte una oreja, y exigir que entre completa dejaria sin
     * Retrato a cualquier primer plano apretado.
     *
     * Lo que no entra aqui es la perspectiva ni el relleno de Expand: los dos mueven la cara
     * dentro del lienzo y ninguno de los dos esta horneado cuando el detector mira. Es una
     * aproximacion deliberada, y la buena: con una perspectiva fuerte la cara se desplaza
     * algo, no cambia de mitad de la foto.
     */
    fun inFrame(face: PortraitMath.Face, baseW: Int, baseH: Int, g: GeometryModel): Boolean {
        if (!face.found) return false
        val c = onCanvas(face, baseW, baseH, g)
        return c.x >= g.cropLeft && c.x <= g.cropRight &&
            c.y >= g.cropTop && c.y <= g.cropBottom
    }

    /**
     * La cara mas grande de las que se ven, o una sin encontrar si no se ve ninguna.
     *
     * Devolver `found = false` es la respuesta honesta y la interfaz ya sabe darla: Pose de
     * cabeza vuelve a pedir los tres toques, que es mucho mejor que tres tiradores sobre
     * nadie, y Retrato lo dice en el panel en vez de alisar un trozo de pared.
     */
    fun best(faces: List<PortraitMath.Face>, baseW: Int, baseH: Int, g: GeometryModel): PortraitMath.Face =
        faces.filter { inFrame(it, baseW, baseH, g) }
            .maxByOrNull { it.eyeDistance }
            ?: PortraitMath.Face()
}

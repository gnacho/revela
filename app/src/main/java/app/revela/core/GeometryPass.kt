package app.revela.core

/**
 * Pase geometrico final: Expand (cambia el lienzo) y, solo cuando Expand esta en la pila,
 * los warps que no lo cambian.
 *
 * Head pose y Perspective se aplican normalmente EN SU SITIO de la pila, dentro de
 * [FramePipeline]: sacarlos al final arrastraba todo lo que se pintara despues de ellos,
 * asi que el pincel, el parche y los puntos selectivos no salian donde se habian puesto
 * (#273). Como no cambian el tamano del lienzo, el bucle los puede resolver in situ.
 *
 * Expand si lo cambia y de momento sigue aqui, al final. Mientras este en la pila los
 * warps tienen que esperar a despues de el, porque si no se invertiria el orden entre los
 * dos y el resultado saldria peor que antes (#275).
 */
object GeometryPass {

    /**
     * Si los warps los tiene que hacer este pase y no el bucle. Es la MISMA cuenta que mira
     * [FramePipeline], y tiene que vivir en un solo sitio: si los dos no coinciden, el warp
     * se aplica dos veces o ninguna.
     */
    fun warpsAlFinal(edits: List<Edit>): Boolean =
        edits.any { it is Edit.Expand && !it.edges.isEmpty() }

    /** Aplica las transformaciones geometricas de la pila sobre el frame compuesto. */
    fun apply(frame: IntArray, w: Int, h: Int, edits: List<Edit>): Triple<IntArray, Int, Int> {
        var f = frame
        var fw = w
        var fh = h

        edits.filterIsInstance<Edit.Expand>().lastOrNull()?.let { e ->
            if (!e.edges.isEmpty()) {
                val r = ExpandMath.expand(f, fw, fh, e.edges, e.fillMode)
                f = r.first; fw = r.second; fh = r.third
            }
        }
        if (warpsAlFinal(edits)) {
            edits.filterIsInstance<Edit.HeadPose>().lastOrNull()?.let { hp ->
                f = HeadPoseMath.warp(f, fw, fh, hp)
            }
            edits.filterIsInstance<Edit.Perspective>().lastOrNull()?.let { p ->
                if (!p.corners.isIdentity()) f = PerspectiveMath.warp(f, fw, fh, p.corners, p.fill)
            }
        }
        return Triple(f, fw, fh)
    }
}

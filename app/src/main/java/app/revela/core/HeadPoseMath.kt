package app.revela.core

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Pose de cabeza sin ML: el usuario coloca ojo izquierdo, ojo derecho y boca;
 * la herramienta deforma la zona facial como si la cabeza girara (yaw/pitch).
 * Desplazamiento por campo de vectores con interpolacion IDW sobre una malla.
 */
object HeadPoseMath {

    private data class Landmark(val x: Float, val y: Float, val depth: Float, val dx: Float, val dy: Float)

    /** Devuelve el frame deformado (mismo tamaño). Sin los 3 puntos: copia identica. */
    fun warp(src: IntArray, w: Int, h: Int, edit: Edit.HeadPose): IntArray {
        val malla = mesh(w, h, edit) ?: return src.copyOf()
        val out = IntArray(w * h)
        var p = 0
        for (y in 0 until h) {
            val v = (y + 0.5f) / h
            for (x in 0 until w) {
                val u = (x + 0.5f) / w
                val d = meshSample(malla.du, malla.dv, malla.g, u, v)
                out[p++] = PerspectiveMath.sampleBilinear(src, w, h, u - d[0], v - d[1])
            }
        }
        return out
    }

    /**
     * De donde sale el punto ([u], [v]) del lienzo deformado, en fracciones del lienzo de
     * antes (#288).
     *
     * El warp ya esta escrito en ese sentido - `out(p) = src(p - d(p))` -, asi que aqui no
     * hay nada que invertir: basta con evaluar la malla en UN punto en vez de en todos. Lo
     * necesita el cuentagotas del balance de blancos, que lee el color de un punto suelto.
     *
     * Puede devolver fracciones fuera de 0..1; quien llame decide que hacer, igual que
     * [PerspectiveMath.sampleBilinear] clava el borde.
     */
    fun sourceOf(w: Int, h: Int, edit: Edit.HeadPose, u: Float, v: Float): Pair<Float, Float> {
        val malla = mesh(w, h, edit) ?: return Pair(u, v)
        val d = meshSample(malla.du, malla.dv, malla.g, u, v)
        return Pair(u - d[0], v - d[1])
    }

    /** La malla de desplazamiento, lo unico que comparten [warp] y [sourceOf]. */
    private class Mesh(val du: FloatArray, val dv: FloatArray, val g: Int)

    /** Nulo cuando la pose no mueve nada: sin los tres puntos, o con todo a cero. */
    private fun mesh(w: Int, h: Int, edit: Edit.HeadPose): Mesh? {
        val le = edit.leftEye ?: return null
        val re = edit.rightEye ?: return null
        val mo = edit.mouth ?: return null
        val quieto = edit.yawDeg == 0f && edit.pitchDeg == 0f &&
            edit.pupilSize == 0f && edit.smile == 0f && edit.focalLength == 0f
        if (quieto) return null

        // Todo lo que sigue se mide en ANCHOS: la x en fracciones tal cual y la y
        // multiplicada por la proporcion del lienzo. Mezclar fracciones de un eje con las
        // del otro, que es lo que se hacia, deja "perpendicular" y "distancia" sin
        // significado en cuanto el lienzo deja de ser cuadrado (#180). En uno cuadrado la
        // proporcion es 1 y sale exactamente lo de antes.
        val asp = h.toFloat() / w
        val leX = le.x; val leY = le.y * asp
        val reX = re.x; val reY = re.y * asp
        val moX = mo.x; val moY = mo.y * asp

        val ejeX = reX - leX; val ejeY = reY - leY
        val eyeDist = max(1e-4f, sqrt(ejeX * ejeX + ejeY * ejeY))
        // Los ejes de la CABEZA, que los tres puntos ya dicen: el de los ojos, y el que
        // baja hacia la barbilla, que es su perpendicular del lado donde esta la boca.
        val ojoX = ejeX / eyeDist; val ojoY = ejeY / eyeDist
        val medX = (leX + reX) / 2f; val medY = (leY + reY) / 2f
        var abajoX = -ojoY; var abajoY = ojoX
        if ((moX - medX) * abajoX + (moY - medY) * abajoY < 0f) { abajoX = -abajoX; abajoY = -abajoY }

        // Landmarks con profundidad simulada: con el giro, los puntos "mas delante" se mueven mas.
        val kx = edit.yawDeg / 45f * eyeDist * 0.6f
        val ky = edit.pitchDeg / 45f * eyeDist * 0.6f
        // El giro horizontal mueve a lo largo del eje de los ojos y el vertical hacia la
        // barbilla. Antes empujaban siempre por los ejes del lienzo, asi que con la cabeza
        // tumbada el deslizador de horizontal la volcaba sobre una oreja.
        val movX = kx * ojoX + ky * abajoX
        val movY = kx * ojoY + ky * abajoY
        val noseX = medX + abajoX * eyeDist * 0.55f
        val noseY = medY + abajoY * eyeDist * 0.55f
        val landmarks = listOf(
            Landmark(leX, leY, depth = 0.5f, dx = movX * 0.5f, dy = movY * 0.5f),
            Landmark(reX, reY, depth = 0.5f, dx = movX * 0.5f, dy = movY * 0.5f),
            Landmark(noseX, noseY, depth = 1.0f, dx = movX, dy = movY),
            Landmark(moX, moY, depth = 0.75f, dx = movX * 0.75f, dy = movY * 0.75f)
        )
        val radius = eyeDist * 2.2f

        // Malla de desplazamiento (forward warp: out(p) = src(p - d(p)))
        //
        // El numero de divisiones ya no es fijo: lo pide el efecto mas fino que este
        // encendido. Con solo el giro salen las 24 de siempre; con el ojo o la boca, las
        // que hagan falta para que el efecto no se diluya entre dos nodos (#264).
        val g = HeadPoseFeatures.meshResolution(
            HeadPoseFeatures.smallestRadius(edit, eyeDist), asp
        )
        val du = FloatArray((g + 1) * (g + 1))
        val dv = FloatArray((g + 1) * (g + 1))
        for (j in 0..g) {
            val y = j.toFloat() / g * asp
            for (i in 0..g) {
                val x = i.toFloat() / g
                var sx = 0f; var sy = 0f; var sw = 0f
                for (lm in landmarks) {
                    val ddx = x - lm.x; val ddy = y - lm.y
                    val dist = sqrt(ddx * ddx + ddy * ddy)
                    if (dist >= radius) continue
                    val wgt = 1f / ((dist * dist + 1e-6f) * (dist + 0.02f))
                    sx += lm.dx * wgt; sy += lm.dy * wgt; sw += wgt
                }
                // El giro: media ponderada de lo que piden los cuatro landmarks.
                // fade suave hacia el borde del radio para evitar pliegues
                var ax = 0f; var ay = 0f
                if (sw > 0f) { ax = sx / sw; ay = sy / sw }

                // Encima, los tres retoques de la cara, cada uno con su propio alcance
                // (#264). Se suman al giro en vez de sustituirlo: girar la cabeza y
                // agrandar los ojos son cosas distintas y tienen que poder ir juntas.
                var extra = HeadPoseFeatures.Disp.ZERO
                if (edit.pupilSize != 0f) {
                    extra += HeadPoseFeatures.pupil(x, y, leX, leY, eyeDist, edit.pupilSize)
                    extra += HeadPoseFeatures.pupil(x, y, reX, reY, eyeDist, edit.pupilSize)
                }
                if (edit.smile != 0f) {
                    extra += HeadPoseFeatures.smile(
                        x, y, moX, moY, ojoX, ojoY, abajoX, abajoY, eyeDist, edit.smile
                    )
                }
                if (edit.focalLength != 0f) {
                    extra += HeadPoseFeatures.focal(x, y, noseX, noseY, eyeDist, edit.focalLength)
                }

                val idx = j * (g + 1) + i
                du[idx] = ax + extra.dx
                // La malla se muestrea en fracciones de cada eje, asi que el
                // desplazamiento vertical vuelve de anchos a fracciones de alto.
                dv[idx] = (ay + extra.dy) / asp
            }
        }

        return Mesh(du, dv, g)
    }

    /** Interpolacion bilineal de la malla de desplazamiento en (u,v) normalizadas. */
    private fun meshSample(du: FloatArray, dv: FloatArray, g: Int, u: Float, v: Float, out: FloatArray = FloatArray(2)): FloatArray {
        val gx = (u * g).coerceIn(0f, g - 1e-4f)
        val gy = (v * g).coerceIn(0f, g - 1e-4f)
        val i0 = gx.toInt(); val j0 = gy.toInt()
        val fx = gx - i0; val fy = gy - j0
        val i1 = min(i0 + 1, g); val j1 = min(j0 + 1, g)
        val s = g + 1
        out[0] = bilin(du, s, i0, j0, i1, j1, fx, fy)
        out[1] = bilin(dv, s, i0, j0, i1, j1, fx, fy)
        return out
    }

    private fun bilin(m: FloatArray, s: Int, i0: Int, j0: Int, i1: Int, j1: Int, fx: Float, fy: Float): Float {
        val a = m[j0 * s + i0]; val b = m[j0 * s + i1]
        val c = m[j1 * s + i0]; val d = m[j1 * s + i1]
        return (a + (b - a) * fx) + ((c + (d - c) * fx) - (a + (b - a) * fx)) * fy
    }
}

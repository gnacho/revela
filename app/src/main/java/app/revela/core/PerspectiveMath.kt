package app.revela.core

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable

/**
 * Esquinas destino normalizadas (0..1) sobre el marco de salida.
 * IDENTITY es el rectangulo completo (sin deformacion).
 */
@Serializable
data class PerspectiveCorners(
    val tlX: Float = 0f, val tlY: Float = 0f,
    val trX: Float = 1f, val trY: Float = 0f,
    val brX: Float = 1f, val brY: Float = 1f,
    val blX: Float = 0f, val blY: Float = 1f
) {
    companion object {
        val IDENTITY = PerspectiveCorners()
    }

    fun isIdentity(eps: Float = 1e-4f): Boolean =
        abs(tlX) < eps && abs(tlY) < eps && abs(1f - trX) < eps && abs(trY) < eps &&
            abs(1f - brX) < eps && abs(1f - brY) < eps &&
            abs(blX) < eps && abs(1f - blY) < eps
}

/** Warp de perspectiva por malla bilineal invertida con Newton (mapeo inverso por pixel). */
object PerspectiveMath {

    /** Evalua la superficie bilineal de las esquinas en (u,v); resultado en out[0..1]. */
    fun bilinear(c: PerspectiveCorners, u: Float, v: Float, out: FloatArray) {
        val x0 = c.tlX + (c.trX - c.tlX) * u
        val x1 = c.blX + (c.brX - c.blX) * u
        val y0 = c.tlY + (c.trY - c.tlY) * u
        val y1 = c.blY + (c.brY - c.blY) * u
        out[0] = x0 + (x1 - x0) * v
        out[1] = y0 + (y1 - y0) * v
    }

    /** Esquinas de un plano rotado (yaw/pitch/roll en radianes) proyectado en perspectiva. */
    fun rotatedPlane(yawDeg: Float, pitchDeg: Float, rollDeg: Float): PerspectiveCorners {
        val yaw = Math.toRadians(yawDeg.toDouble()).toFloat()
        val pitch = Math.toRadians(pitchDeg.toDouble()).toFloat()
        val roll = Math.toRadians(rollDeg.toDouble()).toFloat()
        val cy = kotlin.math.cos(yaw); val sy = kotlin.math.sin(yaw)
        val cp = kotlin.math.cos(pitch); val sp = kotlin.math.sin(pitch)
        val cr = kotlin.math.cos(roll); val sr = kotlin.math.sin(roll)
        val f = 1.35f // distancia focal (mayor = menos deformacion)
        fun proj(x: Float, y: Float): FloatArray {
            // punto en el plano z=0, centrado
            var px = x - 0.5f; var py = y - 0.5f; var pz = 0f
            // rotacion yaw (eje Y) y pitch (eje X)
            var tx = px * cy + pz * sy; var tz = -px * sy + pz * cy
            var ty = py * cp - tz * sp; tz = py * sp + tz * cp
            // roll (eje Z)
            px = tx * cr - ty * sr; py = tx * sr + ty * cr; pz = tz
            val s = f / (f + pz)
            return floatArrayOf(px * s + 0.5f, py * s + 0.5f)
        }
        val tl = proj(0f, 0f); val tr = proj(1f, 0f)
        val br = proj(1f, 1f); val bl = proj(0f, 1f)
        return PerspectiveCorners(tl[0], tl[1], tr[0], tr[1], br[0], br[1], bl[0], bl[1])
    }

    /**
     * Deforma el frame w x h segun las esquinas (mapeo inverso: cada pixel de salida
     * busca su origen resolviendo la bilineal por Newton).
     *
     * [fill] decide que hay donde la foto ya no llega ([ExpandFill]); vacio replica el
     * borde, que es lo unico que hacia hasta #76. Replicar es una suposicion, y cuando
     * falla embadurna una banda; con relleno plano el hueco queda marcado y se ve exacto
     * lo que hay que recortar, que es justo para lo que sirve.
     */
    @JvmOverloads
    fun warp(
        src: IntArray,
        w: Int,
        h: Int,
        corners: PerspectiveCorners,
        fill: String = "",
        blend: Boolean = false
    ): IntArray {
        if (corners.isIdentity()) return src.copyOf()
        val flat = ExpandFill.flatColor(fill)
        val smart = fill == ExpandFill.SMART
        // Donde la foto ya no llega, para el relleno inteligente (#427). Se calcula con la
        // misma funcion publica que prueba el test, asi mascara y warp no se desincronizan.
        val blank = if (smart) blankMask(w, h, corners) else null
        val out = IntArray(w * h)
        val p = FloatArray(2)
        var i = 0
        for (y in 0 until h) {
            val vn = (y + 0.5f) / h
            for (x in 0 until w) {
                val un = (x + 0.5f) / w
                sourceOf(corners, un, vn, p)
                val outside = blank?.get(i) ?: (p[0] < 0f || p[0] > 1f || p[1] < 0f || p[1] > 1f)
                out[i] = if (flat != null && outside) {
                    flat
                } else {
                    sampleBilinear(src, w, h, p[0], p[1])
                }
                i++
            }
        }
        if (blank != null) SmartFill.fill(out, w, h, src, w, h, blank, blend)
        return out
    }

    /**
     * Mascara de los huecos del warp: true donde la foto ya no llega, es decir, donde el
     * origen de un pixel de salida cae fuera de 0..1. Es la cuenta que [warp] usa con el
     * relleno inteligente, sacada para poder probarla sola (#427).
     */
    fun blankMask(w: Int, h: Int, corners: PerspectiveCorners): BooleanArray {
        val blank = BooleanArray(w * h)
        val p = FloatArray(2)
        var i = 0
        for (y in 0 until h) {
            val vn = (y + 0.5f) / h
            for (x in 0 until w) {
                val un = (x + 0.5f) / w
                sourceOf(corners, un, vn, p)
                blank[i++] = p[0] < 0f || p[0] > 1f || p[1] < 0f || p[1] > 1f
            }
        }
        return blank
    }

    /**
     * De donde sale el punto ([un], [vn]) del lienzo deformado, en fracciones del lienzo de
     * antes. Deja el resultado en [out] y lo devuelve (#288).
     *
     * Es el Newton 2D que [warp] hacia en cada pixel, sacado del bucle para poder pedirlo
     * de un punto suelto: lo necesita el cuentagotas del balance de blancos, que lee el
     * color de donde toca el dedo. Cuatro iteraciones, como siempre, que para una
     * deformacion de UI sobran.
     *
     * [out] sirve de borrador durante el Newton y acaba con la respuesta, asi que [warp]
     * puede seguir reutilizando un unico array para todo el frame.
     *
     * Puede devolver fracciones fuera de 0..1: ahi la foto ya no llega y es [warp] quien
     * decide entre el relleno plano y clavar el borde.
     */
    fun sourceOf(
        corners: PerspectiveCorners,
        un: Float,
        vn: Float,
        out: FloatArray = FloatArray(2)
    ): FloatArray {
        var u = un
        var v = vn
        // Newton 2D (max 4 iteraciones; las deformaciones de UI son suaves)
        for (it in 0 until 4) {
            bilinear(corners, u, v, out)
            val f0 = out[0] - un
            val f1 = out[1] - vn
            if (f0 * f0 + f1 * f1 < 1e-9f) break
            val a = (1f - v) * (corners.trX - corners.tlX) + v * (corners.brX - corners.blX)
            val b = (1f - u) * (corners.blX - corners.tlX) + u * (corners.brX - corners.trX)
            val c = (1f - v) * (corners.trY - corners.tlY) + v * (corners.brY - corners.blY)
            val d = (1f - u) * (corners.blY - corners.tlY) + u * (corners.brY - corners.trY)
            val det = a * d - b * c
            if (abs(det) < 1e-9f) break
            u -= (f0 * d - b * f1) / det
            v -= (a * f1 - f0 * c) / det
        }
        out[0] = u
        out[1] = v
        return out
    }

    /**
     * Muestreo bilineal con clamp al borde.
     *
     * [u] y [v] van de 0 a 1 sobre la EXTENSION de la imagen: 0 es el borde de fuera del
     * primer pixel y 1 el borde de fuera del ultimo, asi que el centro del pixel `x` cae
     * en `(x + 0.5) / w`. De ahi el `- 0.5f`: es la cuenta inversa de la que hacen quienes
     * llaman, y con ella un remuestreo 1:1 devuelve cada pixel sobre si mismo.
     *
     * Antes era `u * (w - 1)`, que coloca la imagen sobre las ESQUINAS: acertaba en el
     * centro y fallaba medio pixel en los dos bordes. Medido en un damero mezclado a 1:1
     * con opacidad 1 (que es la identidad), la desviacion de la luminosidad caia de 100 a
     * 66,75 con celdas de 2 px y a 96,05 con celdas de 16 px (#132).
     */
    fun sampleBilinear(src: IntArray, w: Int, h: Int, u: Float, v: Float): Int {
        val uc = u.coerceIn(0f, 1f) * w - 0.5f
        val vc = v.coerceIn(0f, 1f) * h - 0.5f
        val x0 = floor(uc).toInt().coerceIn(0, w - 1)
        val y0 = floor(vc).toInt().coerceIn(0, h - 1)
        val x1 = (x0 + 1).coerceAtMost(w - 1)
        val y1 = (y0 + 1).coerceAtMost(h - 1)
        // Medio pixel por fuera a cada lado: ahi no hay vecino, se clava el del borde.
        val fx = (uc - x0).coerceIn(0f, 1f)
        val fy = (vc - y0).coerceIn(0f, 1f)
        val p00 = src[y0 * w + x0]; val p10 = src[y0 * w + x1]
        val p01 = src[y1 * w + x0]; val p11 = src[y1 * w + x1]
        return mixPixel(mixPixel(p00, p10, fx), mixPixel(p01, p11, fx), fy)
    }

    /**
     * Mezcla dos pixeles. REDONDEA en vez de truncar: truncando, un `t` de 0,9999999 (lo
     * que deja la coma flotante al remuestrear un pixel sobre si mismo) devolvia 229 de un
     * 230, y todo truncamiento tira hacia abajo, asi que el sesgo es siempre a oscurecer.
     */
    private fun mixPixel(a: Int, b: Int, t: Float): Int {
        if (t <= 0f) return a
        if (t >= 1f) return b
        val ia = a ushr 24; val ib = b ushr 24
        val ra = (a shr 16) and 0xFF; val rb = (b shr 16) and 0xFF
        val ga = (a shr 8) and 0xFF; val gb = (b shr 8) and 0xFF
        val ba = a and 0xFF; val bb = b and 0xFF
        val o = (ia + (ib - ia) * t).roundToInt()
        val r = (ra + (rb - ra) * t).roundToInt()
        val g = (ga + (gb - ga) * t).roundToInt()
        val bl = (ba + (bb - ba) * t).roundToInt()
        return (o shl 24) or (r shl 16) or (g shl 8) or bl
    }
}

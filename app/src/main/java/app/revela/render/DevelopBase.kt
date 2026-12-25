package app.revela.render

import app.revela.core.DevelopControls
import app.revela.core.DngDevelop
import app.revela.core.DngRaw
import app.revela.core.Edit
import app.revela.core.ExifOrientation
import app.revela.core.Tiff
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Cache por foto del revelado a mitad de tamano, para que mover un deslizador de Revelar no
 * vuelva a revelar el raw entero (#429).
 *
 * [prepare] revela UNA vez a mitad y guarda las filas lineales (despues de la matriz de color
 * y la exposicion, antes del enganche) reducidas con promedio de caja a como mucho
 * [PreviewRender.PREVIEW_MAX_SIDE] en el lado mayor. Despues, [base] repite solo la cola por
 * pixel: enganche + recorte + LUT + orientacion, que es una pasada sobre ~1,5 Mpx.
 *
 * [exportBase] va por el camino completo (o a mitad cuando la exportacion reintenta por
 * memoria), sin el cache.
 */
internal class DevelopBase(
    private val info: DngRaw.Info,
    private val maxSide: Int = PreviewRender.PREVIEW_MAX_SIDE,
    private val openSource: () -> Tiff.ByteSource?
) {

    private var cache: FloatArray? = null
    private var cacheW = 0
    private var cacheH = 0

    var ready: Boolean = false
        private set
    var failed: Boolean = false
        private set

    private var memoDev: Edit.Develop? = null
    private var memoBase: BaseImage? = null

    /** Revela una vez a mitad y rellena el cache. Sin efecto si ya listo o fallado. */
    suspend fun prepare() {
        if (ready || failed) return
        val ok = try {
            withContext(Dispatchers.Default) { prepareSync() }
        } catch (e: OutOfMemoryError) {
            false
        }
        if (ok) ready = true else failed = true
    }

    private fun prepareSync(): Boolean {
        val src = openSource() ?: return false
        try {
            val halfW = info.cropWidth / 2
            val halfH = info.cropHeight / 2
            val scale = min(1.0, maxSide.toDouble() / max(halfW, halfH))
            val w = max(1, (halfW * scale).roundToInt())
            val h = max(1, (halfH * scale).roundToInt())
            val buf = FloatArray(w * h * 3)
            val stepV = halfH.toDouble() / h
            val stepH = halfW.toDouble() / w
            val acc = FloatArray(w * 3)
            val accW = FloatArray(w)
            val boxed = FloatArray(w * 3)
            val curLinear = FloatArray(halfW * 3)
            var outY = 0
            var outTop = 0.0
            val ok = DngDevelop.develop(
                src, info, half = true,
                sink = { y, _ ->
                    boxHorizontal(curLinear, halfW, stepH, boxed)
                    // El promedio vertical se acumula y se vuelca cuando la fila de salida
                    // queda completa. stepV >= 1, asi que una fila de entrada solo toca una o
                    // dos de salida.
                    val outBottom = outTop + stepV
                    val lo = max(y.toDouble(), outTop)
                    val hi = min(y + 1.0, outBottom)
                    if (hi > lo) {
                        val weight = (hi - lo).toFloat()
                        for (c in 0 until w * 3) acc[c] += boxed[c] * weight
                        for (c in 0 until w) accW[c] += weight
                    }
                    if (y + 1.0 >= outBottom - 1e-9 && outY < h) {
                        for (c in 0 until w) {
                            val weight = accW[c]
                            if (weight > 0f) {
                                buf[outY * w * 3 + c * 3] = acc[c * 3] / weight
                                buf[outY * w * 3 + c * 3 + 1] = acc[c * 3 + 1] / weight
                                buf[outY * w * 3 + c * 3 + 2] = acc[c * 3 + 2] / weight
                            }
                        }
                        acc.fill(0f)
                        accW.fill(0f)
                        outY++
                        outTop = outBottom
                        // El resto de esta fila de entrada, si cae en la salida siguiente.
                        if (outY < h && y + 1.0 > outTop + 1e-9) {
                            val nextBottom = outTop + stepV
                            val lo2 = max(y.toDouble(), outTop)
                            val hi2 = min(y + 1.0, nextBottom)
                            if (hi2 > lo2) {
                                val weight = (hi2 - lo2).toFloat()
                                for (c in 0 until w * 3) acc[c] += boxed[c] * weight
                                for (c in 0 until w) accW[c] += weight
                            }
                        }
                    }
                },
                linear = DngDevelop.LinearHook { rgb, pixels ->
                    System.arraycopy(rgb, 0, curLinear, 0, pixels * 3)
                }
            )
            if (!ok) return false
            cache = buf
            cacheW = w
            cacheH = h
            return true
        } finally {
            (src as? java.io.Closeable)?.close()
        }
    }

    /**
     * La base de preview para [d] (null = neutro). Repite enganche + tono sobre el cache.
     * Devuelve null si el cache no esta listo. Memoiza por el ultimo [d].
     */
    fun base(d: Edit.Develop?): BaseImage? {
        val buf = cache ?: return null
        val dev = d ?: Edit.Develop()
        if (dev == memoDev) return memoBase
        val headroom = DngDevelop.headroom(info)
        val lut = DngDevelop.buildLut(headroom)
        val hook = DevelopControls.hookFor(dev, headroom.toFloat())
        val argb = IntArray(cacheW)
        val pixels = IntArray(cacheW * cacheH)
        val row = FloatArray(cacheW * 3)
        for (y in 0 until cacheH) {
            System.arraycopy(buf, y * cacheW * 3, row, 0, cacheW * 3)
            hook?.apply(row, cacheW)
            DngDevelop.toneRow(row, cacheW, headroom, lut, argb)
            System.arraycopy(argb, 0, pixels, y * cacheW, cacheW)
        }
        val t = ExifOrientation.transformOf(info.orientation)
        val (ox, ow, oh) = ExifOrientation.apply(pixels, cacheW, cacheH, t)
        val base = BaseImage(ox, ow, oh)
        memoDev = dev
        memoBase = base
        return base
    }

    /**
     * Base a resolucion completa (o a mitad con [halfRetry]) para exportar, con [d] aplicado
     * al revelar. Devuelve null si el raw no se pudo revelar.
     */
    fun exportBase(d: Edit.Develop, halfRetry: Boolean): BaseImage? {
        val src = openSource() ?: return null
        try {
            val headroom = DngDevelop.headroom(info)
            val hook = DevelopControls.hookFor(d, headroom.toFloat())
            val w = if (halfRetry) info.cropWidth / 2 else info.cropWidth
            val h = if (halfRetry) info.cropHeight / 2 else info.cropHeight
            val out = IntArray(w * h)
            var y = 0
            val ok = DngDevelop.develop(src, info, half = halfRetry, sink = { _, argb ->
                System.arraycopy(argb, 0, out, y * w, w)
                y++
            }, linear = hook)
            if (!ok) return null
            val t = ExifOrientation.transformOf(info.orientation)
            val (ox, ow, oh) = ExifOrientation.apply(out, w, h, t)
            return BaseImage(ox, ow, oh)
        } finally {
            (src as? java.io.Closeable)?.close()
        }
    }

    /** Promedio de caja horizontal de una fila de [srcW] muestras a [dstW]. */
    private fun boxHorizontal(linear: FloatArray, srcW: Int, stepH: Double, out: FloatArray) {
        val dstW = out.size / 3
        for (cx in 0 until dstW) {
            val left = cx * stepH
            val right = (cx + 1) * stepH
            val i0 = left.toInt().coerceIn(0, srcW - 1)
            val i1 = kotlin.math.ceil(right).toInt().coerceIn(0, srcW)
            var sr = 0.0
            var sg = 0.0
            var sb = 0.0
            var wsum = 0.0
            for (i in i0 until i1) {
                val overlap = min(i + 1.0, right) - max(i.toDouble(), left)
                if (overlap > 0.0) {
                    sr += linear[i * 3] * overlap
                    sg += linear[i * 3 + 1] * overlap
                    sb += linear[i * 3 + 2] * overlap
                    wsum += overlap
                }
            }
            out[cx * 3] = (sr / wsum).toFloat()
            out[cx * 3 + 1] = (sg / wsum).toFloat()
            out[cx * 3 + 2] = (sb / wsum).toFloat()
        }
    }
}

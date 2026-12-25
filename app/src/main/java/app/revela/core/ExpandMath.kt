package app.revela.core

import kotlinx.serialization.Serializable

/** Fracciones de lienzo añadidas por lado (0..1 del tamaño original). */
@Serializable
data class ExpandEdges(val left: Float = 0f, val top: Float = 0f, val right: Float = 0f, val bottom: Float = 0f) {
    fun isEmpty(eps: Float = 1e-4f): Boolean =
        left < eps && top < eps && right < eps && bottom < eps

    fun clamped(): ExpandEdges = ExpandEdges(
        left.coerceIn(0f, 0.45f), top.coerceIn(0f, 0.45f),
        right.coerceIn(0f, 0.45f), bottom.coerceIn(0f, 0.45f)
    )
}

/** Ampliacion de lienzo: replica o espeja el borde en la zona añadida. */
object ExpandMath {

    /**
     * Tamano del lienzo ampliado.
     *
     * Se suma lado a lado con el MISMO redondeo que usan los desplazamientos, no
     * multiplicando por el total: `(3000 * 1.3f).toInt()` da 3899 mientras que el
     * desplazamiento `(3000 * 0.3f).toInt()` da 900, y entonces la foto original ya no
     * cabia entera en su propio lienzo. Se perdia su ultima fila, y el relleno que
     * mira el lienzo pixel a pixel se salia del array.
     */
    fun outputSize(w: Int, h: Int, e: ExpandEdges): Pair<Int, Int> {
        val ec = e.clamped()
        return Pair(
            ((w * ec.left).toInt() + w + (w * ec.right).toInt()).coerceAtLeast(w),
            ((h * ec.top).toInt() + h + (h * ec.bottom).toInt()).coerceAtLeast(h)
        )
    }

    /**
     * Devuelve el frame ampliado. mirror=false replica el borde, mirror=true refleja
     * el contenido hacia dentro.
     */
    fun expand(src: IntArray, w: Int, h: Int, e: ExpandEdges, mirror: Boolean): Triple<IntArray, Int, Int> =
        expand(src, w, h, e, if (mirror) ExpandFill.MIRROR else ExpandFill.EDGE)

    /** Idem, eligiendo el relleno por su identificador ([ExpandFill]). */
    fun expand(
        src: IntArray, w: Int, h: Int, e: ExpandEdges, fill: String, blend: Boolean = false
    ): Triple<IntArray, Int, Int> {
        val ec = e.clamped()
        if (ec.isEmpty()) return Triple(src.copyOf(), w, h)
        val (ow, oh) = outputSize(w, h, ec)
        val offX = (w * ec.left).toInt()
        val offY = (h * ec.top).toInt()
        val mirror = fill == ExpandFill.MIRROR
        val out = IntArray(ow * oh)
        val flat = ExpandFill.flatColor(fill)
        if (flat != null) {
            // Relleno plano: el lienzo se pinta del color y la foto se copia encima en su
            // sitio. No se mapea coordenada por coordenada porque no hay nada que mapear.
            out.fill(flat)
            for (y in 0 until h) {
                System.arraycopy(src, y * w, out, (y + offY) * ow + offX, w)
            }
            return Triple(out, ow, oh)
        }
        for (y in 0 until oh) {
            val sy = mapCoord(y - offY, h, mirror)
            for (x in 0 until ow) {
                val sx = mapCoord(x - offX, w, mirror)
                out[y * ow + x] = src[sy * w + sx]
            }
        }
        if (fill == ExpandFill.SMART) synthesize(out, ow, oh, src, w, h, offX, offY, blend)
        return Triple(out, ow, oh)
    }

    /**
     * Rellena el lienzo nuevo copiando trozos de la propia foto (relleno inteligente).
     *
     * Replicar el borde estira una fila de pixeles por toda la banda: donde habia
     * textura quedan rayas. Aqui se parte la banda en bloques y para cada uno se busca
     * el trozo del original que mejor empalma con lo que ya hay alrededor, que es lo
     * que mantiene el grano y las lineas en vez de alargarlas.
     *
     * El orden importa: se va de dentro hacia fuera, asi cada bloque empalma con
     * vecinos que ya estan decididos y el relleno crece desde la foto, no desde el aire.
     *
     * No puede ser identico en vista previa y exportacion, porque el bloque depende del
     * tamano: lo que se mantiene es el aspecto, no el pixel. El original no se toca.
     *
     * Los primitivos de costura y pegado estan en [SmartFill]; aqui solo se decide que
     * pixeles son la foto (el rectangulo corrido por el margen) y en que orden se llenan
     * los bloques (#427).
     */
    private fun synthesize(
        out: IntArray, ow: Int, oh: Int,
        src: IntArray, w: Int, h: Int,
        offX: Int, offY: Int,
        blend: Boolean
    ) {
        val block = SmartFill.blockSize(w, h)
        val protected = BooleanArray(ow * oh)
        for (y in offY until offY + h) {
            val row = y * ow
            for (x in offX until offX + w) protected[row + x] = true
        }

        // Bloques pendientes, de dentro hacia fuera.
        data class Pending(val bx: Int, val by: Int, val dist: Int)
        val pend = ArrayList<Pending>()
        var by = 0
        while (by < oh) {
            var bx = 0
            while (bx < ow) {
                val insideX = bx >= offX && bx + block <= offX + w
                val insideY = by >= offY && by + block <= offY + h
                if (!(insideX && insideY)) {
                    val dx = maxOf(offX - (bx + block), bx - (offX + w), 0)
                    val dy = maxOf(offY - (by + block), by - (offY + h), 0)
                    pend.add(Pending(bx, by, dx + dy))
                }
                bx += block
            }
            by += block
        }
        pend.sortBy { it.dist }
        SmartFill.synthesize(out, ow, oh, src, w, h, protected, pend.map { Pair(it.bx, it.by) }, blend)
    }

    /** Coordenada origen para una coordenada de salida relativa (puede ser negativa o mayor que n). */
    private fun mapCoord(c: Int, n: Int, mirror: Boolean): Int {
        var s = c
        if (s < 0 || s >= n) {
            s = if (mirror) {
                // reflejo triangular: ...2,1,0 | 0,1,2... | ...n-2,n-1,n-1
                val period = 2 * n
                var m = s % period
                if (m < 0) m += period
                if (m >= n) period - m - 1 else m
            } else {
                s.coerceIn(0, n - 1)
            }
        }
        return s
    }
}

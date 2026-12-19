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
    fun expand(src: IntArray, w: Int, h: Int, e: ExpandEdges, fill: String): Triple<IntArray, Int, Int> {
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
        if (fill == ExpandFill.SMART) synthesize(out, ow, oh, src, w, h, offX, offY)
        return Triple(out, ow, oh)
    }

    /**
     * Lado del parche con el que se sintetiza, atado al tamano de la foto.
     *
     * Con parches pequenos la banda salia en rejilla: el mismo motivo de una docena de
     * pixeles repetido en mosaico. Cuanto mas grande es el trozo que se copia, menos
     * veces se repite y mas se parece a la foto de la que sale.
     */
    private fun blockSize(w: Int, h: Int): Int = (minOf(w, h) / 14).coerceIn(16, 128)

    /** Candidatos que se prueban por bloque antes de quedarse con el mejor. */
    private const val CANDIDATES = 48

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
     */
    private fun synthesize(
        out: IntArray, ow: Int, oh: Int,
        src: IntArray, w: Int, h: Int,
        offX: Int, offY: Int
    ) {
        val block = blockSize(w, h)
        val ov = (block / 3).coerceAtLeast(3)
        // Margen para que el parche tenga vecindario propio con el que comparar.
        val maxSx = w - block - ov
        val maxSy = h - block - ov
        if (maxSx <= ov || maxSy <= ov) return

        val known = BooleanArray(ow * oh)
        for (y in offY until offY + h) {
            val row = y * ow
            for (x in offX until offX + w) known[row + x] = true
        }

        // Bloques pendientes, de dentro hacia fuera.
        data class Pending(val bx: Int, val by: Int, val dist: Int)
        val pending = ArrayList<Pending>()
        var by = 0
        while (by < oh) {
            var bx = 0
            while (bx < ow) {
                val insideX = bx >= offX && bx + block <= offX + w
                val insideY = by >= offY && by + block <= offY + h
                if (!(insideX && insideY)) {
                    val dx = maxOf(offX - (bx + block), bx - (offX + w), 0)
                    val dy = maxOf(offY - (by + block), by - (offY + h), 0)
                    pending.add(Pending(bx, by, dx + dy))
                }
                bx += block
            }
            by += block
        }
        pending.sortBy { it.dist }

        // Semilla fija: dos exportaciones de la misma foto tienen que dar lo mismo.
        val rnd = kotlin.random.Random(0x5EED)
        val chosen = HashMap<Long, Pair<Int, Int>>()

        for (p in pending) {
            var bestSx = -1
            var bestSy = -1
            var bestCost = Long.MAX_VALUE
            var tried = 0
            // Lo que ya funciono al lado suele funcionar aqui: asi el relleno sale
            // continuo en vez de un mosaico de trozos sin relacion.
            val seeds = ArrayList<Pair<Int, Int>>(4)
            chosen[key(p.bx - block, p.by, ow)]?.let { seeds.add(Pair(it.first + block, it.second)) }
            chosen[key(p.bx + block, p.by, ow)]?.let { seeds.add(Pair(it.first - block, it.second)) }
            chosen[key(p.bx, p.by - block, ow)]?.let { seeds.add(Pair(it.first, it.second + block)) }
            chosen[key(p.bx, p.by + block, ow)]?.let { seeds.add(Pair(it.first, it.second - block)) }
            while (tried < CANDIDATES + seeds.size) {
                val cand = if (tried < seeds.size) {
                    seeds[tried]
                } else {
                    Pair(ov + rnd.nextInt(maxSx - ov), ov + rnd.nextInt(maxSy - ov))
                }
                tried++
                val sx = cand.first.coerceIn(ov, maxSx)
                val sy = cand.second.coerceIn(ov, maxSy)
                val cost = seamCost(out, ow, oh, known, src, w, p.bx, p.by, sx, sy, block, ov)
                if (cost in 0 until bestCost) {
                    bestCost = cost
                    bestSx = sx
                    bestSy = sy
                }
            }
            if (bestSx < 0) continue
            chosen[key(p.bx, p.by, ow)] = Pair(bestSx, bestSy)
            paste(
                out, ow, oh, known, src, w, p.bx, p.by, bestSx, bestSy, block, ov,
                offX, offY, offX + w, offY + h
            )
        }
    }

    private fun key(bx: Int, by: Int, ow: Int): Long = by.toLong() * ow + bx

    /**
     * Cuanto se parecen dos pixeles, canal a canal.
     *
     * Comparar solo el brillo no vale: medido en una foto de colores saturados, el
     * relleno empalmaba parches naranjas con azules porque tenian la misma luminancia,
     * y la banda salia a trozos. Con los tres canales eso no pasa.
     */
    private fun diff(a: Int, b: Int): Int =
        Math.abs(((a ushr 16) and 0xFF) - ((b ushr 16) and 0xFF)) +
            Math.abs(((a ushr 8) and 0xFF) - ((b ushr 8) and 0xFF)) +
            Math.abs((a and 0xFF) - (b and 0xFF))

    /**
     * Cuanto desentona el parche con lo que ya hay alrededor del bloque. -1 si no hay
     * ni un vecino conocido con el que comparar.
     */
    @Suppress("LongParameterList")
    private fun seamCost(
        out: IntArray, ow: Int, oh: Int, known: BooleanArray,
        src: IntArray, w: Int,
        bx: Int, by: Int, sx: Int, sy: Int, block: Int, ov: Int
    ): Long {
        var cost = 0L
        var n = 0
        for (d in 1..ov) {
            var i = 0
            while (i < block) {
                // Arriba y abajo del bloque.
                for (dy in intArrayOf(-d, block - 1 + d)) {
                    val oy = by + dy
                    val ox = bx + i
                    if (oy in 0 until oh && ox in 0 until ow && known[oy * ow + ox]) {
                        cost += diff(out[oy * ow + ox], src[(sy + dy) * w + (sx + i)]).toLong()
                        n++
                    }
                }
                // Izquierda y derecha.
                for (dx in intArrayOf(-d, block - 1 + d)) {
                    val oy = by + i
                    val ox = bx + dx
                    if (oy in 0 until oh && ox in 0 until ow && known[oy * ow + ox]) {
                        cost += diff(out[oy * ow + ox], src[(sy + i) * w + (sx + dx)]).toLong()
                        n++
                    }
                }
                i += 2
            }
        }
        return if (n == 0) -1L else cost / n
    }

    /** Copia el parche en el bloque, fundiendo el borde con lo que ya estaba. */
    @Suppress("LongParameterList")
    private fun paste(
        out: IntArray, ow: Int, oh: Int, known: BooleanArray,
        src: IntArray, w: Int,
        bx: Int, by: Int, sx: Int, sy: Int, block: Int, ov: Int,
        origX0: Int, origY0: Int, origX1: Int, origY1: Int
    ) {
        for (dy in 0 until block) {
            val oy = by + dy
            if (oy !in 0 until oh) continue
            val dentroY = oy in origY0 until origY1
            for (dx in 0 until block) {
                val ox = bx + dx
                if (ox !in 0 until ow) continue
                // La foto original no se toca: el relleno solo ocupa lo que se ha anadido.
                if (dentroY && ox in origX0 until origX1) continue
                val idx = oy * ow + ox
                val s = src[(sy + dy) * w + (sx + dx)]
                // Funde los `ov` pixeles del borde para que no se vea el corte.
                val edge = minOf(dx, dy, block - 1 - dx, block - 1 - dy)
                out[idx] = if (known[idx] && edge < ov) {
                    mix(out[idx], s, (edge + 1f) / (ov + 1f))
                } else {
                    s
                }
                known[idx] = true
            }
        }
    }

    private fun mix(a: Int, b: Int, t: Float): Int {
        val ar = (a ushr 16) and 0xFF
        val ag = (a ushr 8) and 0xFF
        val ab = a and 0xFF
        val br = (b ushr 16) and 0xFF
        val bg = (b ushr 8) and 0xFF
        val bb = b and 0xFF
        val r = (ar + (br - ar) * t).toInt().coerceIn(0, 255)
        val g = (ag + (bg - ag) * t).toInt().coerceIn(0, 255)
        val bl = (ab + (bb - ab) * t).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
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

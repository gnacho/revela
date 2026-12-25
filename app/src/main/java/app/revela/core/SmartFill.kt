package app.revela.core

/**
 * Inpaint por bloques compartido: rellena los huecos de un lienzo copiando trozos de la
 * propia foto. Lo usan Expand (banda rectangular anadida) y Perspectiva (bordes del warp),
 * con ordenes de llenado distintos pero los mismos primitivos de costura y pegado (#427).
 *
 * La parte comun es esta: se parte el lienzo en bloques, se buscan los que tienen huecos y,
 * de dentro hacia fuera, para cada uno se prueba una tanda de parches del original y se pega
 * el que mejor empalma con lo que ya hay alrededor. Asi el relleno crece desde la foto y no
 * desde el aire, y el grano y las lineas siguen en vez de estirarse.
 *
 * Cada llamador aporta [protected] (los pixeles que ya llevan la foto y no se tocan) y
 * [pending] (los bloques con huecos, en el orden exacto en que hay que llenarlos). El resto
 * es comun, y por eso Expand y Perspectiva pintan el mismo tipo de relleno.
 */
internal object SmartFill {

    /** Lado del parche con el que se sintetiza, atado al tamano de la foto. */
    fun blockSize(w: Int, h: Int): Int = (minOf(w, h) / 14).coerceIn(16, 128)

    /**
     * Version del relleno que guardan las capas nuevas. 1 = con el tono de cada parche
     * corregido contra sus vecinos (#439); 0 = sin corregir, el de las sesiones viejas.
     */
    const val VERSION = 1

    /**
     * Cuanto pesa el desfase de tono frente a la forma al elegir parche corregido. Pequeno
     * porque la correccion lo absorbe, pero no cero: entre dos parches igual de lisos, mejor
     * el que menos hay que corregir.
     */
    private const val TONE_PENALTY = 0.25f

    /** Si una capa con [fillVersion] lleva la correccion de tono. */
    fun blends(fillVersion: Int): Boolean = fillVersion >= 1

    /** Candidatos que se prueban por bloque antes de quedarse con el mejor. */
    const val CANDIDATES = 48

    /**
     * Cuanto se parecen dos pixeles, canal a canal. Comparar solo el brillo no vale: medido
     * en una foto de colores saturados, el relleno empalmaba parches naranjas con azules
     * porque tenian la misma luminancia, y la banda salia a trozos. Con los tres canales eso
     * no pasa.
     */
    fun diff(a: Int, b: Int): Int =
        Math.abs(((a ushr 16) and 0xFF) - ((b ushr 16) and 0xFF)) +
            Math.abs(((a ushr 8) and 0xFF) - ((b ushr 8) and 0xFF)) +
            Math.abs((a and 0xFF) - (b and 0xFF))

    /**
     * Rellena los huecos de [out] copiando parches de [src].
     *
     * [protected] marca los pixeles que ya tienen la foto y no se deben tocar. [pending] son
     * los bloques con huecos en el orden de llenado (de dentro hacia fuera). El orden importa
     * y lo decide el llamador porque cada herramienta mide la distancia a la foto a su manera.
     *
     * No puede ser identico en vista previa y exportacion, porque el bloque depende del
     * tamano: lo que se mantiene es el aspecto, no el pixel. El original no se toca.
     */
    @Suppress("LongParameterList")
    fun synthesize(
        out: IntArray, ow: Int, oh: Int,
        src: IntArray, w: Int, h: Int,
        protected: BooleanArray,
        pending: List<Pair<Int, Int>>,
        blend: Boolean = false
    ) {
        val block = blockSize(w, h)
        val ov = (block / 3).coerceAtLeast(3)
        // Margen para que el parche tenga vecindario propio con el que comparar.
        val maxSx = w - block - ov
        val maxSy = h - block - ov
        if (maxSx <= ov || maxSy <= ov) return

        val known = protected.copyOf()

        // Semilla fija: dos exportaciones de la misma foto tienen que dar lo mismo.
        val rnd = kotlin.random.Random(0x5EED)
        val chosen = HashMap<Long, Pair<Int, Int>>()

        for ((bx, by) in pending) {
            var bestSx = -1
            var bestSy = -1
            var bestCost = Long.MAX_VALUE
            var tried = 0
            // Lo que ya funciono al lado suele funcionar aqui: asi el relleno sale continuo
            // en vez de un mosaico de trozos sin relacion.
            val seeds = ArrayList<Pair<Int, Int>>(4)
            chosen[key(bx - block, by, ow)]?.let { seeds.add(Pair(it.first + block, it.second)) }
            chosen[key(bx + block, by, ow)]?.let { seeds.add(Pair(it.first - block, it.second)) }
            chosen[key(bx, by - block, ow)]?.let { seeds.add(Pair(it.first, it.second + block)) }
            chosen[key(bx, by + block, ow)]?.let { seeds.add(Pair(it.first, it.second - block)) }
            while (tried < CANDIDATES + seeds.size) {
                val cand = if (tried < seeds.size) {
                    seeds[tried]
                } else {
                    Pair(ov + rnd.nextInt(maxSx - ov), ov + rnd.nextInt(maxSy - ov))
                }
                tried++
                val sx = cand.first.coerceIn(ov, maxSx)
                val sy = cand.second.coerceIn(ov, maxSy)
                val cost = if (blend) {
                    structureCost(out, ow, oh, known, src, w, bx, by, sx, sy, block, ov)
                } else {
                    seamCost(out, ow, oh, known, src, w, bx, by, sx, sy, block, ov)
                }
                if (cost in 0 until bestCost) {
                    bestCost = cost
                    bestSx = sx
                    bestSy = sy
                }
            }
            if (bestSx < 0) continue
            chosen[key(bx, by, ow)] = Pair(bestSx, bestSy)
            val shift = if (blend) {
                toneShift(out, ow, oh, known, src, w, bx, by, bestSx, bestSy, block, ov)
            } else {
                null
            }
            paste(out, ow, oh, known, src, w, bx, by, bestSx, bestSy, block, ov, protected, shift)
        }
    }

    /**
     * Desfase de color de cada lado del bloque (#439): lo que hay ya pintado alrededor menos
     * lo que trae el parche en ese mismo sitio, en media por canal. Cuatro lados, tres
     * canales, y una cuenta por lado; un lado sin vecinos conocidos queda con cuenta 0.
     *
     * Hace falta por lado y no uno solo por bloque: en un cielo el degradado va de arriba
     * abajo, y un desfase unico deja el bloque plano, con escalon contra el de encima.
     */
    @Suppress("LongParameterList")
    private fun toneShift(
        out: IntArray, ow: Int, oh: Int, known: BooleanArray,
        src: IntArray, w: Int,
        bx: Int, by: Int, sx: Int, sy: Int, block: Int, ov: Int
    ): FloatArray {
        // [lado * 4 + 0..2] suma por canal, [lado * 4 + 3] cuenta. Lados: arriba, abajo,
        // izquierda, derecha.
        val acc = FloatArray(16)
        fun add(side: Int, o: Int, sv: Int) {
            val b = side * 4
            acc[b] += (((o ushr 16) and 0xFF) - ((sv ushr 16) and 0xFF)).toFloat()
            acc[b + 1] += (((o ushr 8) and 0xFF) - ((sv ushr 8) and 0xFF)).toFloat()
            acc[b + 2] += ((o and 0xFF) - (sv and 0xFF)).toFloat()
            acc[b + 3] += 1f
        }
        for (d in 1..ov) {
            for (i in 0 until block) {
                val ox = bx + i
                val oyT = by - d
                if (oyT in 0 until oh && ox in 0 until ow && known[oyT * ow + ox]) {
                    add(0, out[oyT * ow + ox], src[(sy - d) * w + (sx + i)])
                }
                val oyB = by + block - 1 + d
                if (oyB in 0 until oh && ox in 0 until ow && known[oyB * ow + ox]) {
                    add(1, out[oyB * ow + ox], src[(sy + block - 1 + d) * w + (sx + i)])
                }
                val oy = by + i
                val oxL = bx - d
                if (oy in 0 until oh && oxL in 0 until ow && known[oy * ow + oxL]) {
                    add(2, out[oy * ow + oxL], src[(sy + i) * w + (sx - d)])
                }
                val oxR = bx + block - 1 + d
                if (oy in 0 until oh && oxR in 0 until ow && known[oy * ow + oxR]) {
                    add(3, out[oy * ow + oxR], src[(sy + i) * w + (sx + block - 1 + d)])
                }
            }
        }
        for (side in 0 until 4) {
            val n = acc[side * 4 + 3]
            if (n > 0f) for (c in 0 until 3) acc[side * 4 + c] /= n
        }
        return acc
    }

    /**
     * Desfase a sumar en el pixel (dx, dy) del bloque: media de los lados con vecinos,
     * pesada por la inversa de la distancia a cada lado. Junto a un lado manda ese lado, y
     * en medio se reparte, asi el parche continua el degradado de todos sus vecinos.
     */
    private fun shiftAt(shift: FloatArray, dx: Int, dy: Int, block: Int, c: Int): Float {
        var num = 0f
        var den = 0f
        val dist = intArrayOf(dy, block - 1 - dy, dx, block - 1 - dx)
        for (side in 0 until 4) {
            if (shift[side * 4 + 3] <= 0f) continue
            val wgt = 1f / (dist[side] + 1f)
            num += shift[side * 4 + c] * wgt
            den += wgt
        }
        return if (den > 0f) num / den else 0f
    }

    private fun key(bx: Int, by: Int, ow: Int): Long = by.toLong() * ow + bx

    /**
     * Cuanto desentona el parche con lo que ya hay alrededor del bloque. -1 si no hay ni un
     * vecino conocido con el que comparar.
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

    /**
     * Coste de costura para el relleno corregido (#439): cuanto desentona la FORMA del
     * parche con su vecindario, con el desfase medio de tono quitado, mas una penalizacion
     * pequena por ese desfase. El tono ya lo arregla [toneShift]; si el coste lo midiera en
     * crudo, lejos de la foto (donde el degradado extrapolado ya no existe en el original)
     * ningun parche casaria y saldrian trozos de roca o de mar en mitad del cielo, medido
     * en una foto de faro al atardecer.
     */
    @Suppress("LongParameterList")
    private fun structureCost(
        out: IntArray, ow: Int, oh: Int, known: BooleanArray,
        src: IntArray, w: Int,
        bx: Int, by: Int, sx: Int, sy: Int, block: Int, ov: Int
    ): Long {
        val cap = 4 * ov * ((block + 1) / 2)
        val dr = IntArray(cap)
        val dg = IntArray(cap)
        val db = IntArray(cap)
        var n = 0
        fun take(o: Int, sv: Int) {
            dr[n] = ((o ushr 16) and 0xFF) - ((sv ushr 16) and 0xFF)
            dg[n] = ((o ushr 8) and 0xFF) - ((sv ushr 8) and 0xFF)
            db[n] = (o and 0xFF) - (sv and 0xFF)
            n++
        }
        for (d in 1..ov) {
            var i = 0
            while (i < block) {
                for (dy in intArrayOf(-d, block - 1 + d)) {
                    val oy = by + dy
                    val ox = bx + i
                    if (oy in 0 until oh && ox in 0 until ow && known[oy * ow + ox]) {
                        take(out[oy * ow + ox], src[(sy + dy) * w + (sx + i)])
                    }
                }
                for (dx in intArrayOf(-d, block - 1 + d)) {
                    val oy = by + i
                    val ox = bx + dx
                    if (oy in 0 until oh && ox in 0 until ow && known[oy * ow + ox]) {
                        take(out[oy * ow + ox], src[(sy + i) * w + (sx + dx)])
                    }
                }
                i += 2
            }
        }
        if (n == 0) return -1L
        var mr = 0L
        var mg = 0L
        var mb = 0L
        for (j in 0 until n) { mr += dr[j]; mg += dg[j]; mb += db[j] }
        val ar = mr.toFloat() / n
        val ag = mg.toFloat() / n
        val ab = mb.toFloat() / n
        var forma = 0f
        for (j in 0 until n) forma += Math.abs(dr[j] - ar) + Math.abs(dg[j] - ag) + Math.abs(db[j] - ab)
        val tono = Math.abs(ar) + Math.abs(ag) + Math.abs(ab)
        return (forma / n + TONE_PENALTY * tono).toLong()
    }

    /** Copia el parche en el bloque, fundiendo el borde con lo que ya estaba. */
    @Suppress("LongParameterList")
    private fun paste(
        out: IntArray, ow: Int, oh: Int, known: BooleanArray,
        src: IntArray, w: Int,
        bx: Int, by: Int, sx: Int, sy: Int, block: Int, ov: Int,
        protected: BooleanArray,
        shift: FloatArray? = null
    ) {
        for (dy in 0 until block) {
            val oy = by + dy
            if (oy !in 0 until oh) continue
            for (dx in 0 until block) {
                val ox = bx + dx
                if (ox !in 0 until ow) continue
                val idx = oy * ow + ox
                // La foto original no se toca: el relleno solo ocupa el hueco.
                if (protected[idx]) continue
                val s = if (shift == null) {
                    src[(sy + dy) * w + (sx + dx)]
                } else {
                    shifted(src[(sy + dy) * w + (sx + dx)], shift, dx, dy, block)
                }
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

    private fun shifted(p: Int, shift: FloatArray, dx: Int, dy: Int, block: Int): Int {
        val r = (((p ushr 16) and 0xFF) + shiftAt(shift, dx, dy, block, 0)).toInt().coerceIn(0, 255)
        val g = (((p ushr 8) and 0xFF) + shiftAt(shift, dx, dy, block, 1)).toInt().coerceIn(0, 255)
        val b = ((p and 0xFF) + shiftAt(shift, dx, dy, block, 2)).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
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

    /**
     * Rellena los huecos de [out] (marcados en [blank]) con parches de [src], en el orden de
     * dentro hacia fuera que sale de una busqueda por distancia en la rejilla de bloques.
     * Es la variante de [synthesize] para mascaras irregulares, como los bordes del warp de
     * perspectiva, donde la foto deformada no es un rectangulo.
     */
    fun fill(
        out: IntArray, ow: Int, oh: Int,
        src: IntArray, w: Int, h: Int,
        blank: BooleanArray,
        blend: Boolean = false
    ) {
        val block = blockSize(w, h)
        val ov = (block / 3).coerceAtLeast(3)
        val maxSx = w - block - ov
        val maxSy = h - block - ov
        if (maxSx <= ov || maxSy <= ov) return

        val protected = BooleanArray(ow * oh) { !blank[it] }

        // Rejilla de bloques. Un bloque es semilla si toca un pixel de foto, y pendiente si
        // lleva al menos un hueco. La distancia a la foto sale de una busqueda desde las
        // semillas, para rellenar primero lo que pega a la foto y crecer hacia fuera.
        val cols = (ow + block - 1) / block
        val rows = (oh + block - 1) / block
        val n = cols * rows
        val hasProtected = BooleanArray(n)
        val fullyProtected = BooleanArray(n)
        for (cy in 0 until rows) {
            val y0 = cy * block
            for (cx in 0 until cols) {
                val x0 = cx * block
                var hp = false
                var fp = true
                var dy = 0
                while (dy < block && y0 + dy < oh) {
                    val oy = y0 + dy
                    var dx = 0
                    while (dx < block && x0 + dx < ow) {
                        val ox = x0 + dx
                        if (protected[oy * ow + ox]) hp = true else fp = false
                        dx++
                    }
                    dy++
                }
                hasProtected[cy * cols + cx] = hp
                fullyProtected[cy * cols + cx] = fp
            }
        }

        val dist = IntArray(n) { -1 }
        val queue = IntArray(n)
        var head = 0
        var tail = 0
        for (i in 0 until n) if (hasProtected[i]) {
            dist[i] = 0
            queue[tail++] = i
        }
        while (head < tail) {
            val cur = queue[head++]
            val cx = cur % cols
            val cy = cur / cols
            val d = dist[cur] + 1
            if (cx > 0 && dist[cur - 1] == -1) { dist[cur - 1] = d; queue[tail++] = cur - 1 }
            if (cx < cols - 1 && dist[cur + 1] == -1) { dist[cur + 1] = d; queue[tail++] = cur + 1 }
            if (cy > 0 && dist[cur - cols] == -1) { dist[cur - cols] = d; queue[tail++] = cur - cols }
            if (cy < rows - 1 && dist[cur + cols] == -1) { dist[cur + cols] = d; queue[tail++] = cur + cols }
        }

        val pend = ArrayList<Pair<Int, Int>>()
        val pendDist = ArrayList<Int>()
        for (cy in 0 until rows) {
            for (cx in 0 until cols) {
                if (!fullyProtected[cy * cols + cx]) {
                    pend.add(Pair(cx * block, cy * block))
                    pendDist.add(dist[cy * cols + cx])
                }
            }
        }
        // Estable: los bloques a la misma distancia mantienen el orden de la rejilla.
        val order = pend.indices.sortedBy { pendDist[it] }
        synthesize(out, ow, oh, src, w, h, protected, order.map { pend[it] }, blend)
    }
}

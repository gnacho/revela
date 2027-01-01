package app.revela.core

/**
 * Lectura y validacion de los tags DNG y streaming de las muestras raw (#429).
 *
 * Separa dos cosas: [inspect] decide si el fichero es un DNG revelable y devuelve un
 * [Info] inmutable con todo lo que el revelado necesita, y [rows] entrega las filas de
 * muestras del area activa, en tiras o en tiles, compresion 1 (sin comprimir) o 7
 * (JPEG sin perdida). Lo que no encaja en las reglas devuelve null o lanza
 * [NotDecodable], y el fichero entero cae en "no decodable" para seguir por su previa.
 */
internal object DngRaw {

    /** Datos corruptos o un modo no soportado, para la frontera publica del revelado. */
    class NotDecodable(message: String) : Exception(message)

    /** Una GainMap del OpcodeList2 (opcode 9), tal cual la escribe el DNG. */
    internal data class GainMap(
        val top: Int,
        val left: Int,
        val bottom: Int,
        val right: Int,
        val plane: Int,
        val planes: Int,
        val rowPitch: Int,
        val colPitch: Int,
        val mapPointsV: Int,
        val mapPointsH: Int,
        val mapSpacingV: Double,
        val mapSpacingH: Double,
        val mapOriginV: Double,
        val mapOriginH: Double,
        val mapPlanes: Int,
        val gains: FloatArray
    )

    /** Lo validado de un DNG raw, listo para revelar. Inmutable. */
    internal class Info(
        val cropWidth: Int,
        val cropHeight: Int,
        val orientation: Int,
        // Datos del layout raw.
        val reader: Tiff.Reader,
        val little: Boolean,
        val imageWidth: Int,
        val imageHeight: Int,
        val bits: Int,
        val linearRaw: Boolean,
        val activeTop: Int,
        val activeLeft: Int,
        val activeWidth: Int,
        val activeHeight: Int,
        val cropX: Int,
        val cropY: Int,
        val compression: Int,
        val stripOffsets: LongArray,
        val stripByteCounts: LongArray,
        val rowsPerStrip: Int,
        val tileOffsets: LongArray,
        val tileByteCounts: LongArray,
        val tileWidth: Int,
        val tileLength: Int,
        val tiled: Boolean,
        // Niveles y color.
        val linearization: DoubleArray?,
        val blackLevel: DoubleArray,
        val blackRepeatR: Int,
        val blackRepeatC: Int,
        val blackDeltaH: DoubleArray?,
        val blackDeltaV: DoubleArray?,
        val whiteLevel: DoubleArray,
        val cfaPattern: IntArray,
        val asShotNeutral: DoubleArray,
        val colorMatrix1: DoubleArray,
        val colorMatrix2: DoubleArray?,
        val calibrationIlluminant1: Int,
        val calibrationIlluminant2: Int,
        val cameraCalibration1: DoubleArray?,
        val cameraCalibration2: DoubleArray?,
        val analogBalance: DoubleArray,
        val forwardMatrix1: DoubleArray?,
        val forwardMatrix2: DoubleArray?,
        val baselineExposure: Double,
        val gainMaps: List<GainMap>
    )

    /** Decide si [src] es un DNG revelable; null si no. Nunca lanza. */
    fun inspect(src: Tiff.ByteSource): Info? = try {
        inspectInternal(src)
    } catch (e: NotDecodable) {
        null
    } catch (e: IndexOutOfBoundsException) {
        null
    }

    /**
     * Entrega las filas del area activa de arriba a abajo. Cada fila es un ShortArray
     * con activeWidth muestras (x spp para LinearRaw), valores sin signo como patron de
     * bits. La fila que entrega se reutiliza: quien llama debe copiarla.
     */
    internal fun rows(
        src: Tiff.ByteSource,
        info: Info,
        sink: (activeRow: Int, samples: ShortArray) -> Unit
    ) {
        if (info.tiled) rowsTiles(src, info, sink) else rowsStrips(src, info, sink)
    }

    // ------------------------------------------------------------------ inspect

    private fun inspectInternal(src: Tiff.ByteSource): Info {
        val r = Tiff.open(src) ?: throw NotDecodable("no es un TIFF")
        val ifds = Tiff.ifds(src)
        if (ifds.isEmpty()) throw NotDecodable("sin IFD")
        val ifd0 = ifds[0]
        if (ifd0.tags[TAG_DNG_VERSION] == null) throw NotDecodable("sin DNGVersion")

        val orientation = ifd0.tags[TAG_ORIENTATION]?.let { r.value(it).toInt() } ?: 0

        // El IFD raw: NewSubFileType 0 (o ausente) con Photometric CFA o LinearRaw,
        // el de mayor numero de pixeles si hay varios.
        var raw: Tiff.Ifd? = null
        var rawPixels = -1L
        for (ifd in ifds) {
            val sub = ifd.tags[TAG_NEW_SUBFILE_TYPE]?.let { r.value(it).toInt() } ?: 0
            if (sub != 0) continue
            val photo = ifd.tags[TAG_PHOTOMETRIC]?.let { r.value(it).toInt() } ?: 0
            if (photo != PHOTO_CFA && photo != PHOTO_LINEAR_RAW) continue
            val w = ifd.tags[TAG_IMAGE_WIDTH]?.let { r.value(it) } ?: 0L
            val h = ifd.tags[TAG_IMAGE_LENGTH]?.let { r.value(it) } ?: 0L
            if (w <= 0 || h <= 0) continue
            if (w * h > rawPixels) {
                rawPixels = w * h
                raw = ifd
            }
        }
        raw ?: throw NotDecodable("sin IFD raw")

        val linearRaw =
            (raw.tags[TAG_PHOTOMETRIC]?.let { r.value(it).toInt() } ?: 0) == PHOTO_LINEAR_RAW

        val width = raw.tags[TAG_IMAGE_WIDTH]?.let { r.value(it).toInt() } ?: throw NotDecodable("sin ancho")
        val height = raw.tags[TAG_IMAGE_LENGTH]?.let { r.value(it).toInt() } ?: throw NotDecodable("sin alto")
        if (width <= 0 || height <= 0) throw NotDecodable("dimensiones nulas")
        if (width > MAX_SIDE || height > MAX_SIDE || width.toLong() * height > MAX_PIXELS) {
            throw NotDecodable("dimensiones ${width}x$height")
        }

        val bitsEntry = raw.tags[TAG_BITS_PER_SAMPLE] ?: throw NotDecodable("sin BitsPerSample")
        val bits = r.value(bitsEntry).toInt()
        if (bits < 8 || bits > 16) throw NotDecodable("bits $bits")
        if (bitsEntry.count > 1) {
            for (i in 1 until bitsEntry.count.toInt()) {
                if (r.valueAt(bitsEntry, i) != bits.toLong()) throw NotDecodable("bits distintos")
            }
        }

        val spp = raw.tags[TAG_SAMPLES_PER_PIXEL]?.let { r.value(it).toInt() } ?: 1
        if ((linearRaw && spp != 3) || (!linearRaw && spp != 1)) throw NotDecodable("spp $spp")

        val planar = raw.tags[TAG_PLANAR_CONFIG]?.let { r.value(it).toInt() } ?: 1
        if (planar != 1) throw NotDecodable("planar $planar")

        val sampleFormat = raw.tags[TAG_SAMPLE_FORMAT]?.let { r.value(it).toInt() } ?: 1
        if (sampleFormat != 1) throw NotDecodable("sampleFormat $sampleFormat")

        val compression = raw.tags[TAG_COMPRESSION]?.let { r.value(it).toInt() }
            ?: throw NotDecodable("sin compresion")
        if (compression != 1 && compression != 7) throw NotDecodable("compresion $compression")

        // Tiras o tiles, exactamente uno de los dos.
        val hasTiles = raw.tags[TAG_TILE_OFFSETS] != null && raw.tags[TAG_TILE_BYTE_COUNTS] != null
        val hasStrips = raw.tags[TAG_STRIP_OFFSETS] != null && raw.tags[TAG_STRIP_BYTE_COUNTS] != null
        if (hasTiles == hasStrips) throw NotDecodable("tiras o tiles ambiguos")

        val tiled = hasTiles
        val stripOffsets: LongArray
        val stripByteCounts: LongArray
        val rowsPerStrip: Int
        val tileOffsets: LongArray
        val tileByteCounts: LongArray
        val tileWidth: Int
        val tileLength: Int
        if (tiled) {
            tileWidth = raw.tags[TAG_TILE_WIDTH]?.let { r.value(it).toInt() }
                ?: throw NotDecodable("sin TileWidth")
            tileLength = raw.tags[TAG_TILE_LENGTH]?.let { r.value(it).toInt() }
                ?: throw NotDecodable("sin TileLength")
            if (tileWidth <= 0 || tileLength <= 0) throw NotDecodable("tile nulo")
            if (tileWidth > MAX_SIDE || tileLength.toLong() * width * spp > MAX_BAND_SAMPLES) {
                throw NotDecodable("tile ${tileWidth}x$tileLength")
            }
            tileOffsets = raw.tags[TAG_TILE_OFFSETS]?.let { r.longs(it) }
                ?: throw NotDecodable("sin TileOffsets")
            tileByteCounts = raw.tags[TAG_TILE_BYTE_COUNTS]?.let { r.longs(it) }
                ?: throw NotDecodable("sin TileByteCounts")
            if (tileOffsets.isEmpty() || tileOffsets.size != tileByteCounts.size) {
                throw NotDecodable("tiles inconsistentes")
            }
            stripOffsets = LongArray(0)
            stripByteCounts = LongArray(0)
            rowsPerStrip = 0
        } else {
            stripOffsets = raw.tags[TAG_STRIP_OFFSETS]?.let { r.longs(it) }
                ?: throw NotDecodable("sin StripOffsets")
            stripByteCounts = raw.tags[TAG_STRIP_BYTE_COUNTS]?.let { r.longs(it) }
                ?: throw NotDecodable("sin StripByteCounts")
            if (stripOffsets.isEmpty() || stripOffsets.size != stripByteCounts.size) {
                throw NotDecodable("tiras inconsistentes")
            }
            val rps = raw.tags[TAG_ROWS_PER_STRIP]?.let { r.value(it).toInt() } ?: height
            rowsPerStrip = if (rps <= 0 || rps > height) height else rps
            tileOffsets = LongArray(0)
            tileByteCounts = LongArray(0)
            tileWidth = 0
            tileLength = 0
        }

        // Area activa y recorte por defecto.
        val aa = raw.tags[TAG_ACTIVE_AREA]?.let { r.longs(it) }
        val activeTop = aa?.getOrNull(0)?.toInt() ?: 0
        val activeLeft = aa?.getOrNull(1)?.toInt() ?: 0
        val activeBottom = aa?.getOrNull(2)?.toInt() ?: height
        val activeRight = aa?.getOrNull(3)?.toInt() ?: width
        if (activeTop < 0 || activeLeft < 0 || activeBottom > height || activeRight > width) {
            throw NotDecodable("ActiveArea fuera del fichero")
        }
        if (activeBottom <= activeTop || activeRight <= activeLeft) throw NotDecodable("ActiveArea nula")
        val activeWidth = activeRight - activeLeft
        val activeHeight = activeBottom - activeTop

        val cropOrigin = raw.tags[TAG_DEFAULT_CROP_ORIGIN]?.let { r.doubles(it) }
        val cropSize = raw.tags[TAG_DEFAULT_CROP_SIZE]?.let { r.doubles(it) }
        var cropX = cropOrigin?.getOrNull(0)?.let { kotlin.math.floor(it).toInt() } ?: 0
        var cropY = cropOrigin?.getOrNull(1)?.let { kotlin.math.floor(it).toInt() } ?: 0
        var cropW = cropSize?.getOrNull(0)?.let { kotlin.math.floor(it).toInt() } ?: activeWidth
        var cropH = cropSize?.getOrNull(1)?.let { kotlin.math.floor(it).toInt() } ?: activeHeight
        if (cropX < 0) cropX = 0
        if (cropY < 0) cropY = 0
        if (cropW <= 0 || cropH <= 0) throw NotDecodable("crop nulo")
        if (cropX >= activeWidth || cropY >= activeHeight) throw NotDecodable("crop fuera")
        if (cropX + cropW > activeWidth) cropW = activeWidth - cropX
        if (cropY + cropH > activeHeight) cropH = activeHeight - cropY

        // CFA (o nada, para LinearRaw).
        val cfaPattern: IntArray
        if (linearRaw) {
            cfaPattern = IntArray(0)
        } else {
            val dim = raw.tags[TAG_CFA_REPEAT_DIM]?.let { r.longs(it) }
            val rr = dim?.getOrNull(0)?.toInt() ?: 2
            val rc = dim?.getOrNull(1)?.toInt() ?: 2
            if (rr != 2 || rc != 2) throw NotDecodable("CFARepeatPatternDim no 2x2")
            val pattern = raw.tags[TAG_CFA_PATTERN]?.let { r.longs(it) }
                ?: throw NotDecodable("sin CFAPattern")
            if (pattern.size != 4) throw NotDecodable("CFAPattern no 2x2")
            var c0 = 0
            var c1 = 0
            var c2 = 0
            for (v in pattern) when (v) {
                0L -> c0++
                1L -> c1++
                2L -> c2++
                else -> throw NotDecodable("CFAPattern invalido")
            }
            if (c0 != 1 || c1 != 2 || c2 != 1) throw NotDecodable("CFAPattern sin un R dos G un B")
            cfaPattern = pattern.map { it.toInt() }.toIntArray()
        }
        val planeColor = raw.tags[TAG_CFA_PLANE_COLOR]?.let { r.longs(it) }
        if (planeColor != null) {
            if (planeColor.size != 3 || planeColor[0] != 0L || planeColor[1] != 1L || planeColor[2] != 2L) {
                throw NotDecodable("CFAPlaneColor no 0 1 2")
            }
        }
        val cfaLayout = raw.tags[TAG_CFA_LAYOUT]?.let { r.value(it).toInt() } ?: 1
        if (cfaLayout != 1) throw NotDecodable("CFALayout no 1")

        // Niveles.
        val linearization = raw.tags[TAG_LINEARIZATION_TABLE]?.let { r.doubles(it) }
        val blackRepeat = raw.tags[TAG_BLACK_LEVEL_REPEAT_DIM]?.let { r.longs(it) }
        val blackRepeatR = blackRepeat?.getOrNull(0)?.toInt() ?: 1
        val blackRepeatC = blackRepeat?.getOrNull(1)?.toInt() ?: 1
        if (blackRepeatR < 1 || blackRepeatC < 1) throw NotDecodable("BlackLevelRepeatDim nulo")
        val blackLevel = raw.tags[TAG_BLACK_LEVEL]?.let { r.doubles(it) } ?: DoubleArray(1)
        if (blackLevel.isEmpty()) throw NotDecodable("BlackLevel vacio")
        val blackDeltaH = raw.tags[TAG_BLACK_LEVEL_DELTA_H]?.let { r.doubles(it) }
        val blackDeltaV = raw.tags[TAG_BLACK_LEVEL_DELTA_V]?.let { r.doubles(it) }

        val whiteEntry = raw.tags[TAG_WHITE_LEVEL]
        val whiteLevel: DoubleArray = if (whiteEntry == null) {
            DoubleArray(spp) { ((1L shl bits) - 1).toDouble() }
        } else {
            val w = r.doubles(whiteEntry)
            if (w.isEmpty()) throw NotDecodable("WhiteLevel vacio")
            if (w.size >= spp) w else DoubleArray(spp) { w[0] }
        }

        // Color: en el IFD raw o, como en los DNG reales, en IFD0.
        fun colour(tag: Int): Tiff.Entry? = raw.tags[tag] ?: ifd0.tags[tag]

        val asShotNeutral = colour(TAG_AS_SHOT_NEUTRAL)?.let { r.doubles(it) }
            ?: throw NotDecodable("sin AsShotNeutral")
        if (asShotNeutral.size < 3) throw NotDecodable("AsShotNeutral corto")

        val colorMatrix1 = colour(TAG_COLOR_MATRIX1)?.let { r.doubles(it) }
            ?: throw NotDecodable("sin ColorMatrix1")
        if (colorMatrix1.size != 9) throw NotDecodable("ColorMatrix1 no 3x3")

        val colorMatrix2 = colour(TAG_COLOR_MATRIX2)?.let { r.doubles(it) }?.takeIf { it.size == 9 }
        val illuminant1 = colour(TAG_CAL_ILLUMINANT1)?.let { r.value(it).toInt() } ?: 0
        val illuminant2 = colour(TAG_CAL_ILLUMINANT2)?.let { r.value(it).toInt() } ?: 0
        val cameraCal1 = colour(TAG_CAMERA_CALIBRATION1)?.let { r.doubles(it) }?.takeIf { it.size == 9 }
        val cameraCal2 = colour(TAG_CAMERA_CALIBRATION2)?.let { r.doubles(it) }?.takeIf { it.size == 9 }
        val analogBalance = colour(TAG_ANALOG_BALANCE)?.let { r.doubles(it) }?.takeIf { it.size >= 3 }
            ?: doubleArrayOf(1.0, 1.0, 1.0)
        val forwardMatrix1 = colour(TAG_FORWARD_MATRIX1)?.let { r.doubles(it) }?.takeIf { it.size == 9 }
        val forwardMatrix2 = colour(TAG_FORWARD_MATRIX2)?.let { r.doubles(it) }?.takeIf { it.size == 9 }
        val baselineExposure = colour(TAG_BASELINE_EXPOSURE)?.let { r.doubleAt(it, 0) } ?: 0.0

        val gainMaps = parseGainMaps(r, raw)

        // Las tiras o tiles no pueden salirse del fichero.
        val offsets = if (tiled) tileOffsets else stripOffsets
        val counts = if (tiled) tileByteCounts else stripByteCounts
        for (i in offsets.indices) {
            val off = offsets[i]
            val cnt = counts[i]
            if (off < 0 || cnt < 0 || off > src.size || cnt > src.size - off) {
                throw NotDecodable("offset fuera del fichero")
            }
        }

        return Info(
            cropWidth = cropW,
            cropHeight = cropH,
            orientation = orientation,
            reader = r,
            little = r.little,
            imageWidth = width,
            imageHeight = height,
            bits = bits,
            linearRaw = linearRaw,
            activeTop = activeTop,
            activeLeft = activeLeft,
            activeWidth = activeWidth,
            activeHeight = activeHeight,
            cropX = cropX,
            cropY = cropY,
            compression = compression,
            stripOffsets = stripOffsets,
            stripByteCounts = stripByteCounts,
            rowsPerStrip = rowsPerStrip,
            tileOffsets = tileOffsets,
            tileByteCounts = tileByteCounts,
            tileWidth = tileWidth,
            tileLength = tileLength,
            tiled = tiled,
            linearization = linearization,
            blackLevel = blackLevel,
            blackRepeatR = blackRepeatR,
            blackRepeatC = blackRepeatC,
            blackDeltaH = blackDeltaH,
            blackDeltaV = blackDeltaV,
            whiteLevel = whiteLevel,
            cfaPattern = cfaPattern,
            asShotNeutral = asShotNeutral,
            colorMatrix1 = colorMatrix1,
            colorMatrix2 = colorMatrix2,
            calibrationIlluminant1 = illuminant1,
            calibrationIlluminant2 = illuminant2,
            cameraCalibration1 = cameraCal1,
            cameraCalibration2 = cameraCal2,
            analogBalance = analogBalance,
            forwardMatrix1 = forwardMatrix1,
            forwardMatrix2 = forwardMatrix2,
            baselineExposure = baselineExposure,
            gainMaps = gainMaps
        )
    }

    // ------------------------------------------------------------------- opcodes

    private fun parseGainMaps(r: Tiff.Reader, raw: Tiff.Ifd): List<GainMap> {
        val entry = raw.tags[TAG_OPCODE_LIST2] ?: return emptyList()
        val bytes = r.bytes(entry) ?: return emptyList()
        val b = BigEndian(bytes)
        val count = b.u32().toInt()
        val out = mutableListOf<GainMap>()
        for (i in 0 until count) {
            val id = b.u32().toInt()
            b.skip(8) // version y flags
            val size = b.u32().toInt()
            if (size < 0) break
            if (id == OPCODE_GAIN_MAP) {
                val p = BigEndian(b.slice(size))
                out += parseGainMap(p)
            } else {
                b.skip(size)
            }
        }
        return out
    }

    private fun parseGainMap(b: BigEndian): GainMap {
        val top = b.u32().toInt()
        val left = b.u32().toInt()
        val bottom = b.u32().toInt()
        val right = b.u32().toInt()
        val plane = b.u32().toInt()
        val planes = b.u32().toInt()
        val rowPitch = b.u32().toInt()
        val colPitch = b.u32().toInt()
        val mapPointsV = b.u32().toInt()
        val mapPointsH = b.u32().toInt()
        val spacingV = b.f64()
        val spacingH = b.f64()
        val originV = b.f64()
        val originH = b.f64()
        val mapPlanes = b.u32().toInt()
        val n = mapPointsV.toLong() * mapPointsH.toLong() * mapPlanes.toLong()
        if (n <= 0 || n > 10_000_000) throw NotDecodable("GainMap enorme")
        val gains = FloatArray(n.toInt())
        for (i in 0 until n.toInt()) gains[i] = b.f32()
        return GainMap(
            top, left, bottom, right, plane, planes, rowPitch, colPitch,
            mapPointsV, mapPointsH, spacingV, spacingH, originV, originH, mapPlanes, gains
        )
    }

    /** Lector big-endian para las listas de opcodes, que siempre van asi. */
    private class BigEndian(private val b: ByteArray) {
        private var p = 0

        fun u32(): Long {
            if (p + 4 > b.size) throw NotDecodable("opcode corto")
            val v = ((b[p].toLong() and 0xFF) shl 24) or ((b[p + 1].toLong() and 0xFF) shl 16) or
                ((b[p + 2].toLong() and 0xFF) shl 8) or (b[p + 3].toLong() and 0xFF)
            p += 4
            return v
        }

        fun f32(): Float {
            if (p + 4 > b.size) throw NotDecodable("opcode corto")
            val v = ((b[p].toInt() and 0xFF) shl 24) or ((b[p + 1].toInt() and 0xFF) shl 16) or
                ((b[p + 2].toInt() and 0xFF) shl 8) or (b[p + 3].toInt() and 0xFF)
            p += 4
            return Float.fromBits(v)
        }

        fun f64(): Double {
            if (p + 8 > b.size) throw NotDecodable("opcode corto")
            val v = ((b[p].toLong() and 0xFF) shl 56) or ((b[p + 1].toLong() and 0xFF) shl 48) or
                ((b[p + 2].toLong() and 0xFF) shl 40) or ((b[p + 3].toLong() and 0xFF) shl 32) or
                ((b[p + 4].toLong() and 0xFF) shl 24) or ((b[p + 5].toLong() and 0xFF) shl 16) or
                ((b[p + 6].toLong() and 0xFF) shl 8) or (b[p + 7].toLong() and 0xFF)
            p += 8
            return Double.fromBits(v)
        }

        fun skip(n: Int) {
            if (n < 0 || p + n > b.size) throw NotDecodable("opcode corto")
            p += n
        }

        fun slice(n: Int): ByteArray {
            if (n < 0 || p + n > b.size) throw NotDecodable("opcode corto")
            val out = b.copyOfRange(p, p + n)
            p += n
            return out
        }
    }

    // --------------------------------------------------------------------- rows

    private fun rowsStrips(src: Tiff.ByteSource, info: Info, sink: (Int, ShortArray) -> Unit) {
        val width = info.imageWidth
        val planes = if (info.linearRaw) 3 else 1
        val rowSamples = width * planes
        val activeSamples = info.activeWidth * planes
        val activeStart = info.activeLeft * planes
        val activeBottom = info.activeTop + info.activeHeight
        var activeRow = 0

        if (info.compression == 7) {
            for (i in info.stripOffsets.indices) {
                val stripRow0 = i * info.rowsPerStrip
                var line = 0
                LosslessJpeg.decode(src, info.stripOffsets[i], info.stripByteCounts[i]) { _, samples ->
                    val row = stripRow0 + line
                    line++
                    if (row >= info.activeTop && row < activeBottom) {
                        val out = ShortArray(activeSamples)
                        for (j in 0 until activeSamples) out[j] = samples[activeStart + j].toShort()
                        sink(activeRow++, out)
                    }
                }
            }
            return
        }

        val bits = info.bits
        val rowBytes = when {
            bits == 8 -> rowSamples
            bits == 16 -> rowSamples * 2
            else -> (rowSamples * bits + 7) / 8
        }
        val rowBuf = ByteArray(rowBytes)
        for (i in info.stripOffsets.indices) {
            val stripRow0 = i * info.rowsPerStrip
            val rowsInStrip = minOf(info.rowsPerStrip, info.imageHeight - stripRow0)
            val stripEnd = info.stripOffsets[i] + info.stripByteCounts[i]
            for (k in 0 until rowsInStrip) {
                val row = stripRow0 + k
                if (row < info.activeTop) continue
                if (row >= activeBottom) return
                val bytePos = info.stripOffsets[i] + k.toLong() * rowBytes
                if (bytePos + rowBytes > stripEnd) throw NotDecodable("tira corta")
                if (src.read(bytePos, rowBuf, rowBytes) < rowBytes) throw NotDecodable("tira corta")
                val full = decodeRow(rowBuf, bits, rowSamples, info.little)
                val samples = ShortArray(activeSamples)
                for (j in 0 until activeSamples) samples[j] = full[activeStart + j]
                sink(activeRow++, samples)
            }
        }
    }

    private fun rowsTiles(src: Tiff.ByteSource, info: Info, sink: (Int, ShortArray) -> Unit) {
        val width = info.imageWidth
        val planes = if (info.linearRaw) 3 else 1
        val rowSamples = width * planes
        val tileWidth = info.tileWidth
        val tileLength = info.tileLength
        val tilesAcross = (width + tileWidth - 1) / tileWidth
        val tilesDown = (info.imageHeight + tileLength - 1) / tileLength
        val band = ShortArray(tileLength * rowSamples)
        val activeSamples = info.activeWidth * planes
        val activeStart = info.activeLeft * planes
        val activeBottom = info.activeTop + info.activeHeight
        var activeRow = 0
        for (ty in 0 until tilesDown) {
            for (tx in 0 until tilesAcross) {
                val tileIndex = ty * tilesAcross + tx
                if (tileIndex >= info.tileOffsets.size) throw NotDecodable("faltan tiles")
                decodeTile(
                    src, info, info.tileOffsets[tileIndex], info.tileByteCounts[tileIndex],
                    band, tx * tileWidth, tileWidth, width, tileLength, planes
                )
            }
            val bandTop = ty * tileLength
            for (k in 0 until tileLength) {
                val row = bandTop + k
                if (row < info.activeTop) continue
                if (row >= activeBottom) return
                val samples = ShortArray(activeSamples)
                val base = k * rowSamples
                for (j in 0 until activeSamples) samples[j] = band[base + activeStart + j]
                sink(activeRow++, samples)
            }
        }
    }

    private fun decodeTile(
        src: Tiff.ByteSource,
        info: Info,
        offset: Long,
        byteCount: Long,
        band: ShortArray,
        x0: Int,
        tileWidth: Int,
        width: Int,
        tileLength: Int,
        planes: Int
    ) {
        val tileSamples = tileWidth * planes
        val rowSamples = width * planes
        val x0Samples = x0 * planes
        if (info.compression == 7) {
            LosslessJpeg.decode(src, offset, byteCount) { line, samples ->
                if (line >= tileLength) return@decode
                val base = line * rowSamples + x0Samples
                val n = minOf(samples.size, tileSamples, rowSamples - x0Samples)
                for (j in 0 until n) band[base + j] = samples[j].toShort()
            }
        } else {
            val bits = info.bits
            val rowBytes = when {
                bits == 8 -> tileSamples
                bits == 16 -> tileSamples * 2
                else -> (tileSamples * bits + 7) / 8
            }
            val rowBuf = ByteArray(rowBytes)
            for (k in 0 until tileLength) {
                val bytePos = offset + k.toLong() * rowBytes
                if (bytePos + rowBytes > offset + byteCount) throw NotDecodable("tile corto")
                if (src.read(bytePos, rowBuf, rowBytes) < rowBytes) throw NotDecodable("tile corto")
                val full = decodeRow(rowBuf, bits, tileSamples, info.little)
                val base = k * rowSamples + x0Samples
                val n = minOf(tileSamples, rowSamples - x0Samples)
                for (j in 0 until n) band[base + j] = full[j]
            }
        }
    }

    /** Desempaqueta una fila de [count] muestras de [bits] bits (8, 16 o 9..15 empaquetado). */
    private fun decodeRow(buf: ByteArray, bits: Int, count: Int, little: Boolean): ShortArray {
        val out = ShortArray(count)
        when (bits) {
            8 -> for (j in 0 until count) out[j] = (buf[j].toInt() and 0xFF).toShort()
            16 -> for (j in 0 until count) {
                val a = buf[2 * j].toInt() and 0xFF
                val b = buf[2 * j + 1].toInt() and 0xFF
                val v = if (little) a or (b shl 8) else (a shl 8) or b
                out[j] = v.toShort()
            }
            else -> {
                var bitPos = 0
                for (j in 0 until count) {
                    var v = 0
                    for (bit in 0 until bits) {
                        val byte = buf[bitPos shr 3].toInt() and 0xFF
                        v = (v shl 1) or ((byte shr (7 - (bitPos and 7))) and 1)
                        bitPos++
                    }
                    out[j] = v.toShort()
                }
            }
        }
        return out
    }

    // ---------------------------------------------------------------------- tags

    // Muy por encima de cualquier camara. Con ellos ningun tamano de buffer se sale de un Int.
    private const val MAX_SIDE = 1 shl 20
    private const val MAX_PIXELS = 1L shl 29
    private const val MAX_BAND_SAMPLES = 1L shl 30

    private const val TAG_NEW_SUBFILE_TYPE = 0x00FE
    private const val TAG_IMAGE_WIDTH = 0x0100
    private const val TAG_IMAGE_LENGTH = 0x0101
    private const val TAG_BITS_PER_SAMPLE = 0x0102
    private const val TAG_COMPRESSION = 0x0103
    private const val TAG_PHOTOMETRIC = 0x0106
    private const val TAG_STRIP_OFFSETS = 0x0111
    private const val TAG_ORIENTATION = 0x0112
    private const val TAG_SAMPLES_PER_PIXEL = 0x0115
    private const val TAG_ROWS_PER_STRIP = 0x0116
    private const val TAG_STRIP_BYTE_COUNTS = 0x0117
    private const val TAG_PLANAR_CONFIG = 0x011C
    private const val TAG_TILE_WIDTH = 0x0142
    private const val TAG_TILE_LENGTH = 0x0143
    private const val TAG_TILE_OFFSETS = 0x0144
    private const val TAG_TILE_BYTE_COUNTS = 0x0145
    private const val TAG_SAMPLE_FORMAT = 0x0153

    private const val TAG_CFA_PLANE_COLOR = 0xC616
    private const val TAG_CFA_LAYOUT = 0xC617
    private const val TAG_LINEARIZATION_TABLE = 0xC618
    private const val TAG_BLACK_LEVEL_REPEAT_DIM = 0xC619
    private const val TAG_BLACK_LEVEL = 0xC61A
    private const val TAG_BLACK_LEVEL_DELTA_H = 0xC61B
    private const val TAG_BLACK_LEVEL_DELTA_V = 0xC61C
    private const val TAG_WHITE_LEVEL = 0xC61D
    private const val TAG_DEFAULT_CROP_ORIGIN = 0xC61F
    private const val TAG_DEFAULT_CROP_SIZE = 0xC620
    private const val TAG_COLOR_MATRIX1 = 0xC621
    private const val TAG_COLOR_MATRIX2 = 0xC622
    private const val TAG_CAMERA_CALIBRATION1 = 0xC623
    private const val TAG_CAMERA_CALIBRATION2 = 0xC624
    private const val TAG_ANALOG_BALANCE = 0xC627
    private const val TAG_AS_SHOT_NEUTRAL = 0xC628
    private const val TAG_BASELINE_EXPOSURE = 0xC629
    private const val TAG_CAL_ILLUMINANT1 = 0xC65A
    private const val TAG_CAL_ILLUMINANT2 = 0xC65B
    private const val TAG_DNG_VERSION = 0xC612
    private const val TAG_ACTIVE_AREA = 0xC68D
    private const val TAG_FORWARD_MATRIX1 = 0xC714
    private const val TAG_FORWARD_MATRIX2 = 0xC715
    private const val TAG_OPCODE_LIST2 = 0xC741

    private const val TAG_CFA_REPEAT_DIM = 0x828D
    private const val TAG_CFA_PATTERN = 0x828E

    private const val PHOTO_CFA = 32803
    private const val PHOTO_LINEAR_RAW = 34892
    private const val OPCODE_GAIN_MAP = 9
}

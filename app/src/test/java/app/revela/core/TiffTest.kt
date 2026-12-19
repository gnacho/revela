package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Lectura de los directorios de un DNG para sacar su previa (#67). */
class TiffTest {

    private class Bytes(val data: ByteArray) : Tiff.ByteSource {
        override val size: Long get() = data.size.toLong()
        override fun read(offset: Long, into: ByteArray, len: Int): Int {
            if (offset < 0 || offset >= data.size) return 0
            val n = minOf(len.toLong(), data.size - offset).toInt()
            System.arraycopy(data, offset.toInt(), into, 0, n)
            return n
        }
    }

    /** Un TIFF de mentira, con los directorios que hagan falta. */
    private class Builder(val little: Boolean) {
        /** tag a (tipo, cuenta, valor) */
        class Ifd(val tags: List<Triple<Int, Int, Long>>, val subs: List<Int> = emptyList())

        private val out = java.io.ByteArrayOutputStream()

        fun u16(v: Int) {
            if (little) {
                out.write(v and 0xFF); out.write((v shr 8) and 0xFF)
            } else {
                out.write((v shr 8) and 0xFF); out.write(v and 0xFF)
            }
        }

        fun u32(v: Long) {
            if (little) {
                out.write((v and 0xFF).toInt()); out.write(((v shr 8) and 0xFF).toInt())
                out.write(((v shr 16) and 0xFF).toInt()); out.write(((v shr 24) and 0xFF).toInt())
            } else {
                out.write(((v shr 24) and 0xFF).toInt()); out.write(((v shr 16) and 0xFF).toInt())
                out.write(((v shr 8) and 0xFF).toInt()); out.write((v and 0xFF).toInt())
            }
        }

        fun size(): Int = out.size()

        fun bytes(b: ByteArray) = out.write(b)

        fun pad(to: Int) {
            while (out.size() < to) out.write(0)
        }

        fun ifd(tags: List<Triple<Int, Int, Long>>, next: Long = 0) {
            u16(tags.size)
            for ((tag, type, value) in tags) {
                u16(tag)
                u16(type)
                u32(1)
                when (type) {
                    TYPE_SHORT -> { u16(value.toInt()); u16(0) }
                    else -> u32(value)
                }
            }
            u32(next)
        }

        fun result(): ByteArray = out.toByteArray()
    }

    private companion object {
        const val TYPE_SHORT = 3
        const val TYPE_LONG = 4
    }

    /**
     * Un DNG con una previa pequena en el directorio principal y una grande en un hijo,
     * que es como lo escribe un movil.
     */
    private fun dng(little: Boolean, grande: ByteArray, pequena: ByteArray): ByteArray {
        val b = Builder(little)
        if (little) { b.bytes(byteArrayOf(0x49, 0x49)) } else { b.bytes(byteArrayOf(0x4D, 0x4D)) }
        b.u16(42)
        b.u32(8)
        // IFD0: previa pequena por JPEGInterchangeFormat, mas el puntero al hijo.
        val offPeq = 400L
        val offGra = 1000L
        b.ifd(
            listOf(
                Triple(0x0100, TYPE_SHORT, 160L),
                Triple(0x0101, TYPE_SHORT, 120L),
                Triple(0x0112, TYPE_SHORT, 6L),
                Triple(0x0201, TYPE_LONG, offPeq),
                Triple(0x0202, TYPE_LONG, pequena.size.toLong()),
                Triple(0x014A, TYPE_LONG, 300L)
            )
        )
        b.pad(300)
        // Hijo: la previa grande, como una sola tira comprimida en JPEG.
        b.ifd(
            listOf(
                Triple(0x00FE, TYPE_LONG, 1L),
                Triple(0x0100, TYPE_SHORT, 1600L),
                Triple(0x0101, TYPE_SHORT, 1200L),
                Triple(0x0103, TYPE_SHORT, 7L),
                Triple(0x0111, TYPE_LONG, offGra),
                Triple(0x0117, TYPE_LONG, grande.size.toLong())
            )
        )
        b.pad(400)
        b.bytes(pequena)
        b.pad(1000)
        b.bytes(grande)
        return b.result()
    }

    private fun jpeg(n: Int, marca: Byte): ByteArray =
        ByteArray(n) { if (it < 2) (if (it == 0) 0xFF.toByte() else 0xD8.toByte()) else marca }

    @Test
    fun `saca la previa mas grande de un dng`() {
        val grande = jpeg(900, 0x11)
        val pequena = jpeg(120, 0x22)
        val previas = Tiff.previews(Bytes(dng(little = true, grande, pequena)))
        assertEquals(2, previas.size, "deberian salir las dos previas")
        val mayor = previas.first()
        assertEquals(1600, mayor.width)
        assertEquals(1200, mayor.height)
        assertEquals(900, mayor.length)
    }

    @Test
    fun `lee igual en los dos ordenes de bytes`() {
        // Un TIFF puede venir del derecho o del reves, y lo dicen sus dos primeras letras.
        val grande = jpeg(900, 0x11)
        val pequena = jpeg(120, 0x22)
        val le = Tiff.previews(Bytes(dng(little = true, grande, pequena)))
        val be = Tiff.previews(Bytes(dng(little = false, grande, pequena)))
        assertEquals(le.map { it.width to it.length }, be.map { it.width to it.length })
    }

    @Test
    fun `lee la orientacion del directorio principal`() {
        val d = dng(little = true, jpeg(900, 0x11), jpeg(120, 0x22))
        assertEquals(6, Tiff.orientation(Bytes(d)), "un SHORT suelto va dentro de la entrada")
    }

    @Test
    fun `un jpeg normal no es un tiff`() {
        val falso = ByteArray(64) { 0xFF.toByte() }
        assertTrue(Tiff.previews(Bytes(falso)).isEmpty())
        assertEquals(0, Tiff.orientation(Bytes(falso)))
    }

    @Test
    fun `un fichero que empieza por II pero no es tiff no cuela`() {
        // La cabecera lleva un 42 detras del orden de bytes justo para esto.
        val falso = ByteArray(64)
        falso[0] = 0x49; falso[1] = 0x49; falso[2] = 99; falso[3] = 0
        assertTrue(Tiff.previews(Bytes(falso)).isEmpty())
    }

    @Test
    fun `un dng sin previa no devuelve nada`() {
        val b = Builder(little = true)
        b.bytes(byteArrayOf(0x49, 0x49))
        b.u16(42)
        b.u32(8)
        // Solo datos del sensor: sin comprimir y sin ninguna previa.
        b.ifd(
            listOf(
                Triple(0x0100, TYPE_SHORT, 4000L),
                Triple(0x0101, TYPE_SHORT, 3000L),
                Triple(0x0103, TYPE_SHORT, 1L),
                Triple(0x0111, TYPE_LONG, 200L),
                Triple(0x0117, TYPE_LONG, 100L)
            )
        )
        b.pad(400)
        assertTrue(Tiff.previews(Bytes(b.result())).isEmpty(), "no hay previa que sacar")
    }

    @Test
    fun `una previa que se sale del fichero se descarta`() {
        // Un fichero cortado a medias: el directorio promete mas de lo que hay.
        val entero = dng(little = true, jpeg(900, 0x11), jpeg(120, 0x22))
        val cortado = entero.copyOfRange(0, 1200)
        val previas = Tiff.previews(Bytes(cortado))
        assertTrue(
            previas.none { it.offset + it.length > cortado.size },
            "devolvio una previa que no cabe en el fichero"
        )
    }

    @Test
    fun `un directorio que apunta a si mismo no cuelga`() {
        val b = Builder(little = true)
        b.bytes(byteArrayOf(0x49, 0x49))
        b.u16(42)
        b.u32(8)
        b.ifd(listOf(Triple(0x0100, TYPE_SHORT, 10L)), next = 8)
        b.pad(200)
        // Si no hubiera tope, esto daria vueltas para siempre.
        assertTrue(Tiff.previews(Bytes(b.result())).isEmpty())
    }
}

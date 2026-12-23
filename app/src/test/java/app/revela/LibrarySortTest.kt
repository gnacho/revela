package app.revela

import app.revela.core.SessionEntry
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Ordenar la biblioteca por nombre cuando parte de las tarjetas se llaman por su fecha.
 *
 * Desde #221 una foto sin nombre legible ensena la fecha en la tarjeta, y A-Z ordenaba ese
 * TEXTO: "23/12/26 12:26" caia antes que "23/12/26 9:05" y "01/01/27" antes que
 * "21/12/26". Las fechas tienen que ir en orden de fecha.
 */
class LibrarySortTest {

    private val es = Locale.forLanguageTag("es-ES")
    private var tz: TimeZone? = null

    @BeforeTest fun fijaZona() { tz = TimeZone.getDefault(); TimeZone.setDefault(TimeZone.getTimeZone("UTC")) }
    @AfterTest fun restauraZona() { TimeZone.setDefault(tz) }

    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int): Long =
        Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear(); set(y, mo - 1, d, h, mi)
        }.timeInMillis

    private fun fecha(id: String, millis: Long) =
        SessionEntry(id = id, uri = "content://x/$id", displayName = "", thumbPath = "", lastOpenedAt = millis, labelDateAt = millis)

    private fun nombre(id: String, name: String) =
        SessionEntry(id = id, uri = "content://x/$id", displayName = name, thumbPath = "", lastOpenedAt = 0)

    private val manana = fecha("manana", at(2026, 12, 23, 9, 5))
    private val tarde = fecha("tarde", at(2026, 12, 23, 12, 26))
    private val diciembre = fecha("dic", at(2026, 12, 21, 21, 7))
    private val enero = fecha("ene", at(2027, 1, 1, 10, 0))
    private val playa = nombre("playa", "playa.jpg")
    private val abuela = nombre("abuela", "Abuela.jpg")

    private val todas = listOf(playa, tarde, enero, abuela, manana, diciembre)

    @Test
    fun datesSortByDateNotByTheirText() {
        val az = sortedEntries(todas, "name_az", es).map { it.id }
        assertEquals(listOf("dic", "manana", "tarde", "ene", "abuela", "playa"), az)
    }

    @Test
    fun zToAIsTheExactReverse() {
        val az = sortedEntries(todas, "name_az", es)
        assertEquals(az.reversed(), sortedEntries(todas, "name_za", es))
    }

    /** Los nombres siguen como estaban: alfabetico sin distinguir mayusculas. */
    @Test
    fun namedEntriesKeepAlphabeticalOrder() {
        val c = nombre("c", "casa.jpg")
        assertEquals(listOf("abuela", "c", "playa"), sortedEntries(listOf(playa, c, abuela), "name_az", es).map { it.id })
    }
}

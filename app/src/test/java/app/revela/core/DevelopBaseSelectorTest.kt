package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals

/** La regla de que base usa la foto (#429): tres salidas, fijadas con un test de JVM. */
class DevelopBaseSelectorTest {

    @Test
    fun `con capa Develop manda el revelado con esa capa`() {
        assertEquals(DevelopBaseChoice.DEVELOPED, DevelopBaseSelector.choose(true, false))
        assertEquals(DevelopBaseChoice.DEVELOPED, DevelopBaseSelector.choose(true, true))
    }

    @Test
    fun `raw sin previa y sin capa Develop usa el revelado neutro`() {
        assertEquals(DevelopBaseChoice.NEUTRAL, DevelopBaseSelector.choose(false, true))
    }

    @Test
    fun `sin capa Develop y sin raw sin previa manda la base de siempre`() {
        assertEquals(DevelopBaseChoice.TODAY, DevelopBaseSelector.choose(false, false))
    }

    @Test
    fun `con Revelar abierto sin tocar nada ya se ve el revelado`() {
        val committed = Edit.Develop(exposure = 0.5f)
        val working = Edit.Develop(exposure = 1f)
        assertEquals(Edit.Develop(), DevelopBaseSelector.visibleDevelop(null, null, toolOpen = true))
        assertEquals(committed, DevelopBaseSelector.visibleDevelop(null, committed, toolOpen = true))
        assertEquals(working, DevelopBaseSelector.visibleDevelop(working, committed, toolOpen = true))
        assertEquals(committed, DevelopBaseSelector.visibleDevelop(null, committed, toolOpen = false))
        assertEquals(null, DevelopBaseSelector.visibleDevelop(null, null, toolOpen = false))
    }
}

package app.revela.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ThemeModeTest {

    @Test
    fun `forzar oscuro manda sobre el sistema`() {
        assertTrue(ThemeMode.isDark(ThemeMode.DARK, systemDark = false))
        assertTrue(ThemeMode.isDark(ThemeMode.DARK, systemDark = true))
    }

    @Test
    fun `forzar claro manda sobre el sistema`() {
        assertFalse(ThemeMode.isDark(ThemeMode.LIGHT, systemDark = true))
        assertFalse(ThemeMode.isDark(ThemeMode.LIGHT, systemDark = false))
    }

    @Test
    fun `seguir al sistema`() {
        assertTrue(ThemeMode.isDark(ThemeMode.SYSTEM, systemDark = true))
        assertFalse(ThemeMode.isDark(ThemeMode.SYSTEM, systemDark = false))
    }

    @Test
    fun `un valor desconocido sigue al sistema`() {
        assertTrue(ThemeMode.isDark(null, systemDark = true))
        assertTrue(ThemeMode.isDark("azul", systemDark = true))
        assertFalse(ThemeMode.isDark("", systemDark = false))
    }

    @Test
    fun `el ajuste por defecto sigue al sistema`() {
        assertEquals(ThemeMode.SYSTEM, AppSettings().theme)
    }
}

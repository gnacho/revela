package app.revela.core

/** Resolucion de la preferencia de tema (system | light | dark) a claro u oscuro. */
object ThemeMode {
    const val SYSTEM = "system"
    const val LIGHT = "light"
    const val DARK = "dark"

    /** Un valor desconocido se trata como "system": es el comportamiento menos sorprendente. */
    fun isDark(pref: String?, systemDark: Boolean): Boolean = when (pref) {
        DARK -> true
        LIGHT -> false
        else -> systemDark
    }
}

package app.revela.core

/**
 * Alto del cajon de Herramientas (la rejilla de la pestana TOOLS) en la pila de siempre, y
 * si la foto tiene que encogerse para dejarle sitio (#494).
 *
 * Antes el cajon solo podia usar lo que quedaba debajo de la foto subida hasta el tope, y
 * la foto nunca encogia. En un telefono vale: la foto va limitada por el ancho y queda
 * baja, asi que la rejilla entra entera. En un plegable abierto (casi cuadrado, en
 * vertical) la foto limitada por el ancho es muy alta, el hueco de debajo se quedaba en
 * tres filas y media y el resto de la rejilla iba escondido tras un scroll.
 *
 * Ahora el cajon se queda con su alto natural mientras a la foto le quede al menos
 * [MIN_PHOTO_SCALE] de su alto, y la foto se encoge a la banda libre con el mismo encaje
 * que ya usan los paneles de herramienta (#46).
 *
 * Todo en px y sin Compose, para poder probarlo en la JVM.
 */
object ToolsDrawerFit {

    /** Alto minimo del cajon, el que ya tenia: por debajo no se ve ni una fila entera. */
    const val MIN_PANEL_PX = 160f

    /**
     * Lo menos que se deja la foto al encogerse por el cajon. Mas abajo la rejilla se
     * queda con su scroll interno: una vista previa diminuta no compensa una fila mas.
     */
    const val MIN_PHOTO_SCALE = 0.5f

    /**
     * Alto maximo del cajon en una zona de [zoneH] con una foto de [photoH] dibujada y una
     * separacion de [margin] entre las dos. [naturalH] es lo que mide la rejilla entera sin
     * scroll, o NaN si todavia no se ha medido.
     */
    fun panelMaxH(zoneH: Float, photoH: Float, naturalH: Float, margin: Float): Float {
        val underFullPhoto = (zoneH - photoH - margin).coerceAtLeast(MIN_PANEL_PX)
        if (naturalH.isNaN() || naturalH <= underFullPhoto) return underFullPhoto
        val underSmallestPhoto = zoneH - photoH * MIN_PHOTO_SCALE - margin
        return minOf(naturalH, underSmallestPhoto).coerceAtLeast(underFullPhoto)
    }

    /**
     * Si la foto de [photoH] no cabe entera, ni subida hasta el tope, encima de un cajon de
     * [panelH] en una zona de [zoneH]. Solo entonces se encoge; si cabe, se queda con la
     * traslacion de siempre y no cambia de tamano.
     */
    fun photoNeedsFit(zoneH: Float, photoH: Float, panelH: Float, margin: Float): Boolean {
        if (zoneH.isNaN() || photoH.isNaN() || panelH.isNaN()) return false
        return photoH > zoneH - panelH - margin + 0.5f
    }
}

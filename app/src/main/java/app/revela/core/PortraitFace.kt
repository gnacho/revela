package app.revela.core

/**
 * Mete en el edit la cara que encontro el detector (#66).
 *
 * Si no hay cara, se queda la de fabrica: el centro del encuadre, con `faceFound` en
 * falso para que el panel pueda decirlo en vez de disimularlo.
 *
 * Vivia en `EditorTools.kt`, que es capa de interfaz, y desde #172 la necesita tambien
 * [LookExpansion], que es nucleo: un look con capa de Retrato tiene que alisar la cara que
 * hay en la foto y no el ovalo de en medio.
 */
fun Edit.Portrait.withFace(face: PortraitMath.Face?): Edit.Portrait {
    if (face == null || !face.found) return this
    return copy(
        faceX = face.x,
        faceY = face.y,
        faceRadius = face.radius,
        eyeDistance = face.eyeDistance,
        faceFound = true
    )
}

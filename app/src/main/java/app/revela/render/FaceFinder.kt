package app.revela.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.PointF
import android.media.FaceDetector
import app.revela.core.PortraitMath
import kotlin.math.max
import kotlin.math.min

/**
 * Encuentra la cara para Retrato (#66).
 *
 * Usa `android.media.FaceDetector`, que es parte de AOSP: funciona sin conexion y sin
 * Servicios de Google Play, que es la condicion de la app. ML Kit queda fuera por eso
 * mismo, no por capacidad.
 *
 * El detector tiene dos exigencias que no estan en su documentacion de forma visible y
 * que lo dejan devolviendo cero caras si se incumplen: el mapa de bits tiene que ser
 * RGB_565 y el ancho tiene que ser PAR. De ahi que aqui se copie siempre a un mapa nuevo
 * en vez de pasar el de la vista previa tal cual.
 */
object FaceFinder {

    /** Lado maximo al que se reduce antes de buscar. */
    private const val MAX_SIDE = 640

    /** Por debajo de esto el detector esta adivinando. */
    private const val MIN_CONFIDENCE = 0.3f

    /**
     * Cuanto mas alta es media cara que la separacion de los ojos.
     *
     * El detector solo da el punto medio entre los ojos y su separacion. Una cara mide
     * alrededor de dos separaciones de ancho y algo mas de alto, asi que el radio, que
     * aqui es medio alto, sale en torno a una separacion y media. Con 0.9 el circulo se
     * quedaba en la frente.
     */
    private const val FACE_OVER_EYES = 1.5f

    /**
     * Devuelve donde cae la cara mas grande, en fracciones del lado, o el apano del
     * centro del encuadre con `found = false` si no hay ninguna.
     *
     * No se inventa un resultado: quien llama puede decirlo en la interfaz, que es lo
     * que pide la issue, en vez de dejar al usuario tocando deslizadores que actuan
     * sobre un sitio equivocado.
     *
     * Elegir la mas grande de la foto entera solo vale cuando se ve la foto entera: con un
     * recorte hay que mirar cual cae dentro del encuadre, y eso lo decide
     * [app.revela.core.FaceChoice] sobre la lista que da [findAll] (#300).
     */
    fun find(src: Bitmap): PortraitMath.Face =
        findAll(src).maxByOrNull { it.eyeDistance } ?: PortraitMath.Face()

    /**
     * TODAS las caras que el detector da por buenas, en fracciones de la foto, sin ordenar.
     *
     * La busqueda cuesta decenas de milisegundos y se hace una vez por foto, mientras que
     * la eleccion depende del encuadre y cambia con cada recorte: por eso lo que se guarda
     * es la lista entera y no la ganadora (#300).
     */
    fun findAll(src: Bitmap): List<PortraitMath.Face> {
        val scale = min(1f, MAX_SIDE.toFloat() / max(src.width, src.height))
        // El ancho a par, que es lo que exige el detector.
        val w = (src.width * scale).toInt().coerceAtLeast(2) and 1.inv()
        val h = (src.height * scale).toInt().coerceAtLeast(2)
        val work = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565)
        Canvas(work).drawBitmap(src, android.graphics.Rect(0, 0, src.width, src.height),
            android.graphics.Rect(0, 0, w, h), null)
        val faces = arrayOfNulls<FaceDetector.Face>(MAX_FACES)
        val found = try {
            FaceDetector(w, h, MAX_FACES).findFaces(work, faces)
        } catch (e: IllegalArgumentException) {
            // El detector es codigo nativo antiguo: si algo no le cuadra, lanza en vez de
            // devolver cero. Un retrato sin foco es mejor que un editor que se cierra.
            android.util.Log.w("FaceFinder", "el detector no acepto el mapa de bits", e)
            0
        } finally {
            work.recycle()
        }
        // El radio en fracciones del lado CORTO, que es como lo espera PortraitMath: asi
        // una cara ocupa lo mismo en vertical que en horizontal.
        val shortSide = min(w, h).toFloat()
        val mid = PointF()
        return (0 until found)
            .mapNotNull { faces[it] }
            .filter { it.confidence() >= MIN_CONFIDENCE }
            .map { cara ->
                cara.getMidPoint(mid)
                val eyes = cara.eyesDistance()
                // El punto medio de los ojos NO es el centro de la cara: el centro cae por
                // debajo, a un tercio del alto. Sin bajarlo, el alisado se iba a la frente.
                val radiusPx = eyes * FACE_OVER_EYES
                PortraitMath.Face(
                    x = (mid.x / w).coerceIn(0f, 1f),
                    y = ((mid.y + radiusPx * PortraitMath.EYE_HEIGHT) / h).coerceIn(0f, 1f),
                    radius = (radiusPx / shortSide).coerceIn(0.05f, 0.9f),
                    eyeDistance = (eyes / w).coerceIn(0f, 1f),
                    found = true
                )
            }
    }

    private const val MAX_FACES = 4
}

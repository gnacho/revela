package app.revela.core

import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Los tres retoques de la cara de Head pose (#264).
 *
 * Las cuentas son campos de desplazamiento, asi que lo que se puede comprobar de verdad no
 * son cifras sueltas sino sus propiedades: donde valen cero, hacia donde empujan, que el
 * empuje se apaga antes de salirse de la cara y que el mapa resultante no se pliega sobre
 * si mismo, que es lo que convierte un retoque en un churro.
 */
class HeadPoseFeaturesTest {

    // Una cara de las de verdad: ojos a 0,16 del ancho, que es lo que mide un retrato
    // normal. Todo en "anchos", el convenio del pase.
    private val eyeDist = 0.16f
    private val leX = 0.42f
    private val leY = 0.40f
    private val reX = 0.58f
    private val reY = 0.40f
    private val moX = 0.50f
    private val moY = 0.57f

    // Ejes de la cabeza derecha: los ojos en horizontal, la barbilla hacia abajo.
    private val ojoX = 1f
    private val ojoY = 0f
    private val abajoX = 0f
    private val abajoY = 1f

    // --- tamano de la pupila -------------------------------------------------------

    @Test
    fun `con el mando a cero el ojo no se toca`() {
        val d = HeadPoseFeatures.pupil(leX + 0.02f, leY, leX, leY, eyeDist, 0f)
        assertEquals(HeadPoseFeatures.Disp.ZERO, d)
    }

    @Test
    fun `agrandar el ojo aparta el contenido de su centro`() {
        // A la derecha del ojo empuja a la derecha, a la izquierda a la izquierda: eso es
        // un escalado y no un desplazamiento.
        val der = HeadPoseFeatures.pupil(leX + 0.02f, leY, leX, leY, eyeDist, 1f)
        val izq = HeadPoseFeatures.pupil(leX - 0.02f, leY, leX, leY, eyeDist, 1f)
        assertTrue(der.dx > 0f, "a la derecha del ojo empuja hacia dentro: $der")
        assertTrue(izq.dx < 0f, "a la izquierda del ojo empuja hacia dentro: $izq")
        assertEquals(der.dx, -izq.dx, 1e-6f, "el escalado no es simetrico")
    }

    @Test
    fun `encoger el ojo acerca el contenido a su centro`() {
        val d = HeadPoseFeatures.pupil(leX + 0.02f, leY, leX, leY, eyeDist, -1f)
        assertTrue(d.dx < 0f, "con el mando en negativo tendria que encoger: $d")
    }

    @Test
    fun `el centro del ojo se queda donde esta`() {
        // Si el centro se moviera, el ojo no se escalaria: se desplazaria entero.
        val d = HeadPoseFeatures.pupil(leX, leY, leX, leY, eyeDist, 1f)
        assertEquals(0f, hypot(d.dx, d.dy), 1e-6f)
    }

    @Test
    fun `fuera del circulo del ojo no se mueve nada`() {
        val fuera = HeadPoseFeatures.PUPIL_RADIUS * eyeDist + 1e-4f
        val d = HeadPoseFeatures.pupil(leX + fuera, leY, leX, leY, eyeDist, 1f)
        assertEquals(HeadPoseFeatures.Disp.ZERO, d)
    }

    @Test
    fun `el empuje del ojo se apaga antes del borde`() {
        // Un escalon en el borde del circulo se ve como un anillo recortado alrededor del
        // ojo. Justo por dentro el empuje ya tiene que ser casi nada.
        val r = HeadPoseFeatures.PUPIL_RADIUS * eyeDist
        val dentro = HeadPoseFeatures.pupil(leX + r * 0.98f, leY, leX, leY, eyeDist, 1f)
        val medio = HeadPoseFeatures.pupil(leX + r * 0.5f, leY, leX, leY, eyeDist, 1f)
        assertTrue(
            hypot(dentro.dx, dentro.dy) < hypot(medio.dx, medio.dy) * 0.2f,
            "en el borde empuja $dentro y a media altura $medio"
        )
    }

    @Test
    fun `el centro del ojo se escala parejo`() {
        // Un ojo mas grande es un ojo ESCALADO: el iris tiene que crecer entero y por
        // igual. Si el escalado cayera ya desde el centro, el centro se estiraria mas que
        // su borde y lo que saldria es un abombamiento de lupa, no un ojo mayor. Por eso el
        // perfil es `1 - t²`, que sale plano del centro, y no `1 - t`, que baja desde el
        // primer pixel.
        val r = HeadPoseFeatures.PUPIL_RADIUS * eyeDist
        fun escala(t: Float): Float {
            val dist = r * t
            return HeadPoseFeatures.pupil(leX + dist, leY, leX, leY, eyeDist, 1f).dx / dist
        }
        val centro = escala(0.02f)
        assertTrue(
            escala(1f / 3f) > centro * 0.85f,
            "en un tercio del radio el escalado ya ha caido a ${escala(1f / 3f) / centro} del central"
        )
    }

    @Test
    fun `el ojo no se pliega sobre si mismo`() {
        // Lo que de verdad hay que garantizar: el mapa radial del que se muestrea tiene que
        // ser creciente. Si en algun tramo decrece, dos anillos distintos del original caen
        // en el mismo sitio y el ojo sale con un pliegue.
        for (amount in listOf(1f, -1f, 0.5f, -0.5f)) {
            val r = HeadPoseFeatures.PUPIL_RADIUS * eyeDist
            var previo = -1f
            for (k in 0..200) {
                val dist = r * k / 200f
                val d = HeadPoseFeatures.pupil(leX + dist, leY, leX, leY, eyeDist, amount)
                val muestra = dist - d.dx
                assertTrue(
                    muestra > previo,
                    "con el mando a $amount el mapa retrocede en $dist: $muestra tras $previo"
                )
                previo = muestra
            }
        }
    }

    @Test
    fun `el ojo se escala con la cara, no con el lienzo`() {
        // La misma fraccion del ojo tiene que moverse la misma fraccion del ojo, mida la
        // cara lo que mida: si no, el mando haria una cosa en un primer plano y otra en una
        // cara pequena dentro de un grupo.
        val grande = HeadPoseFeatures.pupil(
            leX + HeadPoseFeatures.PUPIL_RADIUS * 0.3f * 0.3f, leY, leX, leY, 0.3f, 1f
        )
        val pequena = HeadPoseFeatures.pupil(
            leX + HeadPoseFeatures.PUPIL_RADIUS * 0.05f * 0.3f, leY, leX, leY, 0.05f, 1f
        )
        assertEquals(
            grande.dx / 0.3f, pequena.dx / 0.05f, 1e-6f,
            "el empuje relativo cambia con el tamano de la cara"
        )
    }

    // --- sonrisa ---------------------------------------------------------------------

    @Test
    fun `con el mando a cero la boca no se toca`() {
        val d = HeadPoseFeatures.smile(
            moX + 0.04f, moY, moX, moY, ojoX, ojoY, abajoX, abajoY, eyeDist, 0f
        )
        assertEquals(HeadPoseFeatures.Disp.ZERO, d)
    }

    @Test
    fun `sonreir sube las comisuras`() {
        // En el lienzo, hacia la frente es y decreciente.
        val izq = HeadPoseFeatures.smile(
            moX - 0.05f, moY, moX, moY, ojoX, ojoY, abajoX, abajoY, eyeDist, 1f
        )
        val der = HeadPoseFeatures.smile(
            moX + 0.05f, moY, moX, moY, ojoX, ojoY, abajoX, abajoY, eyeDist, 1f
        )
        assertTrue(izq.dy < 0f, "la comisura izquierda no sube: $izq")
        assertTrue(der.dy < 0f, "la comisura derecha no sube: $der")
        assertEquals(izq.dy, der.dy, 1e-6f, "una comisura sube mas que la otra")
    }

    @Test
    fun `el centro de la boca no sube`() {
        // Subir la boca entera a plomo no es sonreir, es moverla de sitio.
        val d = HeadPoseFeatures.smile(
            moX, moY, moX, moY, ojoX, ojoY, abajoX, abajoY, eyeDist, 1f
        )
        assertEquals(0f, hypot(d.dx, d.dy), 1e-6f)
    }

    @Test
    fun `la comisura sube mas que el punto de al lado del centro`() {
        val cerca = HeadPoseFeatures.smile(
            moX + 0.01f, moY, moX, moY, ojoX, ojoY, abajoX, abajoY, eyeDist, 1f
        )
        val lejos = HeadPoseFeatures.smile(
            moX + 0.06f, moY, moX, moY, ojoX, ojoY, abajoX, abajoY, eyeDist, 1f
        )
        assertTrue(-lejos.dy > -cerca.dy, "junto al centro sube $cerca y en la comisura $lejos")
    }

    @Test
    fun `poner cara larga baja las comisuras`() {
        val d = HeadPoseFeatures.smile(
            moX + 0.05f, moY, moX, moY, ojoX, ojoY, abajoX, abajoY, eyeDist, -1f
        )
        assertTrue(d.dy > 0f, "con el mando en negativo tendria que bajar: $d")
    }

    @Test
    fun `fuera del circulo de la boca no se mueve nada`() {
        val fuera = HeadPoseFeatures.SMILE_RADIUS * eyeDist + 1e-4f
        val d = HeadPoseFeatures.smile(
            moX + fuera, moY, moX, moY, ojoX, ojoY, abajoX, abajoY, eyeDist, 1f
        )
        assertEquals(HeadPoseFeatures.Disp.ZERO, d)
    }

    @Test
    fun `con la cabeza tumbada la sonrisa sube hacia la frente, no hacia arriba del lienzo`() {
        // Cabeza girada un cuarto: los ojos en vertical y la frente hacia la izquierda del
        // lienzo. La comisura tiene que irse hacia la frente, o sea en x negativa.
        val d = HeadPoseFeatures.smile(
            moX, moY + 0.05f, moX, moY,
            ojoX = 0f, ojoY = 1f, abajoX = 1f, abajoY = 0f,
            eyeDist = eyeDist, amount = 1f
        )
        assertTrue(d.dx < 0f, "con la cabeza tumbada la sonrisa no sigue a la cara: $d")
        assertEquals(0f, d.dy, 1e-6f, "y no deberia tener nada de vertical")
    }

    // --- distancia focal ---------------------------------------------------------------

    @Test
    fun `con el mando a cero la cara no se toca`() {
        val nx = moX
        val ny = moY - 0.03f
        val d = HeadPoseFeatures.focal(nx + 0.1f, ny, nx, ny, eyeDist, 0f)
        assertEquals(HeadPoseFeatures.Disp.ZERO, d)
    }

    @Test
    fun `acercarse estira la cara desde la nariz`() {
        val nx = 0.50f
        val ny = 0.48f
        val d = HeadPoseFeatures.focal(nx + 0.2f, ny, nx, ny, eyeDist, 1f)
        assertTrue(d.dx > 0f, "con el mando en positivo tendria que estirar hacia fuera: $d")
        val lejos = HeadPoseFeatures.focal(nx - 0.2f, ny, nx, ny, eyeDist, 1f)
        assertTrue(lejos.dx < 0f, "y al otro lado hacia el otro lado: $lejos")
    }

    @Test
    fun `alejarse la comprime`() {
        val nx = 0.50f
        val ny = 0.48f
        val d = HeadPoseFeatures.focal(nx + 0.2f, ny, nx, ny, eyeDist, -1f)
        assertTrue(d.dx < 0f, "con el mando en negativo tendria que comprimir: $d")
    }

    @Test
    fun `el eje de la camara no se mueve`() {
        val nx = 0.50f
        val ny = 0.48f
        val d = HeadPoseFeatures.focal(nx, ny, nx, ny, eyeDist, 1f)
        assertEquals(0f, hypot(d.dx, d.dy), 1e-6f)
    }

    @Test
    fun `el efecto de la focal muere en el borde de la cara`() {
        // Si no muriera, se veria un corte circular contra el resto de la foto.
        val nx = 0.50f
        val ny = 0.48f
        val r = HeadPoseFeatures.FOCAL_RADIUS * eyeDist
        // Lo que hay que medir es el ESCALON al cruzar el borde: lo de justo dentro contra
        // lo mas fuerte del campo, que cae en dos tercios del radio.
        val borde = HeadPoseFeatures.focal(nx + r * 0.999f, ny, nx, ny, eyeDist, 1f)
        val tope = HeadPoseFeatures.focal(nx + r * 2f / 3f, ny, nx, ny, eyeDist, 1f)
        assertTrue(
            hypot(borde.dx, borde.dy) < hypot(tope.dx, tope.dy) * 0.02f,
            "al cruzar el borde hay un salto: $borde contra un maximo de $tope"
        )
        val fuera = HeadPoseFeatures.focal(nx + r + 1e-4f, ny, nx, ny, eyeDist, 1f)
        assertEquals(HeadPoseFeatures.Disp.ZERO, fuera)
    }

    @Test
    fun `la cara no se pliega con la focal`() {
        val nx = 0.50f
        val ny = 0.48f
        for (amount in listOf(1f, -1f, 0.5f, -0.5f)) {
            val r = HeadPoseFeatures.FOCAL_RADIUS * eyeDist
            var previo = -1f
            for (k in 0..300) {
                val dist = r * k / 300f
                val d = HeadPoseFeatures.focal(nx + dist, ny, nx, ny, eyeDist, amount)
                val muestra = dist - d.dx
                assertTrue(
                    muestra > previo,
                    "con el mando a $amount el mapa retrocede en $dist: $muestra tras $previo"
                )
                previo = muestra
            }
        }
    }

    // --- la malla ----------------------------------------------------------------------

    @Test
    fun `con solo el giro la malla es la de siempre`() {
        // Las sesiones guardadas no se pueden mover: con el giro solo, la malla tiene que
        // salir exactamente con las 24 divisiones con las que se midieron.
        val soloGiro = Edit.HeadPose(yawDeg = 30f)
        val r = HeadPoseFeatures.smallestRadius(soloGiro, eyeDist)
        assertEquals(HeadPoseFeatures.FOCAL_RADIUS * eyeDist, r, 1e-6f)
        assertEquals(HeadPoseFeatures.MESH_MIN, HeadPoseFeatures.meshResolution(r, 1f))
    }

    @Test
    fun `el ojo pide una malla mas fina que la cara`() {
        val conOjo = Edit.HeadPose(yawDeg = 0f, pupilSize = 1f)
        val rOjo = HeadPoseFeatures.smallestRadius(conOjo, eyeDist)
        assertEquals(HeadPoseFeatures.PUPIL_RADIUS * eyeDist, rOjo, 1e-6f)
        assertTrue(
            HeadPoseFeatures.meshResolution(rOjo, 1f) > HeadPoseFeatures.MESH_MIN,
            "con el ojo tocado la malla se queda en la de siempre y el efecto se diluye"
        )
    }

    @Test
    fun `la boca pide una malla intermedia`() {
        val conBoca = Edit.HeadPose(smile = 1f)
        assertEquals(
            HeadPoseFeatures.SMILE_RADIUS * eyeDist,
            HeadPoseFeatures.smallestRadius(conBoca, eyeDist),
            1e-6f
        )
    }

    @Test
    fun `un efecto apagado no sube la malla`() {
        // Pagar una malla de 150 puntos por lado por un mando que esta a cero seria tirar
        // el tiempo de cada fotograma de la vista previa.
        val apagado = Edit.HeadPose(yawDeg = 10f, pupilSize = 0f, smile = 0f)
        assertEquals(
            HeadPoseFeatures.FOCAL_RADIUS * eyeDist,
            HeadPoseFeatures.smallestRadius(apagado, eyeDist),
            1e-6f
        )
    }

    @Test
    fun `una cara pequena pide mas malla que una grande`() {
        val fino = Edit.HeadPose(pupilSize = 1f)
        val grande = HeadPoseFeatures.meshResolution(
            HeadPoseFeatures.smallestRadius(fino, 0.30f), 1f
        )
        val pequena = HeadPoseFeatures.meshResolution(
            HeadPoseFeatures.smallestRadius(fino, 0.05f), 1f
        )
        assertTrue(pequena > grande, "cara pequena $pequena, cara grande $grande")
    }

    @Test
    fun `la malla tiene tope`() {
        // Una cara de cuatro pixeles no puede costar una malla de un millon de nodos.
        assertEquals(HeadPoseFeatures.MESH_MAX, HeadPoseFeatures.meshResolution(1e-6f, 1f))
        assertEquals(HeadPoseFeatures.MESH_MAX, HeadPoseFeatures.meshResolution(0f, 1f))
        assertEquals(HeadPoseFeatures.MESH_MAX, HeadPoseFeatures.meshResolution(Float.NaN, 1f))
    }

    @Test
    fun `en una foto vertical hace falta mas malla`() {
        // La malla parte los dos ejes en el mismo numero de trozos, asi que en una foto
        // vertical la celda es mas alta que ancha y es su lado mayor el que tiene que caber
        // dentro del efecto. Un radio holgado, lejos del tope, para que la comparacion sea
        // de la cuenta y no de los dos valores chocando contra el techo.
        val r = 0.2f
        val cuadrada = HeadPoseFeatures.meshResolution(r, 1f)
        val vertical = HeadPoseFeatures.meshResolution(r, 2.4f)
        assertTrue(
            vertical > cuadrada * 2f,
            "en vertical la celda es 2,4 veces mas alta y la malla casi no sube: " +
                "cuadrada $cuadrada, vertical $vertical"
        )
    }

    @Test
    fun `la distorsion de la focal crece con el cuadrado de la distancia al eje`() {
        // Es lo que hace una lente de verdad: la deformacion va con r², no con r. Con un
        // perfil lineal el centro de la cara ya saldria estirado y lo que se veria no seria
        // un cambio de distancia de camara, solo un zoom raro.
        val nx = 0.50f
        val ny = 0.48f
        val r = HeadPoseFeatures.FOCAL_RADIUS * eyeDist
        fun escala(t: Float): Float {
            val dist = r * t
            return HeadPoseFeatures.focal(nx + dist, ny, nx, ny, eyeDist, 1f).dx / dist
        }
        val razon = escala(0.2f) / escala(0.1f)
        assertTrue(razon > 3f, "al doblar la distancia la distorsion solo se multiplica por $razon")
    }

    @Test
    fun `una foto apaisada no pide mas malla que una cuadrada`() {
        // Con el lienzo mas ancho que alto la celda es mas ancha que alta, y su lado mayor
        // sigue siendo el ancho: la cuenta es la misma, no menos malla.
        val r = HeadPoseFeatures.PUPIL_RADIUS * 0.16f
        assertEquals(
            HeadPoseFeatures.meshResolution(r, 1f),
            HeadPoseFeatures.meshResolution(r, 0.5f)
        )
    }

    @Test
    fun `la malla deja varias celdas dentro del efecto`() {
        // La razon de ser de todo esto: que el efecto no quepa entre dos nodos.
        val r = HeadPoseFeatures.PUPIL_RADIUS * 0.16f
        val g = HeadPoseFeatures.meshResolution(r, 1f)
        val celda = 1f / g
        assertTrue(
            r / celda >= HeadPoseFeatures.CELLS_PER_RADIUS - 1e-3f,
            "solo caben ${r / celda} celdas dentro del radio del ojo"
        )
    }

    // --- suma ------------------------------------------------------------------------

    @Test
    fun `los desplazamientos se suman`() {
        val a = HeadPoseFeatures.Disp(1f, 2f)
        val b = HeadPoseFeatures.Disp(10f, 20f)
        assertEquals(HeadPoseFeatures.Disp(11f, 22f), a + b)
        assertEquals(a, a + HeadPoseFeatures.Disp.ZERO)
    }
}

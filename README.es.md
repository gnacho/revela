# revela

<p align="center">
  <a href="README.md">English</a> |
  <a href="README.es.md">Español</a>
</p>

<p align="center">
  <a href="https://github.com/gnacho/revela/releases"><img alt="Release" src="https://img.shields.io/github/v/release/gnacho/revela"></a>
  <a href="https://github.com/gnacho/revela/actions/workflows/ci.yml"><img alt="CI" src="https://img.shields.io/github/actions/workflow/status/gnacho/revela/ci.yml?branch=main"></a>
  <a href="LICENSE"><img alt="License" src="https://img.shields.io/github/license/gnacho/revela"></a>
</p>

<p align="center"><a href="https://revela.cloudless.club/?lang=es">Web: revela.cloudless.club</a></p>

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/hero-es-dark.png">
    <source media="(prefers-color-scheme: light)" srcset="assets/hero-es-light.png">
    <img alt="El editor de revela con una foto de atardecer abierta y el carrusel de estilos abajo" src="assets/hero-es-light.png" width="300">
  </picture>
</p>

revela es un editor de fotos para Android que funciona sin conexión, al estilo de Snapseed: tocas una herramienta, arrastras para ajustar y tus fotos no salen del teléfono. Sin cuenta, sin nube, sin seguimiento y sin anuncios. Es un clon deliberado, escrito de cero. No lleva código ni recursos de Google ni de Nik Software; los nombres de las herramientas sí son los suyos, a propósito, para que quien venga de Snapseed sepa dónde está.

## Por qué existe

Snapseed es el editor al que volvía siempre, y lleva años a medio gas: alguna actualización de compatibilidad de Google y poco más. Además es cerrado, y las fotos que edito son de mi familia, así que cada retoque pasaba por una aplicación que no puedo leer. Quería la misma forma de trabajar en algo que pudiera hacer yo, mantener sin conexión y acabar publicando en F-Droid. Así que lo escribí.

## Por qué este stack

- **Kotlin y Jetpack Compose, sin backend**: la aplicación es todo. No hay servidor que levantar, ni cuenta que crear, ni nada que seguir pagando.
- **El motor de imagen es Kotlin puro sobre CPU**: sin shaders de GPU y sin librerías nativas, así que las cuentas corren en tests de JVM en el portátil. Hay 593, y pasan en cada push.
- **Un solo pipeline para la previa y la exportación**: la previa al tamaño de la pantalla y la exportación a tamaño completo ejecutan el mismo código, de modo que lo que apruebas es lo que se escribe.
- **Las sesiones son un fichero, no una base de datos**: cada foto editada guarda su pila en un JSON pequeño junto a la miniatura. Una edición es una lista de operaciones, y de ahí salen gratis el deshacer, la hoja de capas y compartir un estilo como texto.

## Funciones

**29 herramientas en la rejilla**, colocadas como las coloca Snapseed:

- **Ajustar imagen** con el gesto por el que se la conoce: arrastras en vertical para elegir el parámetro y en horizontal para ajustarlo. Exposición, contraste, saturación, ambiente, luces, sombras, temperatura y tinte, con histograma en vivo y un Auto de un toque.
- **Detalles, Curvas, Balance de blancos, Contraste tonal, HDR, Brillo glamuroso, Drama, Vintage, Película granulada, Grano, Retrolux, Grunge, Noir, Desenfoque de lente y Viñeta** para todo lo que no es geometría.
- **Recortar, Girar, Perspectiva y Expandir** para lo que sí lo es. Perspectiva deforma las esquinas en cuatro modos y Expandir agranda el lienzo con relleno replicado, en espejo o plano.
- **Selectivo** coloca hasta ocho puntos de control que solo tocan los colores parecidos al que tienen debajo, y **Pincel** pinta exposición, saturación, temperatura o sobreexponer y subexponer, cada uno en su propia capa.
- **Quitamanchas** pinta sobre la mancha y la rellena por difusión, escrito en Kotlin en vez de envolviendo OpenCV.
- **Retrato** y **Pose de cabeza** trabajan sobre puntos que colocas tú, así que no hay modelo que descargar ni nada que enviar a ninguna parte.
- **Blanco y negro** con seis filtros de color y cinco revelados, **Doble exposición** con ocho modos de fusión, y encima **Texto** y **Marcos**.

**Alrededor de las herramientas:**

- **Estilos**: un carrusel de preajustes renderizados con tu propia foto, y cualquier conjunto de ajustes se puede guardar como estilo con nombre y miniatura.
- **Compartir un estilo como texto o como código QR**, generado en el propio teléfono. Quien lo recibe lo pega y se queda con tu edición, no con tu foto.
- **Una hoja de capas** sobre la pila de ediciones: ocultar, retocar o quitar cualquier herramienta, y enmascarar una capa para que solo se aplique donde la pintes.
- **No destructivo por construcción**: el fichero original no se toca nunca. Cada foto guarda su sesión, así que abrirla una semana después te deja justo donde lo dejaste.
- **Abre DNG** leyendo la previa incrustada, que es lo que hace que un raw de 50 MB se abra en lo que tarda un JPEG.
- **Exporta** a JPEG o PNG en `Imágenes/revela`, arrastrando el EXIF de la cámara y de autoría y dejando la orientación ya aplicada. Lo único que no viaja es la ubicación, [a propósito](#privacidad-y-actualizaciones).
- **Copia de seguridad en un fichero tuyo**: desde Ajustes se exportan tus sesiones, miniaturas, estilos guardados y preferencias a un único zip, donde tú decidas dejarlo, y se vuelve a importar sin pisar nada de lo que ya tengas. Tus fotos no van dentro, que es por lo que ocupa tan poco. Android no deja que una aplicación se lleve el permiso para leer una foto al reinstalar, así que una sesión restaurada te pide señalar su foto una vez y luego sigue donde estaba.
- **16 idiomas** (inglés, español, alemán, francés, italiano, portugués de Brasil, catalán, neerlandés, polaco, ruso, ucraniano, turco, japonés, chino simplificado, coreano e indonesio), claro y oscuro y seguir al sistema, todo desde Ajustes. Solo el inglés y el español están escritos a mano. El resto son traducciones asistidas por máquina que aún no ha revisado ningún hablante nativo, así que cualquier corrección es bienvenida como issue o PR.

## Capturas

**Biblioteca**: cada foto que has editado se queda como una tarjeta de sesión con su miniatura.

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="assets/library-es-dark.png">
  <source media="(prefers-color-scheme: light)" srcset="assets/library-es-light.png">
  <img alt="Rejilla de la biblioteca con siete fotos editadas, cada una con su miniatura y cuándo se abrió" src="assets/library-es-light.png" width="280">
</picture>

**Herramientas**: la rejilla completa, con una estrella en las que están ancladas a la barra de favoritos.

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="assets/tools-es-dark.png">
  <source media="(prefers-color-scheme: light)" srcset="assets/tools-es-light.png">
  <img alt="Rejilla de 29 herramientas de edición sobre la foto que se está editando" src="assets/tools-es-light.png" width="280">
</picture>

**Ajustar imagen**: el parámetro y su valor en una regla fina, con la foto intacta detrás.

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="assets/tune-es-dark.png">
  <source media="(prefers-color-scheme: light)" srcset="assets/tune-es-light.png">
  <img alt="Ajustar imagen abierto, con Exposición a 0.0 EV en la regla fina y la fila de parámetros bajo la foto" src="assets/tune-es-light.png" width="280">
</picture>

**Blanco y negro**: filtro naranja y revelado de película, previsualizados antes de confirmarlos.

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="assets/bnw-es-dark.png">
  <source media="(prefers-color-scheme: light)" srcset="assets/bnw-es-light.png">
  <img alt="Panel de blanco y negro con el filtro naranja seleccionado, el revelado de película aplicado y los deslizadores de brillo, contraste y grano" src="assets/bnw-es-light.png" width="280">
</picture>

**Balance de blancos**: Auto lee la dominante de la foto y deja los deslizadores donde los ha puesto, para que puedas discutirle el resultado.

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="assets/wb-es-dark.png">
  <source media="(prefers-color-scheme: light)" srcset="assets/wb-es-light.png">
  <img alt="Panel de balance de blancos tras pulsar Auto, con temperatura en -0,4 y matiz en +0,1" src="assets/wb-es-light.png" width="280">
</picture>

## Instalación

Descarga el APK desde [Releases](https://github.com/gnacho/revela/releases/latest) y ábrelo. Android pregunta antes de instalar algo que no venga de una tienda, y ese aviso está para leerlo, no para pasarlo de largo.

Requisitos: Android 10 (API 29) o posterior.

A partir de ahí, la aplicación te avisa cuando hay una versión nueva y puede instalarla ella misma (ver [Privacidad y actualizaciones](#privacidad-y-actualizaciones)).

También puedes instalarla desde el repositorio F-Droid de las apps de cloudless.club, en F-Droid, Droid-ify o Neo Store: añade `https://fdroid.cloudless.club/repo` con la huella `A48781F4D34B36BD22F64093BEFD5AA184047E42388758EFD7167FD224176F4A`, o abre [este enlace](fdroidrepos://fdroid.cloudless.club/repo?fingerprint=a48781f4d34b36bd22f64093befd5aa184047e42388758efd7167fd224176f4a) en el móvil. Sirve el sabor `fdroid` (sin actualizador ni acceso a la red; lo actualiza F-Droid), firmado con la misma clave que el APK de Releases, así que puedes pasar de uno a otro sin reinstalar.

**Si ya tienes la 0.1.11 o anterior, la 0.2.0 necesita un empujón.** Le ha cambiado el identificador de aplicación, porque el anterior invertido daba un dominio que es de otra persona, así que Android la ve como una aplicación distinta: se instala al lado de la que tienes y acabas con dos iconos iguales. Instala la nueva, comprueba que abre y luego desinstala la revela vieja. Tus fotos no se tocan, porque la aplicación nunca escribe en ellas, pero las sesiones de edición y los estilos guardados viven en el almacenamiento privado de la aplicación antigua y no viajan. Así que antes de desinstalar la antigua, entra en sus Ajustes y exporta una copia de seguridad: la aplicación nueva puede importarla y tu trabajo viaja contigo.

<details>
<summary><strong>Compilarlo tú</strong></summary>

Necesitas JDK 17 y un SDK de Android con la plataforma android-37. Apunta `sdk.dir` en `local.properties` a él, o define `ANDROID_HOME`.

```sh
git clone https://github.com/gnacho/revela.git
cd revela
./gradlew assembleGithubDebug
```

El APK sale en `app/build/outputs/apk/github/debug/`. Las compilaciones de release leen su firma de `keystore.properties` en la raíz del repo, que está en el gitignore; sin él, las de debug funcionan tal cual.

Hay dos sabores. `github` es este: el que se publica en Releases y sabe actualizarse solo. `fdroid` (`./gradlew assembleFdroidDebug`) deja fuera el actualizador entero, porque de eso ya se encarga F-Droid, y con él se van OkHttp, el permiso `INTERNET` y el permiso `REQUEST_INSTALL_PACKAGES`. Esa compilación no tiene por dónde salir a la red.

</details>

## Rendimiento

Medido en un emulador x86_64 con un JPEG de 6000x4500, así que un teléfono de verdad debería ir mejor:

| | |
| --- | --- |
| Abrir la foto hasta tener la primera previa en pantalla | 224 ms |
| Volver a renderizar mientras arrastras un ajuste | de 3 a 7 ms por fotograma |
| Exportar la foto editada | 290 ms |

Todo el pipeline es Kotlin sobre CPU. La previa se renderiza al tamaño del visor mientras arrastras, y la exportación decodifica al mayor muestreo que se queda por debajo del tope de 4096 px, que para esa foto significa escribir 3000x2250.

## Privacidad y actualizaciones

Tus fotos no salen del dispositivo. La aplicación no lleva analítica ni informes de fallos, y nunca escribe en el fichero original. La única librería de terceros que incluye es OkHttp, para la única llamada de red que se describe abajo.

Sí usa la red para una cosa exactamente: preguntarle a GitHub si existe una versión nueva de sí misma, como mucho una vez al día al arrancar, o cuando pulsas "Buscar actualizaciones". Si aceptas, la descarga y se la entrega a Android para que la instale. Por eso declara `INTERNET` y `REQUEST_INSTALL_PACKAGES`, y es el único motivo por el que están ahí. Android sigue pidiéndote confirmación, y rechaza una compilación firmada con otra clave.

La compilación de F-Droid no lleva esa función, porque de actualizar la aplicación se encarga F-Droid. Se compila sin el actualizador, sin cliente HTTP y sin ninguno de los dos permisos, así que aquí no hay nada que creerse: ese build no puede ni abrir un socket.

No pedir permisos tiene un efecto secundario que acabarás notando, así que queda por escrito: **una foto exportada no se lleva la ubicación de la original**. Android entrega una foto que pertenece a otra aplicación con las coordenadas tachadas salvo que esa aplicación tenga `ACCESS_MEDIA_LOCATION`, y toda foto que sale de una cámara pertenece a la cámara, así que a revela sencillamente nunca le dicen dónde se hizo. Podría pedirlo. Eso significa un permiso peligroso, un aviso sobre tu ubicación en mitad de la primera exportación, y todo ello para rellenar un bloque EXIF del fichero guardado: en pantalla no cambiaría nada y la aplicación no usaría esas coordenadas para nada. Pedirlo salía peor trato que perderlas, así que no se pide, y la copia exportada no dice nada sobre dónde se hizo la foto en vez de inventárselo. Si necesitas conservar la ubicación, vuelve a escribirla sobre el exportado con una herramienta como `exiftool`, o geoetiqueta la copia editada igual que geoetiquetaste la original.

Hay una cosa que sí sale del teléfono sin que la aplicación intervenga, y vale más nombrarla que dejar que alguien la descubra leyendo el manifiesto. La aplicación participa en la copia de seguridad del propio Android, así que si la tienes activada el sistema copia cuatro ficheros a tu Google Drive: tus ajustes, tus favoritos, tus elementos ocultos y tus estilos guardados. Como el minSdk es 29, esa copia va siempre cifrada de extremo a extremo con el PIN del dispositivo, y Android la hace sin que la aplicación se ejecute ni pida ningún permiso. Lo que queda fuera a propósito es todo lo demás: ni fotos, ni sesiones de edición, ni miniaturas, y por eso `data_extraction_rules.xml` enumera lo que entra en vez de lo que se queda fuera. Las sesiones de edición sí viajan en una transferencia directa entre teléfonos, donde todavía tienen sentido, y nunca a la nube, donde los URI de contenido a los que apuntan no significarían nada. Desactivar la copia de seguridad de revela en los ajustes de Android quita hasta eso.

## Desarrollo

Stack: Kotlin 2.4, Jetpack Compose, AGP 9.4, Gradle 9.8, compileSdk 37, minSdk 29.

```sh
./gradlew testGithubDebugUnitTest          # 593 tests unitarios de JVM, sin dispositivo
./gradlew testFdroidDebugUnitTest          # 572 de ellos: el actualizador no va en ese build
./gradlew lintGithubDebug lintFdroidDebug
./gradlew connectedGithubDebugAndroidTest  # 28 tests instrumentados, con dispositivo o emulador
./gradlew assembleGithubDebug assembleFdroidDebug
```

Los tests unitarios cubren las cuentas, no las pantallas: color y curvas, zonas tonales, geometría y perspectiva, máscaras de quitamanchas, la pila de ediciones, los niveles automáticos, el codificador QR contra vectores de referencia de `qrencode`, el códec de estilos, el balance de blancos y la aritmética de layout que decide cuánto sitio recibe la previa. Las dos suites corren en CI en cada push.

## Hoja de ruta

Publicar en F-Droid es lo siguiente que merece la pena, y la compilación ya está lista: hay un sabor sin el autoactualizador y la metadata viaja en este repo. Lo que falta es tiempo. La política de inclusión de F-Droid pide seis meses de desarrollo público, y este repo se hizo público el 18 de octubre de 2026, así que la petición de empaquetado toca hacia mediados de abril de 2027.

El resto va por [issues](https://github.com/gnacho/revela/issues); la auditoría contra Snapseed que dio forma a las funciones actuales está cerrada.

## Licencia

[AGPL-3.0](LICENSE). Copyright 2026 Nacho ([github.com/gnacho](https://github.com/gnacho)).

Las issues y los pull requests son bienvenidos.

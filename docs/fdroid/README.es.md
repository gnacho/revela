# Revela en F-Droid

<p align="center">
  <a href="README.md">English</a> |
  <a href="README.es.md">Español</a>
</p>

Notas para meter Revela en el repositorio principal de F-Droid (#473): qué
está listo, qué se ha comprobado y qué falta.

## Cuándo

La política de inclusión pide "al menos 6 meses" de desarrollo público, salvo
que la app tenga usuarios demostrables o su autor ya mantenga apps en F-Droid.
Este repositorio es público desde el 18-10-2026, así que la petición puede
enviarse a partir del **18-04-2027**.

## Fuentes

- Política de inclusión: https://f-droid.org/docs/Inclusion_Policy/
- Referencia de metadatos de compilación: https://f-droid.org/docs/Build_Metadata_Reference/
- Compilaciones reproducibles: https://f-droid.org/docs/Reproducible_Builds/
- Escáner de fdroidserver: https://gitlab.com/fdroid/fdroidserver/-/blob/master/fdroidserver/scanner.py

## Qué está listo

- Application id `club.cloudless.revela`, de un dominio del autor.
- Dos variantes: `github` (actualizador interno, `INTERNET` y
  `REQUEST_INSTALL_PACKAGES`) y `fdroid` (sin actualizador, sin OkHttp y sin
  ningún permiso). F-Droid compila `fdroid`.
- Ficha de la tienda en `fastlane/metadata/android/` (en-US, es-ES), con un
  changelog por versionCode.
- [`club.cloudless.revela.yml`](club.cloudless.revela.yml): el borrador para
  `metadata/` de fdroiddata. Antes de enviarlo, subir `versionName`,
  `versionCode`, `commit` (el hash completo de la etiqueta) y
  `CurrentVersion*` a la última release.

## Qué se ha comprobado (25-12-2026, fdroidserver 2.4.6)

- `fdroid lint`: sin avisos, con el `config/categories.yml` del propio
  fdroiddata.
- `fdroid build` de la v0.2.4 en un fdroiddata local: el escáner del código no
  encuentra nada, la compilación quita `gradle-wrapper.jar` como hace el
  servidor de compilación y la APK sale sin nuestro `keystore.properties`.
- Reproducibilidad: nuestra `assembleFdroidRelease` firmada y la APK sin firmar
  de F-Droid del mismo commit coinciden salvo la firma (`apksigcopier compare`
  sale con 0).
- Hasta la v0.2.4 las APK firmadas llevan el bloque de metadatos de
  dependencias de AGP (`0x504b4453`, cifrado con una llave de Google Play) y el
  escáner las rechaza. La #478 lo desactiva; con ella el escáner no encuentra
  nada en ninguna de las dos variantes y la compilación sigue siendo
  reproducible.

Para repetirlo: poner el borrador en `metadata/` de un repositorio git vacío
(la compilación lee `SOURCE_DATE_EPOCH` de git), añadir un `config.yml` con
`sdk_path` y, si no está instalado `gradlew-fdroid`, `gradle:` apuntando a un
Gradle de la versión de `gradle/wrapper/gradle-wrapper.properties`; después
`fdroid lint club.cloudless.revela` y
`fdroid build club.cloudless.revela:<versionCode>`.

## Qué falta

- **Qué firma publica F-Droid.** Sin `binary:`, F-Droid firma con su llave:
  funciona, pero pasar de la versión de GitHub a la de F-Droid obliga a
  desinstalar. Con `binary:` publica la nuestra, y para eso necesita una APK
  fdroid firmada en una URL fija. No puede ir en la release de GitHub tal como
  está: el actualizador de la variante `github` coge cualquier `.apk` de la
  release, así que un móvil podría actualizarse a la variante sin
  actualizador, y las copias ya instaladas seguirían haciéndolo. O la APK
  fdroid se aloja en otro sitio, o el actualizador aprende a coger solo
  `revela-<versión>.apk` y se dejan pasar unas releases antes de subir las dos
  juntas.
- Enviar el merge request a https://gitlab.com/fdroid/fdroiddata.

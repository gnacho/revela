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

<p align="center"><a href="https://revela.cloudless.club">Website: revela.cloudless.club</a></p>

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/hero-en-dark.png">
    <source media="(prefers-color-scheme: light)" srcset="assets/hero-en-light.png">
    <img alt="The revela editor with a sunset photo open and the looks carousel along the bottom" src="assets/hero-en-light.png" width="300">
  </picture>
</p>

revela is an offline photo editor for Android in the style of Snapseed: tap a tool, drag to adjust, your photos never leave the phone. No account, no cloud, no tracking, no ads. It is a deliberate clone, written from scratch. None of Google's or Nik Software's code or assets are in it; the tool names are theirs on purpose, so that anyone arriving from Snapseed knows where they are.

## Why does this exist?

Snapseed is the editor I kept going back to, and it has been coasting for years: the odd compatibility update from Google and little else. It is also closed, and the photos I edit are of my family, so every edit meant handing them to an app I cannot read. I wanted the same way of working in something I could build myself, keep offline and eventually put on F-Droid. So I wrote it.

## Why this stack?

- **Kotlin and Jetpack Compose, no backend** - the app is the whole thing. There is no server to run, no account to create and nothing to keep paying for.
- **The image pipeline is plain Kotlin on the CPU** - no GPU shaders and no native libraries, so the maths runs in JVM unit tests on a laptop. 593 of them do, on every push.
- **One pipeline for preview and export** - the preview at screen size and the export at full size run the same code, so what you approve is what gets written.
- **Sessions in a file, not a database** - each edited photo keeps a small JSON stack next to its thumbnail. An edit is a list of operations, which is also why undo, the layers sheet and sharing a look as text all fall out of the same model.

## Features

**29 tools in the grid**, laid out the way Snapseed lays them out:

- **Tune image** with the gesture it is known for: drag vertically to choose the parameter, horizontally to set it. Exposure, contrast, saturation, ambiance, highlights, shadows, temperature and tint, with a live histogram and a one-tap Auto.
- **Details, Curves, White balance, Tonal contrast, HDR scape, Glamour glow, Drama, Vintage, Grainy film, Film grain, Retrolux, Grunge, Noir, Lens blur, Vignette** for everything that is not geometry.
- **Crop, Rotate, Perspective, Expand** for everything that is. Perspective warps the corners in four modes and Expand grows the canvas with replicated, mirrored or flat fill.
- **Selective** places up to eight control points that only touch colours like the one under them, and **Brush** paints exposure, saturation, temperature or dodge and burn, each on its own layer.
- **Healing** paints over a blemish and fills it by diffusion inpainting, written in Kotlin rather than wrapped around OpenCV.
- **Portrait** and **Head pose** work from landmarks you place yourself, so there is no model to download and nothing to send anywhere.
- **Black and white** with six colour filters and five developing presets, **Double exposure** with eight blend modes, plus **Text** and **Frames** on top.

**Around the tools:**

- **Looks**: a carousel of presets rendered from your own photo, and any set of adjustments can be saved as a named look with its own thumbnail.
- **Share a look as text or as a QR code**, generated on the device. The person on the other side pastes it and gets your edit, not your photo.
- **A layers sheet** over the edit stack: hide, tweak or remove any tool, and mask any layer so it only applies where you brush it.
- **Non-destructive by construction**: the original file is never written to. Each photo keeps its session, so reopening it a week later lands exactly where you left off.
- **Opens DNG** by reading the embedded preview, which is what makes a 50 MB raw file open in the time a JPEG does.
- **Exports** to JPEG or PNG into `Pictures/revela`, carrying the camera and authorship EXIF over and baking the orientation in. The location is the one thing that does not travel, [on purpose](#privacy-and-updates).
- **Backup to a file you keep**: Settings exports your sessions, thumbnails, saved looks and preferences into a single zip, wherever you choose to put it, and imports it back without overwriting anything you already have. Your photos are never in it, which is why it stays small. Android does not let an app carry the permission to read a photo across a reinstall, so a restored session asks you to point at its photo once and then picks up where it was.
- **16 languages** (English, Spanish, German, French, Italian, Brazilian Portuguese, Catalan, Dutch, Polish, Russian, Ukrainian, Turkish, Japanese, Simplified Chinese, Korean and Indonesian), light and dark and follow-the-system, all switchable in Settings. Only English and Spanish are written by hand; the rest are machine-assisted and not yet reviewed by native speakers, so corrections are very welcome as issues or PRs.

## Screenshots

**Library** - every photo you have edited stays as a session card with a live thumbnail.

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="assets/library-en-dark.png">
  <source media="(prefers-color-scheme: light)" srcset="assets/library-en-light.png">
  <img alt="Library grid with seven edited photos, each as a card with its thumbnail and when it was opened" src="assets/library-en-light.png" width="280">
</picture>

**Tools** - the full grid, with a star on the ones pinned to the favourites bar.

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="assets/tools-en-dark.png">
  <source media="(prefers-color-scheme: light)" srcset="assets/tools-en-light.png">
  <img alt="Grid of 29 editing tools over the photo being edited" src="assets/tools-en-light.png" width="280">
</picture>

**Tune image** - the parameter and its value on a fine ruler, the photo untouched behind it.

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="assets/tune-en-dark.png">
  <source media="(prefers-color-scheme: light)" srcset="assets/tune-en-light.png">
  <img alt="Tune image open, showing Exposure at 0.0 EV on a fine ruler and the parameter row below the photo" src="assets/tune-en-light.png" width="280">
</picture>

**Black and white** - an orange filter and the film developing preset, previewed before you commit them.

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="assets/bnw-en-dark.png">
  <source media="(prefers-color-scheme: light)" srcset="assets/bnw-en-light.png">
  <img alt="Black and white panel with the orange filter selected, the film preset applied, and brightness, contrast and grain sliders" src="assets/bnw-en-light.png" width="280">
</picture>

**White balance** - Auto reads the cast from the photo and leaves the sliders where it put them, so you can argue with it.

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="assets/wb-en-dark.png">
  <source media="(prefers-color-scheme: light)" srcset="assets/wb-en-light.png">
  <img alt="White balance panel after tapping Auto, with temperature at -0.4 and tint at +0.1" src="assets/wb-en-light.png" width="280">
</picture>

## Install

Download the APK from [Releases](https://github.com/gnacho/revela/releases/latest) and open it. Android will ask before installing anything from outside a store, which is the prompt you are meant to read rather than click through.

Requirements: Android 10 (API 29) or newer.

From then on the app tells you when a newer release is out and can install it for you (see [Privacy and updates](#privacy-and-updates)).

You can also install it from the F-Droid repository of the cloudless.club apps, in F-Droid, Droid-ify or Neo Store: add `https://fdroid.cloudless.club/repo` with the fingerprint `A48781F4D34B36BD22F64093BEFD5AA184047E42388758EFD7167FD224176F4A`, or open [this link](fdroidrepos://fdroid.cloudless.club/repo?fingerprint=a48781f4d34b36bd22f64093befd5aa184047e42388758efd7167fd224176f4a) on the phone. It serves the `fdroid` flavour (no updater, no network access; F-Droid updates it), signed with the same key as the APK on Releases, so you can move between the two without reinstalling.

**If you already have 0.1.11 or older, 0.2.0 needs a hand.** Its application ID changed, because the old one reversed to a domain somebody else owns, so Android sees it as a different app: it installs beside the one you have and you end up with two identical icons. Install the new one, check it opens, then uninstall the old revela. Your photos are untouched, since the app never writes to them, but edit sessions and saved looks live in the old app's private storage and do not come across. So before you uninstall the old one, open its Settings and export a backup: the new app can import it and your work comes across.

<details>
<summary><strong>Build it yourself</strong></summary>

Requires JDK 17 and an Android SDK with the android-37 platform. Point `sdk.dir` in `local.properties` at it, or set `ANDROID_HOME`.

```sh
git clone https://github.com/gnacho/revela.git
cd revela
./gradlew assembleGithubDebug
```

The APK lands in `app/build/outputs/apk/github/debug/`. Release builds read their signing config from `keystore.properties` in the repo root, which is gitignored; without it, debug builds work out of the box.

There are two flavours. `github` is this one: the build published on Releases, which can update itself. `fdroid` (`./gradlew assembleFdroidDebug`) leaves the updater out entirely, since F-Droid does that job, and with it go OkHttp, the `INTERNET` permission and the `REQUEST_INSTALL_PACKAGES` permission. That build has no way to reach the network at all.

</details>

## Performance

Measured on an x86_64 emulator with a 6000x4500 JPEG, so a real phone should do better:

| | |
| --- | --- |
| Open the photo until the first preview is on screen | 224 ms |
| Re-render while dragging an adjustment | 3 to 7 ms per frame |
| Export the edited photo | 290 ms |

The whole pipeline is CPU-side Kotlin. The preview renders at viewport size while you drag, and the export decodes at the largest sample that stays under the 4096 px cap, which for that photo means writing 3000x2250.

## Privacy and updates

Your photos never leave the device. The app has no analytics and no crash reporting, and it never writes to the original file. The only third-party library in it is OkHttp, used for the one network call described below.

It does use the network for exactly one thing: asking GitHub whether a newer release of itself exists, once a day at most on start, or when you tap "Check for updates". If you accept, it downloads that release and hands it to Android to install. That is why it declares `INTERNET` and `REQUEST_INSTALL_PACKAGES`, and it is the only reason either is there. Android still asks for your confirmation, and refuses a build signed with a different key.

The F-Droid build does not have that feature, because F-Droid updates the app itself. It is compiled without the updater, without an HTTP client, and without either permission, so there is nothing to take on trust: the build cannot open a socket.

There is a side effect of asking for nothing that you will notice sooner or later, so here it is in writing: **an exported photo does not carry the location of the original**. Android hands a photo belonging to another app over with its coordinates redacted unless the app holds `ACCESS_MEDIA_LOCATION`, and every photo out of a camera belongs to the camera, so revela is simply never told where the picture was taken. It could ask. That means a dangerous permission, a prompt about location in the middle of your first export, and all of it to fill in one EXIF block in the saved file: nothing on screen would change, and nothing in the app would use the coordinates. Asking felt like a worse trade than losing them, so the app does not ask, and the exported copy says nothing about where the photo was taken rather than guessing. If you need the location kept, write it back onto the export with a tool like `exiftool`, or geotag the edited copy the same way you geotagged the original.

One thing does leave the phone without the app being involved, and it is worth naming rather than leaving someone to find it in the manifest. The app takes part in Android's own backup, so if you have that turned on, the system copies four files to your Google Drive: your settings, your favourites, your hidden items and your saved looks. Since minSdk is 29, that copy is always end-to-end encrypted with your device PIN, and Android does it without the app running or asking for a permission. What is deliberately kept out of it is everything else: no photos, no edit sessions and no thumbnails, which is why `data_extraction_rules.xml` lists what goes in rather than what stays out. Edit sessions do travel in a direct phone-to-phone transfer, where they still make sense, and never to the cloud, where the content URIs they point at would be meaningless. Turning off backup for revela in Android's settings removes even that.

## Development

Stack: Kotlin 2.4, Jetpack Compose, AGP 9.4, Gradle 9.8, compileSdk 37, minSdk 29.

```sh
./gradlew testGithubDebugUnitTest          # 593 JVM unit tests, no device needed
./gradlew testFdroidDebugUnitTest          # 572 of them: the updater is not in that build
./gradlew lintGithubDebug lintFdroidDebug
./gradlew connectedGithubDebugAndroidTest  # 28 instrumented tests, needs a device or emulator
./gradlew assembleGithubDebug assembleFdroidDebug
```

The unit tests cover the maths rather than the screens: colour and curves, tonal zones, geometry and perspective, heal masks, the edit stack, auto levels, the QR encoder against reference vectors from `qrencode`, the look codec, white balance, and the layout arithmetic that decides how much room the preview gets. Both suites run in CI on every push.

## Roadmap

Publishing on F-Droid is the next thing worth doing, and the build is ready for it: there is a flavour without the self-updater and the metadata ships in this repo. What is left is time. F-Droid's inclusion policy asks for six months of public development, and this repo went public on 18 October 2026, so the request for packaging is due around mid-April 2027.

Everything else is driven by [issues](https://github.com/gnacho/revela/issues); the audit against Snapseed that shaped the current feature set is closed.

## License

[AGPL-3.0](LICENSE). Copyright 2026 Nacho ([github.com/gnacho](https://github.com/gnacho)).

Issues and pull requests are welcome.

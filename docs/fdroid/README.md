# Revela on F-Droid

<p align="center">
  <a href="README.md">English</a> |
  <a href="README.es.md">Español</a>
</p>

Notes for getting Revela into the main F-Droid repository (#473): what is
ready, what was checked, and what is left.

## When

The Inclusion Policy asks for "at least 6 months" of public development,
unless the app has proven users or its author already maintains apps on
F-Droid. This repository went public on 2026-10-18, so the request can go in
from **2027-04-18**.

## Sources

- Inclusion Policy: https://f-droid.org/docs/Inclusion_Policy/
- Build Metadata Reference: https://f-droid.org/docs/Build_Metadata_Reference/
- Reproducible Builds: https://f-droid.org/docs/Reproducible_Builds/
- fdroidserver scanner: https://gitlab.com/fdroid/fdroidserver/-/blob/master/fdroidserver/scanner.py

## What is ready

- Application id `club.cloudless.revela`, from a domain the author owns.
- Two flavours: `github` (in-app updater, `INTERNET` and
  `REQUEST_INSTALL_PACKAGES`) and `fdroid` (no updater, no OkHttp, no
  permissions at all). F-Droid builds `fdroid`.
- Store listing in `fastlane/metadata/android/` (en-US, es-ES), with a
  changelog per version code.
- [`club.cloudless.revela.yml`](club.cloudless.revela.yml): the draft for
  `metadata/` in fdroiddata. Bump `versionName`, `versionCode`, `commit` (the
  full hash of the tag) and `CurrentVersion*` to the latest release before
  submitting.

## What was checked (2026-12-25, fdroidserver 2.4.6)

- `fdroid lint`: no warnings, using fdroiddata's own `config/categories.yml`.
- `fdroid build` of v0.2.4 in a local fdroiddata checkout: the source scanner
  finds nothing, the build removes `gradle-wrapper.jar` as the build server
  does, and the APK builds without our `keystore.properties`.
- Reproducibility: our signed `assembleFdroidRelease` and F-Droid's unsigned
  APK of the same commit match apart from the signature
  (`apksigcopier compare` exits 0).
- Up to v0.2.4 the signed APKs carry AGP's dependency metadata block
  (`0x504b4453`, encrypted with a Google Play key) and the scanner refuses
  them. #478 turns it off; with it, the scanner finds nothing in either
  flavour and the build is still reproducible.

To repeat it: put the draft in `metadata/` of an empty git repository (the
build reads `SOURCE_DATE_EPOCH` from git), add a `config.yml` with `sdk_path`,
and `gradle:` pointing at a Gradle of the version in
`gradle/wrapper/gradle-wrapper.properties` if `gradlew-fdroid` is not
installed, then `fdroid lint club.cloudless.revela` and
`fdroid build club.cloudless.revela:<versionCode>`.

## What is left

- **Which signature F-Droid ships.** Without `binary:`, F-Droid signs with
  its own key: it works, but moving between the GitHub and F-Droid builds
  needs an uninstall. With `binary:` it ships ours, and then it needs a signed
  fdroid APK at a fixed URL. It cannot go into the GitHub release as it is:
  the updater of the `github` build takes any `.apk` of a release, so a phone
  could update to the build without an updater, and the copies already
  installed would keep doing it. Either the fdroid APK is hosted somewhere
  else, or the updater learns to pick only `revela-<version>.apk` and a few
  releases pass before both go up together.
- Submitting the merge request to https://gitlab.com/fdroid/fdroiddata.

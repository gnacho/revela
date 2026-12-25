---
type: planning
entity: plan
plan: "develop-raw"
status: active  # draft | active | completed | abandoned
created: "2026-12-25"
updated: "2026-12-25"
---

# Plan: develop-raw

Tracks issue #429. Reference: Snapseed's Develop help, [answer/6312515](https://support.google.com/snapseed/answer/6312515).

## Problem / Context

Since #67, revela opens a DNG through its embedded JPEG preview (`core/Tiff.kt` finds the preview, `render/RawPreview.kt` reads it, `PreviewRender` and `ExportProcessor` use it as the base image). The sensor data is never decoded, and a DNG without a usable preview does not open at all (`raw_no_preview`). Snapseed opens a RAW file straight into Develop, a tool that develops the sensor data with seven controls, and on Android it edits DNG files.

## Target Outcome

A DNG from a phone or a camera can be developed from its raw data in revela, with Snapseed's Develop controls, and the developed image is the base for preview, thumbnails and export. Files that cannot be decoded keep opening through the embedded preview, so nothing that opens today stops opening.

## Guiding Decisions & Constraints

- Pure Kotlin, no new dependencies. The decoder lives in `core/` (JVM-testable, no `android.graphics`), like `Tiff.kt`.
- Compatibility rule (user decision, 25-Dec-2026): the raw data is developed only when the stack contains a Develop layer. Existing DNG sessions, and a Develop that was cancelled, keep rendering on the embedded preview exactly as today.
- Fallback: any DNG the decoder does not support (lossy DNG, JPEG XL, unknown compression or photometric) falls back to the embedded preview, silently, as today.
- Develop is a layer fixed at the bottom of the stack, at most one per photo. It appears in the tools menu only when the photo is a RAW, and opens by itself when a RAW is opened with no session yet.
- Develop controls (Snapseed): Exposure, Shadows, Highlights, Contrast, Structure, Temperature, Tint. Neutral values give the neutral development of phase 1.
- Project rules that keep applying: every new persisted field has a default that reproduces the previous render, preview == export, strings in EN and ES, the golden CRC in `LayerIdentityTest` does not change.

### Scope-Bounding Assumptions (optional)

- Supported raw layouts are the ones found in real phone and camera DNGs: CFA 2x2 Bayer and LinearRaw, uncompressed (1) or lossless JPEG (7), in strips or tiles, 8 to 16 bits. Four real files cover them (Pixel 4a, Samsung S7, Ricoh GR III, Leica M 240), from raw.pixls.us.
- The framing of the developed image follows `DefaultCropOrigin`/`DefaultCropSize` inside `ActiveArea`, which is the framing the embedded preview shows, so normalized geometry, masks and points keep landing on the same content.

## Requirements

### Functional

- [ ] Decode the raw image of a DNG: IFD selection (full-resolution raw, NewSubFileType 0, CFA or LinearRaw), strips and tiles, compression 1 and 7, BitsPerSample 8 to 16, LinearizationTable, BlackLevel (with BlackLevelRepeatDim, DeltaH/DeltaV), WhiteLevel, ActiveArea, DefaultCrop, CFAPattern, orientation.
- [ ] Neutral development: normalize to 0..1, demosaic, white balance from AsShotNeutral, camera to sRGB through ColorMatrix/ForwardMatrix (illuminant interpolation by the as-shot white), highlight clipping, a base tone curve and sRGB gamma, to 8-bit ARGB. A half-size path for screen previews and a full path for export.
- [ ] Develop layer `Edit.Develop` with the seven controls, applied at decode time on linear data (Structure on the developed output).
- [ ] Preview, thumbnails and export use the developed raw when the stack has a Develop layer, otherwise the embedded preview as today.
- [ ] Develop tool: menu entry only for RAW photos, auto-open on a RAW with no session, re-edit from the edits list, cannot be moved, one per photo.
- [ ] A DNG with no usable preview but a decodable raw opens (with Develop).

### Non-Functional

- [ ] Memory: export of a 24 MP DNG must fit the same budget as the existing 50 MP JPEG export path (no full-resolution float buffers).

## Scope

### In Scope

- DNG only (it is what Snapseed edits on Android).
- The four sample layouts above and synthetic fixtures for each code path.

### Out of Scope

- Proprietary RAW formats (CR2, NEF, ARW...).
- Lossy DNG and JPEG XL DNG (fallback to preview).
- Lens corrections from DNG opcodes other than GainMap (GainMap is in, user decision 25-Dec-2026), noise reduction, dual illuminant profiles beyond matrix interpolation, DCP profiles.
- Changing how existing DNG sessions render.

## Definition of Done

- [ ] The four real DNGs develop with neutral settings close to LibRaw (`dcraw_emu`) output: same framing, mean per-channel difference within the threshold set in phase 1.
- [ ] Develop works end to end on the emulator: open a DNG, Develop opens, adjust, Apply, more tools, export, reopen after force-stop.
- [ ] Existing DNG sessions render exactly as before (test).
- [ ] Unit tests green on both flavours, lint not above base, instrumented sources compile, CI green, mutation of the new rules with survivors reported.

## Testing Strategy

- [ ] Synthetic DNGs built in tests (tiny CFA and LinearRaw images, uncompressed and lossless JPEG encoded by a test encoder) for every decoder path, with exact expected values.
- [ ] Opt-in local test against the real DNGs and LibRaw reference renders (skipped when the files are not present), with numbers quoted in the PR.
- [ ] Unit tests for the Develop rules (neutral = phase 1 output, each control moves the right way, old sessions unchanged).
- [ ] Emulator walk-through with the real DNGs pushed to MediaStore.

## Phases

| Phase | Title | Contribution | Why Separate | Detail | Status |
|-------|-------|--------------|--------------|--------|--------|
| 1 | DNG decoder and neutral development | Turns the raw data into a correct image | Large pure-core piece, validated against LibRaw, no user-visible change, so it can merge safely on its own | [Phase](phases/phase-1.md) | pending |
| 2 | Develop tool | Puts the developed raw into the editor with Snapseed's controls | Needs a validated decoder; touches stack, pipeline and UI | [Phase](phases/phase-2.md) | pending |

## Risks & Open Questions

| Risk/Question | Impact | Mitigation/Answer |
|---------------|--------|-------------------|
| Colour differs from LibRaw or the embedded preview | Develop looks off | Compare against LibRaw numerically in phase 1; the preview is a camera rendering, not a target |
| Decode time of a 24 MP lossless JPEG on a phone | Slow open | Half-size path for the screen; measure on the emulator and report |

## Changelog

### 2026-12-25

- Plan created (issue #429, scope approved by the user).

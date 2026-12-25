---
type: planning
entity: phase
plan: "develop-raw"
phase: 1
status: pending  # pending | in_progress | completed | skipped
created: "2026-12-25"
updated: "2026-12-25"
---

# Phase 1: DNG decoder and neutral development

> Part of [develop-raw](../plan.md)

## Objective

Decode the raw image of the supported DNG layouts and develop it with neutral settings into an 8-bit image that matches LibRaw closely, entirely in `core/`, with no user-visible change.

## Scope

### Includes

- Raw IFD selection and tag reading on top of `core/Tiff.kt` (shared reader, `ByteSource`).
- Strips and tiles, compression 1 and 7 (lossless JPEG decoder, predictors 1 to 7, multiple components as used by DNG tiles).
- GainMap lens shading opcodes (OpcodeList2), user decision 25-Dec-2026.
- Linearization, black and white levels, active area, default crop, orientation value.
- Demosaic of 2x2 Bayer patterns (any of the four phases), LinearRaw passthrough.
- White balance (AsShotNeutral), colour matrix to sRGB (ColorMatrix1/2 with illuminant interpolation, ForwardMatrix when present), highlight clipping, base tone curve, sRGB gamma, 8-bit ARGB output.
- Half-size output (for screen) and full output (for export), both streaming row by row or by tiles so no full-resolution float buffer exists.
- A parameter hook for the phase 2 linear controls, with neutral values that leave the output unchanged.

### Excludes

- Any UI, stack or render pipeline change.
- Structure and the other Develop controls (phase 2).

## Deliverables

- [ ] `core/` decoder and developer (names decided in the implementation plan), JVM-testable.
- [ ] Test encoder for lossless JPEG and a tiny DNG builder in test sources.
- [ ] Unit tests for every decoder path and colour step.
- [ ] Opt-in real-file test against LibRaw renders, with the threshold fixed from measurements.

## Acceptance Criteria

- [ ] Synthetic fixtures decode to the exact expected raw values (uncompressed and lossless JPEG, strips and tiles, 8/12/14/16 bits, all four CFA phases, LinearRaw, linearization table, per-cell black levels).
- [ ] The four real DNGs decode with the dimensions of their default crop, and the neutral development is within the agreed difference of `dcraw_emu` output for the same crop (numbers in the PR).
- [ ] Unsupported compression or photometric returns "not decodable" without throwing.
- [ ] No change to existing renders: existing tests and golden CRC unchanged, lint not above base, `compileGithubDebugAndroidTestKotlin` passes.

## Notes

- Real samples live outside the repo in `~/.opencode/workspace/temp/opencode-work/dng/` (13 to 33 MB each), downloaded from raw.pixls.us.

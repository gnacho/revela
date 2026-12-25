---
type: planning
entity: implementation-plan
plan: "develop-raw"
phase: 1
status: draft  # draft | active | completed | revised
created: "2026-12-25"
updated: "2026-12-25"
---

# Implementation Plan: Phase 1 - DNG decoder and neutral development

> Implements [Phase 1](../phases/phase-1.md) of [develop-raw](../plan.md)

## Approach

Pure Kotlin in `app/src/main/java/app/revela/core/`, no Android types, no new dependencies, no change to `render/` or `MainActivity.kt`. Nothing in the app calls the new code in this phase, so renders, the golden CRC and existing tests cannot move.

Reuse, not duplicate: `Tiff.kt` already owns header parsing, the IFD walk, inline vs offset values and the `ByteSource` contract. Its private `Reader` and `Entry` become `internal` and gain the numeric accessors the DNG tags need (rationals, signed rationals, bulk arrays). `previews()` and `orientation()` keep their exact behaviour.

Three new files, each a separate concern with its own exact-value tests:

- `core/LosslessJpeg.kt`: the ITU T.81 lossless (SOF3) decoder as DNG uses it, streaming samples from a `ByteSource` range.
- `core/DngRaw.kt`: tag reading and validation into an immutable `DngRaw.Info` (the "not decodable" gate), and a row streamer that yields active-area raw sample rows from strips or tiles, compression 1 or 7.
- `core/DngDevelop.kt`: normalization (linearization, black, white), white balance and clip, half-size binning or full-size demosaic, colour matrices, base tone, sRGB gamma, 8-bit ARGB rows to a caller sink, with the phase 2 linear hook.

Memory model (non-functional requirement): the output goes row by row to a sink `(y: Int, argb: IntArray) -> Unit`; the decoder never holds more than one tile band of raw `ShortArray` samples (tiled files) or one strip row window (strip files), plus a 5-row float ring for demosaic. No full-resolution float or raw buffer exists. Phase 2 decides where rows land (a `Bitmap` via `setPixels`).

Measured facts this plan relies on (inspected with a small TIFF walker and `exiftool`, LibRaw 0.22.3):

| File | Raw IFD | Layout | JPEG SOF3 (first segment) | CFA | Levels | Area / crop | Colour tags | Opcodes |
|---|---|---|---|---|---|---|---|---|
| pixel4a | SubIFD | 192 tiles 256x256, comp 7 | P16, X128, Y256, Nf2, pred 1, no DRI | 0 1 1 2 | black 2x2 1023 1023 1022 1022, white 16368 | AA 0 0 3024 4032, crop 8 8 / 4016 3008 | CM1/2, FM1/2, CC1/2 not identity, AB, BE 0.9, illum 17/21 | List2: 4 GainMap (id 9, not optional, gain 1.02 to 3.41); List3: WarpRectilinear |
| Samsung_G935F | IFD0 | 2268 strips of 1 row, comp 1, 16-bit container | n/a | 1 0 2 1 | black 2x2 0, white 1023 | no AA, crop 0 0 / 4032 2268 | CM1/2, FM1/2, illum 21/17 (D65 first) | List2: 4 GainMap, optional, 1x1 map of 1.0 |
| ricoh_gr3 | SubIFD | 1 strip, comp 7 | P14, X3056, Y4064, Nf2, pred 1 | 0 1 1 2 | black 2x2 64, white 16314 | AA 28 58 4052 6078, crop 10 12 / 6000 4000 | CM1/2, AB, BE -0.506, illum 17/21 | none |
| leica_m240c | SubIFD | 1 strip (29.5 MB), comp 7 | P14, X2992, Y4000, Nf2, pred 1 | 2 1 1 0 | black 1x1 0, white 15000 | no AA, crop 4 4 / 5976 3992 | CM1/2, CC identity, illum 17/21 | none |

No LinearizationTable, no BlackLevelDeltaH/V, no restart markers and no predictor other than 1 in the real files; those paths are covered by synthetic fixtures only. The ricoh file also has a second SubIFD with SubfileType 1 (lossy JPEG preview, comp 7, 3 samples) that raw selection must skip.

## Affected Modules

| Module | Change Type | Description |
|--------|-------------|-------------|
| `core/Tiff.kt` | modify | `Reader`/`Entry` internal, numeric and bulk accessors, IFD collection for the raw reader |
| `core/LosslessJpeg.kt` | create | SOF3 decoder, predictors 1 to 7, 1 to 4 components, sequential fill |
| `core/DngRaw.kt` | create | Tag reading, validation, `Info`, raw row streaming (strips/tiles, comp 1/7, 8 to 16 bits) |
| `core/DngDevelop.kt` | create | Normalization, WB, demosaic/binning, colour, tone, gamma, ARGB rows, linear hook |
| `app/src/test/java/app/revela/core/` | create | `DngFixture.kt` (DNG writer + lossless JPEG test encoder), `LosslessJpegTest.kt`, `DngRawTest.kt`, `DngDevelopTest.kt`, `DngRealFilesTest.kt` |

## Required Context

| File | Why |
|------|-----|
| `plans/develop-raw/plan.md`, `plans/develop-raw/phases/phase-1.md`, `plans/develop-raw/phases/phase-2.md` | Gated scope; phase 2 consumes the hook and the not-decodable contract |
| `app/src/main/java/app/revela/core/Tiff.kt` | Reader to extend; `previews()`/`orientation()` must not change |
| `app/src/test/java/app/revela/core/TiffTest.kt` | Current in-test TIFF builder (`Builder`, `Bytes`) to generalize in `DngFixture.kt` |
| `app/src/main/java/app/revela/render/RawPreview.kt` | Read only: the `ByteSource` implementation returns 0 on IO errors, so short reads must mean "not decodable" |
| `app/src/main/java/app/revela/render/ExportProcessor.kt` (lines 100 to 145) | Read only: export decodes a full-size `Bitmap`; the row sink must fit that later |
| DNG Specification 1.4 / 1.6 (Adobe), chapters 5 and 6 ("Mapping Raw Values to Linear Reference Values", "Mapping Camera Color Space to CIE XYZ Space") | Exact formulas for black/white, CFA origin, illuminant interpolation, ForwardMatrix path |
| ITU T.81 Annex H (lossless mode) | Predictors, initial predictor, Huffman difference coding |

## Implementation Steps

### Step 1: Open the TIFF reader to the raw decoder

- **What**: In `Tiff.kt` change `private class Reader` and `private data class Entry` to `internal`; add `internal fun open(src): Reader?` (header check shared by the raw path; `previews()`/`orientation()` may keep their own header code untouched); add to `Reader`: `doubleAt(e, i)` covering BYTE, SHORT, LONG, SSHORT (8), SLONG (9), RATIONAL (5), SRATIONAL (10), FLOAT (11), DOUBLE (12); bulk `longs(e): LongArray` and `doubles(e): DoubleArray` that read the whole value block with one `src.read` (StripOffsets has 2268 entries on the Samsung file, LinearizationTable can have 65536); and `internal fun ifds(src): List<Ifd>` returning IFD0, its chain and each IFD's first-level SubIFDs, each as a tag map, with the same `MAX_IFDS`/`MAX_SUB_IFDS` guards.
- **Where**: `core/Tiff.kt`.
- **Authorized By**: phase 1 Includes "Raw IFD selection and tag reading on top of `core/Tiff.kt` (shared reader, `ByteSource`)".
- **Why**: DNG colour and level tags are rationals and arrays that `valueAt` cannot read today (it returns 0 for any other type).
- **Considerations**: values that point outside the file return null/empty (never throw); `TiffTest` must stay green unchanged.

### Step 2: Lossless JPEG decoder

- **What**: `internal object LosslessJpeg` with a decoder over a `ByteSource` byte range `[offset, offset+length)` read through a 64 KB buffered byte reader. Parse SOI, DHT (classes 0 only, up to 4 tables, possibly several tables per DHT segment), SOF3 (precision P 2..16, Y lines, X samples per line per component, Nf 1..4, all sampling factors 1x1), SOS (Ns == Nf, per-component table selector, Ss = predictor 1..7, Se 0, Ah 0, Al = point transform). Skip APPn/COM. Unsupported, so the whole file becomes not decodable: other SOF types, sampling factors other than 1x1, Al != 0, a DRI with a non-zero interval (none of the real files has one), Ns != Nf.
  - Entropy decoding: canonical Huffman per table (a 9-bit fast lookup plus slow path is enough), category SSSS 0..16, extra bits sign-extended per T.81 F.12, category 16 means difference 32768 with no extra bits (DNG convention). Byte stuffing `FF 00` removed; any other marker inside the scan before all samples are decoded is corrupt data.
  - Prediction per component, on that component's own previous samples: first sample of the scan `1 shl (P - 1)`; rest of the first line predictor 1 (left); first sample of each later line predictor 2 (above); elsewhere Ss: 1 Ra, 2 Rb, 3 Rc, 4 Ra+Rb-Rc, 5 Ra+((Rb-Rc) shr 1), 6 Rb+((Ra-Rc) shr 1), 7 (Ra+Rb) shr 1; result masked to 16 bits.
  - Output: `fun decode(..., sink: (lineIndex: Int, samples: IntArray /* X*Nf, interleaved c0 c1 ... */) -> Unit)` one JPEG line at a time with a two-line buffer. The caller maps samples to the segment sequentially (Step 3), which covers Nf=2 with X = width/2 (all four real files) and any other X*Nf by Y factorization the DNG writer chose.
- **Where**: `core/LosslessJpeg.kt` (new).
- **Authorized By**: phase 1 Includes "compression 1 and 7 (lossless JPEG decoder, predictors 1 to 7, multiple components as used by DNG tiles)".
- **Why**: a new file because it is a self-contained codec with its own test encoder; `Tiff.kt` stays a container reader.
- **Considerations**: the Leica and Ricoh rasters are a single 29.5 to 30 MB JPEG each, so the decoder must stream from the `ByteSource`, never copy the segment into one array. Errors throw an internal `DngRaw.NotDecodable` (Step 3), caught at the public boundary.

### Step 3: DNG tags, validation and raw row streaming

- **What**: `object DngRaw` with
  - `fun inspect(src: Tiff.ByteSource): Info?`. Requires DNGVersion in IFD0 (otherwise a CR2/NEF, which are also TIFF, would enter). Raw IFD = among IFD0 and its SubIFDs, NewSubFileType 0 (absent means 0) with Photometric 32803 (CFA) or 34892 (LinearRaw); the largest by pixel count if several. Reads from the raw IFD: width, height, BitsPerSample (8..16, all equal), SamplesPerPixel (1 for CFA, 3 for LinearRaw), PlanarConfiguration (1 or absent), SampleFormat (1 or absent), Compression (1 or 7), StripOffsets/StripByteCounts/RowsPerStrip or TileOffsets/TileByteCounts/TileWidth/TileLength, CFARepeatPatternDim (2 2), CFAPattern (exactly one 0, two 1, one 2), CFAPlaneColor (absent or 0 1 2), CFALayout (absent or 1), LinearizationTable, BlackLevelRepeatDim, BlackLevel, BlackLevelDeltaH/V, WhiteLevel (per sample, default `(1 shl bps) - 1`), ActiveArea (top, left, bottom, right; default whole image), DefaultCropOrigin/Size (x, y order; rationals floored; default whole active area; clamped inside it). From IFD0: Orientation (via `Tiff.orientation`), AsShotNeutral (required), ColorMatrix1 (required) and 2, CalibrationIlluminant1/2, CameraCalibration1/2 (default identity), AnalogBalance (default 1 1 1), ForwardMatrix1/2 (optional), BaselineExposure (default 0). Anything outside these rules returns null. `Info` exposes `cropWidth`, `cropHeight`, `orientation` and the internal fields Step 4 needs.
  - `internal fun rows(src, info, sink: (activeRow: Int, samples: ShortArray /* active width * spp */) -> Unit)` streaming active-area rows top to bottom. Strips: compression 1 reads each strip's rows (8 bits as bytes, 16 bits in file byte order, 9 to 15 bits as an MSB-first bit stream with each row starting on a byte boundary); compression 7 decodes the strip's JPEG and fills sequentially. Tiles: decode one tile row band (all tiles across) into a `tileLength x imageWidth*spp` `ShortArray`, then emit its rows; tiles crossing the right or bottom edge are decoded whole and cut. Rows outside ActiveArea are skipped without being emitted.
  - `class NotDecodable` (internal exception) for corrupt or truncated data (short read, segment past end of file, JPEG sample count different from the segment size). Public entry points catch it, plus `IndexOutOfBoundsException`, and report "not decodable"; never catch `OutOfMemoryError`.
- **Where**: `core/DngRaw.kt` (new).
- **Authorized By**: Requirement "Decode the raw image of a DNG: IFD selection ... orientation"; phase 1 Includes "Strips and tiles", "Linearization, black and white levels, active area, default crop, orientation value"; acceptance "Unsupported compression or photometric returns not decodable without throwing".
- **Why**: the gate and the raw layout are the part phase 2 needs to decide "develop or fall back"; keeping them apart from colour lets the exact-value tests target raw samples directly.
- **Considerations**: the "not decodable" contract has two moments: `inspect` returns null (cheap, header only, phase 2 uses it to decide), and `DngDevelop.develop` returns `false` if data turns out corrupt mid-stream; rows already sent to the sink must then be discarded by the caller. Lossy DNG (34892), JPEG XL (52546), deflate/float (8, SampleFormat 3) all fail the compression/format checks. DefaultScale other than 1 is ignored. From the opcode lists only GainMap (OpcodeList2, id 9) is applied, every other opcode is ignored (Reality Check, decision of 25-Dec-2026).

### Step 4: Normalization, white balance and colour matrix

- **What**: in `core/DngDevelop.kt`:
  - Normalize per sample, in active-area coordinates (the CFA and BlackLevel patterns are anchored at the ActiveArea origin, as the DNG SDK and dcraw do): `v = lin(raw)`, with `lin` the LinearizationTable lookup clamped to its last entry, else identity; `black = BlackLevel[(r % rr)][(c % rc)][s] + DeltaV[r] + DeltaH[c]`; `n = (v - black) / (white[s] - black)`.
  - White balance before demosaic, like dcraw: multipliers `m_i = (1 / AsShotNeutral_i) / min_j(1 / AsShotNeutral_j)`, then clip each sample to `[0, 1]`. This is the highlight clipping: saturated pixels become neutral white.
  - Colour (pure functions on `DoubleArray(9)`, computed once per develop call), DNG spec chapter 6:
    - Illuminant temperatures from a fixed table of the EXIF LightSource codes (17 A 2856 K, 21 D65 6504 K, 20 D55 5503 K, 22 D75 7504 K, 23 D50 5003 K, 24 ISO studio tungsten 3200 K, 18 B 4874 K, 19 C 6774 K, 1/4/9 5500 K, 10 6500 K, 11 7500 K, 3 2850 K, 12 6430 K, 13 5000 K, 14 4150 K, 15 3450 K, 2 4150 K). One matrix only when ColorMatrix2 is absent or an illuminant is unknown (0, 255) or both temperatures are equal.
    - Weight `g = (1/T - 1/T2) / (1/T1 - 1/T2)` clamped to `[0, 1]`, whatever the order of the two illuminants (Samsung lists D65 first). CM, CC and FM are interpolated with the same `g`.
    - White point: start from D50 xy (0.3457, 0.3585), iterate `T = cct(xy)`, `XYZtoCamera = AB * CC(g) * CM(g)`, `XYZ = inverse(XYZtoCamera) * AsShotNeutral`, `xy = XYZ / sum`, until the change is below 1e-7 or 30 iterations. `cct` uses McCamy's formula: it only drives the interpolation weight and its error is around 2 K across 2856 to 6504 K, the range of every real file.
    - Without ForwardMatrix: `CameraToPCS = Bradford(xy -> D50) * inverse(XYZtoCamera)`. With ForwardMatrix: `ReferenceNeutral = inverse(AB * CC(g)) * AsShotNeutral`, `CameraToPCS = FM(g) * diag(1 / ReferenceNeutral) * inverse(AB * CC(g))`.
    - Output matrix on white-balanced camera RGB: `M = XYZ_D50_to_linear_sRGB * CameraToPCS * diag(AsShotNeutral / mmin)`, then each row scaled to sum 1, so camera white `(1, 1, 1)` after WB maps to sRGB white exactly (same normalization as dcraw's `rgb_cam`). XYZ D50 to linear sRGB is the Bradford-adapted matrix (3.1338561 -1.6168667 -0.4906146 / -0.9787684 1.9161415 0.0334540 / 0.0719453 -0.2289914 1.4052427).
  - A singular matrix makes `inspect` return null.
- **Where**: `core/DngDevelop.kt` (new), `internal` colour functions so tests can reach them.
- **Authorized By**: Requirement "Neutral development: normalize to 0..1, ... white balance from AsShotNeutral, camera to sRGB through ColorMatrix/ForwardMatrix (illuminant interpolation by the as-shot white), highlight clipping"; phase 1 Includes, colour bullet.
- **Why**: these are the DNG spec formulas; nothing is added beyond what the requirement names.
- **Considerations**: LinearRaw goes through the same normalization, WB and matrix, without demosaic. ProfileHueSatMap, ProfileLookTable and dual-illuminant profiles beyond matrix interpolation stay out (plan Out of Scope); the Pixel file carries them.

### Step 5: Half-size binning and full-size demosaic

- **What**:
  - Half (screen): output `cropWidth / 2 x cropHeight / 2`. Each output pixel takes the 2x2 block at `crop origin + (2x, 2y)`: R, the mean of the two G, B, using the CFA phase at that position (any of the four phases). This is what `dcraw_emu -h` does, so it is also the comparison path. LinearRaw: mean of the 2x2 block per channel.
  - Full (export): output `cropWidth x cropHeight` with Malvar-He-Cutler gradient-corrected linear interpolation (5x5 fixed kernels, one pass). It runs on the normalized, white-balanced, clipped mosaic in a 5-row float ring of `cropWidth + 4` samples; neighbours outside the crop come from the active area when present (Pixel has an 8 px margin), otherwise mirrored with period 2 so the CFA colour is kept. Results clamped to `[0, 1]`.
- **Where**: `core/DngDevelop.kt`.
- **Authorized By**: phase 1 Includes "Demosaic of 2x2 Bayer patterns (any of the four phases), LinearRaw passthrough" and "Half-size output (for screen) and full output (for export), both streaming row by row or by tiles".
- **Why**: algorithm choice by measurement (pixel4a, AHD full render from LibRaw used as ground truth, re-mosaiced RGGB, two 1000x1400 crops, 8-bit sRGB): bilinear mean abs error 1.25 / 2.06 levels, 2.45 / 7.16 on the top 10 % gradient pixels; MHC 1.02 / 1.63, 1.57 / 4.49 on edges. MHC removes about 35 % of the edge error of bilinear at the same structural cost (one pass, fixed kernels, a 5-row window). PPG (LibRaw `-q 2`) is closer to AHD (0.74 mean, 1.63 edges vs AHD) but needs three dependent passes, which complicates row streaming for little gain at export scale.
- **Considerations**: MHC overshoots on hard edges, hence the clamp. No full-resolution buffer: the ring plus one ARGB output row.

### Step 6: Base tone, sRGB gamma, ARGB output and the phase 2 hook

- **What**: public `fun develop(src: Tiff.ByteSource, info: DngRaw.Info, half: Boolean, sink: (y: Int, argb: IntArray) -> Unit, linear: LinearHook? = null): Boolean`, with `fun interface LinearHook { fun apply(rgb: FloatArray, pixels: Int) }` receiving each row as interleaved linear sRGB floats. Per pixel, after the matrix: multiply by `2^BaselineExposure` (DNG intent: the Pixel is shot 0.9 EV under on purpose), call `linear` on the row if not null, clamp to `[0, W]` with `W = 2^max(BaselineExposure, 0)`, then one LUT of 16384 entries over `[0, W]` (linear interpolation between entries) that applies the base tone curve, the extended Reinhard shoulder `y = x * (1 + x / W^2) / (1 + x)`, and the sRGB transfer function, rounded to 8 bits; pack `0xFF000000 or (r shl 16) or (g shl 8) or b`.
  - When `W == 1` the shoulder is the identity, so files with no positive BaselineExposure get plain sRGB gamma; files with headroom keep their highlights instead of clipping them after the exposure lift.
  - An `internal` variant (or internal parameter on an internal overload) skips BaselineExposure and the shoulder; it exists only for the LibRaw comparison (Step 8), because LibRaw applies neither.
  - Returns `false` (after catching `NotDecodable`/`IndexOutOfBoundsException`) when the data turns out corrupt.
- **Where**: `core/DngDevelop.kt`.
- **Authorized By**: Requirement "a base tone curve and sRGB gamma, to 8-bit ARGB"; phase 1 Includes "A parameter hook for the phase 2 linear controls, with neutral values that leave the output unchanged" (null hook == neutral, byte-identical).
- **Why**: the hook sits where phase 2's Exposure, Shadows, Highlights, Contrast, Temperature and Tint can all act on linear data (Temperature/Tint as a 3x3 on linear sRGB); Structure is on the developed output, so it needs nothing here. No parameter class is created because phase 1 has no parameters of its own.
- **Considerations**: the tone shape is a look choice not fixed by the plan (see Reality Check); it is one LUT builder, cheap to change in phase 2.

### Step 7: Synthetic fixtures and unit tests

- **What**:
  - `DngFixture.kt` (test sources): a DNG writer generalizing `TiffTest.Builder`: both byte orders, entries of any type and count with out-of-line values, IFD0 or SubIFD raw, strips or tiles, compression 1 (8, 16 and bit-packed 10/12/14 bits) or 7, and the DNG tags of Step 3 with defaults that give a valid file. A `ByteArray` `Tiff.ByteSource` (same shape as `TiffTest.Bytes`; `TiffTest` stays untouched). A lossless JPEG test encoder: given samples, P, Nf, X, Y and predictor 1..7, it writes SOI, one DHT built from the actual difference categories (canonical code lengths from frequencies, limited to 16 bits), SOF3, SOS, the entropy data with byte stuffing and category 16, and EOI.
  - `LosslessJpegTest.kt`: round trip exact for predictors 1..7 x Nf 1 and 2 x P 8, 12, 14, 16, including a difference of 32768; truncated data and a stray marker throw `NotDecodable`; DRI or Al != 0 rejected.
  - `DngRawTest.kt`: exact raw rows for: uncompressed strips at 8, 12, 14, 16 bits; uncompressed tiles with partial edge tiles; lossless JPEG strips (Nf 2, X = width/2) and tiles; LinearRaw 3 samples; ActiveArea skipping; big-endian file; raw in IFD0 vs SubIFD with a SubfileType 1 preview present (must be skipped); `inspect` returns null without throwing for compression 34892, 52546, 8, Photometric 2, PlanarConfiguration 2, a 2x2 pattern with two R, missing DNGVersion, missing AsShotNeutral, offsets past the end of file; `develop` returns false on a truncated strip.
  - `DngDevelopTest.kt`: normalization exact for a LinearizationTable, per-cell 2x2 black levels and DeltaH/V (anchored at the ActiveArea origin); half output assigns R/G/B correctly for all four CFA phases (distinct flat values per CFA cell, identity-like colour setup); full MHC reproduces a flat field exactly and a horizontal ramp within 1e-5 inside the crop; colour functions: McCamy at A and D65 within 5 K, weight 1 at T1 and 0 at T2 for both illuminant orders, the iterated white converges, a neutral patch gives `R == G == B` (within 1 level) in both the ColorMatrix-only and ForwardMatrix paths; null hook output byte-identical to a hook that does nothing to the data, a hook doubling values brightens; tone LUT monotone, `f(0) = 0`, `f(W) = 255`, identity shoulder when `W == 1`; dimensions equal the default crop (full) and half of it (half).
- **Where**: `app/src/test/java/app/revela/core/`.
- **Authorized By**: Deliverables "Test encoder for lossless JPEG and a tiny DNG builder in test sources", "Unit tests for every decoder path and colour step"; acceptance "Synthetic fixtures decode to the exact expected raw values (...)".
- **Why**: the real files only exercise predictor 1, Nf 2 and no linearization; synthetic fixtures are the only way to pin the other required paths exactly.
- **Considerations**: keep fixtures tiny (a few pixels to 64x64) so the suite stays fast.

### Step 8: Opt-in real-file comparison against LibRaw

- **What**: `DngRealFilesTest.kt` reads `System.getenv("REVELA_DNG_SAMPLES")`; when unset or the directory is missing it calls `org.junit.Assume.assumeTrue(false)` (reported as skipped). For every `<name>.dng` with a `ref_<name>.ppm` next to it:
  1. `inspect` is not null; `cropWidth x cropHeight` equals the DefaultCropSize listed in the table above.
  2. Half development in reference mode (no BaselineExposure, no shoulder) against the LibRaw half render cropped at `DefaultCropOrigin / 2` with size `DefaultCropSize / 2` (LibRaw writes the active area: pixel4a 2016x1512, ricoh 3010x2012, leica 2992x2000, samsung 2016x1134). Metrics per channel on 0..255: mean absolute difference (MAD) and mean signed difference (bias). Framing check: MAD at offsets dx, dy in -1..1 is smallest at (0, 0).
  3. Full development (reference mode) streamed, 2x2 box averaged on the fly against the half output of step 2 (MAD per channel): verifies demosaic and framing of the export path without a 72 MB reference.
  4. Neutral (non-reference) half development is also run and its mean per channel reported, not asserted, so the PR shows the effect of BaselineExposure and the shoulder.
  - Numbers go to `app/build/reports/dng-compare.txt` and stdout. Command: `REVELA_DNG_SAMPLES=$HOME/.opencode/workspace/temp/opencode-work/dng ./gradlew testGithubDebugUnitTest --tests app.revela.core.DngRealFilesTest --rerun`. No Gradle change: Gradle passes the client environment to the test JVM; `--rerun` is needed because an environment change alone does not invalidate the test task. Heap need: one half output (6 MP ints, 24 MB) plus one PPM (18 MB), inside the default 512 MB test worker.
  - References must be regenerated first, outside the repo, with fixed flags (see Reality Check): `dcraw_emu -w -o 1 -h -W -g 2.4 12.92 -H 0 -Z ref_<name>.ppm <name>.dng`. The test KDoc records this command.
  - Threshold procedure: write the test with the asserts for steps 1 and 2-framing only; run; record the MAD/bias table. If any channel MAD exceeds 8 levels, treat it as a defect and investigate before fixing anything (for a colour-model suspicion, a local, uncommitted run with a single D65 matrix and no ForwardMatrix tells model difference from bug); report the numbers to the Maintainer. Then set one constant `MAX_MAD = ceil(max measured MAD over files and channels) + 1` and `MAX_FULL_VS_HALF_MAD` the same way, add both asserts, rerun green, and quote the table in the PR.
- **Where**: `app/src/test/java/app/revela/core/DngRealFilesTest.kt`.
- **Authorized By**: DoD "The four real DNGs develop with neutral settings close to LibRaw output: same framing, mean per-channel difference within the threshold set in phase 1"; Deliverable "Opt-in real-file test against LibRaw renders, with the threshold fixed from measurements"; Testing Strategy "Opt-in local test ... skipped when the files are not present, with numbers quoted in the PR".
- **Why**: LibRaw is the agreed reference; half size compares like with like (`-h` bins 2x2, no demosaic).
- **Considerations**: the PPM reader is a few lines in the test (P6, maxval 255). In CI the variable is unset, so the test is skipped and the verify command stays offline.

## Testing Plan

**Primary Verify Command**: `./gradlew testGithubDebugUnitTest testFdroidDebugUnitTest lintGithubDebug compileGithubDebugAndroidTestKotlin`

### Additional Checks (optional)

- Lint not above the baseline of 48.
- Opt-in comparison (local, after regenerating references): `REVELA_DNG_SAMPLES=$HOME/.opencode/workspace/temp/opencode-work/dng ./gradlew testGithubDebugUnitTest --tests app.revela.core.DngRealFilesTest --rerun`, table from `app/build/reports/dng-compare.txt` into the PR.
- `LayerIdentityTest` golden CRC unchanged (covered by the primary command; no render code is touched).

## Rollback Strategy (optional)

N/A: new files plus visibility and accessor additions in `Tiff.kt`; nothing in the app calls them in this phase, so reverting the commit is the rollback.

## Reality Check (optional)

- **Decided 25-Dec-2026 (user): GainMap is IN phase 1.** Option (b): parse OpcodeList2, apply every GainMap opcode (id 9, honouring Top/Left/Bottom/Right, Plane, Planes, RowPitch, ColPitch, MapPoints, MapSpacing, MapOrigin) by bilinear interpolation of the map, after normalization and before demosaic. Skipped in the LibRaw reference mode, since LibRaw does not apply it. WarpRectilinear and every other opcode stay out. Synthetic fixtures cover a non-flat map; the Pixel 4a real test checks the corner to centre ratio against the embedded preview gets close to 1 (number reported in the PR).
- **The existing LibRaw references are not usable as they are.** They were rendered with `-w -o 1 -h -Z`, which keeps LibRaw's auto-brightening (no `-W`) and the BT.709 gamma (default `-g 2.222 4.5`). Measured on pixel4a: mean levels 38/38/36 for the existing file vs 51/51/48 with `-W -g 2.4 12.92`. Step 8 regenerates them (outside the repo) before measuring.
- **What "close to LibRaw" compares.** LibRaw applies neither BaselineExposure nor a base tone curve, so the thresholded comparison uses the reference mode (matrix, WB, clipping, sRGB gamma); the neutral output with exposure and shoulder is reported, not thresholded. Part of the remaining difference will be colour model, not defect: hypothesis, unverified, that LibRaw uses one embedded ColorMatrix without illuminant interpolation and ignores ForwardMatrix (Pixel and Samsung have ForwardMatrix). The full path is checked against the half path rather than against a full LibRaw render (which uses AHD, a different demosaic).
- **Base tone curve shape is a look choice the plan does not fix.** This plan uses BaselineExposure plus an extended Reinhard shoulder (identity when there is no positive BaselineExposure), with no S contrast, so the neutral development will look flatter than the camera JPEG. It becomes phase 2's "neutral Develop". If the user wants a contrastier default, it is a change to one LUT builder.

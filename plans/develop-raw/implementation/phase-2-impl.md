---
type: planning
entity: implementation-plan
plan: "develop-raw"
phase: 2
status: draft  # draft | active | completed | revised
created: "2026-12-25"
updated: "2026-12-25"
---

# Implementation Plan: Phase 2 - Develop tool

> Implements [Phase 2](../phases/phase-2.md) of [develop-raw](../plan.md)

## Approach

Add one layer type, `Edit.Develop`, and make the editor's base image a function of the visible stack: when the visible stack (hidden layers removed, working edit included) contains a Develop layer, the base is the raw developed by phase 1 with that layer's controls; otherwise the base is exactly today's base. Nothing else in the render chain changes: `PreviewRender.render`, `ThumbRender`, the looks carousel and `ExportProcessor` keep receiving a `BaseImage` and a stack, and `FramePipeline` treats Develop as a no-op except for Structure.

Where each control acts (Snapseed order and names, [answer/6312515](https://support.google.com/snapseed/answer/6312515)):

| Control | Range | Stage | Why |
|---|---|---|---|
| Exposure | -2..2 EV | `LinearHook`, multiply by 2^ev | Same range as Tune's Exposure (`EffectiveAdjustments.rangeFor`); in linear light an EV is an exact gain, and highlights above the headroom are still available before the clamp |
| Shadows | -1..1 | `LinearHook`, luminance-weighted gain below middle grey | Lifting shadows from 14-bit linear data is the point of developing the raw; doing it after the 8-bit LUT would only stretch quantized values |
| Highlights | -1..1 | `LinearHook`, luminance-weighted compression or expansion near and above the headroom `w` | Negative values recover the range between 1 and `w` that the base curve's shoulder otherwise squeezes |
| Contrast | -1..1 | `LinearHook`, S-curve on log2 luminance around 0.18, applied as a per-pixel luminance ratio | Hue-preserving and on scene values |
| Temperature | -1 cool .. +1 warm | `LinearHook`, diagonal gain in linear sRGB | See below |
| Tint | -1 green .. +1 magenta | `LinearHook`, diagonal gain in linear sRGB | Same convention as the White balance tool |
| Structure | -1..1 | `FramePipeline`, `FrameMath.applyDetails(pixels, w, h, structure, 0f)` on the 8-bit output | Spatial local contrast is not a per-row operation; the hook only sees one row. Reusing Details' structure gives the same look at every output scale the Details layer already handles |

The six -1..1 ranges match Tune and `ToolParams` (`TONAL`, `WHITE_BALANCE`, `DETAILS` use -1..1); Snapseed shows -100..+100 for every Develop control, which is the same span written as a percent, so revela keeps its own decimal convention (`ParamFormat.DECIMAL_PARAMS`) instead of introducing a percent one for this tool. Exposure keeps Tune's -2..2 so "+1.0" means one stop in both tools.

Temperature and Tint are relative to the as-shot white, not absolute kelvin. The phase 1 matrix already maps the as-shot neutral to D65 white, so the hook only needs a relative shift: Temperature computes the linear sRGB white of the Planckian illuminant at mired = 153.8 - 100 * v (v = +1 gives about 18 600 K, v = -1 about 3 900 K) and multiplies each channel by white_D65 / white_T, renormalized to keep luminance; Tint multiplies green by 2^(-0.35 * v) and renormalizes luminance. The constants are a starting point tuned on the emulator against the four samples; tests pin the direction, not the constants. This avoids exposing the as-shot xy from `DngDevelop.colorMatrices`, which the earlier sketch needed.

Speed: measured on the JVM (desktop Ryzen, warm second run), half development takes 190 ms (Samsung 4032x2268), 570 ms (Pixel 4a), 743 ms (Leica), 753 ms (Ricoh); full takes 386 to 1233 ms. A phone is slower (estimate, not measured: 3x to 5x), so redeveloping on every slider move is out. The tool develops the half raw ONCE per photo into a cache of linear rows, captured inside the existing `LinearHook` before any control, box-downscaled to at most `PreviewRender.PREVIEW_MAX_SIDE` (1440) on the long side: 1440x1078 floats x 3 is about 18.6 MB for the Pixel 4a, 1440x960 for Ricoh and Leica. A slider move replays hook + clamp + LUT + orientation on the cache, which is one pass over 1.5 Mpx. Half (not full) is the source because half is already 2008 to 3000 px on the long side, more than 1440, and binning gives a cleaner image than demosaic plus downscale.

Framing: the developed image is exactly DefaultCrop (phase 1). Measured embedded previews against DefaultCrop aspect:

| File | DefaultCrop | Preview `Tiff.previews` would serve | Aspect |
|---|---|---|---|
| pixel4a | 4016x3008 (1.3351) | 672x504 JPEG (1.3333) | 0.13 % apart, under 1 px at 672 |
| Samsung_G935F | 4032x2268 | none | n/a |
| ricoh_gr3 | 6000x4000 | first entry 6112x4064 is the lossless raw strip (comp 7, starts with FFD8), second is a 6000x4000 JPEG | equal for the JPEG |
| leica_m240c | 5976x3992 (1.4970) | first entry 5984x4000 is the lossless raw strip, second a 160x120 thumbnail (1.3333) | 11 % apart |

Every position in the stack (crop, points, text, masks) is stored as a fraction of the canvas, so a base with a slightly different aspect keeps every edit at the same relative place. Develop is normally applied first (auto-open on a RAW with no session), so the only case where earlier edits move is adding Develop to an old session whose preview had a different aspect; that is accepted and documented, not corrected (correcting would mean rewriting fractions in every layer type). The developed base also applies `info.orientation` with `ExifOrientation`, like the preview path.

Stack rules: at most one Develop, always at index 0, never moved, never masked, never copied into styles, never pasted (it is part of the photo's base, like geometry, which paste also does not copy). Hidden Develop means preview base. A neutral Develop is a real layer (it switches the base), so `hasVisibleEffect` stays true. The insertion slot cannot fall below it because `insertAfter` always inserts after a row and there is no "insert at the bottom" row; the only path that could put a layer at index 0 is `place` and `paste`, both handled in Step 2.

A DNG with no usable preview but a decodable raw (Samsung, and probably Ricoh and Leica, see Reality Check) gets the neutral development as its base whenever the visible stack has no Develop, and opens straight into Develop. This is the only case where a session without Develop renders the raw, and it only affects files that do not open at all today.

## Affected Modules

| Module | Change Type | Description |
|--------|-------------|-------------|
| `app/src/main/java/app/revela/core/EditStack.kt` | modify | `Tool.DEVELOP`, `Edit.Develop`, Develop placement in `place`, `paste`, load normalization |
| `app/src/main/java/app/revela/core/DevelopControls.kt` | create | Pure `LinearHook` for the six linear controls |
| `app/src/main/java/app/revela/core/DngDevelop.kt` | modify | Expose the tone step (headroom, LUT, row to ARGB) so the cache can replay it; `develop` output unchanged |
| `app/src/main/java/app/revela/render/DevelopBase.kt` | create | Per-photo cache: one half development, replay to a `BaseImage`, full-size export path |
| `app/src/main/java/app/revela/core/FramePipeline.kt` | modify | `is Edit.Develop` branch (Structure only), not maskable |
| `app/src/main/java/app/revela/core/ToolParams.kt`, `ParamFormat.kt`, `EffectiveAdjustments.kt`, `StyleLayers.kt`, `StackClipboard.kt` | modify | Swipe params, decimal format, exhaustive `when`s, style and clipboard exclusion |
| `app/src/main/java/app/revela/render/PreviewRender.kt`, `RawPreview.kt` | modify | Skip undecodable preview candidates; report "raw, no preview, decodable" |
| `app/src/main/java/app/revela/render/ExportProcessor.kt` | modify | Full-size developed base when the visible stack has Develop |
| `app/src/main/java/app/revela/MainActivity.kt`, `EditorTools.kt`, `ToolBars.kt`, `EditorWidgets.kt`, `ParamSwipeOverlay.kt`, `Tutorials.kt` | modify | Base selection, tool panel and gesture, menu entry for RAW only, auto-open, labels |
| `app/src/main/res/values/strings.xml`, `values-es/strings.xml` | modify | `tool_develop`, `develop_failed` |
| `app/src/test/java/app/revela/core/DevelopStackTest.kt`, `DevelopControlsTest.kt`, `DevelopBaseTest.kt` | create | Rules, control directions, cache equals direct development |

## Required Context

| File | Why |
|------|-----|
| `plans/develop-raw/plan.md`, `phases/phase-2.md`, `implementation/phase-1-impl.md` | Compatibility rule, scope, phase 1 API and memory model |
| `app/src/main/java/app/revela/core/DngDevelop.kt` (l.17-82, 575-645) | `develop`, `LinearHook`, `emitRow`, `buildLut`, headroom `w` |
| `app/src/main/java/app/revela/core/EditStack.kt` (l.1-60, 590-1160) | `Tool`, `Edit`, `apply`/`place`/`applyAll`/`applyStyle`/`paste`/`removeTool`/`reset`, JSON (`classDiscriminator = "type"`, no `encodeDefaults`) |
| `app/src/main/java/app/revela/core/FramePipeline.kt` (l.53, 172-296) | `isMaskable`, per-edit `when` |
| `app/src/main/java/app/revela/core/StyleLayers.kt`, `StackClipboard.kt` | Style and copy filters |
| `app/src/main/java/app/revela/render/PreviewRender.kt` (l.32-130, 150-165) | `decode`, `decodeRaw`, `cannotOpenMessage` |
| `app/src/main/java/app/revela/render/RawPreview.kt` | `open`, `isRaw`, the `ByteSource` over a `ContentResolver` |
| `app/src/main/java/app/revela/render/ExportProcessor.kt` (l.40-200) | Base decode at full size, halving retry (#160) |
| `app/src/main/java/app/revela/MainActivity.kt` (l.555-565, 850-1000, 1117-1135, 1229-1290, 1417-1470, 1536-1600, 1659-1680, 3590-3612, 4860-4880, 6150-6230) | `base` state, `openTool`, `flushThumb`, `renderStack`, `revertAll`, picker, initial load, render effect, `ParamSwipeOverlay`, Details panel as the template, layers sheet callbacks |
| `app/src/main/java/app/revela/EditorTools.kt`, `ToolBars.kt` (l.193-240), `ParamSwipeOverlay.kt` (l.40-130) | Tool enum, labels, reopen, catalog, swipe labels |
| `app/src/test/java/app/revela/core/LayerIdentityTest.kt`, `PasteStackTest.kt`, `ApplyStyleTest.kt`, `ToolParamsTest.kt`, `TutorialsTest.kt`, `DngRealFilesTest.kt` | Invariants that must keep passing and the opt-in real-file harness |

## Implementation Steps

### Step 1: Confirm how DNGs reach the base on the emulator today

- **What**: Before coding, push the four samples to MediaStore on the emulator, open each through "Open photo" (multi-select picker, then "Done"), and read logcat tag `revela`: `decode bounds=... mime=...` means `BitmapFactory` decoded the DNG itself (Skia's raw codec), `decode raw previa WxH` means the #67 path, `ni imagen conocida ni previa` or a `raw_no_preview` snackbar means it does not open. Record per file which path ran and the base size.
- **Where**: emulator, no code.
- **Authorized By**: phase acceptance "a session without Develop renders exactly as before"; plan context "since #67 revela opens a DNG through its embedded preview".
- **Why**: The compatibility rule protects today's base, so the plan must know what today's base is. On the JVM, ImageIO cannot read the comp 7 strip that `RawPreview.open` returns first for Ricoh and Leica, and `open` does not try the next candidate; whether Android behaves the same is a hypothesis this step settles.
- **Considerations**: If a file already opens through `BitmapFactory`, its no-Develop base stays that and Step 5's fallback never runs for it. Adjust Step 5 only if the log contradicts the table in Approach.

### Step 2: `Edit.Develop` and its stack rules

- **What**: Add `Tool.DEVELOP = "develop"` and `@Serializable @SerialName("develop") data class Develop(exposure, shadows, highlights, contrast, structure, temperature, tint)`, every field `Float = 0f` so missing fields decode as neutral and old sessions without it decode unchanged; `toolId = Tool.DEVELOP`; no `hasVisibleEffect` override. In `EditStack`: `place` puts a Develop at index 0 (replacing an existing Develop in place and keeping its id; with a step open the same, and the id joins `stepAnchors`), ignoring `insertAfter`; `paste` drops Develop from the source in both modes and, in Replace, keeps the target's Develop and its id at index 0 (Insert never touches it because the slot inserts after a row and the no-slot case appends); construction from JSON and `reset` normalize: keep the first Develop, move it to index 0 with its id, drop extra ones. `StyleLayers.reusable` and `shareable` exclude `Edit.Develop`; `StackClipboard.save` stores the stack without it. `FramePipeline.isMaskable` returns false for it. Fix every exhaustive `when` the compiler reports (`EffectiveAdjustments` l.46 list of non-Tune edits, labels, `toolForLayer`, `layerReopen` -> open Develop).
- **Where**: `core/EditStack.kt`, `core/StyleLayers.kt`, `core/StackClipboard.kt`, `core/FramePipeline.kt`, `core/EffectiveAdjustments.kt`, `EditorTools.kt`.
- **Authorized By**: phase scope "Edit.Develop ... persisted with defaults on every field" and "at most one Develop layer, always at the bottom, not movable, re-editable from the edits list, excluded from styles".
- **Why**: Every rule lives where the stack already enforces its others, so undo, Revert all (`reset(emptyList())`), hidden layers and the layers sheet need no new code: undo restores a snapshot without Develop and the base follows; Revert all removes it.
- **Considerations**: No layer reordering exists (the only `onMove` is for custom styles), so "not movable" needs no UI guard. The layers sheet must not offer the mask action on the Develop row (`LayerList` already reads `isMaskable`). The `LayerIdentityTest` golden CRC must stay unchanged: legacy sessions carry no Develop and `FramePipeline` is untouched for them.

### Step 3: Linear controls as a pure hook

- **What**: `core/DevelopControls.kt`: `fun hookFor(d: Edit.Develop, headroom: Float): DngDevelop.LinearHook?`, null when the six linear fields are all zero (so neutral Develop goes through the exact phase 1 code path). Per pixel, in this order: white balance gains (Temperature, Tint), Exposure gain, then Contrast, Shadows and Highlights as a single luminance ratio `Y' / Y` (Y from linear sRGB, Rec. 709 weights), with Highlights acting between 0.5 and `headroom` so -1 brings values back under the clamp.
- **Where**: new `core/DevelopControls.kt`.
- **Authorized By**: plan guiding decision "applied at decode time on linear data (Structure on the developed output)"; acceptance "each control moves the image in the expected direction".
- **Why**: Pure Kotlin on `FloatArray` rows, testable on the JVM with synthetic rows and against the real samples.
- **Considerations**: The ratio form preserves hue and avoids per-channel clipping shifts. Pixels with Y near 0 use ratio 1. Clipped sensor highlights are neutral after the phase 1 clip, so Temperature on blown areas tints them; accepted, same as Snapseed's behaviour on clipped skies (not verified).

### Step 4: Replayable tone step and the develop cache

- **What**: In `DngDevelop` make `buildLut` and `lutAt` internal and add `internal fun headroom(info): Double` (the existing `2^max(BE, 0)`) and `internal fun toneRow(rgb, n, headroom, lut, argb)` holding the clamp + LUT loop that `emitRow` runs now; `emitRow` calls it, so `develop` output is bit-identical (the phase 1 tests prove it). New `render/DevelopBase.kt`: `class DevelopBase(info, src opener)` with `suspend fun prepare()` running one `develop(half = true)` whose hook copies each row into a scratch buffer and whose sink commits it with `y`, box-averaging into a linear `FloatArray` cache of at most 1440 px on the long side; `fun base(d: Edit.Develop?): BaseImage` copies each cached row, applies `hookFor(d)`, `toneRow`, and orientation; results memoized by the last `Edit.Develop` value. `fun exportBase(maxSide)` runs `develop(half = false)` (or `half = true` when the export retry asks for half the side) with `hookFor(d)` straight into an `IntArray`, then orientation.
- **Where**: `core/DngDevelop.kt`, new `render/DevelopBase.kt`.
- **Authorized By**: phase scope "Base image selection in PreviewRender, ThumbRender and ExportProcessor: developed raw when the stack has a Develop layer".
- **Why**: Measured half development is 0.2 to 0.8 s on desktop JVM, so it runs once per photo; a slider move replays only the per-pixel tail.
- **Considerations**: Cache equality: a test checks that `base(d)` equals `develop(half = true, hookFor(d))` downscaled the same way, within 1 level per channel (the box average happens before the hook, which is non-linear, so equality is approximate; the tolerance is the contract). Memory at export: Ricoh 6000x4000 is a 96 MB `IntArray`, the same size today's 6000x4000 JPEG preview decodes to, and phase 1 streams rows, so the peak does not grow; the existing #160 retry covers OOM. `DevelopBase` is dropped when the photo changes.

### Step 5: Base selection and opening DNGs without a usable preview

- **What**: `RawPreview.open` skips a candidate whose bytes `BitmapFactory` cannot bound-decode and tries the next (so Ricoh gets its 6000x4000 JPEG, Leica its 160x120 thumbnail if Step 1 shows the strip fails); `Tiff.previews` stays untouched. `PreviewRender` gains `fun rawInfo(resolver, uri): DngRaw.Info?` (`DngRaw.inspect` over the existing `ByteSource`). On load in `MainActivity` (initial load and picker): decode as today; if that fails and `rawInfo` is non-null, the photo opens with `DevelopBase` and its neutral base instead of the `raw_no_preview` message; `raw_no_preview` stays for raws that neither have a preview nor decode. In the render effect, the base for a frame is `developBase.base(develop)` when `renderStack()` (visible, with the working edit) has a Develop, the neutral developed base when the photo has no preview, else today's `base`. `originalBitmap` (the Original eye) stays the base with no stack. `flushThumb` and the looks carousel take the same selected base. `ExportProcessor.export` gets the Develop from the visible stack and, when present and `inspect` succeeds, uses `DevelopBase.exportBase` instead of `RawPreview.open`.
- **Where**: `render/RawPreview.kt`, `render/PreviewRender.kt`, `render/ExportProcessor.kt`, `MainActivity.kt`.
- **Authorized By**: phase scope "Base image selection ..." and "A DNG with no usable preview but a decodable raw opens and goes to Develop"; excludes "changing how sessions without a Develop layer render".
- **Why**: One selection rule, applied where the base is consumed, keeps thumbnails, carousel, preview and export consistent.
- **Considerations**: The preview-candidate skip changes rendering only for files that failed to decode before, so it does not break the compatibility rule. If decoding the raw fails mid-way (`develop` returns false), show `develop_failed` and keep the preview base; the layer stays in the stack so the session is not lost. `prepare()` runs on `Dispatchers.Default` with a progress state; until it ends, the preview shows the previous base.

### Step 6: Develop tool UI

- **What**: `EditorTool.DEVELOP(Tool.DEVELOP)` with label `R.string.tool_develop` ("Develop" / "Revelar"); catalog entry first in `toolCatalog()` but `ToolsGrid` and the favourites bar filter it out unless the open photo is a RAW (`rawInfo != null`, computed once at load and kept as state; `RawPreview.isRaw` is not enough because it only checks the TIFF header). Panel modelled on the Details panel: seven sliders in Snapseed order, `workingEdit` as `Edit.Develop`, Apply via `stack.apply`, Cancel discards `workingEdit` (no layer, base falls back), Reset to `Edit.Develop()`. `ToolParams.of(Edit.Develop)` lists the seven `Bound`s (Exposure -2..2, rest -1..1) so `ParamSwipeOverlay` gives the vertical-choose, horizontal-adjust gesture; `ParamFormat.DECIMAL_PARAMS` gets the seven pairs; `paramLabelRes` maps to the existing `exposure`, `shadows`, `highlights`, `contrast`, `structure`, `temperature`, `tint` strings. `TonalSlider` gets an optional range (default -1..1) for Exposure. Auto-open: after a load that found no session and `rawInfo != null`, call `openTool(EditorTool.DEVELOP)`. `Tutorials` gets a "develop" tip (EN/ES) so `TutorialsTest` stays green.
- **Where**: `EditorTools.kt`, `ToolBars.kt`, `MainActivity.kt`, `EditorWidgets.kt`, `ParamSwipeOverlay.kt`, `core/ToolParams.kt`, `core/ParamFormat.kt`, `Tutorials.kt`, `strings.xml` (EN, ES).
- **Authorized By**: phase scope "Tool UI: menu entry only for RAW photos, auto-open on a RAW with no session, swipe and slider controls like other tools, EN and ES strings".
- **Why**: Reusing `workingEdit` + `ParamSwipeOverlay` (the pattern of every layer tool) instead of Tune's `workingAdj` keeps one Develop layer per apply and one undo step.
- **Considerations**: Opening Develop on a RAW triggers `prepare()`; the panel is usable while it runs, values apply when the cache is ready. `ToolParamsTest` checks by reflection that every Float field of the edit is in `ToolParams.of`, so Structure must be listed even though it acts in `FramePipeline`.

### Step 7: Tests

- **What**: `DevelopStackTest`: Develop lands at index 0 from an empty and a non-empty stack, with and without an open step and a set `insertAfter`; second apply replaces keeping the id; `applyStyle` with a style that came from a stack with Develop leaves no Develop; `paste` Replace keeps the target's Develop first, Insert drops the source's; normalization of a JSON with Develop at index 2 and two Develops; undo after apply removes it; JSON round trip of `{"type":"develop"}` gives all zeros. `DevelopControlsTest`: on synthetic rows, `hookFor(Develop())` is null; each control at +0.5 and -0.5 moves mean luminance (Exposure, Shadows on dark rows, Highlights on bright rows, Contrast on the spread) or R/B ratio (Temperature) or G (Tint) in the expected direction. `DevelopBaseTest` on `DngFixture` synthetic DNGs: neutral `base(Develop())` equals phase 1 `develop(half = true)` downscaled; cache replay within 1 level of direct development; `FramePipeline` with Develop (structure 0) equals the stack without it. Extend `DngRealFilesTest` (opt-in) with one line per sample: neutral Develop equals phase 1 output, and replay timing.
- **Where**: `app/src/test/java/app/revela/core/`.
- **Authorized By**: phase acceptance "Neutral Develop equals the phase 1 neutral output; each control moves the image in the expected direction (tests)"; "A session without Develop renders exactly as before".
- **Why**: Covers each rule and the base selection on the JVM; `LayerIdentityTest`, `PasteStackTest` and `ApplyStyleTest` stay as the regression net.
- **Considerations**: Mutation pass after green, survivors reported in the PR as in phase 1.

### Step 8: Emulator walk-through

- **What**: Push the four DNGs to MediaStore (`adb push` to `/sdcard/Pictures/` and a media scan broadcast or `content` insert); a VIEW intent with a MediaStore URI does not open the editor, so open each through the app's "Open photo" picker (multi-select, tap the file, then "Done"). Per file: Develop opens by itself; move each slider and one swipe; Apply; add a filter (for example Drama); export and check the file size and orientation; force-stop, reopen from the library, check Develop is still at the bottom of the edits list and the base is developed; on a fresh copy, Cancel Develop and check the preview base (Samsung: neutral development, since it has no preview). Also: hide the Develop row (preview base), Revert all, undo, copy the stack and paste onto a JPEG (no Develop arrives).
- **Where**: emulator.
- **Authorized By**: phase acceptance "Emulator: open each real DNG, Develop opens, adjust, Apply, add a filter, export, force-stop and reopen; cancel Develop leaves the preview base".
- **Why**: Base selection, picker flow and export memory only show on a device.
- **Considerations**: Time from opening to developed preview per file is recorded in the PR (this is the on-device number the JVM estimate stands in for).

## Testing Plan

**Primary Verify Command**: `./gradlew testGithubDebugUnitTest testFdroidDebugUnitTest lintGithubDebug compileGithubDebugAndroidTestKotlin`

### Additional Checks (optional)

- Lint not above the baseline of 48.
- `REVELA_DNG_SAMPLES=$HOME/.opencode/workspace/temp/opencode-work/dng ./gradlew testGithubDebugUnitTest --tests app.revela.core.DngRealFilesTest --rerun` stays within the phase 1 thresholds.
- Step 8 walk-through on the emulator.

## Rollback Strategy (optional)

Revert the PR. Sessions saved with a Develop layer would then fail to decode that entry (`classDiscriminator` with an unknown `type`); since the stack's JSON is decoded as a whole, the rollback build must be checked against such a session before shipping a revert, or the revert keeps `Edit.Develop` as a no-op type.

## Reality Check (optional)

Decisions recorded on 25-Dec-2026 (user):

1. Copy and paste: Develop travels between RAWs. `StackClipboard.save` keeps it. `paste` gets the target's RAW status (a parameter such as `targetIsRaw`): onto a RAW, the source Develop goes to index 0 with a fresh id and replaces the target's Develop in both modes; onto a non-RAW, it is dropped in both modes, and in Replace the target keeps nothing of it. One undo step as before. This supersedes "never pasted" in the Stack rules paragraph and in Step 2, and the tests in Step 7 follow it (paste RAW to RAW in Replace and Insert, paste RAW to JPEG). Styles still never carry Develop.
2. Tiny previews count as no preview: an embedded preview whose long side is less than 1/4 of the DefaultCrop long side is treated as missing, so the file opens on the neutral development and goes to Develop, like a DNG without a preview (Leica M 240 case, 160x120). The aspect mismatch issue for such files disappears with it.


- Ricoh and Leica probably do not open today: `RawPreview.open` returns the first candidate that starts with FFD8, and for both files that is the lossless raw strip (comp 7, 30 MB), which ImageIO cannot read on the JVM and which `decodeRaw` does not retry. If Android's `BitmapFactory` behaves the same, the plan's line "files that cannot be decoded keep opening through the embedded preview, so nothing that opens today stops opening" holds but understates it: Step 5 makes them open. Leica's only real preview is 160x120 at 4:3 while its crop is 3:2, so its "preview base" is unusable either way. Step 1 confirms on the emulator; it is also possible that `BitmapFactory` decodes DNG itself (Skia raw codec), in which case today's base for some files is not the embedded preview at all. Not blocking: Step 5 adapts to what Step 1 shows.
- Copy and paste: the phase text "excluded from styles and from copy and paste of geometry-like special cases only where the existing rules require it" does not say whether Develop travels in copy/paste. This plan treats Develop like geometry: never copied, the target's Develop is kept. The alternative (paste a RAW's Develop onto another RAW, dropped on a JPEG) is a user decision; it changes only Step 2's `paste` and `StackClipboard` lines and two tests. Not blocking, but the user should confirm.
- Neutral-development base for previewless files is a session-without-Develop that renders the raw. The plan's compatibility rule says the raw is developed only with a Develop layer; the phase brief allows it for files that do not open today. Taken as allowed, since no existing session can be affected.
- Develop on a session that already has a crop or points, when the preview aspect differs from DefaultCrop (Leica: 11 %), moves those edits proportionally with the new canvas. Accepted, not corrected.

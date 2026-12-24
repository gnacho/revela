---
type: planning
entity: implementation-plan
plan: "stack-model"
phase: 2
status: active  # draft | active | completed | revised
created: "2026-12-24"
updated: "2026-12-24"
---

# Implementation Plan: Phase 2 - Repeated tools and insert after

> Implements [Phase 2](../phases/phase-2.md) of [stack-model](../plan.md)

## Approach

The core change is a **step** in `EditStack`: the tool visit that is open now. Everything that phase 1 resolved as "the layer of tool T" resolves, while a step is open, to "the layer of T that belongs to this step" (its id is in the step's anchor set, which is today's `keepInPlace`):

- Menu path: the step opens with no anchors. The first commit of tool T creates a new layer, at the insert slot if one is set, otherwise on top, and that new id joins the anchors. Later commits in the same visit (WB drags, heal strokes, brush passes, selective points) change that layer in place. Panels seed from the step's layers, so a menu visit starts from neutral or from the opening look.
- List path: the step opens anchored to the selected row's layer, so commits replace it in place (#407).
- With no step open (Looks strip, styles carousel, tests, `Confirm` outside a visit) every rule stays exactly as in phase 1: one layer per tool, replaced and moved to the top.

The preview reuses that same placement. It renders a copy of the stack, with the working state committed into the copy through the same `EditStack` calls the tick uses (`Confirm.applyTo`, `applyAll`, `updateSelectivePoint`, `setMask`), then drops hidden layers by layer id. Preview and commit therefore place a working layer in the same slot by construction (#164), and the render input is always an `EditStack` whose `edits`, `layerIds` and `layerMasks` line up. `FramePipeline` reads the mask of each layer by its id, so masks and hidden flags work per layer in preview, compare, thumbnails and export. The tool-keyed `EditStack.masks` view and `toolIdsOf` go away, which turns any remaining tool-keyed render site into a compile error.

Colour folding: a run of consecutive global colour layers is flushed before it would take a second layer of a tool it already holds. A run therefore never holds a repeated tool, and `EffectiveAdjustments.fromEdits` keeps its "last wins" semantics only where they are exact. Stacks without repeated tools fold exactly as before, which keeps them byte-identical.

Insert slot: `EditStack.insertAfter` (layer id). A new layer created in a step lands right after it, and the slot moves to the new layer so that a multi-layer commit (Tune image `applyAll`) stays contiguous and in order. The slot clears when the step that used it ends. Phase 3's "Paste with Insert" reuses this field.

Labels need no change: edits-list rows already show their position number (`LayersSheet`, `R.string.layer_number`), and that is what tells two layers of the same tool apart.

## Affected Modules

| Module | Change Type | Description |
|--------|-------------|-------------|
| `core/EditStack.kt` | modify | Step API, step-aware placement and tool lookups, insert slot, preview copy, unique legacy ids, `reset` with ids, per-layer style masks; remove `masks` view and `toolIdsOf` |
| `core/FramePipeline.kt` | modify | Mask per layer id, Look recipe layers expanded per layer, colour run flushed on a repeated tool |
| `core/LayerList.kt` | modify | `visibleStack` filters by layer id and keeps ids; `visibleEdits` removed |
| `core/PendingEdits.kt`, `core/Confirm.kt` | modify | Preview = `Confirm.applyTo` on a copy of the stack |
| `core/ToolCompare.kt` | modify | Snapshot is a stack copy taken when the tool opens |
| `render/PreviewRender.kt`, `render/ThumbRender.kt`, `render/ExportProcessor.kt` | modify | Render a stack; hidden set is layer ids |
| `MainActivity.kt` | modify | Steps on open/close, panel reads from the step, render stack, AUTO undo, insert-after callback |
| `LayersSheet.kt`, `res/values*/strings.xml` | modify | "Insert after" row action, EN + ES |
| `Tutorials.kt` | modify | Hint: re-touching a step is done from the edits list |
| `EditorTools.kt` | modify | `layersKeptInPlace` for Tune (blocked, see Reality Check 1) |
| `app/src/test/...` | create/modify | Repeated-tools tests; adapt tests to the changed APIs |

## Required Context

| File | Why |
|------|-----|
| `app/src/main/java/app/revela/core/EditStack.kt` (590-1050) | `place`, `apply`, `applyAll`, `applyStyle`, `removeTool`, `removeWhere`, `reset`, `moveToEnd`, selective/heal helpers, constructor id fallback, `masks`, `toolIdsOf` |
| `app/src/main/java/app/revela/core/FramePipeline.kt` (58-140) | Mask lookup `masks[e.toolId]`, `LookExpansion.expand`, `colourRun`/`flushColour` |
| `app/src/main/java/app/revela/core/LookExpansion.kt` | `expand` puts a Look's recipe layers right after it |
| `app/src/main/java/app/revela/core/LayerList.kt`, `PendingEdits.kt`, `Confirm.kt`, `ToolCompare.kt` | Render-boundary helpers that change |
| `app/src/main/java/app/revela/render/PreviewRender.kt` (181-240), `ThumbRender.kt` (25-160), `ExportProcessor.kt` (49-100, 215-225) | Renderer signatures (`edits`, `masks`, `hidden`) |
| `app/src/main/java/app/revela/MainActivity.kt` | `openTool` (1050), `LaunchedEffect(activeTool)` keepInPlace clear (840) and seeding (845-932), `capaEnCurso` (980), `effective` (1077), `flushThumb` (1115), `workingFor` (1157), `runAuto`/`undoAuto` (1178-1206), `effectiveEdits`/`effectiveMasks` (1209-1255), `currentBnwFilter` (1297), render effect (1666-1687), looks thumbs (1691-1699), custom style thumbs (1789-1808), panel reads `stack.edits.filterIsInstance<...>()` (3182-5453), brush commit (4309-4333), tick (5896-5986), style save (6015-6027), layers sheet (6151-6225), export (6372) |
| `app/src/main/java/app/revela/EditorTools.kt` (98-132) | `layersKeptInPlace`, `layerReopen` |
| `app/src/main/java/app/revela/LayersSheet.kt` (83-150) | Row actions (`maskable`, `hideable`, delete) |
| `app/src/main/java/app/revela/Tutorials.kt` | `tipFor`; `TutorialsTest` checks accents and the 31 ids |
| `app/src/test/java/app/revela/core/LayerIdentityTest.kt` | Golden CRC frozen on main; its helper pre-expands looks (see Step 2) |
| `app/src/test/java/app/revela/core/KeepInPlaceTest.kt`, `ConfirmTest.kt`, `PendingEditsTest.kt`, `HiddenLayersTest.kt`, `LayerMaskTest.kt`, `StyleLayersTest.kt`, `LookExpansionTest.kt`, `MirrorTest.kt`, `app/src/test/java/app/revela/ToolCompareTest.kt`, `LayerReopenTest.kt` | Tests that use APIs changed here |

## Implementation Steps

### Step 1: Step model, insert slot and placement in `EditStack`

- **What**:
  - Step state: `beginStep(anchors: Set<String> = emptySet())` opens a step with `keepInPlace = anchors`. `endStep()` closes it, empties the anchors and clears `insertAfter` if this step used it. `keepInPlace` stops being publicly settable.
  - `var insertAfter: String? = null` (layer id).
  - Private `targetIndex(toolId)`. With a step open it is the index of the layer of `toolId` whose id is an anchor, or -1. With no step it is the first layer of `toolId`, as in phase 1.
  - `place` with a step open: if `targetIndex >= 0`, replace in place and keep the id. Otherwise create a fresh id, insert it right after `insertAfter` when that id exists (else on top), add it to the anchors and, if the slot was used, set `insertAfter` to the new id and mark it used. With no step: the phase 1 rule, unchanged. `place` returns the id it wrote.
  - Step-aware through `targetIndex`: `removeTool` (with a step, only the anchored layer of that tool, and its anchor goes too; with no step, every layer of the tool), `moveToEnd` (with a step: merge in place, or create at the slot/top like `place`), `updateSelectivePoint`, `removeSelectivePoint`, `selectivePoints()`, `healStrokes()`.
  - `stepLayers(): List<Edit>`: the anchored layers, in stack order (empty with no step).
  - `copy(): EditStack`: same edits, ids, masks and step state, no history. The preview uses it (Step 2).
  - `applyStyle`: drop and set style masks only on the ids that this `applyAll` wrote (collected from `place`), not on every layer of the style's tools.
  - Constructor fallback with no usable ids: the first layer of each tool keeps `layerId = toolId`, and any later layer of the same tool gets a fresh id.
  - `reset(edits, geometry, ids: List<String>? = null)`: aligned, unique `ids` are used as given. Otherwise today's rule applies.
  - Remove the `masks` tool view and `toolIdsOf`.
- **Where**: `core/EditStack.kt`.
- **Authorized By**: Scope "Opening a tool from the tools menu creates a new step... goes on top on Apply"; "Re-editing from the edits list keeps changing the selected layer in place"; Deliverable "Insert-after action and slot handling in `EditStack`, one undo step per insert"; phase 3 dependency "Paste with Insert reuses the insert slot"; plan invariant "Masks and hidden state attach to a layer identity" and "Old ... styles, look codes ... load and render exactly as before".
- **Why**: Every tool commit in `MainActivity` already goes through `apply`/`applyAll`/`removeTool`/selective/heal. Making those step-aware gives the new menu and list semantics without touching each panel's commit code. Anchoring the layer created on the first commit is what stops later commits in the same visit (WB drags, heal strokes) from stacking extra layers. The no-step branch keeps the Looks strip, styles and existing tests on phase 1 behaviour. The unique fallback is needed because styles and look codes are saved without ids (`editsJson`) and can now hold repeated tools. Without it, loading one gives duplicate layer ids. `reset` with ids is what `undoAuto` needs (Step 3). Without it, restoring by tool would hand a repeated layer's id, and with it its mask and hidden flag, to the wrong layer.
- **Considerations**: No new `pushUndo`. The insert is one `apply`/`applyAll`, so it is one undo step. Step state and the slot are not part of undo snapshots and are not saved. If the slot's layer no longer exists, the new layer goes on top. Mutation targets: anchored replace vs. create, slot position and advance, slot clearing, unique fallback.

### Step 2: Per-layer render boundary and colour folding

- **What**:
  - `FramePipeline.apply`: `masks` defaults to `stack.layerMasks` (keyed by layer id), and the mask of `edits[i]` is `masks[stack.layerIds[i]]`. Callers pass `edits` only as the stack's own list or with a stack that has no masks. Expand Looks per input layer (`LookExpansion.expand(listOf(e), face)`). The first element keeps the layer's mask and recipe layers get none. In the colour loop, keep the set of `toolId`s in `colourRun` and call `flushColour()` before adding a layer whose tool is already in it.
  - `LayerList.visibleStack(stack, hiddenLayerIds)`: filter edits and ids together by layer id, returning `EditStack(edits, stack.layerMasks, ids)`. Remove `visibleEdits`.
  - `PendingEdits.resolve(stack: EditStack, removalToolId, working): EditStack` = `stack.copy()` plus `Confirm.applyTo` on the copy. Update the `Confirm` KDoc.
  - `ToolCompare`: replace `edits`/`masks` with `stack(live: EditStack, atOpen: EditStack?, comparing, hidden): EditStack`, which returns `visibleStack(atOpen, hidden)` when comparing and `live` otherwise.
  - `PreviewRender.render`: drop the `edits` and `masks` parameters and render the stack it receives.
  - `ThumbRender.forEdits(base, stack, hidden, overlay, geometry, maxSide)`: drop `edits` and render `visibleStack(stack, hidden)`. `ThumbRender.looks(base, stack, overlay, geometry)`: for each look, take an unstepped copy (`EditStack(stack.edits, stack.layerMasks, stack.layerIds)`), call `removeTool(Tool.LOOK)` and then `apply(Edit.Look(id))` unless the look is "none", and render it. `renderEdits` renders a stack.
  - `ExportProcessor.export`: `hidden` is layer ids, and `visibleStack` already does the rest.
- **Where**: `core/FramePipeline.kt`, `core/LayerList.kt`, `core/PendingEdits.kt`, `core/Confirm.kt`, `core/ToolCompare.kt`, `render/PreviewRender.kt`, `render/ThumbRender.kt`, `render/ExportProcessor.kt`.
- **Authorized By**: Scope "The render boundary addresses masks and hidden layers per layer, not per tool"; "Colour folding ... a repeated tool inside a run is never collapsed with last wins"; Deliverables "Per-layer masks and hidden state at the render boundary (preview, compare, thumbnails, export)" and "Colour folding that composes repeated tools"; Acceptance "Any stack without repeated tools renders byte-identical".
- **Why**: With two layers of one tool, a tool-keyed mask or hidden set hits both layers. A render input that carries its own ids is the only way to tell them apart, and the code already passes `EditStack` objects to every renderer. The flush rule is the smallest change that makes a run equal to applying its layers one by one when a tool repeats, and it never fires on a stack without repeats. The looks carousel uses stack operations so that masks of the other layers stay aligned with their ids.
- **Considerations**: In `LayerIdentityTest.renderLegacy`, filter hidden with `visibleStack` by id. Keep its pre-expansion, because the frozen CRC includes it: the helper renders recipe layers twice. Build an `EditStack` aligned with that pre-expanded list (placeholder ids for recipe layers) and drop `masks = stack.masks`. `GOLDEN_CRC` must not change. Recipe layers now render unmasked (Reality Check 3).

### Step 3: `MainActivity` on steps and render stacks

- **What**:
  - `openTool(t, anchors: Set<String> = emptySet())`: call `stack.beginStep(anchors)` and set `toolOpenStack = EditStack(stack.edits, stack.layerMasks, stack.layerIds)`, which replaces `toolOpenEdits`/`toolOpenMasks`. The `LaunchedEffect(activeTool)` that today empties `keepInPlace` calls `stack.endStep()` instead.
  - Panel and seeding reads of "the layer of this tool" read from `stack.stepLayers()` instead of `stack.edits`: `abrirCon`, the vignette seed, Perspective/Expand/HeadPose seeds (845-914), `capaEnCurso` (983), `currentBnwFilter` (1297), the brush `previa` (4309), and the `?: stack.edits.filterIsInstance<X>()...` fallbacks in the tool panels (3182-5453). Leave alone the reads that mean the whole photo: the Looks strip `selectedId` (5576), `isWindowSensitive` (1656), `loQueSeVe` and `currentDoubleExpo` (Reality Check 2).
  - `effective()` and `workingFor` take their base from `EffectiveAdjustments.fromEdits(stack.stepLayers())` instead of `from(stack)`.
  - Replace `effectiveEdits()`/`effectiveMasks()` with `renderStack(): EditStack`. Start from `PendingEdits.resolve(stack, workingRemoval, workingEdit ?: workingVignette when VIGNETTE)`. In SELECTIVE with a `workingPoint`, call `updateSelectivePoint(activePoint, wp)` on the copy. With `workingAdj`, call `applyAll(workingEditsFor(activeColourToolIds(), adj))` on the copy. In MASK with a target, call `setMask(maskTarget, pendingMask())` on the copy. Finish with `LayerList.visibleStack(copy, hiddenLayers)`. The render effect passes `ToolCompare.stack(renderStack(), toolOpenStack, comparando, hiddenLayers)` to `PreviewRender.render`. The looks-thumb effect passes `renderStack()` to `ThumbRender.looks`.
  - `flushThumb`, custom style thumbs, style save and `positionBound` (6015-6027) and export (6372) pass `hiddenLayers` (layer ids) directly.
  - `runAuto`/`undoAuto`: `autoSnapshot` holds `stack.toState()`, and `undoAuto` calls `stack.reset(s.edits, ids = s.ids)`. AUTO runs inside the Tune step, so its `removeTool`/`apply` calls act on that step.
  - Layers sheet `onEdit` (6184-6197): call `openTool(destino.tool, anchors)` with `anchors = setOf(row.layerId)`, or the Tune set from Step 5.
- **Where**: `MainActivity.kt` at the lines listed.
- **Authorized By**: Scope "Opening a tool from the tools menu creates a new step. It starts from neutral (or the tool's opening look)... This applies to Tune image too"; phase note "The list path keeps seeding from the selected layer"; Scope "render boundary ... per layer" (preview, compare, thumbnails, export); invariant #164 (confirming does not change what is seen).
- **Why**: These are the places that seed a panel from "the existing layer" or build the render input. Reading from the step is what makes a menu visit start clean and a list visit start from its row. Building the preview by committing into a copy keeps preview and tick identical, and it removes the tool-keyed `PendingEdits`/`mergeWorking` placement from the render path.
- **Considerations**: `PendingEdits.resolve` and `copy()` cost a few list copies per preview frame. `EffectiveAdjustments.mergeWorking` stops being called. It and its `StackOrderTest` cases can stay as they are.

### Step 4: "Insert after" in the edits list

- **What**: Add an `onInsertAfter: (LayerRow) -> Unit` row action to `LayersSheet`, shown on every row except `LayerList.GEOMETRY_ROW`. Add `layer_insert_after` strings ("Insert after" / "Insertar después"). In `MainActivity`, the callback sets `stack.insertAfter = row.layerId` and closes the sheet, so the next tool picked from the menu creates its layer there (Step 1).
- **Where**: `LayersSheet.kt`, `res/values/strings.xml`, `res/values-es/strings.xml`, `MainActivity.kt` (layers sheet block).
- **Authorized By**: Scope "'Insert after' action on an edits-list row. The next tool applied lands directly above that row, then the insert point clears"; Acceptance "'Insert after' on step 1 of a 3-step stack, then applying Vignette, gives the order 1, Vignette, 2, 3. One undo removes it."
- **Why**: The row is where the user picks the step, and the slot logic already lives in `EditStack`.
- **Considerations**: There is no extra marker for the pending slot, because the scope does not ask for one.

### Step 5: Tune image anchors on list re-edit (option B, Reality Check 1)

- **What**: Change `layersKeptInPlace` so it returns the layer ids to anchor when a Tune value row is reopened, given the stack and the row. For every other tool it returns `setOf(row.layerId)`. For Tune (option B): for each Tune parameter, the id of that parameter's layer nearest to the selected row, ties to the upper one.
- **Where**: `EditorTools.kt` (`layersKeptInPlace`), `MainActivity.kt` `onEdit`, `LayerReopenTest`.
- **Authorized By**: Scope "Re-editing from the edits list keeps changing the selected layer in place (#407)"; Scope "This applies to Tune image too: a second visit creates its own value layers".
- **Why**: Phase 1 anchors every Tune value layer when a Tune row is reopened. With two Tune visits there are two layers per parameter, and the model does not record which visit wrote which layer.
- **Considerations**: Without repeated tools there is one layer per parameter, so the result equals phase 1.

### Step 6: Tool hint

- **What**: `Tutorials.tipFor` adds one sentence to every tip except `crop`, `rotate` and `looks`: ES "Cada visita añade un paso nuevo; para retocar uno, tócalo en Ver modificaciones.", EN "Each visit adds a new step; to change one, tap it in View edits."
- **Where**: `Tutorials.kt`.
- **Authorized By**: Deliverable "the tool hint text updated: re-touching a layer is done from the edits list"; plan risk "the tool hint should say so".
- **Why**: Opening a tool from the menu no longer reopens its values, and the per-tool tip is the hint the tool already shows. Crop and rotate change geometry, not the stack, and Looks are not opened from the menu.
- **Considerations**: The wording uses the existing menu labels ("Ver modificaciones" / "View edits") and passes the accent check in `TutorialsTest`.

### Step 7: Tests

- **What**: New `app/src/test/java/app/revela/core/RepeatedToolsTest.kt`:
  - Tune (`applyAll` in a step) → Grainy film (`apply` in a step) → Tune gives three steps in that order, with distinct ids. Its render equals the reference, which applies each step's layers with a separate `FramePipeline.apply` on the previous output.
  - Two Exposure +0.5 steps render equal to two sequential single-layer passes and differ from one +0.5.
  - Insert after step 1 of A, B, C followed by a Vignette step gives A, Vignette, B, C. The slot is cleared after `endStep`, and one `undo` gives A, B, C. A multi-layer commit through the slot stays contiguous and in order.
  - Re-editing step 2 in a step anchored to its id keeps position 2 and the id.
  - With two Exposure layers, a mask on the second and hiding the second each match the reference stack, through `visibleStack` and `FramePipeline`.
  - A stack without ids but with repeated tools gets unique ids, the first one equal to `toolId`.
  - Outside a step, `apply` still replaces by tool (phase 1).

  Adapt: `KeepInPlaceTest` (`beginStep`), `ConfirmTest`/`PendingEditsTest` (stack-based `resolve`), `HiddenLayersTest` (`visibleStack` by id, no `visibleEdits`), `ToolCompareTest` (`stack`), `LayerIdentityTest` (Step 2 helper; `layerMasks` instead of `masks`/`toolIdsOf`), `LayerMaskTest`, `StyleLayersTest`, `LookExpansionTest`, `MirrorTest` (`layerMasks`), `TutorialsTest` if its exact-text checks break.
- **Where**: `app/src/test/java/app/revela/...`.
- **Authorized By**: Acceptance criteria 1-5; Deliverable "Tests"; Acceptance "mutation on the placement and folding rules reported".
- **Why**: These tests pin the acceptance cases and give the mutation runs something to break.
- **Considerations**: The reference render for the Tune case folds within each visit, which is the existing invariant for consecutive colour layers of different tools.

## Testing Plan

**Primary Verify Command**: `./gradlew testGithubDebugUnitTest testFdroidDebugUnitTest lintGithubDebug`

### Additional Checks (optional)

- Lint stays at the current 48 (46 baseline plus 2 dependency-version warnings).
- `LayerIdentityTest.GOLDEN_CRC` is unchanged.
- Mutation (acceptance): disable the colour-run flush on a repeated tool; make a created layer always go on top (ignore the slot); stop advancing the slot; skip anchoring a created layer (a second commit in the same step then adds a layer); make the legacy fallback reuse `toolId` for repeats. Each must turn a test red. Report in the PR.
- Emulator (acceptance): Tune → Grainy film → Tune; two Exposure layers; insert after step 1 then Vignette; undo once; re-edit step 2 from the list; force-stop, reopen and check order, masks and hidden flags.

## Reality Check (optional)

Decisions recorded on 24-Dec-2026:

1. Tune image re-edit from the edits list: option B. For each Tune parameter, anchor the layer of that parameter nearest to the selected row (ties go to the upper one). Without repeated tools this equals phase 1. Step 5 is unblocked.
2. Double exposure stays single-instance in this phase: opening it from the menu reopens its layer, as today. One overlay per layer is tracked in #416. Steps 1 and 3 must not make DoubleExpo layers repeatable.
3. Accepted: a Look's recipe layers render unmasked. The old lookup `masks[recipeLayer.toolId]` leaked a user mask into the recipe. This is an accepted exception to "byte-identical" for stacks where a masked layer shares a tool with a recipe layer of a Look in the same stack. The golden is not affected.
4. Applying styles with repeated tools stays as today (one layer per tool) in this phase. Tracked in #417.
5. The `LayerIdentityTest` golden helper expands looks twice, while the app expands once inside `FramePipeline.apply`. First commit of phase 2: render the golden the way the app does (no pre-expansion) and re-freeze the CRC on `main` before any phase 2 change. Phase 1 did not touch any renderer, so `main` is still the reference.

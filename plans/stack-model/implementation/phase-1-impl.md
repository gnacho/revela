---
type: planning
entity: implementation-plan
plan: "stack-model"
phase: 1
status: draft  # draft | active | completed | revised
created: "2026-12-24"
updated: "2026-12-24"
---

# Implementation Plan: Phase 1 - Stable layer identity

> Implements [Phase 1](../phases/phase-1.md) of [stack-model](../plan.md)

## Approach

Keep `List<Edit>` as the stack and add a parallel, position-independent `List<String>` of layer ids inside `EditStack` (same length and order as `current`). No change to the 35 `Edit` data classes: putting an id inside each edit would change their equality and JSON and touch every render and test call site, with no phase 1 outcome that needs it.

Migration rule: a stack loaded without ids gets `layerId = toolId` for every layer. Today a stack holds at most one layer per `toolId` (every insertion path filters by tool), so these ids are unique and deterministic. Old `masks` keys and old hidden-layer rows are toolIds, so they already equal the migrated layer ids and need no rewriting. Hidden layers keep their file format, only the meaning of each value becomes "layer id". Layers created after load get a fresh random id (`UUID`), so new ids never depend on position.

Identity side (moves to ids): `EditStack` storage, snapshots, masks, `removeLayer`, `replaceInPlace`, `setMask`/`maskFor`, the #407 `keepInPlace` anchor, `EditState` JSON, `LayerRow`, `LayerList.rows`/`prunedHidden`, the `hiddenLayers` state and the edits-list and mask-tool callbacks in `MainActivity`.

Render side (stays tool-keyed, per phase note "render dispatch stays tool-based"): `FramePipeline`, `PreviewRender`, `ThumbRender`, `ExportProcessor`, `ToolCompare`, `PendingEdits`, `EffectiveAdjustments`, `LookExpansion` and `LayerList.visibleEdits`/`visibleStack` keep working on bare `List<Edit>` plus tool-keyed masks/hidden sets. `EditStack` gives them a tool-keyed view (`masks`, `toolIdsOf(layerIds)`), which is exact while there is one layer per tool, so no renderer changes and renders stay byte-identical.

Tool-semantic callers keep `removeTool(toolId)` and tool lookups (in-tool reset, AUTO, Confirm, Looks "none", brush erase, `toolForLayer`, `layerReopen`, labels, "current layer of the open tool" reads), because there `toolId` means the tool itself.

## Affected Modules

| Module | Change Type | Description |
|--------|-------------|-------------|
| `core/EditStack.kt` | modify | Parallel layer ids, id-keyed masks, id API, `EditState.ids`, tool-keyed render view, style JSON helper |
| `core/LayerList.kt` | modify | `LayerRow.layerId`, `rows` and `prunedHidden` by layer id |
| `core/HiddenLayers.kt` | modify (docs only) | Values are layer ids; format unchanged |
| `core/StyleLayers.kt`, `core/LookCodec.kt` | modify | Encode style edits without ids so the style/look format is unchanged |
| `MainActivity.kt` | modify | Hidden state, mask target, edits-list callbacks and render boundary use layer ids |
| `app/src/test/...` | create/modify | New identity/migration/golden test; adapt tests to changed signatures |

## Required Context

| File | Why |
|------|-----|
| `app/src/main/java/app/revela/core/EditStack.kt` (lines 590-940) | `EditState`, `EditStack` internals: `placed`, `apply`, `applyAll`, `applyStyle`, `removeTool`, `setMask`, `replaceInPlace`, `reset`, selective/heal helpers, `Snapshot`, `fromState` |
| `app/src/main/java/app/revela/core/LayerList.kt` | `LayerRow`, `rows`, `visibleEdits`, `visibleStack`, `prunedHidden` |
| `app/src/main/java/app/revela/core/HiddenLayers.kt` | Hidden file format (`sessionId|value` rows) that must stay unchanged |
| `app/src/main/java/app/revela/core/StyleLayers.kt` (`reusableJson`), `core/LookCodec.kt` (`decode`, line ~110) | The two places that re-encode style JSON |
| `app/src/main/java/app/revela/EditorTools.kt` (lines 91-132) | `toolForLayer`, `layersKeptInPlace`, `layerReopen`: stay tool-based |
| `app/src/main/java/app/revela/MainActivity.kt` | `hiddenLayers` (677), `maskTarget` (773), mask reopen (922), `effectiveEdits` (1209-1233), `effectiveMasks` (1247-1251), `flushThumb` (1120), `prunedHidden` effect (1738-1744), render effect (1669-1670), mask label (4181-4184), mask commit (5943-5945), style save (6012, 6023), layers sheet (6147-6216), export (6364-6365) |
| `app/src/main/java/app/revela/core/FramePipeline.kt` (lines 58-140) | Render reads `masks[e.toolId]`; confirms why the render view stays tool-keyed |
| `app/src/test/java/app/revela/core/LayerMaskTest.kt`, `HiddenLayersTest.kt`, `KeepInPlaceTest.kt`, `ReplaceInPlaceTest.kt`, `ApplyStyleTest.kt`, `app/src/test/java/app/revela/LayerLabelTest.kt` | Existing tests touching changed signatures and render-with-masks pattern |

## Implementation Steps

### Step 1: Golden render of an old session, captured before any change

- **What**: Add `app/src/test/java/app/revela/core/LayerIdentityTest.kt` with a fixture written in today's format: an `editsJson` without ids containing several layers including a `look`, a masked layer (`masks` keyed by toolId) and a layer listed in an old hidden-file text (`HiddenLayers.encode` rows with toolIds). Render it the way the app does (fromJson, drop hidden layers via `LayerList.visibleStack`, `FramePipeline.apply` on a synthetic pixel buffer like `LayerMaskTest`) and assert the CRC32 of the output plus the visible `layer`/`mask`/`hidden` sets. Run it on the unchanged code first and freeze the CRC as a constant.
- **Where**: new `LayerIdentityTest.kt`.
- **Authorized By**: Acceptance "An old session with masks, hidden layers and a look opens with the same layers, masks and hidden flags, and renders byte-identical to `main`"; Deliverable "golden renders of old fixtures".
- **Why**: The only way to prove byte-identity to `main` in a JVM test is to capture the value on `main` before the refactor.
- **Considerations**: After Step 6 the render call adapts to the id API (hidden ids converted with `toolIdsOf`); the frozen CRC must not change.

### Step 2: Layer ids, id-keyed masks and serialization in `EditStack`

- **What**:
  - `EditState`: add `val ids: List<String> = emptyList()`; document `masks` as keyed by layer id.
  - `EditStack`: constructor gains `initialIds: List<String>? = null`; ids are used only when their size equals `initialEdits.size`, otherwise every layer gets `layerId = edit.toolId`. `initialMasks` are keyed by layer id (legacy tool keys match the legacy ids).
  - Private `currentIds` aligned with `current`; `currentMasks` keyed by layer id; `Snapshot` carries ids; `undo`/`redo`/`pushUndo` save and restore them.
  - Public: `layerIds: List<String>`, `layerMasks: Map<String, LayerMask>`. `masks` stays as the tool-keyed render view (`toolId` of each layer to the mask of its id), so `FramePipeline`/`PreviewRender` defaults, `toolOpenMasks`, `ToolCompare` and `applyStyle(st.edits, st.masks)` keep working unchanged. Add `toolIdsOf(layerIds: Set<String>): Set<String>` for hidden sets at the render boundary.
  - `toState()` writes ids; `fromState` drops a `DoubleExpo` without uri together with its id (filter edits and ids jointly).
  - Companion `editsJson(edits: List<Edit>): String` that encodes `EditState(edits)` (no ids, no masks), used by Step 4.
- **Where**: `core/EditStack.kt` (`EditState`, constructor, `Snapshot`, `undo`, `redo`, `pushUndo`, `toState`, `fromState`, companion).
- **Authorized By**: Scope "A layer id per stack entry, serialized with the session. Old sessions without ids get deterministic ids on load"; "Masks keyed by layer id. Old `masks` keyed by toolId map to the layer of that tool"; "Undo/redo snapshots keep ids"; plan rule "any new serialized field gets a default that reproduces the old behaviour".
- **Why**: Parallel ids add identity without touching any `Edit` class or renderer. `layerId = toolId` for legacy data makes old mask keys and hidden rows valid ids with no rewrite step. The tool-keyed `masks` view is exact in phase 1 and avoids changing every render call site.
- **Considerations**: Fresh ids use `java.util.UUID.randomUUID().toString()` (already used in `LookCodec`). Session JSON grows by an `ids` array; old readers ignore it (`ignoreUnknownKeys`).

### Step 3: Mutating operations by layer id

- **What**:
  - `placed` (used by `apply`/`applyAll`): if a layer of `edit.toolId` exists and its id is in `keepInPlace`, replace it in place keeping its id; else if a layer of that tool exists, remove it and append the edit with that same id (today's mask and hidden flag follow the re-applied tool, so this keeps behaviour); else append with a fresh id.
  - `keepInPlace`: now a set of layer ids (#407 anchor).
  - `applyStyle`: touched ids = ids of the layers of the style's tools after `applyAll`; drop their masks and set `styleMasks[toolId]` (style masks stay tool-keyed, style format unchanged) on the matching id.
  - `removeTool(toolId)`: remove that tool's layer, its id and the mask of that id (kept for tool-semantic callers). Add `removeLayer(layerId)` with the same rules for the edits list.
  - `maskFor(layerId)`, `setMask(layerId, mask)`; `replaceInPlace(layerId, edit)` (no production caller today, only `ReplaceInPlaceTest`).
  - `reset(edits, geometry)`: each edit reuses the id of the current layer of its tool, otherwise gets a fresh id; masks filtered to the resulting ids (callers `revertAll`, `undoAuto`).
  - `applySelectivePoint`/`applyHealStrokes`: keep the existing layer's id when moving it to the end (today they always move to the end, not through `placed`; keep that). `removeSelectivePoint` drops the id, and the mask of that id, when it removes the layer.
  - `turnPoints`/`mirror`: unchanged logic over id-keyed masks.
- **Where**: `core/EditStack.kt` (`placed`, `apply`, `applyAll`, `applyStyle`, `removeTool`, new `removeLayer`, `maskFor`, `setMask`, `replaceInPlace`, `reset`, selective/heal helpers).
- **Authorized By**: Scope "`EditStack` API by layer id: replace in place, remove, mask get/set, the #407 anchor"; Excludes "Allowing a second layer of the same tool (phase 2)"; non-functional "One user action is one undo step" (no new `pushUndo` calls).
- **Why**: These are every path that writes `current`/`currentMasks`; each must keep ids aligned or masks and hidden flags detach. Reusing the existing id on replace is what keeps one layer per tool with no visible change.
- **Considerations**: `removeSelectivePoint` dropping the mask follows the rule already written in `removeTool` (masks go with their layer).

### Step 4: Styles and look codes keep their format

- **What**: `StyleLayers.reusableJson` returns `EditStack.editsJson(reusable(stack.edits))` and `LookCodec.decode` uses `EditStack.editsJson(reusables)` instead of `EditStack(...).toJson()`.
- **Where**: `core/StyleLayers.kt` (`reusableJson`), `core/LookCodec.kt` (`decode`).
- **Authorized By**: Scope "Styles, looks and look codes keep their current format and load as today. Ids are assigned when they are applied."
- **Why**: Without this, `toJson()` would now add an `ids` array to every saved style and shared code (longer QR codes, changed format). `editsJson` produces exactly today's bytes. Applying a style goes through `applyStyle`, which assigns ids (Step 3).
- **Considerations**: Saved styles and codes have no masks today (`reusableJson` drops them), so tool-keyed style masks only come from older styles; `applyStyle` handles them.

### Step 5: Edits list rows and hidden pruning by layer id

- **What**:
  - `LayerRow`: rename `toolId` to `layerId` (row identity); `tool` stays the tool kind. The geometry row keeps `layerId = GEOMETRY_ROW`.
  - `LayerList.rows(stack: EditStack, hidden, geometry, geometryLabel, detailFor, labelFor)`: read `edits`, `layerIds` and `layerMasks` from the stack; `hidden` and `masked` checked by layer id.
  - `prunedHidden(layerIds: List<String>, hidden)`: keep hidden ids that still exist.
  - `visibleEdits`/`visibleStack`: unchanged (tool-keyed render side); update KDoc to say they take tool ids.
  - `HiddenLayers`: KDoc only, values are layer ids, format unchanged.
- **Where**: `core/LayerList.kt`, `core/HiddenLayers.kt`. `LayersSheet.kt` needs no change (it passes `LayerRow` through).
- **Authorized By**: Scope "Edits list rows (`LayerList`, `LayersSheet`) carry the layer id"; "Hidden layers keyed by layer id. Old hidden files keyed by toolId map the same way".
- **Why**: The sheet callbacks act on whatever id the row carries. `prunedHidden` must compare ids, otherwise every fresh UUID layer would be pruned from the hidden set on the next `stackVersion`.
- **Considerations**: Legacy hidden rows equal legacy ids, so old files keep working with no migration code. A stray id equal to `GEOMETRY_ROW` is not possible: `crop` is not an `Edit` in the stack.

### Step 6: `MainActivity` on the id API

- **What**:
  - `hiddenLayers` holds layer ids. Convert at the render boundary with `stack.toolIdsOf(hiddenLayers)` in `effectiveEdits` (1232), `ToolCompare.edits` (1669), `flushThumb` (1120), the two `visibleStack` calls of the style dialog (6012, 6023) and `ExportProcessor.export` (6365).
  - `prunedHidden(stack.layerIds, hiddenLayers)` (1739).
  - `maskTarget` holds a layer id: `stack.maskFor(it)` (922) and `stack.setMask(id, ...)` (5944) work as is; mask label (4181-4184) looks the edit up by id; `effectiveMasks` (1250) adds the pending mask under the tool of the target layer, since it feeds the tool-keyed render.
  - Layers sheet (6147-6216): `LayerList.rows(stack, hiddenLayers, ...)`; `onToggle`, `onMask`, `onDelete` use `row.layerId` (`onDelete` calls `stack.removeLayer`); `onEdit` calls `layerReopen(row.tool)` and sets `stack.keepInPlace` to the ids of the current layers whose tool is in `layersKeptInPlace(destino.tool, row.tool)`.
  - All other `toolId` uses (lines 855-996, 1160, 1255-1266, 1367-1384, 3287-3798, 4326, 5574, 5587, 5900) are tool semantics and stay.
- **Where**: `MainActivity.kt` at the lines listed.
- **Authorized By**: Deliverable "Every `toolId`-addressed path in `EditStack`, `MainActivity`, `LayerList`/`LayersSheet` and `HiddenLayers` moved to the id API, or explicitly kept where `toolId` still means the tool itself"; Scope "Reopen, mask, hide and delete act on that id".
- **Why**: These are the places where a layer (not a tool) is addressed; the rest identify the tool being opened or reset.
- **Considerations**: The id-to-edit lookups can be inlined from the aligned `layerIds`/`edits` lists; no extra API needed. `layerReopen`/`layersKeptInPlace` must receive `row.tool`, not the id, because fresh ids are not tool names.

### Step 7: Identity tests and adapting existing tests

- **What**: In `LayerIdentityTest.kt` add: legacy load gives `layerIds == toolIds` and masks/hidden map to them; `toJson`/`fromJson` round trip keeps ids, masks and hidden flags on the same layers; a newly applied tool gets a non-tool id that survives save/load; re-applying an existing tool keeps its id and mask; undo/redo after `setMask`, `removeLayer` and a `keepInPlace` re-edit restore the same ids with their masks; `fromState` drops a uri-less `DoubleExpo` with its id; `StyleLayers.reusableJson` and `LookCodec` output contain no `ids`. Update `ReplaceInPlaceTest` (id argument), `HiddenLayersTest` and `LayerLabelTest` (`rows(stack, ...)`, `prunedHidden(ids, ...)`) and any test failing on `keepInPlace` with stacks built through `apply` (use `layerIds`).
- **Where**: `app/src/test/java/app/revela/core/LayerIdentityTest.kt`, the listed existing tests.
- **Authorized By**: Acceptance "Undo/redo after hide, mask, delete and re-edit restores the same layer ids with their masks"; "Saving and reopening a session keeps the ids"; Deliverable "Tests for migration and identity".
- **Why**: These pin the identity contract phase 2 builds on and give the mutation runs something to break.
- **Considerations**: Hide is not an undo step (hidden lives outside the stack), so the hide case checks that undo/redo do not change ids, which keeps the hidden set valid.

## Testing Plan

**Primary Verify Command**: `./gradlew testGithubDebugUnitTest testFdroidDebugUnitTest lintGithubDebug`

### Additional Checks (optional)

- Lint stays at the 46-issue baseline.
- Mutation (acceptance): flip the legacy default (legacy id = fresh id instead of `toolId`), the ids size check (always ignore stored ids), and the joint `DoubleExpo` filter in `fromState`; each must turn a test red. Report in the PR.
- Emulator (acceptance): open an existing session, hide a layer, mask another, delete a third, undo all three, force-stop and reopen; layers, masks and hidden flags come back as they were.

## Reality Check (optional)

- Non-blocking: the render side (`FramePipeline` mask lookup, hidden filtering in `effectiveEdits`/`ToolCompare`/`ThumbRender`/`ExportProcessor`) stays tool-keyed through `EditStack.masks` and `toolIdsOf`. This is exact while there is one layer per tool, but phase 2 must make mask lookup and hidden filtering layer-aware as soon as a tool can repeat. Primary should confirm this reading of "render dispatch stays tool-based".
- Non-blocking: a hidden flag no longer survives a remove plus re-add of the same tool inside one action (AUTO, in-tool reset confirmed with its opening look), because the re-added layer gets a fresh id. Today it survived only because `prunedHidden` runs after the action. This matches the intent written in #118 and does not affect saved renders.

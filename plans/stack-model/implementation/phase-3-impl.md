---
type: planning
entity: implementation-plan
plan: "stack-model"
phase: 3
status: active  # draft | active | completed | revised
created: "2026-12-24"
updated: "2026-12-24"
---

# Implementation Plan: Phase 3 - Copy and paste stack

> Implements [Phase 3](../phases/phase-3.md) of [stack-model](../plan.md)

## Approach

Phase 2 left everything the paste needs inside `EditStack`: stable ids, masks keyed by id, the `insertAfter` slot, `pushUndo` snapshots that hold edits, ids and masks together, and `toJson`/`fromJson` for a full `EditState` (edits, masks, ids). Hidden state lives outside the stack, in `MainActivity.hiddenLayers` (layer ids), persisted per session by `HiddenLayers`.

The change has three parts:

- **One new `EditStack.paste(source: EditStack, replace: Boolean): Map<String, String>`.** It gives every source layer a fresh id, remaps the source masks onto those ids and either replaces all layers and masks (Replace) or inserts the block right after `insertAfter`, or on top (Insert). It is one `pushUndo`, so one undo reverts it. It returns the old-to-new id map so the caller can carry the hidden flags. Geometry is never touched, so Replace keeps B's crop, which is what "geometry is not copied" means here.
- **One small clipboard store, `core/StackClipboard.kt`**, shaped like `HiddenLayers` (a `@Serializable` state, a file in `filesDir`, `runCatching` with a safe default). It stores the copied stack as `EditStack.toJson()` plus the hidden layer ids, and loads it back through `EditStack.fromJson`, which already realigns ids and drops a DoubleExpo layer without a photo. Copy overwrites the file, so the clipboard lives until the next copy, across photos and restarts.
- **UI**: "Copy edits" and "Paste edits" in the `LayersSheet` header, and a Replace/Insert dialog. The callbacks in `MainActivity` follow the pattern of `revertAll` and `onDelete`: change the stack and `hiddenLayers`, then `stackVersion++`, `persistSession()`, `persistHidden()`.

The overlay photo of a DoubleExpo layer travels inside the edit (`uri`), its read permission is already persistable (`overlayPickerLauncher`), and the `LaunchedEffect(overlayUri)` loader reacts to the new stack, so nothing extra is needed for Replace. Insert onto a photo that already has a DoubleExpo layer skips the copied DoubleExpo layer (Reality Check 1, option A).

No new abstraction beyond `StackClipboard`: no existing store holds a stack plus hidden ids. `SessionStore` is keyed by photo URI and `CustomStylesStore` stores `editsJson` without ids, masks or hidden state, so neither can hold what the scope asks to copy.

## Affected Modules

| Module | Change Type | Description |
|--------|-------------|-------------|
| `core/EditStack.kt` | modify | `paste(source, replace)`: fresh ids, mask remap, Replace or Insert at the slot, one undo step |
| `core/StackClipboard.kt` | create | Persistent clipboard: copied stack JSON plus hidden layer ids, and the hidden-id mapping on paste |
| `LayersSheet.kt` | modify | Copy and Paste header actions, Replace/Insert dialog |
| `MainActivity.kt` | modify | Clipboard state, copy and paste callbacks in the layers sheet block |
| `res/values/strings.xml`, `res/values-es/strings.xml` | modify | EN and ES strings |
| `app/src/test/java/app/revela/core/PasteStackTest.kt` | create | Paste modes, fresh ids, masks, hidden mapping, single undo, clipboard round trip |

## Required Context

| File | Why |
|------|-----|
| `app/src/main/java/app/revela/core/EditStack.kt` (603-617, 660-800, 964-1007, 1088-1151) | `EditState`, constructor id fallback, step state and `insertAfter`, `place`, `undo`/`redo`, `reset`, `toJson`/`fromJson`/`fromState`, `newId` |
| `app/src/main/java/app/revela/core/HiddenLayers.kt` | Store pattern to mirror (file in `filesDir`, `runCatching`, defaults) |
| `app/src/main/java/app/revela/core/LayerList.kt` (94-121) | `visibleStack`, `prunedHidden` (hidden ids must always be present layers, #118) |
| `app/src/main/java/app/revela/LayersSheet.kt` | Header row (Undo/Redo/Revert) where Copy and Paste go |
| `app/src/main/java/app/revela/EditorDialogs.kt` (332-346) | `RevertAllDialog`: dialog style to follow |
| `app/src/main/java/app/revela/MainActivity.kt` | `hiddenLayers` (676), `persistSession` (1134), `persistHidden`/`revertAll` (1266-1285), pruning effect (1732-1738), overlay loader (1743), layers sheet block (6141-6218) |
| `app/src/test/java/app/revela/core/RepeatedToolsTest.kt` | Test helpers and style for stack tests |

## Implementation Steps

### Step 1: `EditStack.paste`

- **What**: Add `fun paste(source: EditStack, replace: Boolean): Map<String, String>`.
  - Build `idMap`: each `source.layerIds[i]` to `newId()`. New ids: `source.layerIds.map { idMap.getValue(it) }`. New masks: `source.layerMasks` re-keyed through `idMap` (entries whose key is not a source layer are dropped).
  - Return an empty map without touching the stack when `source.edits` is empty.
  - `pushUndo()` once.
  - Replace: `current = source.edits`, `currentIds` = new ids, `currentMasks` = new masks. `geometry` is not touched.
  - Insert: position = index after `insertAfter` if that id is present, else the end. Insert the source edits and new ids there as one contiguous block, in source order. `currentMasks` = existing masks plus the new masks. Existing layers, ids and masks stay as they are.
  - Clear `insertAfter` after an Insert that used it.
  - DoubleExpo conflict on Insert (Reality Check 1, option A): when the target already has a DoubleExpo layer, Insert skips the source DoubleExpo layer together with its mask and hidden id.
- **Where**: `core/EditStack.kt`, next to `applyStyle`.
- **Authorized By**: Scope "Replace overwrites all current edits, masks and hidden state", "Insert adds the copied layers at the selected insert point (phase 2), or on top if none is selected, without touching existing layers", "Pasted layers get fresh layer ids. Pasting one action is one undo step"; Excludes "Copying geometry"; Acceptance 1, 2 and 4.
- **Why**: Paste must be one snapshot so that one undo reverts it (#226), and only `EditStack` can write edits, ids and masks in one `pushUndo`. `applyAll` and `applyStyle` cannot do it: they go through `place`, which replaces by tool outside a step and so would merge A's layers into B's. `reset` reuses ids by tool and drops masks. Fresh ids are what make two pastes of the same stack independent for masks and hidden flags.
- **Considerations**: The layers sheet is only reachable with no tool open (menu at `MainActivity` 5737 is inside `activeTool == null`), so no step is open during a paste and step anchors need no handling. Clearing the slot after use matches phase 2, where the slot clears once a step has used it. A slot id that no longer exists means top, as in `place`. Mutation targets: Replace vs Insert branch, slot index vs end, fresh ids vs reused source ids, mask re-keying, slot clearing.

### Step 2: Persistent clipboard `StackClipboard`

- **What**: New `core/StackClipboard.kt`:
  - `@Serializable data class CopiedStack(val stack: String = "", val hidden: List<String> = emptyList())`, where `stack` is `EditStack.toJson()`.
  - `object StackClipboard` with file `revela_portapapeles.json` in a given `dir`, `Json { ignoreUnknownKeys = true }`:
    - `save(dir, stack: EditStack, hidden: Set<String>)`: writes `CopiedStack(stack.toJson(), LayerList.prunedHidden(stack.layerIds, hidden).toList())`, inside `runCatching`.
    - `load(dir): CopiedStack?`: decodes, returns null on a missing or unreadable file or on an empty stack.
    - `stackOf(c: CopiedStack): EditStack = EditStack.fromJson(c.stack)`.
    - `pastedHidden(current: Set<String>, copied: CopiedStack, idMap: Map<String, String>, replace: Boolean): Set<String>`: the copied hidden ids mapped through `idMap` (unmapped ones dropped), alone for Replace, added to `current` for Insert.
- **Where**: `app/src/main/java/app/revela/core/StackClipboard.kt`.
- **Authorized By**: Scope "A clipboard that persists until the next copy, across photos and app restarts", "It copies every layer with its mask and hidden state"; Deliverable "Persistent clipboard storage with a backward-safe format"; Acceptance 3.
- **Why**: The clipboard must survive a force-stop, so it needs a file. No existing store fits (see Approach). Reusing `toJson`/`fromJson` keeps the stack format identical to sessions, with their existing id realignment and the drop of a DoubleExpo without photo. Taking `dir` instead of `Context`, like `HiddenLayers`, keeps it testable on the JVM. `pastedHidden` is a pure function so the hidden-state rule of both modes can be tested and mutated.
- **Considerations**: Backward-safe means defaults on every field, unknown keys ignored and any decode error read as "no clipboard". The file is not added to `BackupArchive.PLAIN_FILES`: the scope does not ask for the clipboard to travel in backups.

### Step 3: Copy and Paste in the edits sheet

- **What**:
  - `LayersSheet`: new parameters `canCopy: Boolean`, `canPaste: Boolean`, `onCopy: () -> Unit`, `onPaste: (replace: Boolean) -> Unit`. A second header row under Undo/Redo/Revert with `TextButton`s "Copy edits" (enabled when `canCopy`) and "Paste edits" (shown only when `canPaste`). "Paste edits" opens a local `PasteStackDialog` with title "Paste edits", body text, confirm buttons "Insert" and "Replace", and "Cancel".
  - Strings (EN / ES): `layers_copy` "Copy edits" / "Copiar modificaciones"; `layers_paste` "Paste edits" / "Pegar modificaciones"; `paste_message` "Insert adds the copied edits after the selected step, or on top. Replace swaps all current edits for them." / "Insertar añade las modificaciones copiadas detrás del paso elegido, o encima. Reemplazar cambia todas las actuales por ellas."; `paste_insert` "Insert" / "Insertar"; `paste_replace` "Replace" / "Reemplazar". "Cancel" reuses `R.string.cancel`.
  - `MainActivity`: `var copiedStack by remember { mutableStateOf(StackClipboard.load(context.filesDir)) }`. In the layers sheet block:
    - `canCopy = stack.edits.isNotEmpty()`, `canPaste = copiedStack != null`.
    - `onCopy`: `StackClipboard.save(context.filesDir, stack, hiddenLayers)`, then `copiedStack = StackClipboard.load(context.filesDir)`.
    - `onPaste(replace)`: `val c = copiedStack ?: return`, `val idMap = stack.paste(StackClipboard.stackOf(c), replace)`, return if empty. `hiddenLayers = StackClipboard.pastedHidden(hiddenLayers, c, idMap, replace)`, then `stackVersion++`, `persistSession()`, `persistHidden()`, and close the sheet.
- **Where**: `LayersSheet.kt`, `MainActivity.kt` (6141-6218, plus the `copiedStack` state near `hiddenLayers` at 676), `res/values/strings.xml`, `res/values-es/strings.xml` (next to `layer_insert_after`).
- **Authorized By**: Scope "'Copy stack' in the edits list", "'Paste stack' in the edits list when the clipboard is not empty, with a choice: Replace / Insert"; Deliverable "Copy and paste actions with the Replace/Insert dialog, strings in EN and ES".
- **Why**: The edits sheet is where the scope puts both actions, and its callbacks already own the "change stack, then persist session and hidden" sequence. Keeping `copiedStack` in Compose state is what lets "Paste edits" appear right after a copy without reading the file on every recomposition.
- **Considerations**: Labels use "modificaciones" / "edits", which is how the sheet is already named ("Ver modificaciones" / "View edits"). The second header row avoids overflowing the existing three buttons in Spanish. Copy uses the committed stack (no tool is open, see Step 1). Copying an empty stack is disabled, so the clipboard never holds nothing.

### Step 4: Tests

- **What**: New `app/src/test/java/app/revela/core/PasteStackTest.kt`:
  - Replace: B (with its own layers, a mask and a geometry) after `paste(A, true)` has exactly A's edits in A's order, masks equal to A's re-keyed by the returned map, no B ids left, and B's geometry unchanged.
  - Insert with slot: B = b1, b2, b3, `insertAfter = id(b1)`, `paste(A, false)` gives b1, A..., b2, b3. B's ids and masks are unchanged and `insertAfter` is null afterwards.
  - Insert without slot (and with a slot id that is gone) appends A on top.
  - Pasting A twice with Insert gives two disjoint id sets, none equal to A's ids. `setMask` on one copy and hiding one copy (through `pastedHidden` and `LayerList.visibleStack`) leave the other copy unmasked and visible.
  - One `undo()` after each mode restores B's edits, ids and masks exactly.
  - Pasting an empty source returns an empty map and adds no undo step.
  - `pastedHidden`: Replace returns only mapped copied ids; Insert keeps current ids and adds the mapped ones.
  - `StackClipboard` round trip in a temp dir: save, load, `stackOf` gives the same edits, masks and hidden; a second save replaces the first; a missing file, garbage text and `{}` all load as null; a file with an unknown extra key still loads.
- **Where**: `app/src/test/java/app/revela/core/PasteStackTest.kt`.
- **Authorized By**: Deliverable "Tests for both paste modes, id freshness, masks travelling with their layers and single-step undo"; Acceptance 1-5.
- **Why**: These pin the acceptance cases on the JVM, since Compose UI tests cannot run on API 37, and they give the mutation runs something to break.
- **Considerations**: Follow `RepeatedToolsTest` style (`kotlin.test`). The temp dir comes from `kotlin.io.path.createTempDirectory`.

## Testing Plan

**Primary Verify Command**: `./gradlew testGithubDebugUnitTest testFdroidDebugUnitTest lintGithubDebug`

### Additional Checks (optional)

- Lint stays at 48.
- Mutation (acceptance, report in the PR): Insert always appends (ignores the slot); Replace keeps B's layers; paste reuses the source ids; masks are not re-keyed; the slot is not cleared; `pastedHidden` keeps current ids on Replace. Each must turn a test red.
- Emulator walk-through via adb (acceptance): copy on photo A (with a mask and a hidden layer), open photo B with edits, Replace, undo; Insert after B's step 1, undo; Insert twice and mask/hide one copy; force-stop and reopen, Paste still offered; copy on B replaces the clipboard.

## Rollback Strategy (optional)

Revert the PR. The clipboard file is read only by this feature, and an orphan file left behind is harmless.

## Reality Check (optional)

Decisions recorded on 24-Dec-2026:

1. Insert-paste when both stacks have a DoubleExpo layer: option A. Insert skips A's DoubleExpo layer, together with its mask and hidden state, and B keeps its own. Replace is not affected. Revisit when #416 lands.
2. Accepted: undoing a Replace restores edits, ids and masks but not B's hidden state. Hidden layers live outside the undo history by design, as with Revert all. If it becomes a problem it gets its own issue.

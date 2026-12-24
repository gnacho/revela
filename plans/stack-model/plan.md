---
type: planning
entity: plan
plan: "stack-model"
status: draft  # draft | active | completed | abandoned
created: "2026-12-24"
updated: "2026-12-24"
---

# Plan: stack-model

Tracks issue #409. Reference: Snapseed's Stacks help, [answer/6155543](https://support.google.com/snapseed/answer/6155543).

## Problem / Context

revela's edit stack is keyed by tool. `EditStack.apply`, `applyAll` and `applyStyle` all do `filterNot { it.toolId == edit.toolId } + edit`, so each tool can have at most one layer. Everything else addresses a layer by its `toolId`:

- masks (`EditState.masks: Map<toolId, LayerMask>`);
- hidden layers (`HiddenLayers`, a separate file mapping sessionId to a set of toolIds);
- reopen from the edits list (`layerReopen`, `EditStack.keepInPlace` from #407);
- `removeTool`, undo/redo snapshots, styles/looks (`StyleLayers`, `LookCodec`) and `EffectiveAdjustments`.

Snapseed allows three things this model cannot express:

1. The same tool more than once.
2. Inserting a tool or filter after any selected step.
3. Copying a stack and pasting it onto another photo with Replace or Insert.

The render itself is already positional. `FramePipeline` applies layers in stack order, so each one reads the output of the previous one. Consecutive global colour layers are folded into one LUT pass with "last entry of each tool wins" semantics, which is only correct while a tool appears once.

## Target Outcome

The stack behaves like Snapseed's:

- a tool can appear several times;
- a new step can be inserted after any selected step;
- a whole stack can be copied from one photo and pasted onto another, replacing or inserting.

Every session, style and look saved before this work opens and renders pixel for pixel as it does today.

## Guiding Decisions & Constraints

- **Opening a tool from the tools menu creates a new step.** It starts from neutral (or the tool's opening look) and goes on top, as in Snapseed, even if the tool already has a layer. An existing layer is only re-touched from the edits list, in place (#407). User decision, 24-Dec-2026.
- **Copy stack copies everything,** as Snapseed does: all layers with their masks, including positional tools (Healing, Brush, Selective, Head pose). Geometry (crop, rotate, perspective, expand) is not part of the edit stack in revela and is not copied. User decision, 24-Dec-2026.
- **The copied stack stays available until another stack is copied** (Snapseed: "the Stack will remain copied until it is overwritten by another copied Stack"), across photos and app restarts.
- **Backward compatibility is mandatory.** Old `editsJson`, masks keyed by toolId, hidden-layer files, styles and look codes must load as one layer per tool and render identically. Any new serialized field gets a default that reproduces the old behaviour, validated by mutation (project rule).
- Usual project flow: one issue-linked PR per phase, CI green, squash merge.

### Scope-Bounding Assumptions

- Snapseed's "Insert" makes the preview drop the steps above the selected one until they are reapplied. revela may keep showing them, as long as the new step lands in the right slot and the final render is correct. This is a UI shortcut, not a different result.

## Requirements

### Functional

- [ ] Each layer has a stable identity that survives undo/redo, hide/show, masking, reopening and session save/load.
- [ ] Masks and hidden state attach to a layer identity, not to a tool.
- [ ] Opening a tool from the menu and applying adds a new layer on top, even if the tool already has one.
- [ ] Re-editing a layer from the edits list changes that layer in place (keeps #407).
- [ ] The edits list offers "Insert after" on a step. The next tool applied lands directly above that step.
- [ ] Repeated colour tools compose in stack order. Two Exposure layers add up, and a Tune before a filter differs from one after it.
- [ ] The edits list can copy the current stack. On another photo it can paste with Replace (overwrite all edits and masks) or Insert (at the selected position, or on top if none is selected).
- [ ] Old sessions, styles, look codes and hidden-layer files load and render exactly as before.

### Non-Functional

- [ ] Render is pixel-identical for any stack that has no repeated tool (existing invariant, from #8 and the LUT folding).
- [ ] One user action is one undo step: insert, paste and re-edit (existing invariant, #226).

## Scope

### In Scope

- Layer identity model, migration of masks and hidden layers, serialization.
- Menu semantics, repeated tools, colour folding with repeats, "Insert after" in the edits list.
- Copy stack / Paste stack (Replace, Insert), with a persistent clipboard.
- Styles and looks keep working with repeated tools: saving, applying, sharing codes and thumbnails.

### Out of Scope

- Reordering layers by drag and drop (Snapseed does not have it).
- Copying geometry.
- Showing mask strokes in orange (separate small gap, not part of #409).
- Multi-photo batch paste.

## Definition of Done

- [ ] All three phases merged, each with CI green and its acceptance criteria verified.
- [ ] Unit tests cover the migration of old sessions, masks, hidden layers, styles and look codes, with identical renders.
- [ ] Mutation testing on every new default and on every rule that decides placement, reported in each PR.
- [ ] Emulator walk-through on the final build: two Tune image steps around a filter; insert after the first step; copy, open another photo, paste with Replace and with Insert; undo each action once; reopen the app and confirm the session, the hidden layers and the masks.
- [ ] `revela.md` memory updated and #409 closed.

## Testing Strategy

- [ ] JVM unit tests in `app/src/test`: identity, migration, placement (apply, insert, re-edit), colour folding with repeats against a sequential reference render, and the paste modes.
- [ ] Golden-render tests: old fixtures (sessions with masks, hidden layers and looks) render byte-identical before and after each phase.
- [ ] Mutation runs on new defaults and on placement and folding rules, using the project's usual procedure.
- [ ] Emulator checks through adb/uiautomator per phase. Compose UI tests cannot run on API 37 (known limitation).

## Phases

| Phase | Title | Contribution | Why Separate | Detail | Status |
|-------|-------|--------------|--------------|--------|--------|
| 1 | Stable layer identity | Every layer, mask and hidden flag is addressed by layer id. Old data migrates. No visible change. | Pure model and serialization refactor across the whole app. It must land and be proven render-identical before behaviour changes on top of it. | [Phase](phases/phase-1.md) | pending |
| 2 | Repeated tools and insert after | New-step-from-menu semantics, colour folding with repeats, "Insert after" in the edits list | First user-visible change. Depends on ids, and is testable on its own on one photo. | [Phase](phases/phase-2.md) | pending |
| 3 | Copy and paste stack | Copy stack, Paste with Replace or Insert, persistent clipboard | Cross-photo feature, uses the insert slot from phase 2. | [Phase](phases/phase-3.md) | pending |

## Risks & Open Questions

| Risk/Question | Impact | Mitigation/Answer |
|---------------|--------|-------------------|
| Colour folding uses "last wins" (`EffectiveAdjustments.fromEdits`). With repeats it would drop the earlier layer. | Wrong render with repeated Tune or Curves | Phase 2: a repeated tool inside a run must not be folded with "last wins". Verified against a layer-by-layer reference. |
| Many call sites in `MainActivity` (39 `toolId` uses) and `EditStack` (50) | Missed path, e.g. a mask or hidden flag lost after undo | Phase 1 migrates every path behind the id API, and golden tests cover sessions with masks and hidden layers. |
| Tune image commits several value layers at once (`applyAll`) | A second Tune visit must create a new set of layers, not overwrite the first | Phase 2 acceptance includes two Tune visits around a filter. |
| Positional tools pasted onto a photo with another size or framing | Strokes land in fractional canvas positions, which can be meaningless on the new photo | Accepted by the user decision: it matches Snapseed. Fractions are kept, nothing is clamped. |
| Opening a tool from the menu no longer reopens its values | Users used to today's behaviour lose a shortcut | User decision. The edits list is the place to re-touch a layer, and the tool hint should say so. |

## Changelog

### 2026-12-24

- Phase 1 implementation plan authored and verified against the code. Per-layer masks and hidden state at the render boundary moved explicitly into phase 2.
- Plan created from issue #409. Decisions: the menu opens a new step from neutral, copy includes everything, 3 phases.

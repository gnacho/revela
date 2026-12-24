---
type: planning
entity: phase
plan: "stack-model"
phase: 1
status: pending  # pending | in_progress | completed | skipped
created: "2026-12-24"
updated: "2026-12-24"
---

# Phase 1: Stable layer identity

> Part of [stack-model](../plan.md)

## Objective

Give every layer in the stack a stable identity. Address masks, hidden state, reopening, deletion and undo/redo by that identity instead of by `toolId`. Make no behaviour or render change: the app still keeps one layer per tool after this phase.

## Scope

### Includes

- A layer id per stack entry, serialized with the session. Old sessions without ids get deterministic ids on load.
- Masks keyed by layer id. Old `masks` keyed by toolId map to the layer of that tool.
- Hidden layers keyed by layer id. Old hidden files keyed by toolId map the same way.
- `EditStack` API by layer id: replace in place, remove, mask get/set, the #407 anchor. Undo/redo snapshots keep ids.
- Edits list rows (`LayerList`, `LayersSheet`) carry the layer id. Reopen, mask, hide and delete act on that id.
- Styles, looks and look codes keep their current format and load as today. Ids are assigned when they are applied.

### Excludes

- Allowing a second layer of the same tool (phase 2).
- Any change to what the tools menu does (phase 2).

## Deliverables

- [ ] Layer identity in the model and in the session JSON, with backward-compatible defaults.
- [ ] Migration of masks and hidden layers from toolId to layer id on load.
- [ ] Every `toolId`-addressed path in `EditStack`, `MainActivity`, `LayerList`/`LayersSheet` and `HiddenLayers` moved to the id API, or explicitly kept where `toolId` still means the tool itself (render dispatch, tool lookup, labels).
- [ ] Tests for migration and identity, plus golden renders of old fixtures.

## Acceptance Criteria

- [ ] An old session with masks, hidden layers and a look opens with the same layers, masks and hidden flags, and renders byte-identical to `main`.
- [ ] Undo/redo after hide, mask, delete and re-edit restores the same layer ids with their masks.
- [ ] Saving and reopening a session keeps the ids, so masks and hidden flags stay on the same layers.
- [ ] Unit test suites green on both flavours, lint at baseline, and mutation on the migration defaults reported.
- [ ] Emulator: open an existing session, hide a layer, mask another, delete a third, undo all three, force-stop and reopen. Everything comes back as it was.

## Notes

- Accepted (24-Dec-2026): a tool removed and re-added within one action (AUTO, or resetting a tool and confirming its opening look) gets a new layer id, so it no longer inherits the old layer's hidden flag. A new layer is born visible, consistent with #118. No saved render changes.
- Accepted (24-Dec-2026): the render boundary keeps looking up masks and hidden layers by tool in this phase (`EditStack.masks` as a per-tool view). Making it per layer is a phase 2 deliverable.

- Ids must be stable across save/load and must not depend on list position. A position-based id would break as soon as phase 2 inserts layers.
- Keep `toolId` for what it really means: the kind of tool. Render dispatch (`FramePipeline`), labels and `toolForLayer` stay tool-based.

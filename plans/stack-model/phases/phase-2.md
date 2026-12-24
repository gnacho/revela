---
type: planning
entity: phase
plan: "stack-model"
phase: 2
status: pending  # pending | in_progress | completed | skipped
created: "2026-12-24"
updated: "2026-12-24"
---

# Phase 2: Repeated tools and insert after

> Part of [stack-model](../plan.md)

## Objective

Let a tool appear more than once and let a new step be inserted after any selected step, matching Snapseed's Stacks behaviour on a single photo.

## Scope

### Includes

- Opening a tool from the tools menu creates a new step. It starts from neutral (or the tool's opening look) and goes on top on Apply, even if the tool already has a layer. This applies to Tune image too: a second visit creates its own value layers.
- Re-editing from the edits list keeps changing the selected layer in place (#407, now by layer id).
- "Insert after" action on an edits-list row. The next tool applied lands directly above that row, then the insert point clears.
- The render boundary addresses masks and hidden layers per layer, not per tool. Phase 1 keeps `masks[e.toolId]` and the toolId-based hidden filtering in `FramePipeline`, `effectiveEdits`, `ToolCompare`, `ThumbRender` and `ExportProcessor`, which only works while a tool appears once.
- Colour folding in `FramePipeline` / `EffectiveAdjustments` is correct with repeated tools. Layers are applied in stack order, and a repeated tool inside a run is never collapsed with "last wins".
- Labels in the edits list distinguish repeated tools where needed, e.g. by position number, which rows already show.

### Excludes

- Copy and paste between photos (phase 3).
- Drag-and-drop reordering (out of scope for the plan).

## Prerequisites

- [ ] Phase 1 merged: layers, masks and hidden state are addressed by layer id.

## Deliverables

- [ ] Menu semantics: a new step from neutral, on top.
- [ ] Insert-after action and slot handling in `EditStack`, one undo step per insert.
- [ ] Per-layer masks and hidden state at the render boundary (preview, compare, thumbnails, export).
- [ ] Colour folding that composes repeated tools.
- [ ] Tests and the tool hint text updated: re-touching a layer is done from the edits list.

## Acceptance Criteria

- [ ] Tune image → Grainy film → Tune image gives three steps in that order. The render equals applying them one by one in a reference pass.
- [ ] Two Exposure layers of +0.5 each give the same result as the reference sequential render, not the result of a single +0.5.
- [ ] "Insert after" on step 1 of a 3-step stack, then applying Vignette, gives the order 1, Vignette, 2, 3. One undo removes it.
- [ ] Re-editing step 2 from the list keeps it at position 2.
- [ ] Any stack without repeated tools renders byte-identical to before (golden fixtures from phase 1).
- [ ] Unit test suites green on both flavours, lint at baseline, mutation on the placement and folding rules reported.
- [ ] Emulator walk-through of the cases above, with the session reopened after force-stop.

## Dependencies on Other Phases

| Phase | Relationship | Notes |
|-------|-------------|-------|
| 1 | blocked-by | Needs layer ids to hold two layers of the same tool. |
| 3 | blocks | Paste with Insert reuses the insert slot. |

## Notes

- The opening-look logic in `MainActivity` (`LaunchedEffect(activeTool)` seeds `workingEdit` from an existing layer) is what changes for the menu path. The list path keeps seeding from the selected layer.

---
type: planning
entity: phase
plan: "stack-model"
phase: 3
status: pending  # pending | in_progress | completed | skipped
created: "2026-12-24"
updated: "2026-12-24"
---

# Phase 3: Copy and paste stack

> Part of [stack-model](../plan.md)

## Objective

Copy the whole edit stack of one photo and paste it onto another, choosing Replace or Insert, as in Snapseed.

## Scope

### Includes

- "Copy stack" in the edits list. It copies every layer with its mask and hidden state, positional tools included. Geometry is not copied.
- A clipboard that persists until the next copy, across photos and app restarts.
- "Paste stack" in the edits list when the clipboard is not empty, with a choice:
  - **Replace** overwrites all current edits, masks and hidden state.
  - **Insert** adds the copied layers at the selected insert point (phase 2), or on top if none is selected, without touching existing layers.
- Pasted layers get fresh layer ids. Pasting one action is one undo step.

### Excludes

- Pasting onto several photos at once.
- Copying geometry.

## Prerequisites

- [ ] Phase 2 merged: repeated tools and insert slot exist.

## Deliverables

- [ ] Copy and paste actions with the Replace/Insert dialog, strings in EN and ES.
- [ ] Persistent clipboard storage with a backward-safe format.
- [ ] Tests for both paste modes, id freshness, masks travelling with their layers and single-step undo.

## Acceptance Criteria

- [ ] Copy on photo A, open photo B with its own edits. Replace leaves B with exactly A's layers and masks. Insert after B's step 1 puts A's layers between B's step 1 and step 2.
- [ ] Pasting the same stack twice with Insert gives two independent copies. Masking or hiding one does not affect the other.
- [ ] The clipboard survives a force-stop. It is replaced by the next Copy.
- [ ] One undo reverts a paste completely.
- [ ] Unit test suites green on both flavours, lint at baseline, mutation on the paste-mode rules reported.
- [ ] Emulator walk-through of the cases above.

## Dependencies on Other Phases

| Phase | Relationship | Notes |
|-------|-------------|-------|
| 2 | blocked-by | Insert mode reuses the insert slot, and repeated tools are needed when A and B share tools. |

## Notes

- Positional tools are copied as they are, in canvas fractions. On a photo with another aspect ratio they land at the same relative spot, as in Snapseed (user decision).

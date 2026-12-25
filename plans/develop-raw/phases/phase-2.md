---
type: planning
entity: phase
plan: "develop-raw"
phase: 2
status: pending  # pending | in_progress | completed | skipped
created: "2026-12-25"
updated: "2026-12-25"
---

# Phase 2: Develop tool

> Part of [develop-raw](../plan.md)

## Objective

Let the user develop a DNG from its raw data with Snapseed's Develop tool, with the developed raw as the base of preview, thumbnails and export.

## Scope

### Includes

- `Edit.Develop` (Exposure, Shadows, Highlights, Contrast, Structure, Temperature, Tint), defaults neutral, persisted with defaults on every field.
- Stack rules: at most one Develop layer, always at the bottom, not movable, re-editable from the edits list, excluded from styles and from copy and paste of geometry-like special cases only where the existing rules require it.
- Base image selection in `PreviewRender`, `ThumbRender` and `ExportProcessor`: developed raw when the stack has a Develop layer, embedded preview otherwise.
- Tool UI: menu entry only for RAW photos, auto-open on a RAW with no session, swipe and slider controls like other tools, EN and ES strings.
- A DNG with no usable preview but a decodable raw opens and goes to Develop.
- Copy and paste carries Develop between RAWs and drops it onto non-RAW photos (user decision 25-Dec-2026).
- A preview whose long side is under 1/4 of the default crop counts as no preview (user decision 25-Dec-2026).

### Excludes

- Changing how sessions without a Develop layer render.

## Deliverables

- [ ] `Edit.Develop` and its stack rules with tests.
- [ ] Pipeline integration for preview, thumbnails and export.
- [ ] Develop tool UI and strings.
- [ ] Emulator walk-through with the real DNGs.

## Acceptance Criteria

- [ ] A session without Develop renders exactly as before (test on a DNG session).
- [ ] Neutral Develop equals the phase 1 neutral output; each control moves the image in the expected direction (tests).
- [ ] Emulator: open each real DNG, Develop opens, adjust, Apply, add a filter, export, force-stop and reopen; cancel Develop leaves the preview base.
- [ ] Unit tests green on both flavours, lint not above base, instrumented sources compile, CI green, mutation with survivors reported.

## Dependencies on Other Phases

| Phase | Relationship | Notes |
|-------|-------------|-------|
| 1 | blocked-by | Needs the decoder and the linear parameter hook |

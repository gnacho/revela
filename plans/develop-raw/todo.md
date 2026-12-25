---
type: planning
entity: todo
plan: "develop-raw"
updated: "2026-12-25"
---

# Todo: develop-raw

> Tracking [develop-raw](plan.md)

## Active Phase: 1 - DNG decoder and neutral development

### Phase Context

- **Scope**: [Phase 1](phases/phase-1.md)
- **Implementation**: [phase-1-impl.md](implementation/phase-1-impl.md)
- **Latest Handover**: None
- **Relevant Docs**: `core/Tiff.kt`, `render/RawPreview.kt`, `render/PreviewRender.kt`, `render/ExportProcessor.kt`

### Completed

- [x] Phase 1 implementation plan (GainMap in, user decision) <!-- completed: 2026-12-25 -->
- [x] Phase 1 implemented: decoder + neutral development, MAD vs LibRaw <= 5.22, GainMap corner/centre 1.11, mutation 15/15 <!-- completed: 2026-12-25 -->

### Completed (phase 2)

- [x] Phase 2: Develop tool, base selection, own tone curve fitted to Android's render, compact panel, mutation 16/16, emulator walk-through <!-- completed: 2026-12-25 -->

### Pending

- Leica M 240 saturated blues colour difference, tracked in #431



## Changelog

### 2026-12-25

- Plan created from issue #429, scope approved by the user.

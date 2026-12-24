---
type: planning
entity: todo
plan: "stack-model"
updated: "2026-12-24"
---

# Todo: stack-model

> Tracking [stack-model](plan.md)

## Active Phase: none (plan complete)

### Phase Context

- **Scope**: [Phase 1](phases/phase-1.md)
- **Implementation**: [Phase 1 impl](implementation/phase-1-impl.md)
- **Latest Handover**: None
- **Relevant Docs**: `app/src/main/java/app/revela/core/EditStack.kt`, `core/HiddenLayers.kt`, `core/LayerList.kt`, `LayersSheet.kt`, `render/SessionStore.kt`, `render/SessionIndexStore.kt`, `core/StyleLayers.kt`, `core/LookCodec.kt`

### Pending

### In Progress

### Completed

- [x] Inventory every `toolId`-addressed path and classify it as layer identity or tool kind <!-- completed: 2026-12-24 -->
- [x] Golden fixtures: old sessions with masks, hidden layers and a look <!-- completed: 2026-12-24 -->
- [x] Layer id in the model and the session JSON, with migration on load <!-- completed: 2026-12-24 -->
- [x] Masks and hidden layers keyed by layer id, with migration <!-- completed: 2026-12-24 -->
- [x] Edits-list actions and the #407 anchor by layer id <!-- completed: 2026-12-24 -->
- [x] Tests, mutation and emulator walk-through, then the PR referencing #409 <!-- completed: 2026-12-24 -->
- [x] Author and verify the phase 1 implementation plan against the code <!-- completed: 2026-12-24 -->

### Blocked

## Changelog

### 2026-12-24

- Phase 3 implemented (copy and paste the stack with Insert or Replace, persistent clipboard): 12/12 mutants killed, emulator walk-through passed. Plan complete, closes #409.
- Phase 2 implemented (repeated tools, insert after, per-layer render boundary): 14/14 mutants killed, emulator walk-through passed. Double exposure stays single-instance (#416), styles with repeated tools in #417.
- Phase 1 implemented in PR #415 (golden CRC unchanged, 11/11 mutants killed, emulator walk-through passed). Phase 2 is next.
- Plan created from #409 with 3 phases. Phase 1 active.

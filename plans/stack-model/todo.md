---
type: planning
entity: todo
plan: "stack-model"
updated: "2026-12-24"
---

# Todo: stack-model

> Tracking [stack-model](plan.md)

## Active Phase: 1 - Stable layer identity

### Phase Context

- **Scope**: [Phase 1](phases/phase-1.md)
- **Implementation**: [Phase 1 impl](implementation/phase-1-impl.md)
- **Latest Handover**: None
- **Relevant Docs**: `app/src/main/java/app/revela/core/EditStack.kt`, `core/HiddenLayers.kt`, `core/LayerList.kt`, `LayersSheet.kt`, `render/SessionStore.kt`, `render/SessionIndexStore.kt`, `core/StyleLayers.kt`, `core/LookCodec.kt`

### Pending

- [ ] Inventory every `toolId`-addressed path and classify it as layer identity or tool kind <!-- added: 2026-12-24 -->
- [ ] Golden fixtures: old sessions with masks, hidden layers and a look <!-- added: 2026-12-24 -->
- [ ] Layer id in the model and the session JSON, with migration on load <!-- added: 2026-12-24 -->
- [ ] Masks and hidden layers keyed by layer id, with migration <!-- added: 2026-12-24 -->
- [ ] Edits-list actions and the #407 anchor by layer id <!-- added: 2026-12-24 -->
- [ ] Tests, mutation and emulator walk-through, then the PR referencing #409 <!-- added: 2026-12-24 -->

### In Progress

### Completed

- [x] Author and verify the phase 1 implementation plan against the code <!-- completed: 2026-12-24 -->

### Blocked

## Changelog

### 2026-12-24

- Plan created from #409 with 3 phases. Phase 1 active.

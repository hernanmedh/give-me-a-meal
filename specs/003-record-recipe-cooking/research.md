# Research and design decisions

## Recipe snapshot

**Decision.** Derive an opaque version from recipe ID, serving count and canonical requirements ordered by ingredient ID with normalized exact decimals and unit codes. Expose it with detail. For a fresh command, load the current published requirements and servings in one catalogue statement inside the locked command and compare versions. This snapshot defines when publication and the reviewed version are evaluated. Changes to labels or instructions leave the version intact.

**Rationale.** Authoritative requirements come from a consistent catalogue snapshot. Recipe orchestration calls the pantry through its application boundary with pantry-owned inputs. The stock allocator needs no recipe module dependency.

**Alternatives considered.** Client-submitted quantities could disagree with the catalogue, and a mutable version column would require an enforced increment on every requirement change.

## Lock, allocation and audit

**Decision.** Acquire the existing owner-scoped pantry lock and check the receipt before fresh validation. Under that lock, load eligible entries, allocate the complete recipe before writing, and reuse exact stock deduction rules. Evaluate the pantry-local date from one clock instant. Store a dedicated recipe-cooking source on existing consume events.

**Rationale.** Manual writes, proposal confirmation and cooking share one lock. Grouped events identify all stock touched by a cooking action without another inventory ledger.

**Alternatives considered.** One request per ingredient can partially apply. Client-side allocation can go stale. The existing aggregate availability read loses stock entry identifiers.

## Confirming a shortage

**Decision.** A shortage returns a persisted preview with the exact totals to deduct and the amounts missing. The preview receipt designates one key for confirmation. Recompute the totals under the pantry lock on confirmation. Deduct only after they match what was shown. If they differ, return a fresh preview. With no eligible stock, record an applied receipt without writing stock events.

**Rationale.** A cook may have obtained ingredients outside the tracked pantry. Confirmation lets them record the recipe without assuming any missing quantity was in stock. Binding one confirmation key to the preview makes retries safe.

**Alternatives considered.** Blocking shortages prevents users with incomplete inventories from recording meals. Deducting whatever remains automatically could surprise them.

## Durable terminal outcomes

**Decision.** Store applied and known business rejection outcomes as HTTP 200 result envelopes in the existing command receipts. Only pre-mutation business rejections can be recorded this way. Infrastructure or persistence errors roll back without a receipt. The JWT-derived pantry must match the request's expected scope before replay or execution. Persist the pending intent on the device before sending it.

**Rationale.** The current command receipt accepts 2xx responses. Stable rejections prevent a lost response from later turning into a deduction after stock changes. Scope checks protect pending requests when users switch accounts or a pantry is recreated.

**Alternatives considered.** Success-only receipts leave ambiguous retries for business rejections. A separate command ledger duplicates existing storage and lock behavior.

**Retention.** Keep server receipts and event metadata for the pantry lifetime under existing owner deletion rules. Delete pending device records after a definitive result, explicit local data deletion, or confirmed invalidation of the original scope. Ordinary disconnect suspends a pending intent. Store no bearer token in it.

# Research and proposed architecture decisions

## ADR-001 — One deployable with explicit application boundaries

**Decision.** Use a Spring Boot modular monolith with pantry and proposal use cases sharing one transaction manager. Use Java 21 and a Gradle build with a separate Kotlin Multiplatform application. Align compatible Spring Boot, Spring AI and Compose versions in foundation work.

**Rationale.** A single database commit covers stock, events and proposal state. Domain rules remain testable without framework wiring.

**Alternatives.** Services and asynchronous event delivery would introduce distributed consistency or reconciliation. A shared controller-to-repository path would make core rules difficult to reuse across manual and proposal operations.

## ADR-002 — Serialize writes per pantry

**Decision.** Lock the existing pantry row first in PostgreSQL at READ COMMITTED, then read current mutable data. Enforce null-safe active-key uniqueness in the database and keep immutable events and merge ancestry.

**Rationale.** A per-pantry lock covers absent keys, multiple entries and whole batches with a single lock order. It permits independent owners to write concurrently. Same-pantry bursts queue behind short transactions.

**Alternatives.** Entry-level locks need a strategy for missing keys and deterministic multi-key locking. Serializable transactions need whole-command retries and careful handling of uniqueness conflicts. Revisit granularity if measured lock waits warrant the change.

References — [PostgreSQL transaction isolation](https://www.postgresql.org/docs/17/transaction-iso.html), [CREATE INDEX](https://www.postgresql.org/docs/17/sql-createindex.html).

## ADR-003 — Exact quantities and immutable lineage

**Decision.** Use a BigDecimal quantity value object, decimal-string REST fields and PostgreSQL NUMERIC with explicit precision and range checks. Keep a merged source ID and a directed link to the surviving entry, plus append-only before/after events.

**Rationale.** The same quantity is preserved in mobile transport, database arithmetic and history. Recursive history handles successive merges and preserves the original IDs. A depleted key holder can be replenished without replacing its identity.

**Alternatives.** Scaled integers are exact but require scaling at every boundary. A fixed-scale NUMERIC column can round before validation. Rewriting event ownership would lose the original association. A closure table adds writes for history paths that are expected to be short.

Reference — [PostgreSQL numeric types](https://www.postgresql.org/docs/17/datatype-numeric.html).

## ADR-004 — Structured interpretation behind an outbound port

**Decision.** Use Spring AI against OpenAI with a schema-constrained object containing a list of candidate changes. Perform deterministic parsing, catalog matching and target resolution in application services. Proposals use explicit user confirmation and the same domain commands as manual changes.

**Rationale.** Schema constraints reduce parsing failures. Backend rules preserve correctness even when a provider returns a syntactically valid but incorrect candidate. Provider latency stays outside the pantry lock.

**Alternatives.** Letting the model call inventory tools gives it write authority. Rules-only parsing can remain a future alternative behind the same port but has limited input coverage for this slice.

Reference — [Spring AI structured output](https://docs.spring.io/spring-ai/reference/api/structured-output.html).

## ADR-005 — Online-first shared mobile integration

**Decision.** Share Compose screens, state and a Ktor client in common code. Use OkHttp on Android and Darwin on iOS, with platform secure credential storage.

**Rationale.** Both platforms share decimal representations and error handling. Server-owned state makes confirmation and merge behavior consistent. Network failure leaves the form available for retry with the same command ID.

**Alternatives.** Offline mutations require synchronization, conflict resolution and delayed confirmation semantics. Separate clients would duplicate contract behavior across platforms.

Reference — [Ktor client engines](https://ktor.io/docs/client-engines.html).

## ADR-006 — Explicit JDBC persistence for the pantry slice

**Decision (2026-11-23).** Retain the existing Spring JDBC adapters behind application ports rather than introduce JPA entities. All inventory writers share the PostgreSQL transaction manager and first-statement pantry lock. Manual additions/deductions and proposal confirmation invoke shared StockMutations application commands; source-specific audit events remain in their use cases. Multi-statement proposal reads use a repeatable-read transaction outside write commands.

**Rationale.** Explicit SQL makes null-safe keys, recursive lineage and the lock order visible and testable. This reconciles the implementation with the original JPA plan without replacing working transaction logic. JPA is still on the dependency path, but no JPA entities are authoritative inventory state.

**Verification.** Real PostgreSQL tests exercise runtime-role grants, migrations, transaction rollback, replay, owner isolation and overlapping requests. Architectural package rules continue to exclude adapters from domain/application dependencies.

## Privacy and retention decisions

Expire pending proposals after 30 days from creation or the last successful edit. Remove expired draft contents and remove cancelled draft contents after 30 days from cancellation through a bounded owner-scoped maintenance job. Preserve minimal terminal tombstones as described in the data model. Keep confirmed proposal summaries and their receipts alongside stock history for stable replay and audit. Retain inventory history and stock command receipts for the life of the pantry, subject to the foundation account deletion policy. Keep raw instructions and model responses only in request memory. Exclude them from logs, traces, receipts and inventory events. Configure the provider with the approved project data controls and verify its request retention policy before enabling production traffic. The approved pending lifetime and replay metadata lifecycle are recorded below.

## Confirmed product decisions

- **Pending-proposal retention.** Approved on 2026-11-23 and recorded in FR-005. The 30-day review window starts at creation or the last successful edit. Cancelled draft content is removed after 30 days from cancellation. Keep minimal owner-scoped replay metadata until pantry deletion.
- **Maximum inventory quantity.** Approved on 2026-11-23 and recorded in FR-006. The inclusive ceiling of 999999999999.999 applies to input quantities and resulting balances in every supported unit.
- **Review result.** The merge, replay and conflict refinements preserve the existing architecture and workflows. FR-006 now includes the approved ceiling. FR-005 now includes the approved proposal expiry and retention policy.

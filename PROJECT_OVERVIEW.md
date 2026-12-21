# GiveMeAMeal — Project Overview

> **Purpose:** A shared product and engineering reference for contributors and AI coding agents.
>
> **Status:** Living project overview, prepared 2026-11-23. The constitution, current feature specifications, and accepted architecture decisions govern implementation. If documents disagree, resolve the conflict explicitly.
>
> **Current-spec reconciliation:** FR-006 approves an inclusive cap of 999,999,999,999.999 for inputs and resulting balances. FR-005 approves a 30-day pending proposal window from creation or the last successful edit, removal of cancelled draft contents after 30 days, and minimal retry records until pantry deletion. These decisions supersede the provisional wording in the original overview.

## 1. Vision

GiveMeAMeal is a mobile-first, AI-assisted kitchen companion that helps people understand what food they have, decide what to cook, and buy what they are missing.

A user maintains a digital representation of their pantry, refrigerator, and freezer and asks questions such as “What can I cook with what I have?”, “I want an easy one-pot meal that takes about 15 minutes”, “I'm craving Mexican food today”, “What should I use before it expires?”, or “I bought two avocados, 500 g of chicken, and tortillas.”

### Product principles

1. Recommend recipes from an approved, structured catalogue. Stored recipe records control instructions and ingredient amounts.
2. Validate inventory changes, apply them transactionally, and preserve an audit trail.
3. Give users explicit confirmation over uncertain image and language input.
4. Deliver manual inventory and deterministic recipe matching independently of AI services.
5. Keep affiliate incentives out of recipe ranking and ingredient recommendations.
6. Minimize data shared with providers and retailers and protect pantry and account data.
7. Deliver a working end-to-end MVP before adding complex infrastructure or autonomous behavior.

## 2. Target users and primary journeys

The initial user is an individual home cook on Android or iOS. Germany is the initial market for retailer and affiliate exploration. Keep the core pantry domain market-independent.

### Know what is in the kitchen

Organize stock by pantry, refrigerator, freezer, or unspecified location. Add, view, consume, discard, and correct stock. Review optional expiry dates and change history.

### Enter groceries conveniently

| Input | Experience and guardrail | Delivery |
| --- | --- | --- |
| Manual | Choose ingredient, quantity, unit, location, and expiry. Validate and resolve the canonical ingredient. | Pantry MVP P1 |
| Natural language | Review and edit an interpreted batch before explicitly confirming it. | Pantry MVP P2 |
| Barcode | Look up an EAN/GTIN and possible package size. Ask how many packages the user owns. | Later |
| Photo | Identify candidate ingredients and ask for confirmation. Quantities may be uncertain, and appearance cannot establish expiry. | Later |

Open Food Facts is a potential barcode data source, subject to API, quality, licensing, and coverage evaluation. Mobile camera and barcode integrations are future work.

### Find a meal

Accept preferences about cuisine, diet, time, difficulty, or equipment. Shortlist eligible curated recipes, calculate pantry availability and missing ingredients, and provide explanations.

### Buy missing ingredients

Create an editable shopping list and optional retailer links. German retailer leads include REWE, Picnic, myTime.de, EDEKA24, and KoRo. Verify program availability, terms, deep links, product coverage, and postal-code restrictions before integration. Awin is a possible affiliate network. The [REWE merchant profile](https://ui.awin.com/merchant-profile/11652) is an investigation lead.

Use replaceable retailer adapters. Start with product or search deep links. Verify cart API availability before relying on it. Disclose affiliate relationships and review German privacy, consumer-protection, and tracking-consent requirements.

### Get proactive help

Expiry-aware suggestions, weekly plans, low-stock reminders, and notifications are future ideas. Inventory changes and purchases require user authority.

## 3. Conceptual mobile navigation

The early concept has Home for conversation and suggestions, Recipes for curated browsing and pantry coverage, Pantry for inventory and entry, Shopping for lists and retailer links, and Plan for later meal planning and reminders. This remains a concept. The current technical direction is shared Compose Multiplatform UI.

## 4. Catalogue-first recipe system

Store recipe identity, description, cuisine, tags, difficulty, prep and cook times, servings, canonical ingredients with quantities and units, ordered instructions, dietary attributes, and suitable provenance and licensing metadata.

1. Interpret intent and constraints.
2. Apply deterministic eligibility filters to the curated catalogue.
3. Compare recipe ingredients with recorded stock using explicit quantity and unit rules.
4. Shortlist eligible recipe IDs.
5. Optionally have AI rank the shortlist or explain subjective fit.
6. Validate returned IDs against the shortlist.
7. Render authoritative instructions and amounts from storage.
8. Calculate missing ingredients and shopping suggestions in backend logic.

Keep substitutions backed by validated catalogue rules if introduced. PostgreSQL and conventional queries are sufficient initially. Embeddings and RAG are optional for appropriate unstructured knowledge.

## 5. Pantry Management MVP

The [feature specification](specs/001-pantry-management-mvp/spec.md) defines exact behavior.

- One private pantry per authenticated user. Account registration, login UX, and sharing are outside this feature.
- Shared canonical ingredients and explicitly created pantry-private identities. Ambiguity requires clarification.
- Add positive quantities with explicit units and optional location and expiry.
- Support `count`, `g`, `kg`, `mL`, and `L` in exact 0.001 increments, including fractional counts. Reject excess precision and quantities above the approved ceiling.
- Use the existing unit for ordinary quantity changes. Unit correction requires an explicit replacement quantity.
- Match on canonical ingredient, unit, location, and expiry. Two missing values for an optional field match. Different keys remain separate.
- Display positive expired stock with a flag. Expiry creates no deduction or event. Hide zero stock in available views while retaining history.
- Support addition, consumption, disposal, absolute quantity setting, and correction. Explicitly select a stock entry for ambiguous deductions. Never permit negative stock.
- When a correction produces a matching key, merge balances and preserve both original IDs and their full event lineage.
- Record actor, time, source, entry, delta, and before/after values where relevant. Record applied changes only. Keep raw instructions out of inventory history.
- Parse natural language into reviewable operations. Unresolved fields remain visible. Users can edit or cancel. Confirm only a fully valid batch, revalidating against current stock and committing all stock changes and events atomically.
- Resolve identifiers and permissions in application logic. “2 avocados” can supply a count. “Some peppers” requires clarification.
- Scope reads and writes to the authenticated owner's pantry. Concurrent operations must preserve a valid serial result, including when users race additions, deductions, and confirmation.

Photo recognition, barcode scanning, recipes, shopping lists, affiliate integrations, notifications, onboarding, and sharing are outside the Pantry Management MVP.

## 6. Technology and architecture

| Layer | Direction |
| --- | --- |
| Mobile | Kotlin Multiplatform and Compose Multiplatform |
| Backend | Java 21 and Spring Boot modular monolith |
| AI | Spring AI and OpenAI behind a replaceable interpretation port |
| Database and migrations | PostgreSQL with Flyway |
| Persistence | The recipe catalogue uses Spring Data JPA with adapter-owned models and MapStruct. Pantry adapters use Spring JDBC. See [ADR-007](docs/architecture/recipe-catalogue-persistence.md). |
| Mobile networking | Shared Ktor client, with OkHttp on Android and Darwin on iOS |
| Build and CI | Gradle and GitHub Actions |
| Testing | JUnit, AssertJ, Mockito, Testcontainers, Cucumber JVM, JaCoCo, and mobile tests |

Keep compatible dependency versions pinned. Introduce additional infrastructure only for measured needs.

| Module | Responsibility |
| --- | --- |
| Identity | Authenticated actor mapping and private pantry provisioning |
| Ingredients | Canonical catalogue, aliases, deterministic resolution and private identities |
| Pantry | Quantities, inventory operations, corrections, merges, events and history |
| Proposals | Revisions, review, cancellation and batch confirmation |
| Interpretation | Structured candidate extraction without authority to write stock |
| Bootstrap | Wiring, REST, security, migrations and observability |

REST adapters call application use cases, which call domain rules and outbound ports. Persistence and AI adapters implement those ports. Keep the pantry domain free of Spring AI, JPA entities, and provider SDK types.

Send the user's instruction and a generic extraction schema to the AI provider. Keep pantry snapshots and account IDs local. Call the provider outside inventory write transactions and treat returned candidates as untrusted. Keep raw instructions and responses in request memory and verify provider data controls before production.

## 7. Persistence, transactions, and retention

The [data model](specs/001-pantry-management-mvp/data-model.md) and [architecture decisions](specs/001-pantry-management-mvp/research.md) detail the records and invariants.

- Pantry records bind a stable owner ID to a private pantry and IANA time zone.
- Ingredient records have a canonical identity, normalized name, scope, and aliases.
- Stock records include a pantry-scoped ID, ingredient, unit, location, expiry, exact balance, revision, and optional merge pointer.
- Proposal records include lifecycle state, revision, structured items, unresolved fields, stock selection, and confirmation metadata.
- Append-only inventory events preserve original stock identity, actor, source, sequence, snapshots, and operation group.
- Command receipts retain the request fingerprint and stable committed result for safe replay.

Lock the pantry row first in a PostgreSQL transaction, then read mutable state, validate, write, append events, and commit. Serialize writes within a pantry and allow separate pantries to proceed concurrently. Use a null-safe unique key for unmerged stock, including zero-balance rows. Retired rows preserve identity without holding an active key.

Represent quantities as Java BigDecimal, PostgreSQL NUMERIC, and decimal strings in JSON. Repeated merges such as A → B → C expose all original events once. Detect stale absolute sets and corrections, check fingerprint mismatches on command replay, and prevent concurrent confirmation from applying a batch twice. Failed confirmations remain editable where appropriate. Evaluate stock expiry in the pantry's local calendar.

Pending proposals expire after 30 days from creation or the last successful edit. Remove expired contents and remove cancelled draft contents after 30 days from cancellation. Keep minimal replay metadata until pantry deletion. Retain confirmed proposal summaries and inventory history for the pantry lifetime. Account deletion and production provider retention still require foundation work.

## 8. REST and mobile integration

Use the [REST contract](specs/001-pantry-management-mvp/contracts/rest.md) for routes, payloads, and errors.

The mobile app uses server-owned stock and online-first operation. Use decimal strings, explicit date handling, entry selection for deductions, editable AI proposal items, per-item errors, stable retry IDs, and revision checks. Use secure platform credential storage and provide meaningful empty, expired, loading, unresolved, conflict, and retry states. Offline mutation and synchronization are outside the first release.

## 9. Testing and engineering quality

| Level | Tools and focus |
| --- | --- |
| Unit | JUnit, AssertJ, and Mockito for exact quantities, resolution, stock rules, merges, and proposals |
| Integration | Spring Boot Test and PostgreSQL Testcontainers for real transactions, migrations, security, replay, and concurrency |
| Acceptance | Cucumber JVM and Gherkin for user behavior traced to requirements |
| Mobile | Kotlin and Compose UI tests for shared state, forms, errors, and confirmation |
| Coverage | JaCoCo with at least 85% aggregate line coverage for backend domain and application code, plus branch review |
| CI | GitHub Actions for required unit, integration, and acceptance suites |

Stub external AI at the boundary for most tests. Use controlled overlap with real separate PostgreSQL transactions for concurrency cases and assert final outcomes, balances, and event counts. A competing deduction test should show one success and one rejection when both requests together would overdraw stock. A proposal acceptance test should show unchanged stock and history during review, then both additions after confirmation.

## 10. Spec-driven development

Use GitHub Spec Kit and OpenAI Codex. Spec Kit's Python and uv dependencies are development tooling. The application backend is Java.

Maintain the [constitution](.specify/memory/constitution.md), specify behavior, clarify consequential choices, plan implementation, generate ordered tasks, analyze consistency, and deliver verified vertical slices. Typical commands include `$speckit-constitution`, `$speckit-specify`, `$speckit-clarify`, `$speckit-plan`, `$speckit-tasks`, `$speckit-analyze`, and `$speckit-implement`.

The constitution governs the project. The specification governs behavior. The plan, research, data model and ADRs record implementation choices. The REST contract defines API behavior. The task list tracks delivery and verification. This overview supplies context and vocabulary.

## 11. Suggested roadmap

1. Foundation for builds, KMP shells, PostgreSQL, Flyway, authentication, and CI.
2. Manual pantry inventory and history.
3. Natural-language pantry input with review and confirmation.
4. Curated recipe catalogue and deterministic pantry-aware matching with optional AI ranking and explanation.
5. Barcode and photo entry with explicit confirmation.
6. Shopping lists and German retailer integrations with disclosed affiliate links.
7. Explore meal planning, expiry suggestions and reminders.

The catalogue may be seeded earlier to validate the cooking experience. Deliver a small working slice before expanding infrastructure.

## 12. Open decisions and verification

- Production authentication provider and onboarding.
- Recipe sourcing, rights, editorial review, and seeding.
- Dietary and allergy handling and substitutions.
- German retailer terms, product matching, deep links, and legal review.
- Future conversion and more expressive package units.
- Deployment, monitoring, secret management, and production infrastructure.
- Account deletion and provider retention controls.
- Proactive permissions, notification preferences and scheduling.
- Potential web, WhatsApp, and voice channels after mobile validation.

## 13. Python learning track

Java and Spring AI are suitable for the application backend. Python remains available as a separate learning or experimentation track for FastAPI, Pydantic, the OpenAI SDK, evaluation, or LangGraph.

## 14. Repository references

- [Pantry feature specification](specs/001-pantry-management-mvp/spec.md)
- [Implementation plan](specs/001-pantry-management-mvp/plan.md)
- [Data model](specs/001-pantry-management-mvp/data-model.md)
- [Research and architecture decisions](specs/001-pantry-management-mvp/research.md)
- [REST contract](specs/001-pantry-management-mvp/contracts/rest.md)
- [Validation guide](specs/001-pantry-management-mvp/quickstart.md)
- [Implementation tasks](specs/001-pantry-management-mvp/tasks.md)
- [Project constitution](.specify/memory/constitution.md)

**Guidance for Codex:** Read this overview for product context, then consult the constitution and current feature specification. Preserve approved behavior and keep future ideas outside the active implementation scope.


## 15. Implementation handoff — 2026-11-23

The task list now records 41 of 43 tasks complete. The two remaining tasks are external verification, not waived release gates: T041 (approved OpenAI project retention/data controls and live smoke check) and T042 (native Android/iOS walkthroughs).

- Fixed default-profile startup without OpenAI credentials by disabling unused model types, and corrected authenticated JWT conversion that previously rejected valid users with 403.
- Manual and proposal additions/deductions share application commands. Proposal reads use a consistent snapshot; review responses include owner-scoped ingredient/stock choices and field-specific issues. Malformed requests and persistence failures return sanitized problem responses.
- Added PostgreSQL fixtures using signed test JWTs, real HTTP, the actual Flyway migrations and a separate restricted runtime login. Covered ownership, exact arithmetic, replay, overlapping stock writes and proposals, competing corrections/merges, rollback after writes, expiry/cleanup, event permissions, migration failure/checksum drift and lock timeout recovery.
- Added Android Keystore encrypted session storage, iOS device-only Keychain storage, proposal view-model tests, a SwiftUI iOS host, and Android/shared-test and macOS iOS CI jobs. Android debug assembly and five shared mobile tests pass. iOS source, Keychain behavior and the new macOS job have not been built or exercised here.
- Final backend check passes: 43 unit tests, 19 PostgreSQL integration tests, and 21 executable acceptance cases. Aggregate domain/application coverage is 93.65% of lines and 82.97% of branches; the unchanged 85% line gate passes. Remaining branch gaps are recorded in the validation guide.
- No Android device or configured emulator was available. Windows cannot run the iOS walkthrough. OpenAI account-level settings and live output were not verified. No hosted CI run occurred because no Git remote is configured; the workspace still has no initial commit.

See the [validation guide](specs/001-pantry-management-mvp/quickstart.md) for exact commands, runtime-role grants, session integration, platform build instructions and remaining checks. ADR-006 reconciles the existing JDBC persistence with the original JPA plan. Barcode/photo input, recipes and shopping remain future features outside this Pantry MVP.

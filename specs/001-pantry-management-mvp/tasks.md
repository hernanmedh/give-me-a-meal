# Tasks — Pantry Management MVP

**Inputs** — [Specification](spec.md), [plan](plan.md), [data model](data-model.md), [REST contract](contracts/rest.md), [architecture decisions](research.md), [validation guide](quickstart.md), and [constitution](../../.specify/memory/constitution.md).

Paths are proposed repository-relative implementation targets. **[P]** marks work that can run concurrently with the other work listed in its dependency group once prerequisites are complete. Implementations use the reviewed design and its owner-scoped transaction model.

## Phase 1 — Setup
- [X] T001 Initialize the Gradle wrapper and module layout, pin Java 21 and compatible Spring Boot, Spring AI, Kotlin and Compose versions in `gradle/wrapper/gradle-wrapper.properties` and `settings.gradle.kts` and `gradle.properties`.
- [X] T002 [P] Configure backend dependencies, separate JUnit, PostgreSQL integration and Cucumber tasks, and merged JaCoCo reporting and verification in `backend/build.gradle.kts` and `backend/src/acceptanceTest/java/com/givemeameal/acceptance/PantryAcceptanceSuite.java`.
- [X] T003 [P] Set up Android and iOS Compose targets and shared Ktor serialization and networking dependencies in `mobile/composeApp/build.gradle.kts`.
- [X] T004 Run backend unit, integration, acceptance and coverage gates on pull requests and mainline pushes using a Docker-capable runner in `.github/workflows/ci.yml`.

## Phase 2 — Foundation

Complete shared infrastructure before connecting story implementations. Apply the approved quantity ceiling and proposal retention rules when implementing stock range checks and draft expiry.
- [X] T005 [P] Record maintainer approval or a revised policy for the quantity ceiling and align FR-006 and range expectations with the decision in `specs/001-pantry-management-mvp/research.md` and `specs/001-pantry-management-mvp/spec.md`.
- [X] T006 [P] Wire verified issuer, audience, signature and token times and map issuer/subject to a stable internal account ID in `backend/src/main/java/com/givemeameal/identity/adapter/security/PantrySecurityConfig.java` and `backend/src/main/java/com/givemeameal/identity/application/AuthenticatedActor.java`.
- [X] T007 [P] Configure Flyway and PostgreSQL with separate migration and runtime roles, transactional migration and fail-closed startup in `backend/src/main/resources/application.yml` and `backend/src/main/resources/db/runtime-grants.sql`.
- [X] T008 [P] Provide the shared mobile API client, platform-protected token storage and exact decimal string and problem codecs in `mobile/composeApp/src/commonMain/kotlin/com/givemeameal/network/PantryApiClient.kt` and `mobile/composeApp/src/androidMain/kotlin/com/givemeameal/network/AndroidTokenStore.kt` and `mobile/composeApp/src/iosMain/kotlin/com/givemeameal/network/IosTokenStore.kt`.
- [X] T009 Create unique owner-to-pantry storage and idempotent provisioning from verified actors, with the UTC time-zone fallback in `backend/src/main/resources/db/migration/V1__pantry_ownership.sql` and `backend/src/main/java/com/givemeameal/identity/application/PantryProvisioning.java`.
- [X] T010 Implement the first-statement per-pantry lock at READ COMMITTED, scoped receipts, canonical fingerprints covering route, revision, item order and null versus omitted, and committed-result replay in `backend/src/main/resources/db/migration/V2__command_receipts.sql` and `backend/src/main/java/com/givemeameal/pantry/application/PantryCommandExecutor.java`.
- [X] T011 Map authentication, private-resource lookup, lock timeouts and sanitized integrity faults to the shared problem format in `backend/src/main/java/com/givemeameal/bootstrap/PantryProblemHandler.java`.
- [X] T012 Provide PostgreSQL fixtures, independent transactions and bounded concurrency barriers, and verify Flyway startup failure, checksum drift, lock timeout and stable error mapping in `backend/src/testSupport/java/com/givemeameal/support/PostgresPantrySupport.java` and `backend/src/integrationTest/java/com/givemeameal/bootstrap/DatabaseFoundationIT.java`.
- [X] T013 Enforce directional domain, application and adapter package boundaries in the backend test gate in `backend/src/test/java/com/givemeameal/architecture/ModuleBoundariesTest.java`.

## Phase 3 — US1 Add and view ingredients (P1)

**Goal** — Enter stock manually and see its location, exact balance and expiry.

**Independent test** — Start empty, resolve aliases and add stock across the three named locations and unspecified. Confirm matching keys sum, differing keys remain separate, ambiguous or incomplete input leaves stock unchanged, and expired positive stock remains visible.
- [X] T014 [P] [US1] Test exact increments, unit rules, ingredient normalization and ambiguous versus unknown resolution with JUnit and AssertJ in `backend/src/test/java/com/givemeameal/pantry/domain/QuantityTest.java` and `backend/src/test/java/com/givemeameal/ingredients/application/IngredientResolutionTest.java`.
- [X] T015 [P] [US1] Define REST integration cases for resolve/create and add/list, including nullable match-key uniqueness, same-pantry references, quantity bounds, response loss and concurrent add to present and absent keys in `backend/src/integrationTest/java/com/givemeameal/pantry/PantryApiIT.java`.
- [X] T016 [P] [US1] Express story 1 acceptance and exact-decimal behavior with FR tags and bind observable results to REST in `backend/src/acceptanceTest/resources/features/add_and_view.feature` and `backend/src/acceptanceTest/java/com/givemeameal/acceptance/AddAndViewSteps.java`.
- [X] T017 [US1] Implement shared and owner-private ingredients, normalized aliases and explicit creation under the lock after re-resolution in `backend/src/main/resources/db/migration/V3__ingredients.sql` and `backend/src/main/java/com/givemeameal/ingredients/application/IngredientCatalog.java`.
- [X] T018 [US1] Implement exact quantities and supported units, stock and event schemas with a nullable retirement pointer reserved for US2, private ingredient visibility checks, and the null-safe partial unique index that includes zero unmerged entries in `backend/src/main/resources/db/migration/V4__stock_and_events.sql` and `backend/src/main/java/com/givemeameal/pantry/domain/Quantity.java`.
- [X] T019 [US1] Implement transactional addition, immutable event append and receipt persistence, plus owner-scoped location and ingredient filtering, pagination and derived expiry in `backend/src/main/java/com/givemeameal/pantry/application/AddStock.java` and `backend/src/main/java/com/givemeameal/pantry/application/StockQuery.java`.
- [X] T020 [US1] Expose ingredient resolve/create and stock addition/list contracts with decimal strings and problem responses in `backend/src/main/java/com/givemeameal/ingredients/adapter/web/IngredientsController.java` and `backend/src/main/java/com/givemeameal/pantry/adapter/web/StockController.java`.
- [X] T021 [US1] Build manual entry, canonical selection and creation, four location groups, exact quantities, empty state and expiry, with same-key transport retry in `mobile/composeApp/src/commonMain/kotlin/com/givemeameal/pantry/StockScreen.kt` and `mobile/composeApp/src/commonMain/kotlin/com/givemeameal/pantry/StockViewModel.kt`.

## Phase 4 — US2 Update stock, correct mistakes, and review history (P1)

**Goal** — Record usage, disposal, set and corrections and follow history through repeated merges.

**Independent test** — Seed stock, consume and discard from a chosen ID, set and correct quantities, then merge A → B → C. Verify history from every original ID, no overdraw, and owner-only access.
- [X] T022 [P] [US2] Unit-test reviewed key comparisons, revisions, signed deductions, no conversion and replacement quantity rules in `backend/src/test/java/com/givemeameal/pantry/domain/StockAdjustmentTest.java`.
- [X] T023 [P] [US2] Define REST and PostgreSQL cases for deductions, set, correction and both history routes, including competing writes, immutable events, cross-owner references, chained history, tied timestamps and cursor invalidation in `backend/src/integrationTest/java/com/givemeameal/pantry/PantryApiIT.java` and `backend/src/integrationTest/java/com/givemeameal/bootstrap/DatabaseFoundationIT.java`.
- [X] T024 [P] [US2] Bind the manual adjustment and domain race scenarios and the existing merge-lineage Gherkin to authenticated REST in `backend/src/acceptanceTest/resources/features/pantry_integrity.feature` and `backend/src/acceptanceTest/resources/features/merge_lineage.feature` and `backend/src/acceptanceTest/java/com/givemeameal/acceptance/StockAdjustmentSteps.java`.
- [X] T025 [US2] Enforce write-once same-pantry merge pointers and database protection against retired targets, self-links and cycles; preserve zero-balance source rows and original event IDs in `backend/src/main/resources/db/migration/V5__merge_lineage.sql`.
- [X] T026 [US2] Implement reusable deductions, set and correction commands with current balance validation, revision checks and atomic correction/merge events in `backend/src/main/java/com/givemeameal/pantry/application/AdjustStock.java` and `backend/src/main/java/com/givemeameal/pantry/domain/StockAdjustment.java`.
- [X] T027 [US2] Implement owner-scoped recursive history with the current root, distinct original events, descending sequences and cursor watermark and lineage checks in `backend/src/main/java/com/givemeameal/pantry/adapter/persistence/StockHistoryRepository.java` and `backend/src/main/java/com/givemeameal/pantry/application/StockHistoryQuery.java`.
- [X] T028 [US2] Expose deduction, set, correction and both history routes and actionable stale, merged, reclassified, insufficient and history-changed conflicts in `backend/src/main/java/com/givemeameal/pantry/adapter/web/StockAdjustmentController.java` and `backend/src/main/java/com/givemeameal/pantry/adapter/web/StockHistoryController.java`.
- [X] T029 [US2] Build explicit deduction target selection, correction and history screens; preserve edit input on conflicts and route to surviving history without silently retrying a mutation in `mobile/composeApp/src/commonMain/kotlin/com/givemeameal/pantry/AdjustStockScreen.kt` and `mobile/composeApp/src/commonMain/kotlin/com/givemeameal/pantry/StockHistoryScreen.kt`.

## Phase 5 — US3 Review and confirm changes from natural language (P2)

**Goal** — Interpret instructions into editable proposals and apply a complete batch only after explicit confirmation.

**Independent test** — Submit the two-ingredient example and verify no stock changes during review. Edit and confirm it, then try ambiguous input, cancellation and a batch with an invalid later item. Verify exact results and all-or-nothing history.
- [X] T030 [P] [US3] Confirm proposal expiry, the proposed 30-day window and minimal tombstone retention with the maintainer; update the specification and policy if approved or revised in `specs/001-pantry-management-mvp/research.md` and `specs/001-pantry-management-mvp/spec.md`.
- [X] T031 [P] [US3] Unit-test resolution issues, revision transitions, target selection and ordered staged commands using Mockito at application ports in `backend/src/test/java/com/givemeameal/proposals/application/ProposalReviewTest.java`.
- [X] T032 [P] [US3] Define REST and PostgreSQL cases for all five proposal routes, access control, commit-response loss, replay with same and fresh keys, post-flush rollback, competing confirmations, stale revision and expiry boundary and cleanup in `backend/src/integrationTest/java/com/givemeameal/proposals/ProposalApiIT.java` and `backend/src/integrationTest/java/com/givemeameal/bootstrap/DatabaseFoundationIT.java`.
- [X] T033 [P] [US3] Bind the story 3 and natural-language domain scenarios to REST with a deterministic interpretation fake in `backend/src/acceptanceTest/resources/features/review_proposals.feature` and `backend/src/acceptanceTest/java/com/givemeameal/acceptance/ProposalSteps.java`.
- [X] T034 [US3] Persist structured proposals, ordered items, revisions, target snapshots and confirmation results using owner-scoped references and the approved retention policy in `backend/src/main/resources/db/migration/V6__proposals.sql` and `backend/src/main/java/com/givemeameal/proposals/adapter/persistence/ProposalRepository.java`.
- [X] T035 [US3] Implement bounded Spring AI/OpenAI structured extraction against the interpretation port with validated output and sanitized error handling; keep provider calls outside transactions in `backend/src/main/java/com/givemeameal/proposals/application/InterpretationPort.java` and `backend/src/main/java/com/givemeameal/interpretation/adapter/OpenAiInterpretationAdapter.java`.
- [X] T036 [US3] Implement create, review, edit and cancel with deterministic catalog resolution, explicit target selection and safe fingerprints for instructions; exclude raw instructions and output from persistence and logs in `backend/src/main/java/com/givemeameal/proposals/application/ProposalReview.java`.
- [X] T037 [US3] Implement approved expiry checks, cleanup and minimal tombstones under the pantry lock, including safe replay after draft removal in `backend/src/main/java/com/givemeameal/proposals/application/ProposalRetention.java`.
- [X] T038 [US3] Implement confirmation with revision checks, ordered shared commands and one commit for stock, events, state and receipts; replay the original result without repeated stock effects in `backend/src/main/java/com/givemeameal/proposals/application/ConfirmProposal.java`.
- [X] T039 [US3] Expose proposal creation, read, edit, confirmation and cancellation routes, including per-item issues, stale state and approved expiry responses in `backend/src/main/java/com/givemeameal/proposals/adapter/web/ProposalController.java`.
- [X] T040 [US3] Build instruction entry, review and item editing with target selection, cancellation, confirmation and recovery for stale, expired and unavailable responses in `mobile/composeApp/src/commonMain/kotlin/com/givemeameal/proposals/ProposalReviewScreen.kt` and `mobile/composeApp/src/commonMain/kotlin/com/givemeameal/proposals/ProposalViewModel.kt`.

## Phase 6 — Cross-cutting verification
- [ ] T041 [P] Verify the approved OpenAI project's data retention and request storage settings, provider timeout and sanitized telemetry using synthetic inputs in `backend/src/main/resources/application.yml` and `specs/001-pantry-management-mvp/research.md`.
- [ ] T042 [P] Run the Android and iOS walkthroughs and record manual coverage and any inapplicable test layer with rationale in `specs/001-pantry-management-mvp/quickstart.md`.
- [X] T043 Run the complete unit, PostgreSQL integration and Cucumber suites, enforce at least 85% aggregate domain/application line coverage and review branch gaps before feature completion in `.github/workflows/ci.yml` and `backend/build.gradle.kts`.

## Dependencies and execution order

| Work | Prerequisite |
| --- | --- |
| Backend and mobile setup | T001. Backend and mobile configuration can run in parallel. |
| Shared foundation | Setup. Security, migration wiring and mobile transport can proceed in parallel. Provisioning requires security and database wiring; the command executor builds on provisioning. |
| US1 | Foundation. Use the approved FR-006 ceiling for range-dependent schema, behavior and tests. |
| US2 | US1 stock, event and transaction interfaces. Use committed fixtures for independent US2 validation. |
| US3 | US1 ingredient and stock interfaces, plus US2 deduction handling. Use the approved FR-005 retention policy for expiry-dependent schema, behavior and tests. |
| Final verification | All story increments and policy-dependent work complete. |

## Parallel examples

- **US1** — Write the pure domain tests, REST/PostgreSQL tests and Gherkin scenarios in their separate files once fixture interfaces are defined.
- **US2** — Write adjustment unit cases, database/API cases and acceptance scenarios in parallel once US1's stock and event interfaces are available.
- **US3** — Write resolution tests, lifecycle/confirmation integration cases and deterministic acceptance scenarios in parallel. Use separate fixtures for retention-independent behavior.

Use smaller unit tests for pure rules and PostgreSQL tests for database enforcement, real overlap and rollback. Use Gherkin for user-observable outcomes. Validate each story with committed fixtures and the real REST contract.

## Implementation strategy

Deliver and demonstrate US1 as the first usable slice. Follow with US2 to complete the manual inventory workflow, then US3 to complete the specified Pantry Management MVP. Verify each slice before moving to the next. The final gate covers SC-001 through SC-005.




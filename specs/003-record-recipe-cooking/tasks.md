---
description: "Implementation tasks for Record Recipe Cooking"
---

# Tasks: Record Recipe Cooking

**Branch** · `codex/003-record-recipe-cooking`

**Design** · [Spec](spec.md), [plan](plan.md), [research](research.md), [data model](data-model.md), [REST contract](contracts/rest.md), and [validation guide](quickstart.md)

**Format** · `[ID] [P?] [Story?] Description with file paths`. **[P]** marks work that can proceed alongside the stated peers after prerequisites are complete.

## Phase 1: Setup

- [X] T001 Confirm the active feature in `.specify/feature.json` and the feature branch. Run the existing backend and Android baseline checks from `.github/workflows/ci.yml` and record results in `specs/003-record-recipe-cooking/quickstart.md`.

## Phase 2: Foundation

- [X] T002 Define the reviewed-recipe snapshot and opaque version in `backend/src/main/java/com/givemeameal/recipes/application/ReviewedRecipe.java`. Include recipe ID, serving count and exact canonical requirements ordered by ingredient ID. Normalize decimal scale and exclude labels and instructions. Add a published snapshot read to `backend/src/main/java/com/givemeameal/recipes/application/RecipeCatalogue.java`. Keep JPA and mapping types inside the adapter.
- [X] T003 Add the backward-compatible event source, nullable recipe ID and title, and constraints requiring recipe metadata for new recipe-cooking consume events in `backend/src/main/resources/db/migration/V10__recipe_cooking_events.sql`. Verify that existing events and restricted runtime grants in `backend/src/main/resources/db/runtime-grants.sql` still work. Keep the existing command receipt schema.
- [X] T004 Define pantry-owned ingredient requirements and per-entry allocation results in `backend/src/main/java/com/givemeameal/pantry/domain/CookingStockAllocation.java`. Keep the pantry domain independent of the recipe module and preserve the existing rules in `backend/src/test/java/com/givemeameal/architecture/ModuleBoundariesTest.java`. Cover version stability and meaningful changes in `backend/src/test/java/com/givemeameal/recipes/application/ReviewedRecipeTest.java`.

## Phase 3: User Story 1 — Deduct what I cooked (P1)

**Goal** · A cook records one published recipe and sees exact deductions, related history entries and updated availability.

**Independent test** · Stock a recipe across two expiry dates and locations. Tap **Made it** and verify earlier-expiring stock is used first, both entries share one action ID in history, and returning to Recipes refreshes ranking.

### Tests

- [X] T005 [P] [US1] Test the exact allocation in `backend/src/test/java/com/givemeameal/pantry/domain/CookingStockAllocationTest.java`. Cover same-unit matching, split stock, expiry today in the pantry zone, expired, depleted and retired entries, undated entries last, stable entry-ID tie order and exact shortages, including zero-stock allocation.
- [X] T006 [P] [US1] Add PostgreSQL and HTTP checks for detail and availability version parity, authorized successful deduction, allocation order, grouped event data, preview cancellation with no writes, confirmed partial and zero-stock outcomes, and earlier history compatibility in `backend/src/integrationTest/java/com/givemeameal/recipes/RecipeCookingApiIT.java`. Exercise clean installation and upgrade from V9.
- [X] T007 [P] [US1] Add an executable cooking journey for FR-001–FR-005 and FR-007 in `backend/src/acceptanceTest/resources/features/record_recipe_cooking.feature` with bindings in `backend/src/acceptanceTest/java/com/givemeameal/acceptance/RecipeCookingSteps.java`.
- [X] T008 [P] [US1] Test button eligibility, exact request version selection, partial and zero-coverage eligibility, preview amounts, confirm or cancel, successful feedback and refresh behavior in `mobile/composeApp/src/commonTest/kotlin/com/givemeameal/recipes/CookingViewModelTest.kt`.

### Implementation

- [X] T009 [US1] Implement exact, deterministic allocation and complete shortage reporting in `backend/src/main/java/com/givemeameal/pantry/domain/CookingStockAllocation.java`. Compute all entry deductions before applying any of them.
- [X] T010 [US1] Add a bounded owner-scoped eligible-entry read and recipe event append to `backend/src/main/java/com/givemeameal/pantry/application/StockStore.java` and `backend/src/main/java/com/givemeameal/pantry/adapter/persistence/PostgresStockStore.java`. Preserve the existing mutation rules in `backend/src/main/java/com/givemeameal/pantry/application/StockMutations.java`. Use the action ID as the audit group ID and one pantry-local date from an injected clock.
- [X] T011 [US1] Implement the single-statement published recipe snapshot in `backend/src/main/java/com/givemeameal/recipes/adapter/persistence/RecipeJpaRepository.java`, `PostgresRecipeCatalogue.java` in the same directory, and `backend/src/main/java/com/givemeameal/recipes/adapter/persistence/RecipePersistenceMapper.java`. Fetch requirements and servings together within the command transaction.
- [X] T012 [US1] Implement the owner-scoped operation in `backend/src/main/java/com/givemeameal/recipes/application/RecordRecipeCooking.java`. Bind the intended pantry to the JWT, check the existing command receipt before current recipe validation, and apply version validation, allocation, stock writes, events, and the terminal receipt through `backend/src/main/java/com/givemeameal/pantry/application/PantryCommandExecutor.java`. Record known recipe rejections and shortage previews before writes. Bind one confirmation key to each preview receipt and recheck all reviewed totals under the lock before applying partial deductions. Record a confirmed zero-stock action with no inventory events. Roll back unexpected failures.
- [X] T013 [US1] Wire detail and availability version and scope fields and the cooking route in `backend/src/main/java/com/givemeameal/recipes/adapter/web/RecipeController.java` and `backend/src/main/java/com/givemeameal/recipes/adapter/web/RecipeViews.java`. Use a thin controller and the established sanitized response handling in `backend/src/main/java/com/givemeameal/recipes/adapter/web/RecipeProblemHandler.java`.
- [X] T014 [US1] Surface grouped recipe metadata alongside existing manual and proposal events in `backend/src/main/java/com/givemeameal/pantry/application/StockHistoryQuery.java`, `backend/src/main/java/com/givemeameal/pantry/adapter/persistence/StockHistoryRepository.java`, `backend/src/main/java/com/givemeameal/pantry/adapter/web/StockHistoryController.java`, and `mobile/composeApp/src/commonMain/kotlin/com/givemeameal/pantry/StockHistoryScreen.kt`. Update history decoding in `mobile/composeApp/src/commonMain/kotlin/com/givemeameal/network/PantryApiClient.kt`.
- [X] T015 [US1] Add cooking request and terminal result types in `mobile/composeApp/src/commonMain/kotlin/com/givemeameal/network/RecipeModels.kt` and client calls in `mobile/composeApp/src/commonMain/kotlin/com/givemeameal/network/PantryApiClient.kt`. Prepare the connected success path, version-matched eligibility, pending UI, and refresh through `mobile/composeApp/src/commonMain/kotlin/com/givemeameal/recipes/RecipeCatalogueViewModel.kt`, `mobile/composeApp/src/commonMain/kotlin/com/givemeameal/recipes/RecipeDetailScreen.kt`, and `mobile/composeApp/src/commonMain/kotlin/com/givemeameal/PantryApp.kt`. Keep the mobile button disabled until T023 implements durable submission.

**Checkpoint** · Run T005–T007 against the backend command. Verify the mobile action remains disabled, and run the connected success assertions in T008 once T023 enables durable submission.

## Phase 4: User Story 2 — Recover safely (P1)

**Goal** · Stale data results in a clear rejection, and interrupted requests can recover the same outcome without applying another deduction.

**Independent test** · Submit against stale stock, then simulate losing the response after a different action commits. Relaunch and retry with the originating session. Verify zero changes for the first action and exactly one deduction group for the second.

### Tests

- [X] T016 [P] [US2] Test stable rejection and success replay, changed or unpublished recipe, mismatched key payload, wrong or recreated pantry, stale previews, duplicate confirmation, competing cooking and manual writes, overlapping same-key submissions, competing different-key cooking submissions, and rollback after an injected mid-write failure in `backend/src/integrationTest/java/com/givemeameal/recipes/RecipeCookingRecoveryIT.java`. Assert that same-key requests return the same result and produce one receipt and one event group. For different keys with stock sufficient for one, assert one applied result, one confirmation-required preview and no overdraw. Assert balance, group and receipt counts for failures.
- [X] T017 [P] [US2] Add executable FR-004, FR-006 and FR-008 scenarios for stale stock and a lost response in `backend/src/acceptanceTest/resources/features/recover_recipe_cooking.feature` and `backend/src/acceptanceTest/java/com/givemeameal/acceptance/RecipeCookingSteps.java`.
- [X] T018 [P] [US2] Test persistence-before-send, repeat taps, restored identical requests, known rejection, both conflict codes, scope lookup failure, switch away and back to the original pantry, and retry after the recipe is unpublished in `mobile/composeApp/src/commonTest/kotlin/com/givemeameal/recipes/CookingViewModelTest.kt`.

### Implementation

- [X] T019 [US2] Define the durable pending intent and store interface in `mobile/composeApp/src/commonMain/kotlin/com/givemeameal/recipes/PendingCookingActionStore.kt`. Key unresolved records by normalized endpoint and server scope. Include action UUID, recipe ID, reviewed version and any confirmation reference. Keep records credential-free and distinguish unknown outcomes from known terminal results.
- [X] T020 [P] [US2] Implement atomic, backup-excluded device persistence and inject it from `mobile/composeApp/src/androidMain/kotlin/com/givemeameal/recipes/AndroidPendingCookingActionStore.kt` and `mobile/composeApp/src/androidMain/kotlin/com/givemeameal/MainActivity.kt`.
- [X] T021 [P] [US2] Implement device-only pending intent persistence and inject it from `mobile/composeApp/src/iosMain/kotlin/com/givemeameal/recipes/IosPendingCookingActionStore.kt` and `mobile/composeApp/src/iosMain/kotlin/com/givemeameal/MainViewController.kt`.
- [X] T022 [US2] Implement authenticated, read-only `GET /v1/pantry/scope` in `backend/src/main/java/com/givemeameal/pantry/adapter/web/PantryScopeController.java` using the existing ownership lookup. Add the client call in `mobile/composeApp/src/commonMain/kotlin/com/givemeameal/network/PantryApiClient.kt`. Verify null for no pantry, 503 for lookup failure, and availability with an empty catalogue.
- [X] T023 [US2] Persist the intent before the first send, restore it after reconnect, and expose retry with the same key and payload through `mobile/composeApp/src/commonMain/kotlin/com/givemeameal/recipes/RecipeCatalogueViewModel.kt` and `mobile/composeApp/src/commonMain/kotlin/com/givemeameal/PantryApp.kt`. Enable the button only once durable storage and scope verification are wired. If persistence fails, send no request. Clear on definitive outcomes, suspend the originating record on mismatch or ordinary disconnect, and prevent stale responses from crossing sessions. Never generate a new key in response to a conflict.
- [X] T024 [US2] Show the shortage confirmation with exact available and missing quantities, cancel, and a fresh preview when amounts change. Show changed-recipe guidance, an explicit unknown-outcome retry state, and success after replay in `mobile/composeApp/src/commonMain/kotlin/com/givemeameal/recipes/RecipeDetailScreen.kt`. Provide a recovery entry accessible after relaunch even if the recipe detail cannot load. Reserve a fresh key for a deliberate new cook action.

**Checkpoint** · Run T016–T018 and repeat the connected walkthrough. An unresolved intent must survive relaunch in the same pantry.

## Phase 5: Verification and handoff

- [ ] T025 Run the full backend suite, 85% coverage gate, and Android checks. Open a draft PR from the feature branch to trigger hosted checks in `.github/workflows/ci.yml`, then record results and branch coverage findings against the tested commit in `specs/003-record-recipe-cooking/quickstart.md`.
- [ ] T026 Run the native Android and iOS walkthroughs and five-cook usability check. Record outcomes against SC-001–SC-004, capture the tap, deduction, history and recovery screens, and record any inapplicable layer or incomplete check in `specs/003-record-recipe-cooking/quickstart.md`.
- [ ] T027 Recheck hosted CI against the PR head, mark the PR ready when the validation gates pass and hand it over for the maintainer's review using the evidence in `specs/003-record-recipe-cooking/quickstart.md`. Leave merging to the maintainer.

## Dependencies & Execution Order

| Work | Prerequisites |
| --- | --- |
| Foundation | T001, then T002–T004 |
| US1 | T005–T008 after foundation. T009–T011 after the test drafts. T012 requires T009–T011. T013–T015 then wire web, history and mobile state. Keep the mobile action disabled until T023. |
| US2 | T016–T019 after the connected checkpoint. T020 and T021 can run together after T019. T023 requires T019–T022. T024 follows T023. Run the enabled connected-flow tests from T008 after T023. |
| Handoff | T025 after both story checkpoints. Run the T026 walkthroughs while CI runs, then record evidence without overlapping edits. T027 follows passing checks and documented validation. |

### Parallel examples

- **US1:** Draft stock allocator tests (T005), the API checks (T006), acceptance scenarios (T007) and mobile success tests (T008) in separate source sets.
- **US2:** Draft recovery tests (T016–T018) in separate files. After the shared store interface is defined, implement the Android and iOS adapters independently (T020 and T021).

## Implementation Strategy

Use the backend command as the first independently testable slice. Demonstrate the mobile cooking flow after durable submission is wired. The release includes both stories because an interrupted deduction must remain safe. Stop at each story checkpoint to validate its observable behavior before moving to the next phase.

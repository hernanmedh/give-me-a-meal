---
description: "Implementation tasks for the Pantry-Aware Recipe Catalogue"
---

# Tasks: Pantry-Aware Recipe Catalogue

**Branch**: `codex/002-recipe-catalogue`
**Input**: [Specification](spec.md), [plan](plan.md), [research](research.md), [data model](data-model.md), [REST contract](contracts/rest.md), and [validation guide](quickstart.md)

**Format**: `[ID] [P?] [Story?] Description with repository-relative file paths`. **[P]** marks tasks that can proceed alongside the stated peers once their prerequisites are complete.

## Phase 1: Setup

- [X] T001 Confirm work is on `codex/002-recipe-catalogue`, resolve the active feature through `.specify/feature.json`, and capture baseline backend and Android check results in `specs/002-recipe-catalogue/quickstart.md` using the existing commands from `.github/workflows/ci.yml`.

## Phase 2: Foundation

- [X] T002 Define immutable recipe, ingredient requirement, and ordered step records with positive quantities, serving counts, and unique ingredient identities and positions in `backend/src/main/java/com/givemeameal/recipes/domain/Recipe.java`, and define published catalogue reads in `backend/src/main/java/com/givemeameal/recipes/application/RecipeCatalogue.java`. Extend `backend/src/test/java/com/givemeameal/architecture/ModuleBoundariesTest.java` to allow `recipes.application` dependencies on the domain and application layers of recipes, identity, and pantry. Keep recipe domain isolation and other modules' dependency rules. Run the boundary test again after the comparison use case is wired.
- [X] T003 Add the shared authenticated Java and PostgreSQL test fixture for recipe scenarios in `backend/src/testSupport/java/com/givemeameal/support/PostgresRecipeSupport.java`, building on `backend/src/testSupport/java/com/givemeameal/support/PostgresPantrySupport.java`. Provide synthetic recipes, separate signed-in owners, and repeatable fixture setup and cleanup.

## Phase 3: User Story 1 — Browse curated recipes (P1)

**Goal**: Signed-in users can browse published recipes and see authoritative details.

**Independent test**: With empty pantry stock, browse the catalogue, open a published recipe, and verify its title, servings, quantities, units, and step order. Check empty, failed, and retry states independently of comparison.

- [X] T004 [P] [US1] Write HTTP contract tests for list and detail, covering title order and ties, authoritative detail order, empty catalogue, unknown and unpublished IDs, malformed IDs, authentication, and sanitized failures in `backend/src/integrationTest/java/com/givemeameal/recipes/RecipeCatalogueApiIT.java`.
- [X] T005 [P] [US1] Add Cucumber browse and detail scenarios for FR-001–FR-003 and FR-008 in `backend/src/acceptanceTest/resources/features/browse_recipes.feature` with bindings in `backend/src/acceptanceTest/java/com/givemeameal/acceptance/RecipeBrowseSteps.java`.
- [X] T006 [P] [US1] Test the shared mobile catalogue and detail states, navigation selection, and retry behavior with controlled responses in `mobile/composeApp/src/commonTest/kotlin/com/givemeameal/recipes/RecipeCatalogueViewModelTest.kt`.
- [X] T007 [US1] Create the recipe, requirement, and step tables, foreign keys, ordering constraints, and publication metadata in `backend/src/main/resources/db/migration/V7__recipe_catalogue.sql`. Configure recipe table SELECT grants for the restricted runtime role in `backend/src/main/resources/db/runtime-grants.sql`.
- [ ] T008 [P] [US1] Curate at least five launch recipes and record each source and publication permission in `specs/002-recipe-catalogue/recipe-sources.md`. Confirm ingredient totals, supported units, serving counts, and step order before publication. Synthetic fixtures may be used for development while content approval is pending.
- [ ] T009 [US1] Seed the approved recipes and any required shared canonical ingredients in `backend/src/main/resources/db/migration/V8__seed_recipe_catalogue.sql`. Publish only entries with complete reviewed content and recorded permission.
- [X] T010 [US1] Validate seed completeness, provenance, shared ingredient scope, ordering constraints, and runtime permissions in `backend/src/integrationTest/java/com/givemeameal/recipes/RecipePublicationIT.java`. Exercise clean installation and upgrade from the current pantry schema.
- [X] T011 [US1] Implement published-only JDBC list and detail mapping in `backend/src/main/java/com/givemeameal/recipes/adapter/persistence/PostgresRecipeCatalogue.java`, including case-insensitive title order with stable ID tie-break and curated ingredient and step ordering.
- [X] T012 [US1] Implement authenticated list and detail GET routes and sanitized contract errors in `backend/src/main/java/com/givemeameal/recipes/adapter/web/RecipeController.java` and `backend/src/main/java/com/givemeameal/bootstrap/PantryProblemHandler.java`. Catalogue reads do not provision a pantry.
- [X] T013 [US1] Implement recipe list and detail decoding through the existing authenticated Ktor client in `mobile/composeApp/src/commonMain/kotlin/com/givemeameal/network/PantryApiClient.kt`.
- [X] T014 [US1] Implement list and detail view states with independent loading, empty, retry, and failure handling in `mobile/composeApp/src/commonMain/kotlin/com/givemeameal/recipes/RecipeCatalogueViewModel.kt`.
- [X] T015 [US1] Render the browse and recipe-detail screens in `mobile/composeApp/src/commonMain/kotlin/com/givemeameal/recipes/RecipeCatalogueScreen.kt` and `mobile/composeApp/src/commonMain/kotlin/com/givemeameal/recipes/RecipeDetailScreen.kt`, and wire the Recipes entry and back navigation in `mobile/composeApp/src/commonMain/kotlin/com/givemeameal/PantryApp.kt`.

**Checkpoint**: Catalogue browsing works on its own. Run T004–T006 against the completed slice and verify the published seed with T010.

## Phase 4: User Story 2 — Compare a recipe with my pantry (P1)

**Goal**: Show eligible quantities, availability statuses, and exact shortages from the signed-in owner's pantry while keeping the detail screen usable during comparison failures.

**Independent test**: Use one published recipe fixture with covered, partial, missing, and different-unit cases. Check the same recipe with a second owner and with a failed pantry read. The availability API can be tested independently of the US1 screens.

- [X] T016 [P] [US2] Write availability HTTP and PostgreSQL tests for authentication, unknown and unpublished recipes, status and decimal response fields, no-store, exact owner isolation, no owner provisioning, expiry boundary and pantry zone, multiple locations, empty pantry, and sanitized read failures in `backend/src/integrationTest/java/com/givemeameal/recipes/RecipeAvailabilityApiIT.java`.
- [X] T017 [P] [US2] Test exact arithmetic, all statuses, different units, large aggregate balances, and identity matching in `backend/src/test/java/com/givemeameal/recipes/domain/RecipeAvailabilityTest.java`.
- [X] T018 [P] [US2] Add executable FR-004–FR-008 scenarios for shortage, expired and depleted stock, isolation, freshness, and unchanged stock/events in `backend/src/acceptanceTest/resources/features/compare_recipe_availability.feature` with bindings in `backend/src/acceptanceTest/java/com/givemeameal/acceptance/RecipeAvailabilitySteps.java`.
- [X] T019 [P] [US2] Test independent comparison failure and retry, refresh after reopening, mismatch status, and rejection of stale recipe or account responses in `mobile/composeApp/src/commonTest/kotlin/com/givemeameal/recipes/RecipeAvailabilityViewModelTest.kt`.
- [X] T020 [P] [US2] Implement read-only owner and pantry lookup from the trusted issuer and subject in `backend/src/main/java/com/givemeameal/identity/application/PantryOwnership.java` and `backend/src/main/java/com/givemeameal/identity/adapter/persistence/PostgresPantryOwnership.java`. Preserve the existing provisioning paths and distinguish an absent pantry from failed lookup.
- [X] T021 [P] [US2] Implement one consistent, clock-based owner pantry snapshot for the selected canonical ingredient IDs in `backend/src/main/java/com/givemeameal/pantry/application/PantryAvailabilitySnapshot.java` and `backend/src/main/java/com/givemeameal/pantry/adapter/persistence/PostgresPantryAvailabilitySnapshot.java`. Scope by pantry ID, exclude retired, zero and expired stock, include every storage location, and retain unit groups.
- [X] T022 [P] [US2] Implement exact coverage and shortage calculations, stable requirement order, and the other-unit indicator in `backend/src/main/java/com/givemeameal/recipes/domain/RecipeAvailability.java`. Keep aggregate totals exact without applying the per-entry stock limit to the sum.
- [X] T023 [US2] Coordinate ownership, published recipe lookup, snapshot, and pure calculation, mapping absent pantry to an empty snapshot, in `backend/src/main/java/com/givemeameal/recipes/application/CompareRecipeAvailability.java`.
- [X] T024 [US2] Implement the authenticated availability route, plain decimal shortage strings, no-store header, and sanitized failure mapping in `backend/src/main/java/com/givemeameal/recipes/adapter/web/RecipeController.java` and `backend/src/main/java/com/givemeameal/bootstrap/PantryProblemHandler.java`.
- [X] T025 [US2] Add availability response decoding in `mobile/composeApp/src/commonMain/kotlin/com/givemeameal/network/PantryApiClient.kt` and comparison refresh, retry, and stale-response handling in `mobile/composeApp/src/commonMain/kotlin/com/givemeameal/recipes/RecipeCatalogueViewModel.kt`.
- [X] T026 [US2] Render ingredient statuses, exact shortages, unit mismatch guidance, and independent comparison failure/retry in `mobile/composeApp/src/commonMain/kotlin/com/givemeameal/recipes/RecipeDetailScreen.kt`. Join comparisons by canonical ingredient ID and keep recipe details visible.

**Checkpoint**: Run T016–T019 against the completed slice and repeat the browse checks.

## Phase 5: Cross-cutting validation and handoff

- [X] T027 Push `codex/002-recipe-catalogue` and open a draft PR targeting `main` to trigger `.github/workflows/ci.yml`. Verify that the run matches the implementation commit and passes backend unit, integration, and acceptance tests, the 85% coverage gate, and Android and iOS jobs. Record results in `specs/002-recipe-catalogue/quickstart.md`. Recheck the PR head before handoff.
- [ ] T028 Run the Android and iOS walkthroughs and the five-participant usability check, record outcomes against SC-001–SC-004, and document any inapplicable layer or remaining release gate in `specs/002-recipe-catalogue/quickstart.md`.
- [ ] T029 Mark the draft PR ready for the user's review once T027 and T028 pass, using the evidence in `specs/002-recipe-catalogue/quickstart.md`. Wait for the user's approval and leave the merge to them. Until GitHub protection is available, follow this as a manual review gate.

## Dependencies & Execution Order

| Work | Prerequisites |
| --- | --- |
| Foundation | T001, then T002–T003 |
| US1 tests and curation | T002–T003, then T004–T006 and T008 can run concurrently |
| US1 storage and release seed | T007 after foundation and test drafts, followed by T009 after T008 and T010 after T009 |
| US1 endpoints and screens | T011 after T007. T012–T015 follow in order. Seed approval is needed for launch and can proceed separately from implementation with fixtures. |
| US2 tests and core | T016–T019 after foundation and catalogue contract definition. T020–T022 after these tests are drafted. They can proceed alongside each other and use separate files. |
| US2 integration | T023 after T020–T022 and the catalogue reader from T011. T024–T026 then follow in order and extend the corresponding US1 endpoint and mobile files. |
| Final validation and handoff | After both story checkpoints, T027 opens the draft PR before collecting hosted CI results. Walkthroughs may run during hosted CI, with T028 recording evidence after T027 to avoid overlapping edits. T029 follows the checks and documentation. |

### Parallel examples

- **US1:** Draft the browse HTTP contract tests (T004), executable acceptance scenarios (T005), and mobile state tests (T006) while launch recipe provenance is researched (T008).
- **US2:** After the test drafts, implement read-only owner lookup (T020), pantry snapshot (T021), and the pure calculator (T022) in separate packages, then integrate them through T023.

## Implementation Strategy

1. Deliver browsing and details first. Verify on an empty pantry using published recipe fixtures and keep launch publication tied to approved content.
2. Add quantity-aware comparison as the second increment. Validate its API independently, then verify comparison and retry behavior through the mobile detail view.
3. The smallest demo is US1. The requested feature includes both stories, along with approved launch recipes, passing checks, and user review before any merge.

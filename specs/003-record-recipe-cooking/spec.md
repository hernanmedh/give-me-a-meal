# Feature Specification: Record Recipe Cooking

**Feature Branch**: `codex/003-record-recipe-cooking`
**Created**: 2026-12-21
**Status**: Draft
**Input**: Let a cook tap **Made it** to deduct the ingredients for a recipe from their pantry.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Deduct what I cooked (Priority: P1)

As a home cook, I want one tap to record that I made a recipe so I can keep my pantry accurate without adjusting every ingredient myself.

**Why this priority**: Cooking from the catalogue should naturally update the inventory used to recommend what to cook next.

**Independent Test**: Open a fully covered published recipe, tap **Made it**, and verify the resulting balances, history, and recipe availability.

**Acceptance Scenarios**

1. **Given** a published recipe fully covered by my pantry, **when** I tap **Made it**, **then** the pantry deducts the exact quantities for the displayed serving count, shows success, and refreshes the recipe comparison.
2. **Given** a recipe that requires 500 g of chicken and eligible entries of 300 g and 400 g with different expiry dates, **when** I record cooking it, **then** the earlier-expiring entry loses 300 g and the other loses 200 g. History identifies both deductions as part of the same cooked recipe.
3. **Given** I successfully record a recipe, **when** I return to the catalogue, **then** its ordering reflects the updated pantry.
4. **Given** the recipe requires 500 g of chicken and one avocado and my pantry has only 300 g of chicken, **when** I tap **Made it**, **then** I see what will be deducted and what is missing. Confirming records the recipe and deducts 300 g of chicken. Cancelling leaves the pantry and history untouched.
5. **Given** none of the recipe ingredients are available, **when** I confirm the shortage, **then** the recipe is recorded and I am told that no pantry stock changed.

### User Story 2 - Recover safely when stock or connectivity changes (Priority: P1)

As a home cook, I want to know whether a recipe deduction happened when my pantry changes or the connection drops, so I can retry without losing stock twice.

**Why this priority**: A failed or duplicate deduction would undermine trust in the pantry.

**Independent Test**: Simulate an intervening stock change and a lost response after a successful deduction. Verify the shortage message and the retry outcome independently.

**Acceptance Scenarios**

1. **Given** chicken and avocado were both available when I opened a recipe, **when** another action consumes the chicken before I tap **Made it**, **then** I see the current shortage and no stock is deducted until I confirm.
2. **Given** the deduction succeeded but the response was lost, **when** I retry, **then** I see the outcome of that same cooking action and the pantry and history show only one deduction group.
3. **Given** two separate cooking actions compete for stock sufficient for one, **when** both are submitted without shortage confirmation, **then** only one deducts stock. The other shows a shortage and offers confirmation.
4. **Given** I reopen a recipe after a confirmed cooking action and my pantry can still cover it, **when** I deliberately select **Made it** again, **then** that action records a second cooking occurrence.
5. **Given** the recipe was unpublished or its serving count or ingredient requirements changed after I opened it, **when** I tap **Made it**, **then** no stock changes and I’m prompted to reopen or refresh the recipe.
6. **Given** the proposed deduction or shortage changes after I saw the confirmation, **when** I submit that confirmation, **then** no stock changes and I see the updated amounts before deciding again.

### Edge Cases

- An empty pantry, incompatible units, different ingredient identities with the same label, expired stock, depleted entries, and entries retired by a merge cannot satisfy a requirement. Stock expiring today is eligible according to the pantry’s local date.
- Stock can be split across locations. Consume the eligible entries with the earliest expiry first, then entries with no expiry. Break expiry ties consistently by stock entry ID.
- A failed pantry read is distinct from a confirmed shortage. In both cases recipe details remain readable.
- A retry with an unknown outcome, including after app relaunch for the same signed-in account, must recover the original action rather than submit a new one. Pending actions must stay with their originating account.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: Show **Made it** on published recipe details and explain that it records the displayed serving count and deducts pantry stock. Keep it available when the pantry comparison succeeds with shortages, including an empty pantry. If the pantry cannot be checked, keep the recipe readable and offer retry.
- **FR-002**: Treat the tap as authorization for one cooking occurrence at the recipe’s published serving count. Recheck publication, the reviewed ingredient requirements and serving count, and the signed-in cook’s eligible stock before applying anything. Apply catalogue quantities exactly.
- **FR-003**: Apply the same stock eligibility rules as recipe comparison. Allocate by canonical ingredient and exact unit across locations, using earliest expiry first, undated entries last, and stock entry ID for ties. Never make a stock balance negative.
- **FR-004**: If any ingredient is short, show the available amounts to deduct and the missing amounts, and offer **Confirm** or **Cancel**. Deduct nothing until confirmation. On confirmation, deduct at most the recipe amount and only what the pantry has. If the shown amounts change, ask again before deducting. Apply all approved deductions and events atomically. If a write fails, apply none. A confirmed zero-stock action records that the recipe was made and creates no stock events.
- **FR-005**: Record one event per affected stock entry with the actor, timestamp, exact quantity change, recipe reference, and a shared cooking action identifier. History must distinguish recipe cooking from manual consumption.
- **FR-006**: Disable repeat submission while an action is pending. Repeated submissions for the same action, including after a timeout, must yield the original outcome without deducting twice. Require a deliberate new action for a second cooking occurrence. Protect the same guarantee when requests overlap.
- **FR-007**: On success, show that the recipe was recorded and refresh pantry balances and recipe coverage, including catalogue ranking on return. On failure, keep the recipe readable, state whether the outcome is known, and offer the appropriate refresh or retry.
- **FR-008**: Require a signed-in cook and scope all deductions, history, and retries to their own pantry. Keep pantry data within GiveMeAMeal.

### Key Entities

- **Reviewed recipe** — the published catalogue recipe and its serving count and exact ingredient requirements as viewed when the user chose to cook it.
- **Cooking action** — one user-authorized use of a reviewed recipe, bound to the cook’s pantry and linked to its outcome and inventory events.
- **Stock allocation** — the quantity taken from each eligible stock entry to cover a requirement.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: In every successful scenario, the recipe is recorded and stock reflects the exact deduction authorized by the initial tap or shortage confirmation.
- **SC-002**: In every tested unconfirmed shortage, cancelled preview, changed recipe, stale preview, or failed-write case, the pantry and inventory history show zero changes from that attempt.
- **SC-003**: In all duplicate-tap, lost-response, and resumed-retry cases, a confirmed action is recorded once. If it changes stock, it produces exactly one group of deduction events. Concurrent actions never overdraw stock or affect another owner.
- **SC-004**: At least four of five representative cooks can record a prepared recipe and identify whether it updated their pantry within 30 seconds from recipe detail, without assistance.

## Assumptions

- The initial tap is enough when all stock is available. Confirmation is required when the pantry cannot cover the full recipe.
- Serving adjustments, substitutions, unit conversions, undo, and offline submission are outside this first slice. Existing manual stock correction remains available.
- The feature extends the [pantry-aware recipe catalogue](../002-recipe-catalogue/spec.md) and its existing stock eligibility rules. The original catalogue feature remains read-only by itself.

# Feature Specification: Pantry-Aware Recipe Catalogue

**Feature Branch**: `codex/002-recipe-catalogue`
**Created**: 2026-12-19
**Status**: Draft
**Input**: Let users browse a small curated recipe catalogue and see which ingredients they already have and which they’re missing.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Browse curated recipes (Priority: P1)

As a home cook, I want to browse recipes and read their ingredients and instructions so I can decide what to cook.

**Why this priority**: Browsing and reading a recipe is useful even with an empty pantry.

**Independent Test**: Open the catalogue with an empty pantry, select a published recipe, and verify that the details match the curated entry.

**Acceptance Scenarios**

1. **Given** a curated catalogue with published recipes, **when** a signed-in user opens Recipes, **then** they see the published recipes in a stable order and can open each one.
2. **Given** a published recipe, **when** the user opens it, **then** they see its title, serving count, ingredient quantities and units, and ordered instructions.
3. **Given** an empty catalogue or a load failure, **when** the user opens Recipes, **then** the view distinguishes an empty catalogue from a failure and offers a retry for the failure.
4. **Given** recipes with full, partial, and zero pantry coverage, **when** the user opens Recipes, **then** cookable recipes come first, recipes with some matching stock follow in order of fewest shortages, and recipes with zero matching stock come last. For equal shortages, fewer completely missing ingredients come first.

### User Story 2 - Compare a recipe with my pantry (Priority: P1)

As a home cook, I want to see what I have and how much I still need so I can decide whether to cook a recipe or buy more ingredients.

**Why this priority**: Quantity-aware comparison helps the cook distinguish usable stock from a shortage.

**Independent Test**: Open a recipe with test stock that covers one ingredient, partly covers another, and contains none of a third. Verify each status and shortage.

**Acceptance Scenarios**

1. **Given** a recipe that needs 500 g of chicken and the user has two eligible entries totaling 300 g, **when** the user opens the recipe, **then** chicken is partly available and the shortage is 200 g.
2. **Given** an eligible balance that exactly meets a requirement and a separate requirement with no eligible stock, **when** the user opens the recipe, **then** the first is available and the second is missing, with the full required amount shown as its shortage.
3. **Given** a different owner's stock or the current owner's expired, depleted, or retired stock, **when** availability is calculated, **then** none of those entries contributes to the result.
4. **Given** that the user's pantry cannot be loaded, **when** the recipe details open, **then** the ingredients and instructions remain readable and comparison is marked unavailable with a retry option.
5. **Given** that the user changed their pantry after viewing a recipe, **when** they reopen the recipe or retry the comparison, **then** the statuses use the updated stock.
6. **Given** a recipe that requires chicken in grams and the user has only an active, unexpired chicken entry in kilograms, **when** the comparison loads, **then** the full gram amount is shown as missing and the view explains that the kilogram entry uses a different unit.

### Edge Cases

- Display whole counts without decimals or a unit suffix. Keep meaningful fractional counts. Show other units with up to two decimal places, rounded to the nearest hundredth with ties rounded up. Show a positive amount that rounds to zero as less than 0.01 in its unit. Apply this to both required amounts and shortages. Compare stock using exact amounts.

- An empty pantry produces a missing status for each required ingredient. A pantry load failure produces an unavailable comparison.
- Positive stock with no expiry date or an expiry date on or after the pantry's local date can contribute. Earlier expiry dates, zero balances, and entries retired by a merge are excluded.
- Stock with a different unit is excluded. If positive, unexpired stock exists only in another unit, the comparison explains why that stock was excluded.
- Shared canonical identities link recipes to pantry entries. A pantry-private ingredient with the same display name cannot satisfy a recipe requirement unless it shares the canonical identity.
- If an ingredient is used in multiple steps, the curated ingredient list provides one total per canonical ingredient. The detail view compares the total once so stock cannot be counted twice.

## Requirements *(mandatory)*

### Functional Requirements

- **FR-001**: Signed-in users MUST see recipes they can cook with their current pantry first. Recipes with some matching stock follow in order of fewest ingredients needing more stock, with fewer completely missing ingredients breaking ties. Recipes with no matching stock appear last. Further ties use stable title order. Users can select any listed recipe. If pantry availability cannot be checked, recipes remain browsable in title order and the list offers a retry. The catalogue MUST have at least five approved recipes at launch.
- **FR-002**: Each recipe detail MUST present the curated title, serving count, required ingredients, quantities and units, and instructions in the curated order. Each required ingredient MUST link to a shared canonical ingredient and have one positive total in a supported pantry unit.
- **FR-003**: The catalogue MUST distinguish loading, loaded-empty, and load-failure states. A failed load MUST offer a retry.
- **FR-004**: For each required ingredient, the comparison MUST sum only the current owner's eligible stock with the same canonical ingredient and unit across all storage locations, including unspecified. Eligible stock MUST have a positive balance, be active, and be unexpired according to the pantry's local date.
- **FR-005**: The recipe detail MUST show required amount and status for each ingredient. A covered requirement is **Available**. A positive eligible balance below the requirement is **Partly available**. Zero eligible balance is **Missing**. For shortages, show the required amount minus the eligible balance in the recipe unit. When a missing ingredient has active, positive, unexpired stock in a different unit, explain the unit mismatch.
- **FR-006**: Availability MUST be reproducible from the same recipe requirements, pantry state, and pantry local date. Opening or reopening a recipe or retrying the comparison MUST use the current pantry state. Comparison MUST leave pantry balances and inventory history intact.
- **FR-007**: When the current owner's pantry cannot be checked, recipe details MUST remain readable, the comparison MUST say it is unavailable, and the user MUST have a way to retry. The view MUST distinguish this state from a confirmed shortage.
- **FR-008**: Only approved, published recipes with recorded source and permission to publish MUST appear in the catalogue. Catalogue content is the source of the displayed ingredient amounts and instructions. The comparison MUST use only the signed-in user's pantry and MUST keep pantry data within GiveMeAMeal.

### Key Entities

- **Curated recipe** — a published or unpublished entry with title, serving count, required ingredients, ordered instructions, and internal source and publication permission.
- **Recipe ingredient requirement** — the total positive amount of one shared canonical ingredient for the stated serving count, expressed in a supported pantry unit.
- **Pantry availability** — a per-requirement comparison of eligible owner stock against the required amount, including the status and any shortage. It reflects the pantry at the time checked.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: All five or more launch recipes are reachable from the catalogue and show the approved serving count, ingredient amounts, and instructions.
- **SC-002**: All verification examples show the expected status and exact shortage across the three availability states, multi-location stock, expired stock, unit mismatch, empty pantry, and a second owner's pantry.
- **SC-003**: In a walkthrough with at least five representative home cooks, at least four can open a recipe and correctly identify one shortage and its quantity within 60 seconds without assistance.
- **SC-004**: In every tested pantry-load failure, users can still read the selected recipe, see why availability is unavailable, and retry. Across browsing and comparison checks, stock balances and inventory event counts do not change.

## Assumptions

- This is a signed-in mobile experience built on the existing private pantry. Catalogue curation is handled by the project team.
- The launch set uses the serving counts as published and compares quantities in the exact recipe unit. Unit conversion, substitutions, optional ingredients, and serving adjustments are outside this first slice.
- Recipes are ranked by current pantry coverage. Search, filters, preference-based ranking, generated recipes, shopping lists, and stock deductions from cooking are outside this first slice.
- Launch depends on approved recipe content and shared canonical identities for the launch ingredients. The feature uses existing pantry quantities, expiry dates, and owner boundaries.

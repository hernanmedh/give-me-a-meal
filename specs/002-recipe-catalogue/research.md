# Research and design decisions

## Catalogue storage and publication

**Decision.** Store recipes, ordered requirements, and ordered steps in PostgreSQL through Flyway. Ship approved launch content as a versioned seed. Preserve internal provenance, permission reference, and publication state. Reuse the ingredient table's shared canonical IDs, adding shared catalogue entries only where approved recipes need them.

**Rationale.** PostgreSQL and Flyway already serve structured pantry data. A versioned seed makes launch content reviewable and repeatable. A published entry must be complete and approved. Availability never changes its recipe quantities.

**Alternatives considered.** A mobile bundle would duplicate catalogue data across releases. A CMS or editing workflow would add infrastructure before there is an editorial UI requirement.

## Availability and consistency

**Decision.** Use a pantry-owned read boundary that returns the pantry date and eligible stock for the requested canonical ingredient IDs from one consistent snapshot. Resolve existing ownership from the authenticated actor through a lookup with no provisioning. An authenticated actor without a persisted pantry gets an empty comparison. Use the existing pantry-zone date rule when a pantry exists. Keep row eligibility and pantry access in the read boundary and calculate shortage in a pure recipe domain function.

**Rationale.** Using the stock screen's paginated listing would omit balances or combine different snapshots. A read-only query scoped to the selected recipe can cover every location. Use BigDecimal totals without applying the per-entry stock cap to aggregates. Quantities stay exact at three decimal places. Compare unit codes and canonical IDs directly.

**Alternatives considered.** Client-side summation would require transferring more pantry data and duplicating business rules. Reusing the write executor would introduce unnecessary locking and command receipts.

## Independent detail and comparison

**Decision.** Use separate authenticated GET requests for catalogue list, recipe details, and recipe availability. Present independent detail and comparison states in Compose, and clear or discard responses after a recipe or authenticated session change.

**Rationale.** A temporary pantry failure can be retried while the recipe stays readable. Separate requests also exclude personalized pantry state from the recipe document.

**Alternatives considered.** A combined response requires partial-failure encoding and coordinating catalogue and pantry reads in the same response path. No new client or server cache is needed for the initial catalogue.

## Verification and release

**Decision.** Verify pure arithmetic and boundary cases with unit tests, ownership and migration behavior with PostgreSQL integration tests, and the observable journeys with Cucumber and the shared mobile UI/state tests. Run native walkthroughs and the specified usability check before marking the feature complete.

**Rationale.** This follows the current CI and constitution. The existing recipes-for-stock user flow does not depend on OpenAI or the pantry proposal smoke test.

**Alternatives considered.** Manual checks alone would leave authorization, exact arithmetic, and retry regressions uncovered.

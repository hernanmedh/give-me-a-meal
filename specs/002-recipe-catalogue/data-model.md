# Data Model

## Recipe

| Field | Rule |
| --- | --- |
| Recipe ID | Stable UUID. |
| Title | Required, nonblank. Display order is case-insensitive title, then ID for ties. |
| Serving count | Positive integer for the published preparation. |
| Publication state | Draft or published. Only published entries are returned by user-facing endpoints. |
| Source and publication permission | Internal references required for publication. Store a source reference and an explicit basis or approval reference for publishing the material. |
| Ingredients and steps | A published recipe has at least one of each. Preserve their curated display order. |

Publication requires editorial approval, complete content, and validation of every referenced ingredient. Validate the versioned seed in integration tests. This slice has no user-facing publication endpoints.

## Recipe ingredient requirement

- One row belongs to one recipe and one shared canonical ingredient. Enforce uniqueness per recipe and canonical ingredient so each ingredient is compared once.
- Store a unique positive position per recipe, the canonical ingredient ID, a supported unit (`count`, `g`, `kg`, `mL`, or `L`), and a positive quantity with at most three decimal places within the pantry quantity range.
- A foreign key supplies referential integrity. The publication path must also verify that the referenced ingredient has shared scope. Test that a private ingredient cannot be published.
- Preserve the canonical ingredient label for display through the shared catalogue.

## Recipe step

- One row belongs to one recipe and has a positive position unique within that recipe.
- Store nonblank curated instruction text. Return it in ascending position order.

## Availability result

Compute on request. Do not retain it or store new user data.

- Match active, positive stock across all locations by the authenticated pantry ID and required canonical IDs. Exclude rows expired before the pantry-local date. A missing expiry date and the local date itself are eligible.
- For each requirement, sum stock in its exact unit. Include only relevant eligible rows when identifying other units.
- `AVAILABLE`: exact-unit sum meets the requirement. Shortage is zero.
- `PARTLY_AVAILABLE`: exact-unit sum is positive and below the requirement. Shortage is requirement minus sum.
- `MISSING`: exact-unit sum is zero. Shortage is the required amount. Attach the other-unit indicator if eligible stock for that ID exists in another unit.
- Preserve decimal precision without using floating-point arithmetic. The sum of multiple valid stock rows can exceed the allowed amount of one row. The displayed shortage remains bounded by the requirement.
- A missing persisted pantry is an empty comparison. An unavailable pantry check is an error that leaves recipe details independently readable.

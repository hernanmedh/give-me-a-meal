# Made it REST and mobile contract

All requests use the existing bearer JWT. Personalized responses use `Cache-Control: no-store`. Deduction quantities are derived from the catalogue.

| Request | Contract |
| --- | --- |
| `GET /v1/recipes/{recipeId}` | Existing detail fields plus opaque `recipeVersion`. |
| `GET /v1/recipes/{recipeId}/availability` | Existing comparison fields plus `recipeVersion` for the snapshot used and nullable `pantryScope`. Scope is null for an authenticated owner with no pantry. |
| `GET /v1/pantry/scope` | **200** with `{"pantryScope": "<opaque scope>" }` for the pantry owned by the authenticated actor, or `{"pantryScope": null}` when that actor has no pantry. Read-only and independent of the recipe catalogue. Returns **401** for an invalid session and **503** when the lookup fails. A failed lookup does not establish a scope. |
| `POST /v1/recipes/{recipeId}/cooking-actions` | Required UUID `Idempotency-Key`. JSON fields `recipeVersion` and `pantryScope`. For confirmation, also send `confirmationOf` with the preview's action ID and use the exact `confirmationKey` returned by that preview. The server verifies the preview receipt and binds it to the same pantry, recipe and version. Authorization always uses the JWT. Replays are checked before current recipe and stock validation. |

## Responses

- **200 APPLIED** includes outcome, action ID, recipe ID, servings, occurrence time and deductions with stock entry, event, ingredient, exact quantity and unit.
- **200 CONFIRMATION_REQUIRED** includes outcome, action ID, designated confirmation key, and current deductions and shortages by ingredient ID, exact quantity and unit. No stock or history changes. A confirmation whose amounts have changed returns a fresh preview and key. Each preview has one designated key so repeated confirmation cannot apply twice.
- A confirmed action can return **200 APPLIED** with an empty deductions list. This records the cooking action without stock events.
- **200 RECIPE_CHANGED** includes outcome and action ID. Covers a changed version or a recipe no longer published or available. Refresh details before authorizing a new action.
- **400** for malformed requests or a confirmation reference or key that does not match a valid preview for the request. **401** for an invalid or expired session. Use sanitized problem responses for both **409** cases below.
- **409 `IDEMPOTENCY_CONFLICT`** means the same pantry already used the key with a different request. Do not retry the conflict or replace its key automatically. Surface a conflict and refresh pantry state. Never treat it as confirmation that the requested deduction happened.
- **409 `PANTRY_SCOPE_MISMATCH`** means the authenticated actor has no pantry or its scope differs from the asserted scope. Return it before receipt lookup or mutation. Suspend the pending request under its original scope. A different signed-in pantry does not invalidate that record. Resume only once the original scope is verified.
- A **5xx** or transport failure can leave the outcome unknown. Retry with the original payload and key after verifying the scope, preserving the pending request through reauthentication.
- Exact amounts use plain decimal strings with three fractional digits. History adds the `RECIPE_COOKING` source and recipe reference fields, while preserving all current event fields and sources.

## Mobile behavior

Render **Made it** with the serving count and deduction intent. Allow it after a successful pantry comparison for the displayed recipe version, including partial or zero coverage, with matching scope and working durable storage. When confirmation is required, show the proposed deductions and missing amounts. Confirm submits the designated key and preview reference. Cancel dismisses the preview without a deduction. Persist each pending request before sending. If saving fails, show a local error and send nothing. Disable new submissions for that pantry until the pending request settles. An unknown result offers **Retry** with the same payload and key. Verify endpoint and scope after reconnect, and keep recovery reachable even if the recipe can no longer be loaded. On success refresh recipe coverage, stock, history and ranking. If no stock changed, say so. Further cooking starts only from a new deliberate tap.

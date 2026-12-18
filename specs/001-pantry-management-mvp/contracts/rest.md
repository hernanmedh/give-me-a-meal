# Pantry REST contract

Base path `/v1/pantry`. Require a bearer access token on every route. Derive pantry and actor from the validated issuer/subject mapping. Validate issuer, audience, signature and token time claims. IDs are UUID strings. Private resources belonging to another owner return the same 404 as unknown IDs. Missing or invalid credentials return 401.

## Representations

- **Stock** — `id, ingredientId, ingredientName, quantity, unit, location, expiryDate, expired, revision`. Quantity is a plain decimal string. No numeric JSON, exponents or rounding. Return strings with three decimal places. Units are `count, g, kg, mL, L`. Location is `PANTRY, REFRIGERATOR, FREEZER` or null. Expiry is an ISO calendar date or null. Timestamps are UTC ISO instants.
- **Event** — `eventId, originalStockId, operationGroupId, action, actorId, source, occurredAt, before, after, quantityDelta, deltaUnit, merge, proposalId, proposalItemId`. Source is `MANUAL` or `NATURAL_LANGUAGE`. Actions are `ADD, CONSUME, DISCARD, SET, CORRECT, MERGE`. Before/after are stock snapshots excluding derived expiry/revision. Omit delta and unit when the snapshots use different units. Merge includes source, target and result IDs and the quantities before and after the transfer.
- **Proposal** — `id, state, revision, items, createdAt, updatedAt`. Each item has `id, operation, ingredientId, ingredientName, quantity, unit, location, expiryDate, stockId, candidates, issues` as applicable. Candidates contain authorized stock or ingredient choices. Issues carry stable codes and field paths. Confirmation returns applied stock results and event IDs.

## Routes

| Method and path | Request and outcome |
| --- | --- |
| GET `/ingredients/resolve?name=...` | Return 200 with `MATCHED, AMBIGUOUS, UNKNOWN` and matching identities. Search shared and current-pantry names/aliases. |
| POST `/ingredients` | Explicitly create a private canonical identity from `name`. Return 201 and identity. Re-resolve under the lock and return 409 with authorized matches if the name has become known. |
| GET `/stock` | Return 200 with positive unmerged entries. Optional `location` filter includes `UNSPECIFIED`. Omitted filter returns all groups via each item's location. |
| POST `/stock/additions` | Supply exactly one of `ingredientId` or `ingredientName`, plus quantity and unit, optional location and expiryDate. Return 201 for a new key holder, 200 for a matched entry, with stock and appended event IDs. Unknown/ambiguous names return 422 with the resolution issue. |
| GET `/stock/{id}` | Return the current owner-scoped entry for review, including a zero unmerged balance. An owned retired entry returns ENTRY_MERGED. |
| POST `/stock/{id}/deductions` | Supply `operation` (`CONSUME` or `DISCARD`), quantity, unit and a `reviewedKey` object (`ingredientId, unit, location, expiryDate`, with explicit nulls for unspecified fields). Return 200 with resulting stock and event IDs. The client selects a target via stock lookup before submitting this route. |
| PUT `/stock/{id}/quantity` | Supply quantity, unit and expected revision. Return 200 with resulting stock and event IDs. |
| PATCH `/stock/{id}` | Supply expected revision and the fields being corrected. Omitted properties keep their values. Null clears location or expiry only. Unit changes require quantity. Return 200 with stock, event IDs and `mergedFromStockId` when applicable. |
| GET `/stock/{id}/history` | Return 200 with `resolvedStockId, items, nextCursor`, including every contributor to the current root when starting from an absorbed ID. Use descending event sequence and a snapshot watermark. A changed lineage invalidates the cursor. The path works for depleted entries. |
| GET `/history` | List pantry history with cursor, including entries no longer present in current stock. Return original event IDs in descending event sequence. |
| POST `/proposals` | Submit `instruction` for interpretation. Return 201 with a structured pending proposal. Recoverably ambiguous interpretations return issues. Uninterpretable or unsupported instructions return 422. |
| GET `/proposals/{id}` | Return 200 with the current review state and resolution issues. |
| PUT `/proposals/{id}/items` | Supply expected revision and the entire ordered item list with stable item IDs. Allow correction of fields and target selections. Return 200 with a new revision and refreshed issues. |
| POST `/proposals/{id}/confirmation` | Supply expected revision. Return 200 with the recorded result once the whole batch commits. Reconfirmation of the same confirmed revision replays this result. |
| POST `/proposals/{id}/cancellation` | Supply expected revision. Return 200 with cancelled state. |

The initial interpretation vocabulary is ADD, CONSUME and DISCARD. Direct set and correction remain manual commands. Stock listing supports an optional ingredient ID filter for target selection. Paginated requests accept `limit` (default 50, max 100) and an opaque cursor bound to the owner and filters. Use a stable sort with the unique ID as a tie-breaker. Mutation requests carry `Idempotency-Key` as a client-generated UUID. Replay successful identical requests within the receipt lifetime. A changed route or payload with the same key returns 409. Concurrent interpretation requests may both call the provider, with one committed draft per command ID.

## Errors

Use `application/problem+json` with `type, title, status, detail, code` and optional `issues[]` containing field path or item ID, stable code and owner-scoped candidate choices. Use validated display messages or client translations. Exclude raw instructions and provider or database diagnostics.

| Status | Cases |
| --- | --- |
| 400 | Malformed JSON, malformed ID/key, invalid cursor or unsupported filter. |
| 401 / 404 | Authentication required / unknown or inaccessible resource. |
| 409 | `STALE_REVISION, TARGET_CHANGED, ENTRY_MERGED, INSUFFICIENT_STOCK, INVALID_PROPOSAL_STATE, IDEMPOTENCY_CONFLICT, INGREDIENT_ALREADY_KNOWN`. An owned merged target can return the surviving ID. |
| 422 | `INGREDIENT_AMBIGUOUS, INGREDIENT_UNKNOWN, QUANTITY_REQUIRED, UNIT_REQUIRED, INVALID_QUANTITY, UNSUPPORTED_UNIT, UNIT_MISMATCH, TARGET_REQUIRED, UNRESOLVED_PROPOSAL, UNSUPPORTED_INSTRUCTION`. Return candidate choices for missing selection. |
| 503 | `INTERPRETATION_UNAVAILABLE` or `WRITE_BUSY`. Supply Retry-After when a delay is known. |

Bound provider time and input length at the adapter. A provider failure leaves inventory and history unchanged. Use an approved OpenAI project and stateless requests with storage disabled where supported, and verify provider retention settings before production. [OpenAI API data controls](https://developers.openai.com/api/docs/guides/your-data)

## Retry and replay contract

Proposal items expose `issues` as stable code strings for client translation, `fieldIssues` as `{code, field}` records, and `candidates` as `{ingredients: [...], stock: [...]}`. Candidate lists contain only the authenticated pantry's accessible identities and active stock. Stock candidates include ID, ingredient ID/name, exact quantity, unit, location, expiry and revision; clients may refresh the paginated stock endpoint for further choices. Replayed draft choices are the original review snapshot and must be saved and revalidated before confirmation. Malformed JSON, required headers and identifier parsing failures use `400 INVALID_REQUEST` without echoing input.

A command key identifies a single committed mutation per owner. If the server commits and the HTTP response is lost, resend the same request and key. The server returns the original success status, body and resource identifiers from the receipt, including the original balances and revisions. Treat replayed values as historical and refresh current stock as needed. Reusing a committed key with a different method, resource ID or canonical payload returns 409 IDEMPOTENCY_CONFLICT, without exposing the original payload. Check the receipt before revision or target checks. Proposal retention limits replay of draft-bearing responses as described below.

Deterministic rejection creates no receipt or applied changes. Resolve the issue and submit a revised request with a fresh key. For a timeout, dropped connection or 503, retry the unchanged request with the same key. Controlled server retries, if used, restart the whole transaction after rollback and are bounded. The server never retries a deterministic business failure.

A confirmation of the revision that originally committed returns the same result even with a fresh key. Any different expected revision returns 409 STALE_REVISION. A different request using a previously committed key still returns IDEMPOTENCY_CONFLICT first. A failed confirmation preserves the current proposal for review unless it has expired.

## Actionable conflict responses

Problem responses include only authorized resource details. Return the most specific state the client can act on.

| Response | Safe fields | Mobile behavior |
| --- | --- | --- |
| 409 STALE_REVISION | Resource ID, current revision, current resource link | Refresh and preserve the draft. Ask the user to review before retrying with a new key. |
| 409 ENTRY_MERGED | Requested ID, resolved current stock ID and history link | Open the survivor's history or ask the user to select stock again. Never silently apply to the survivor. |
| 409 TARGET_CHANGED | Target ID or proposal item ID, current stock summary or authorized choices | Review and select a target again. This includes reclassification by ingredient, unit, location or expiry date. |
| 409 INSUFFICIENT_STOCK | Stock ID, current quantity and unit, item ID if applicable | Show available balance and ask for a smaller amount or a different entry. A quantity-only concurrent change may still permit a deduction when enough stock remains. |
| 409 HISTORY_CHANGED | Requested ID and first-page link | Discard the old cursor and restart the history view. |
| 409 INVALID_PROPOSAL_STATE | Proposal ID and terminal state | Close the review for a cancelled proposal or show the recorded outcome of a confirmed one. |
| 410 PROPOSAL_EXPIRED | Proposal ID, expiry instant | Close review and offer a new interpretation from user-entered text. |
| 503 WRITE_BUSY or INTERPRETATION_UNAVAILABLE | Retry-After when known | Retry unchanged with the same key. |
| 500 INTERNAL_ERROR | Correlation ID | Show a generic error and retain the original key for a subsequent retry of the same request. |

A pending proposal expires 30 days after creation or the last successful edit. Cancelled draft contents and draft-bearing receipts are eligible for cleanup 30 days after cancellation. Keep minimal replay metadata until pantry deletion. For authenticated owners, an expired proposal returns 410 for reads, edits, confirmation and cancellation, including retries of commands whose response contained an expired draft. After cancelled draft bodies are removed, reads may return a minimal CANCELLED representation and draft-bearing replays return 409 INVALID_PROPOSAL_STATE. Matching cancellation replays return their terminal result. Unknown or foreign proposals return 404, including expired ones. For stock mutation conflicts, resolve an owned retired ID before checking expected revision. A requested deduction unit that differs from an otherwise unchanged reviewed unit returns 422 UNIT_MISMATCH. Balance overflow returns 422 QUANTITY_LIMIT_EXCEEDED, including when caused by an addition or merge. Every rejected mutation leaves stock, inventory events and confirmation state untouched.

A successful replay of the committed confirmation revision with a fresh key binds that key to the existing result. For a stock set or correction, check retirement and the expected revision before applying changes. For a deduction, check retirement, then reviewed match key, then requested unit and current available quantity. Confirmations identify the failing item without disclosing foreign resources.

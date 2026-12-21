# Recipe catalogue REST contract

All routes require the existing bearer JWT. Derive pantry ownership from its authenticated actor. No client-supplied user or pantry ID is accepted. These routes perform no pantry writes and send no data to external providers.

| Method and route | Success | Errors |
| --- | --- | --- |
| `GET /v1/recipes` | `200` with `items`, ranked by pantry coverage as described below. Each item includes `id`, `title`, `servings`, and `canMake`. Send `Cache-Control: no-store`. Empty catalogue returns `items: []`. | `401` authentication required, `503` catalogue unavailable |
| `GET /v1/recipes/{recipeId}` | `200` with `id`, `title`, `servings`, ordered `ingredients` and ordered `steps`. | `400` malformed UUID, `401` authentication required, `404` unknown or unpublished, `503` catalogue unavailable |
| `GET /v1/recipes/{recipeId}/availability` | `200` with `recipeId` and `items` in recipe ingredient order, calculated from current owner stock. Send `Cache-Control: no-store`. | `400` malformed UUID, `401` authentication required, `404` unknown or unpublished, `503` catalogue or pantry comparison unavailable |

## Detail and comparison fields

- `canMake` is true when the current pantry covers every required ingredient in the recipe unit. If the pantry check fails, the catalogue remains in title order, with unknown (`null`) availability. Mobile displays a retry option.
- Cookable recipes come first. Recipes with some matching stock follow, sorted by fewest insufficient requirements, then by fewest entirely missing requirements. Recipes with no matching stock come last and sort by fewest required ingredients. Remaining ties use case-insensitive title and ID.

- Detail `ingredients[]` entries carry `ingredientId`, `name`, `quantity`, and `unit`. Detail `steps[]` entries carry `position` and `instruction`.
- Availability `items[]` entries carry `ingredientId`, `status`, `requiredQuantity`, `shortageQuantity`, `unit`, and `otherUnitStockPresent`. Join the two views by canonical `ingredientId`.
- Required and shortage quantities are plain decimal strings with three fractional digits. Status values are `AVAILABLE`, `PARTLY_AVAILABLE`, and `MISSING`. `otherUnitStockPresent` is true only on `MISSING` when eligible stock exists in another unit.
- Example for chicken required at 500 g with 300 g eligible: `status: "PARTLY_AVAILABLE"`, `requiredQuantity: "500.000"`, `shortageQuantity: "200.000"`, `unit: "g"`, `otherUnitStockPresent: false`.

Use the existing sanitized problem response shape. Distinguish `RECIPE_NOT_FOUND`, `RECIPE_CATALOGUE_UNAVAILABLE`, and `PANTRY_COMPARISON_UNAVAILABLE`. Authentication failures use the existing authentication response. An authenticated actor who has no pantry receives a successful comparison with all requirements missing. A pantry read failure returns `503` rather than a fabricated stock result.

## Mobile behavior

The catalogue shows loading, empty, loaded, and retryable failure states. Detail loads independently of personalized availability. Show the authoritative ingredients and instructions while comparison loads or fails. After a successful comparison, show each status and shortage. Reopening or retrying requests a fresh comparison. Discard results from a previously selected recipe or authenticated session.

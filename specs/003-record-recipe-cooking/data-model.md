# Data model

## Reviewed recipe

A published recipe snapshot contains its stable ID, serving count, and exact positive quantities by canonical ingredient and supported unit. An opaque version binds those values. An unpublished recipe or changed version rejects a fresh command.

## Cooking action and receipt

- The client creates a command UUID, which is also the cooking action ID on success.
- The pantry-scoped command receipt associates the UUID and request content with its terminal result. The same key and payload replay the recorded result. Reusing the key with a different payload yields a conflict.
- Command outcomes are applied, confirmation required, and changed or unavailable recipe. A preview is terminal for its request key and writes no stock or events. Its receipt stores the proposed totals, the shortages, and a dedicated confirmation key for the same pantry and recipe version. Use the same key on every submission of that confirmation.
- An applied result includes recipe ID, servings, occurrence time and affected stock and event IDs. A confirmed zero-stock action is recorded in its applied receipt with an empty deductions list and no inventory events. No separate cooking table is required.

## Allocation and inventory history

- Select positive active owner stock for the reviewed canonical ingredients. Match the exact unit and exclude expiry dates before the pantry-local date.
- Sort eligible rows by expiry ascending, undated entries last, then stock entry ID. Split across entries. For shortages, calculate the available and missing quantities by requirement before writing. On confirmation, compare those totals under the pantry lock to the reviewed preview. Changed totals require a fresh preview and confirmation.
- Decrease each affected row exactly. Append one consume event per stock entry with source `RECIPE_COOKING`, actor, time, quantity delta, existing snapshots, recipe ID and title at cooking time, and operation group ID equal to the action ID.
- Add nullable metadata for existing event sources and require recipe metadata for new cooking events. Preserve the historical reference when a recipe is unpublished.

## Pending mobile command

Keep one unresolved action per normalized server endpoint and server-provided pantry scope. Store its command ID, recipe ID, reviewed recipe version and any confirmation reference in durable device-local storage without credentials or backup synchronization. An unknown outcome leaves it pending. On relaunch only retry with the originating scope and the original payload.

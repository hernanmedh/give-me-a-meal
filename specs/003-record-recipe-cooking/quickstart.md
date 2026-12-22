# Validation quickstart

These steps apply after implementation. Use Java 21, Docker, the Android SDK and emulator, and macOS with Xcode for the iOS walkthrough. See the [pantry quickstart](../001-pantry-management-mvp/quickstart.md) for running the demo and using test accounts.

## Automated checks

From the repository root on Windows:

```powershell
.\gradlew.bat -PbackendOnly :backend:check
.\gradlew.bat :mobile:composeApp:assembleDebug :mobile:composeApp:testDebugUnitTest --max-workers=2
```

On macOS or Linux use `./gradlew`. Use the existing CI workflow for shared iOS tests and host build. Check the 85% line gate and record branch coverage findings.

## Walkthrough

1. Start the demo with `./gradlew -PbackendOnly :backend:demoRun` or the Windows equivalent. Use the first demo owner and stock enough ingredients for a published recipe. Split one requirement over two entries at different locations with different expiry dates.
2. Open the recipe and tap **Made it**. Verify earlier-expiring deduction, grouped cooking history, and refreshed coverage and ranking. Check that the second owner sees none of those changes.
3. Open an eligible recipe and use a separate session to remove a needed ingredient. Tap **Made it** and verify the preview and no writes. Cancel and check that stock and history stayed the same. Repeat and confirm, then verify only the displayed available amounts were deducted. Repeat with zero stock, with changed stock between preview and confirmation, and with an unpublished recipe using controlled fixtures.
4. Force a connection loss after a committed action. Relaunch and sign in to the same pantry. Retry and confirm the same outcome and action ID. Verify a separate pantry cannot replay the pending action.
5. Exercise two overlapping attempts against stock sufficient for one. Verify only one succeeds. Verify a known rejection replays after stock is replenished. Check rollback on a persistence failure in PostgreSQL tests.
6. Repeat the connected and retry flows on Android and iOS. Ask at least five representative cooks to record a meal and identify the outcome without help. Record whether at least four complete the task within 30 seconds.

Use the [REST contract](contracts/rest.md) and [data model](data-model.md) for field and allocation expectations. Record results with the commit tested.

## Verification

- Baseline on `74c4a4d` passed the backend checks and Android debug assembly and tests.
- Backend checks and Android debug assembly and tests passed locally on `61b3d55`. The follow-up duplicate-tap test also passed. JaCoCo reported 619 of 655 business lines (94.5%) and 258 of 317 business branches (81.4%). The cooking command covered 17 of 20 branches, and the stock allocator covered 16 of 18. PostgreSQL tests also verified owner scope, conflicts, overlap, rollback and an upgrade from V9 with an existing manual event.
- On the Android emulator, the chicken, avocado and spring onion recipe displayed shortages. Cancelling brought back **Made it**. Confirmation deducted 300 g of chicken, one avocado and two spring onions. The events appeared in history and the catalogue ranking refreshed. A second confirmation with no stock displayed a success message and left the event list unchanged.
- For the Android recovery walkthrough, the backend committed a full deduction and a local test helper withheld the response. The app showed **Retry cooking action**, restored it after relaunch, and displayed the successful outcome after retry. The event IDs were identical before and after the retry. Ten screenshots were captured in the local `build/made-it-walkthrough` directory.
- Track the hosted backend, Android and iOS checks in [draft PR #4](https://github.com/hernanmedh/give-me-a-meal/pull/4/checks). The native iOS walkthrough and five-cook usability check remain open.

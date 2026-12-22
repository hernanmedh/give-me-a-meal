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
- After adding cooking and correcting the migration, the backend checks and Android debug assembly and tests passed locally. JaCoCo reported 617 of 655 business lines (94.2%) and 257 of 317 business branches (81.1%). The cooking command covered 16 of 20 branches, and the stock allocator covered 16 of 18. Additional cases exercise scope lookup, conflict handling and an upgrade from V9 with an existing manual event.
- On the Android emulator, the chicken, avocado and spring onion recipe displayed shortages. Cancelling brought back **Made it**. Confirming a new preview displayed the success message, showed the recipe in inventory history, and refreshed the recipe ranking. Five screenshots were captured in the local `build/made-it-walkthrough` directory.
- PostgreSQL and shared mobile tests cover replay after a lost response and recovery scoped to the original pantry. Native interruption and retry screens, the native iOS walkthrough, and the five-cook usability check remain open.

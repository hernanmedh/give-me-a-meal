# Validation Quickstart

These checks apply after implementation. Run from the repository root with Java 21 and a running Docker engine. Android requires the configured SDK and emulator. iOS requires macOS and Xcode. Use the existing [pantry validation guide](../001-pantry-management-mvp/quickstart.md) for the demo, signed-in test sessions, and iOS host setup.

## Automated checks

```powershell
.\gradlew.bat -PbackendOnly :backend:check
.\gradlew.bat :mobile:composeApp:assembleDebug :mobile:composeApp:testDebugUnitTest --max-workers=2
```

On macOS or Linux, use `./gradlew`. Use the platform-specific iOS test command from the pantry guide. Verify that CI passes backend unit, integration, and acceptance tests, the coverage gate, and both mobile jobs.

## Validate browsing and comparison

1. Start the demo with `.\gradlew.bat -PbackendOnly :backend:demoRun` or `./gradlew -PbackendOnly :backend:demoRun`. Launch the app and open Recipes as the first test owner. Verify that at least five approved recipes are reachable in order and that ingredients, servings, and steps match the approved content. Use controlled fixtures to verify unpublished recipes and empty and failed catalogue loads.
2. Choose a test recipe with one fully covered ingredient, one partly covered, and one missing. For a test requirement of 500 g of chicken, add eligible entries of 100 g and 200 g in different locations. Expect a shortage of 200 g. Add the remaining 200 g and reopen the recipe. Expect Available.
3. With controlled fixtures, repeat with an expiry yesterday and today, an expired positive balance, a depleted or retired entry, an ingredient with only another unit, and a private ingredient with the same label. Verify the [data model](data-model.md) rules, including a full shortage and unit explanation in the other-unit-only case.
4. Sign in as the second test owner. Verify that the first owner's stock does not contribute, that direct requests without valid authentication fail, and that the [REST contract](contracts/rest.md) distinguishes an empty pantry from a failed comparison. Compare balances and event counts before and after the read flows.
5. In a controlled test, cause only the availability request to fail. The recipe remains readable, availability is marked unavailable, and a retry recovers once the read succeeds. Verify the same behavior on Android and iOS and that switching recipes or accounts cannot show a delayed response for the previous view.
6. Ask at least five representative home cooks to open a recipe and identify a shortage and its quantity without help. Record timing and completion. The target is at least four of five within 60 seconds.

For release evidence, record the seeded publication review, test run links, native results, usability outcomes, and any inapplicable layer with its reason.

## Verification record

- Baseline backend check including the coverage gate and baseline Android debug build and unit test tasks succeeded before implementing the feature.
- Android Pixel 10 emulator with the disposable demo showed all five preview recipes. The chicken and bell pepper recipe showed a 200.000 g shortage with 300 g in stock, missing vegetables, and the curated cooking steps. Reopening it after adding 200 g showed chicken as available.
- A controlled read failure in the disposable demo kept the ingredients and instructions visible on Android. Retry recovered availability after the database permission was restored.
- Local backend check passed, including 44 unit tests, 23 acceptance scenarios, and the aggregate coverage gate (93.82% lines, 80.00% branches). The follow-up run of all four recipe integration checks passed. The Android debug build and all eight shared Android tests passed.
- [Draft PR #2 CI](https://github.com/hernanmedh/give-me-a-meal/actions/runs/50412441834) passed backend, Android, and iOS on implementation commit `a6cd4cd`. The iOS job built the host and ran shared tests.
- [Draft PR #2 CI for `dad04a5`](https://github.com/hernanmedh/give-me-a-meal/actions/runs/50895033423) passed backend, Android, and iOS after the recipe ranking and quantity formatting changes. The backend job passed the unit, integration, and acceptance suites and the coverage gate. The ranking regression covers fully cookable recipes, partial coverage, missing-ingredient tie-breaking, and recipes with zero matching stock. The Android emulator results above were captured before this ranking change.
- The maintainer approved the five [launch recipes](recipe-sources.md). Migration V9 publishes them when applied. The production database will receive them when the feature is merged and deployed.
- Native iOS walkthrough and the five-participant usability check are pending.

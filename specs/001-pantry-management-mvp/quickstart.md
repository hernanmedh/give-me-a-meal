# Validation quickstart and traceability

Run the configured checks from the repository root. Use -PbackendOnly for backend commands when the mobile SDK is not installed.

## Try the local demo

Start Docker Desktop, then run from the repository root:

```powershell
.\gradlew.bat -PbackendOnly :backend:demoRun
```

This supplies test settings automatically, starts disposable PostgreSQL, applies migrations and restricted runtime-role grants, generates two 12-hour signed test-user tokens, and starts the API on `http://localhost:8080`. It verifies signed-user access and anonymous rejection. It uses the configured Java 21 toolchain and does not change machine-wide environment variables. The demo source set is excluded from the production application.

The Android debug build automatically connects to http://10.0.2.2:8080 as demo-alice using the fixed token pantry-local-demo-alice, so no pasting is needed. Restart Pantry Demo in IntelliJ and rebuild/relaunch the Android debug app after this change. The shortcut is accepted only by the loopback-only demo launcher, and the fixed token is absent from release resources. Saved authenticated HTTPS sessions take precedence. Connection values and signed tokens remain in the ignored `backend/build/demo/session.json`; manual connection can still use `androidEmulatorApiUrl` and `aliceToken`. `bobToken` opens a separate private pantry. For API requests use `apiUrl` and append `/v1/pantry` plus the route. Restarting replaces tokens and discards demo inventory. Stop with Ctrl+C in the terminal running the demo.

The demo binds only to loopback and makes no OpenAI calls. Manual inventory works normally. Interpretation recognizes only “I bought 2 avocados and 500 g of chicken” (or “two avocados”), producing an editable proposal with a deterministic adapter. Other instructions return unsupported. Use an approved real-provider environment for arbitrary instructions.

The ordinary bootRun/IDE application launcher still requires the environment settings below. Use demoRun for this self-contained trial; its database and credentials are temporary.

## Prerequisites and commands

Install Java 21 and make Docker available to Testcontainers. Android requires an SDK/emulator. iOS requires macOS, Xcode and a simulator. For a local app walkthrough, provide a development PostgreSQL connection, issuer/audience and two owner test accounts. Flyway applies the schema at backend startup. Use a deterministic interpretation adapter and fixture catalog by default. Run real provider smoke checks separately with an approved test project and synthetic instructions.

| Check | Command on Windows |
| --- | --- |
| Backend unit tests | `./gradlew.bat :backend:test` |
| Spring Boot and PostgreSQL integration tests | `./gradlew.bat :backend:integrationTest` |
| Executable Gherkin acceptance | `./gradlew.bat :backend:acceptanceTest` |
| Aggregate coverage gate | `./gradlew.bat :backend:jacocoTestCoverageVerification` |
| Local API | `./gradlew.bat :backend:bootRun` |

Use `./gradlew` on Unix runners. Configure the mobile runtime to use the development API, launch the platform target from the foundation application shell and authenticate as the first test owner. GitHub Actions runs all four backend checks on pull requests and mainline pushes on a Docker-capable runner. Aggregate coverage includes domain/application production classes across backend modules, with at least 85% line coverage and branch coverage reviewed for gaps. Use JUnit, AssertJ and Mockito for unit tests. Use Spring Boot Test with PostgreSQL Testcontainers for integration and Cucumber JVM with a deterministic provider fake for acceptance. Report unavailable or inapplicable layers during implementation review.

## Acceptance traceability

Story numbers below refer to the acceptance scenarios in [spec.md](spec.md). Drive assertions through REST and the mobile walkthrough. Use independent authenticated transactions and controlled overlap for races, then assert on both request outcomes, persisted stock and complete history.

| Requirement | Coverage in the specification | Primary verification and responsible component |
| --- | --- | --- |
| FR-001 | Story 1.1, 1.2, 1.7 | Pantry commands and PostgreSQL match index. Verify same key sums, changed fields split and nulls match. |
| FR-002 | Story 1.4–1.6, 2.7, 3.1, 3.3 | Ingredients resolution and private creation. Verify aliases, ambiguity, explicit creation and corrected identity. |
| FR-003 | Story 1.1–1.3, 1.7–1.8, 2.4 | Stock query and Compose grouping. Verify unspecified, depleted and expired views using a controlled clock. |
| FR-004 | Story 2.1–2.3, 2.6–2.8; specific target and merged history domain scenarios | Pantry commands and history. Verify selected-entry behavior, no conversion, explicit replacement and chained merge. |
| FR-005 | Story 3.1–3.5; specific target and concurrent confirmations | Proposals REST and confirmation use case. Verify edits, cancellation, unresolved review and all-or-nothing confirmation. |
| FR-006 | Story 1.5, 2.4, 2.6–2.7, 3.3–3.4; decimal and competing stock scenarios | Quantity value object, REST parsing and PostgreSQL. Verify all five units and exact precision, zero rules and insufficient stock. |
| FR-007 | Story 1.5, 1.8, 2.1–2.4, 2.6–2.8, 3.2, 3.4–3.5; deduction, concurrent write, merge and decimal domain scenarios | Event store and history. Verify event metadata, unchanged original snapshots, no events for unapplied changes and atomic rollback. |
| FR-008 | Story 1.6, 2.5; owner-only domain outline | Security and owner-scoped queries. Test anonymous access and cross-owner stock, proposals, private ingredients and merged history. |
| FR-009 | Concurrent deductions, additions and confirmation domain scenarios | Transaction integration. Add coverage for concurrent creation of a previously absent matching key, correction against add/deduction, competing merges and response-loss retry. |

## Mobile walkthrough and expected outcomes

1. Add stock across all four groups, including unspecified, then add matching stock. The same entry shows the summed exact amount and expired positive stock stays visible. This covers SC-001.
2. Consume and discard from a selected entry. Correct another entry so it merges into an existing one. Verify the surviving entry, both original IDs and the original events. Reopen depleted history from the pantry history list. This covers SC-002 and SC-005.
3. Submit “I bought 2 avocados and 500g of chicken” and inspect both review items. Confirm once and verify the inventory and two natural-language events. Repeat with cancellation, ambiguous input, and a batch where one deduction exceeds stock. Verify stock and history after each case. This covers SC-002 through SC-004.
4. Switch to the second account and attempt to open known first-account stock, proposal and history IDs using the REST contract. Expect the same response as for unknown IDs. Close out SC-005 by running the full domain scenario suite against PostgreSQL.

## Test design for the strengthened invariants

The [merge-lineage Gherkin](merge-lineage.feature) is acceptance source for the Cucumber JVM suite. Include it in the planned acceptance feature resources and bind its steps to authenticated REST calls and observable results. It is ready for step binding once the test runtime exists. Keep the existing specification scenarios as the primary acceptance suite. Add only the user-observable lineage and navigation behavior here. Use small unit tests for quantity parsing, domain transitions, reviewed-target comparison and fingerprint canonicalization. Use integration tests for behavior that depends on transaction boundaries, database enforcement or API authorization.

### PostgreSQL integration matrix

Run Spring Boot Test and PostgreSQL Testcontainers using the same major PostgreSQL version as deployment and actual Flyway migrations. Seed fixtures in committed transactions. Use separate connections for raw SQL constraint tests and the runtime role where permissions are under test.

| Scenario | Assertions |
| --- | --- |
| Match-key constraints | Directly insert duplicates for both nulls, only location null, only expiry null, and neither null. Expect the unique index to reject each duplicate. Verify different keys and owners are accepted, retired duplicates are allowed, and a zero unmerged row still owns the key. |
| Balance constraints | Attempt negative, over-precision, over-ceiling, null and PostgreSQL special numeric values. Assert rejection with no rounding or partial writes. Verify zero, 0.001 and the approved ceiling are accepted exactly. Parameterize across units only where mappings differ. |
| Owner references and immutable data | Directly attempt cross-pantry stock, proposal-item, merge and event relationships, and foreign private ingredient use. Assert database rejection. Verify runtime UPDATE/DELETE on events fails. Through REST, verify 401 and indistinguishable 404 for anonymous, foreign and unknown private resources as applicable. |
| Chained history | Build A → B → C through corrections and assert persisted links and unchanged original event rows. Use equal timestamps to prove sequence ordering. Page from a retired ID, then add a contributor between pages and verify HISTORY_CHANGED with a usable first-page link. Confirm a new ordinary event stays outside the existing watermark. |
| Rollback | Make a later proposal item invalid and assert no stock, events, status or receipt change. Separately inject failure after a real stock/event flush and before commit to prove database rollback after persistence begins. Verify the same pending revision can be reviewed again. |
| Response loss and retry | Complete a request but discard its response after commit. Replay identical requests and assert original status, body and event IDs with one actual effect. Reuse the key with a different payload or route and assert 409. Verify a rolled-back attempt leaves no receipt and a transient retry succeeds once. |
| Confirmation and expiry | Confirm once, replay with the same key and then a fresh key for the committed revision, and compare exact results and event counts. A different revision returns stale, and an edited pending proposal cannot be confirmed using its old revision. Use a test clock to check just before and at expiration, before and after cleanup, and verify the expired creation key cannot create another draft. |
| Conflict recovery | Assert stale set and correction responses expose the current revision without writes. Verify correction or merge invalidates the reviewed target as specified, quantity-only changes permit sufficient deductions, and no rejected batch can partially apply. |
| Migration failure | Apply migrations from an empty PostgreSQL database. Induce a failed transactional migration in an isolated test schema and verify rollback, startup/readiness failure and sanitized diagnostics. Test checksum drift validation without automatic repair. |

### Controlled concurrency

Run real overlapping requests through separate PostgreSQL transactions. Use test-only barriers around the first pantry lock acquisition and a checkpoint before the second request attempts that lock. Verify lock contention through PostgreSQL when it is the subject of the test. Release the first request and await both outcomes with bounded timeouts. Avoid sleeps and outer test transactions. Assert committed state using a fresh connection.

Cover concurrent deductions, existing-key additions and first creation of a matching null key, competing proposal confirmations, correction against add or deduction, competing merges, and duplicate keys. Exercise both winner orders where the outcome changes. Verify quantities, identity and lineage, exact event and receipt counts, and all-or-nothing effects. Force one bounded lock timeout to verify 503 and same-key recovery. Use Gherkin for the observable scenarios and these database checks for the mechanisms and failure modes that REST acceptance cannot establish.

CI must run unit, integration and Cucumber acceptance suites and fail below 85% aggregate line coverage on backend domain and application logic. Merge execution data across the configured suites for that check, publish branch coverage for review, and record any inapplicable layer with rationale. Treat these as implementation completion gates.

## Backend foundation configuration

Set `PANTRY_DATABASE_URL` to the PostgreSQL JDBC URL. Set `PANTRY_MIGRATION_USER` and `PANTRY_MIGRATION_PASSWORD` for the role that owns the application schema and runs Flyway. Set `PANTRY_DATABASE_USER` and `PANTRY_DATABASE_PASSWORD` for a separate runtime role. After V1 runs, grant that role schema usage and SELECT and INSERT on `pantry_owner` and `pantry`. Grant UPDATE on the pantry ID column so PostgreSQL permits the runtime role to lock the pantry row with SELECT FOR UPDATE. Set `PANTRY_JWT_ISSUER` and `PANTRY_JWT_AUDIENCE` to the trusted issuer and audience. Keep credentials outside source control.

The first executable acceptance scenario uses PostgreSQL 17 through Testcontainers and checks that returning owners get the same pantry and distinct owners get distinct pantries. Run it with `./gradlew.bat -PbackendOnly :backend:acceptanceTest` from a session that can access Docker.

After V2, grant SELECT and INSERT on `pantry_command_receipt` to the runtime role. The application sets a five-second PostgreSQL lock timeout on runtime connections. A retryable write error uses the original command key on an unchanged request.

After V3, grant the runtime role SELECT and INSERT on ingredient and SELECT on ingredient_alias. Shared canonical names and aliases are maintained through the migration/administrative role. The application creates private names only.

After V4, grant the runtime role SELECT, INSERT and UPDATE on pantry_stock, INSERT and SELECT on pantry_inventory_event, and USAGE on pantry_inventory_event_sequence_seq. Keep UPDATE and DELETE off the event table for the runtime role.

## Mobile manual stock walkthrough

The Android debug build can connect to a development pantry from its first screen. Use the backend base URL and a short-lived bearer token for an existing test owner. For the Android emulator, the default API URL is http://10.0.2.2:8080. The debug app allows cleartext only to that emulator host. Use HTTPS for other endpoints. The token is held in memory for this debug session and is discarded on disconnect.

Resolve “scallion” and verify that the selected canonical name is “Spring onion”. Try “peppers” and select one of the matching ingredients, then try an unknown name and explicitly create it. Add stock with and without a location or expiry. Confirm that matching additions update the quantity in the same group and positive expired stock is marked. The iOS framework exposes AuthenticatedPantryViewController for a host that supplies an authenticated HTTPS session.

## Natural-language inventory

After V6, grant the runtime role SELECT, INSERT and UPDATE on pantry_proposal, SELECT, INSERT and DELETE on pantry_proposal_item, and UPDATE (response_body) on pantry_command_receipt for retention cleanup. Supply a stable, private PANTRY_PROPOSAL_FINGERPRINT_SECRET of at least 32 bytes. Enable the pantry-ai Spring profile and configure OPENAI_API_KEY in the environment only when using the real provider. A test environment can inject an InterpretationPort fake while leaving that profile disabled. Configure PANTRY_OPENAI_MODEL if the default model is unsuitable for your OpenAI project.

## Runtime grants and secure mobile sessions

After migrating, run `psql -v runtime_role=your_runtime_role -f backend/src/main/resources/db/runtime-grants.sql` as the schema owner. Create the runtime login separately and inject its credentials through the environment. The runtime login must not own the schema or inherit an administrative role. The PostgreSQL test fixture applies this same grant file and exercises HTTP requests under that runtime login, including failed event update/delete and DDL attempts.

Manual pantry operation requires no OpenAI credential. The default profile disables chat, embedding, image, moderation, speech and transcription models. The pantry-ai profile enables chat only, sets a 10-second OpenAI SDK timeout with zero SDK retries and requests nonstored schema-constrained responses. The provider adapter receives only generic extraction instructions and the user instruction. Unit tests use synthetic model responses; these are not verification of an OpenAI project's account-level retention settings.

An authentication host can save `SessionCredentials(endpoint, accessToken)` through `AndroidTokenStore(context)` before opening MainActivity. The activity restores the stored HTTPS session; disconnect clears it. Android encrypts the endpoint/token pair with AES-GCM and an Android Keystore key, and backup is disabled. Debug manual connection remains memory-only. On iOS, `AuthenticatedPantryViewController` saves the supplied HTTPS credentials in a device-only, when-unlocked Keychain item; MainViewController restores it, and disconnect removes it. These are session integration boundaries; registration, interactive login and token refresh remain owned by the authentication host.

## iOS host and CI

The SwiftUI host is in `mobile/iosApp`. On macOS with Xcode, Java 21 and XcodeGen, build the matching shared framework, then generate and build the host. For an Apple silicon simulator:

```sh
./gradlew :mobile:composeApp:linkDebugFrameworkIosSimulatorArm64 :mobile:composeApp:iosSimulatorArm64Test
export KOTLIN_IOS_TARGET=iosSimulatorArm64
cd mobile/iosApp
xcodegen generate
xcodebuild -project GiveMeAMeal.xcodeproj -scheme GiveMeAMeal -sdk iphonesimulator -configuration Debug KOTLIN_IOS_TARGET="$KOTLIN_IOS_TARGET" CODE_SIGNING_ALLOWED=NO build
```

For an Intel simulator use IosX64/iosX64 instead. The macOS CI job selects the runner architecture, builds the framework, runs shared tests, and builds the generated host. The generated Xcode project is ignored. A device release requires an iosArm64 framework and the host's signing configuration.

The Android CI job runs `assembleDebug` and `testDebugUnitTest`. Shared mobile tests cover exact decimal transport, authentication headers, retry keys, duplicate submission suppression, stale/expired proposal state, HTTPS restrictions and preserving forms after network failures. Native Keystore/Keychain behavior and screen rendering still require platform walkthroughs; shared tests do not replace them.

## Verification record — 2026-11-23

The final `./gradlew.bat -PbackendOnly :backend:check` passed with 43 unit tests, 19 integration tests and 21 Cucumber cases. PostgreSQL 17 ran in Docker. The integration suite uses real signed JWTs and restricted runtime credentials, including the runtime-grants.sql permissions. The acceptance suite now exercises all five exact-decimal units, additions, deductions, merges, editable/cancelled/confirmed proposals, target selection, owner isolation and overlapping stock/proposal requests.

`./gradlew.bat :mobile:composeApp:assembleDebug :mobile:composeApp:testDebugUnitTest --max-workers=2` passed with five shared mobile tests. No native UI walkthrough or native credential-store test was run. Android device discovery found no connected device, and emulator discovery found no configured AVD. macOS/Xcode are not available on this Windows host. The iOS host, framework, Keychain adapter and macOS workflow remain unverified until the macOS job and walkthrough run. T042 remains open.

JaCoCo reports 457/488 domain/application lines (93.65%) and 190/229 branches (82.97%). The 85% aggregate line gate passes without changing its scope or threshold. Branch review identified remaining invalid-constructor/claim combinations, invalid or incomplete proposal field combinations, defensive target checks, no-op cleanup races and exceptional command-result validation. The important stock races, insufficient-balance rollback, expiry boundary, stale revisions, merge lineage and cross-owner outcomes have executable tests. Remaining defensive branches are visible in the HTML report and are not counted as evidence of untested platform/provider behavior.

Backend reports are in backend/build/reports/tests and backend/build/reports/jacoco/test/html. Android test results are in mobile/composeApp/build/reports/tests/testDebugUnitTest. These generated outputs are ignored by Git.

T041 remains open: request storage is disabled in application options and synthetic adapter tests pass, but an approved OpenAI project, its retention controls and live synthetic-input smoke checks have not been verified. Do not treat an application store=false setting as proof of account-level retention policy. Confirm the project and data controls before production AI traffic; never commit credentials or use real pantry data for this smoke check.

No hosted CI evidence exists yet because the repository has no remote or initial commit. The configured workflow, when published by the maintainer, must pass on Linux and macOS before release. No extension hooks are configured. The requirements checklist remains unchanged and fully checked.



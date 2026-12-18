# GiveMeAMeal

GiveMeAMeal is a mobile-first kitchen assistant for tracking food at home and, eventually, deciding what to cook with it. The current Pantry Management MVP supports private pantries, manual stock entry and adjustments, expiry flags, and inventory history. You can also review, edit, or cancel proposed changes from a grocery instruction before confirming them.

Recipe matching, barcode and photo entry, shopping lists, and account onboarding are planned work.

## Run the local demo

Install Java 21, start Docker, and run from the repository root.

**Windows PowerShell**

```powershell
.\gradlew.bat -PbackendOnly :backend:demoRun
```

**macOS or Linux**

```sh
./gradlew -PbackendOnly :backend:demoRun
```

The demo starts a disposable PostgreSQL database and serves the API at `http://localhost:8080`. It generates two test sessions in the ignored `backend/build/demo/session.json` file. The database is discarded when the demo stops. No OpenAI key is required. Try “I bought 2 avocados and 500 g of chicken” to exercise the demo's sample interpretation and confirm the resulting proposal.

For Android, install the Android SDK and run the debug app on an emulator. It connects to the demo at `10.0.2.2:8080`. For iOS, use macOS with Xcode and XcodeGen and follow the [iOS host instructions](specs/001-pantry-management-mvp/quickstart.md#ios-host-and-ci).

## Run checks

```sh
./gradlew -PbackendOnly :backend:check
./gradlew :mobile:composeApp:assembleDebug :mobile:composeApp:testDebugUnitTest --max-workers=2
```

On Windows, use `.\gradlew.bat` in place of `./gradlew`. The backend checks use Docker for PostgreSQL integration and acceptance tests. The Android command requires the Android SDK. GitHub Actions defines separate backend, Android, and iOS jobs.

## Project layout

| Path | Contents |
| --- | --- |
| `backend/` | Java 21 and Spring Boot API, PostgreSQL and Flyway migrations, and the optional OpenAI interpretation adapter |
| `mobile/composeApp/` | Shared Kotlin and Compose Multiplatform app, with Android and iOS integrations |
| `mobile/iosApp/` | SwiftUI host and XcodeGen project definition |
| `specs/001-pantry-management-mvp/` | Feature requirements, REST contract, implementation tasks, and validation guide |

For a persistent development environment, configure PostgreSQL and JWT authentication using environment variables. Keep connection credentials, API keys, and signing secrets outside Git. The real OpenAI adapter requires the `pantry-ai` profile and `OPENAI_API_KEY`. See the [validation guide](specs/001-pantry-management-mvp/quickstart.md) for runtime grants, mobile sessions, and provider setup.

## Project references

- [Project overview and roadmap](PROJECT_OVERVIEW.md)
- [Pantry MVP specification](specs/001-pantry-management-mvp/spec.md)
- [REST API contract](specs/001-pantry-management-mvp/contracts/rest.md)
- [Implementation checklist](specs/001-pantry-management-mvp/tasks.md)

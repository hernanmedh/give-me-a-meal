# Implementation Plan: Record Recipe Cooking

**Branch** · `codex/003-record-recipe-cooking`

**Feature spec** · [Made it](spec.md)

## Summary

Add a **Made it** button that records one cooking occurrence. Deduct the published amounts when covered, or confirm the available amounts when stock is short. Use one pantry transaction for the final deductions and reuse the receipt path for both the preview and confirmation. Keep recipe JPA reads, pantry JDBC writes and mobile recovery state behind their respective interfaces.

## Technical Context

| Area | Design |
| --- | --- |
| Backend | Java 21, Spring Boot and existing JWT security |
| Persistence | Existing recipe JPA adapter and MapStruct mapping, pantry JDBC, PostgreSQL and Flyway |
| Mobile | Shared Compose and Ktor, device-local storage for unfinished commands on Android and iOS |
| Verification | JUnit, PostgreSQL integration, Cucumber acceptance, shared mobile tests and native walkthroughs |
| Scope | One published recipe and its advertised servings per authorized tap |
| Performance | Read a recipe snapshot and its eligible stock in bounded queries. Serialize stock writes within each pantry. |

## Constitution Check

| Principle | Before design | After design |
| --- | --- | --- |
| Catalogue integrity | Pass | A server-derived version binds the published servings and exact ingredient requirements. |
| Inventory integrity | Pass | The existing pantry lock covers revalidation, deductions, audit events and receipt recording. |
| Commercial independence | Pass | Recipe availability and deductions use catalogue and pantry data alone. |
| Privacy | Pass | JWT determines ownership. Device records are scoped to one owner and server. No data goes to external providers. Server receipt and history retention follow the pantry lifecycle. |
| Maintainable delivery | Pass | Extend the existing service and mobile app. Keep catalogue JPA and pantry JDBC separate. |

Keep the 85% aggregate line coverage gate and review branch coverage. Exercise affected unit, integration and acceptance layers in CI. Record the native walkthroughs and usability results before handoff.

## Project Structure

- `backend/src/main/java/com/givemeameal/recipes/` for the recipe version, endpoint and application orchestration.
- `backend/src/main/java/com/givemeameal/pantry/` for owner-scoped stock reading, allocation, mutation and audit.
- `backend/src/main/resources/db/` for additive event metadata, constraints and runtime grants.
- `mobile/composeApp/src/commonMain/` for request, retry and refresh behavior. Wire durable storage through `androidMain` and `iosMain`.
- Existing backend and mobile test source sets for verification.

## Delivery sequence

1. Define recipe versions and the pantry allocation policy. Extend history to identify recipe cooking.
2. Connect the authenticated command to the existing lock and receipt path. Exercise atomicity, replays, owner isolation and concurrent mutations against PostgreSQL.
3. Add mobile authorization by tap, durable retry state and refresh. Run the acceptance and platform walkthroughs before handoff.

## Design artifacts

- [Research and decisions](research.md)
- [Data model](data-model.md)
- [REST and mobile contract](contracts/rest.md)
- [Validation quickstart](quickstart.md)

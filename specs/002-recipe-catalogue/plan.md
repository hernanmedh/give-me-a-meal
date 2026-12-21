# Implementation Plan: Pantry-Aware Recipe Catalogue

**Branch**: `codex/002-recipe-catalogue` · **Feature**: `002-recipe-catalogue` · **Date**: 2026-12-19 · **Spec**: [spec.md](spec.md)

## Summary

Add two shared mobile screens for browsing curated recipes and viewing recipe details. Expose read-only catalogue and comparison endpoints in the existing backend. Calculate ingredient coverage from exact quantities in the signed-in owner's pantry. Keep recipe details usable when the pantry comparison fails.

## Technical Context

| Area | Design |
| --- | --- |
| Languages | Java 21 and the repository's existing Kotlin Multiplatform toolchain |
| Dependencies | Spring Boot, Spring Security, Spring Data JPA for the catalogue, Spring JDBC for pantry reads, Flyway, MapStruct, Lombok, Compose Multiplatform, and Ktor. See [ADR-007](../../docs/architecture/recipe-catalogue-persistence.md). |
| Storage | PostgreSQL for published recipe content and existing pantry stock |
| Platforms | Existing Android and iOS app targets and the existing Spring backend |
| Testing | JUnit, PostgreSQL Testcontainers, executable Cucumber scenarios, shared mobile tests, and native walkthroughs |
| Constraints | JWT-authorized, exact decimal comparison, same canonical ingredient and unit, no external provider calls or pantry writes |
| Scale | Initial catalogue of at least five recipes. Fetch and compare only the ingredients of the selected recipe in a bounded set of queries. |

## Constitution Check

| Principle | Before research | After design |
| --- | --- | --- |
| Catalogue integrity | Pass. Published recipes and deterministic availability | Curated amounts and instructions are authoritative. Comparison uses canonical IDs and exact quantities. |
| Inventory integrity | Pass. Read-only feature | Comparison uses a read-only pantry boundary. Tests verify balances and inventory history. |
| Commercial independence | Pass. No commercial data | Ordering uses current pantry coverage and catalogue title. |
| Privacy and security | Pass. Reuse existing authenticated identity | Derive owner from JWT, scope the stock read by owner, disable shared caching of personalized responses, and send no pantry data to providers. No new retained user data. |
| Incremental delivery | Pass. Extend existing modules | Reuse current service, database, mobile navigation, and test suites. Implement browsing first, then comparison. |

The existing 85% aggregate line coverage gate applies to new domain and application classes. Keep all backend suites and both mobile CI jobs active. Record native validation and any inapplicable layer in the validation guide.

Extend the architecture test to allow recipe application dependencies on the recipe, identity, and pantry domain and application layers. Keep the recipe domain independent of other modules and preserve the existing dependency rules for those modules.

## Project Structure

### Documentation

- [Research and decisions](research.md)
- [Data model](data-model.md)
- [REST contract](contracts/rest.md)
- [Validation quickstart](quickstart.md)

### Source code

- `backend/src/main/java/com/givemeameal/recipes/` for the catalogue and comparison domain, use cases, and REST/JDBC adapters.
- `backend/src/main/java/com/givemeameal/identity/` and `pantry/` for the owner lookup and stock read boundary. Wire components through the existing bootstrap conventions.
- `backend/src/main/resources/db/` for the next Flyway migration and grants for read-only access to the recipe tables.
- `backend/src/{test,integrationTest,acceptanceTest}/` for business rules, PostgreSQL and HTTP integration, and observable user scenarios.
- `mobile/composeApp/src/commonMain/kotlin/com/givemeameal/recipes/` and adjacent shared navigation and networking code for the catalogue and detail screens. Extend `commonTest` for view state and response handling.

## Delivery sequence

1. Add published recipe storage, approved seed content, security and read grants, list and detail endpoints, and mobile catalogue navigation. Verify empty, unpublished, error, and retry cases.
2. Add the owner-scoped pantry snapshot and deterministic calculator. Expose availability separately and render it alongside recipe detail. Guard against stale responses after navigation or a session change.
3. Exercise boundary and failure cases, then open a draft PR from the feature branch to trigger the existing CI matrix. Record hosted results for the PR head, native walkthroughs, and usability results before marking the PR ready for the user's review. Entry into release requires five approved recipes with recorded source and publication permission.

No constitution exceptions were identified.

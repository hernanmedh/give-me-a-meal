<!--
Sync Impact Report
- Version change: unversioned draft to 1.0.0 (first formal constitution)
- Principles formalized: catalogue and recommendations, inventory integrity, commercial independence,
  privacy and security, incremental engineering
- Sections added: Core Principles, Technology and Architecture, Testing and Completion Gates, Governance
- Sections replaced: informal product, engineering, and testing notes
- Deferred: confirm the original ratification date
-->

# GiveMeAMeal Constitution

## Core Principles

### I. Catalogue and Recommendation Integrity

Every recommended recipe MUST come from the curated, structured catalogue. The backend MUST
deterministically calculate ingredient availability and select eligible candidates. AI MAY interpret
preferences, reorder eligible candidates, and explain recommendations using catalogue and backend
facts. The backend MUST validate returned recipe IDs against the eligible set. AI MUST NOT invent
recipes or alter eligibility or availability results.

### II. Inventory Integrity and Traceability

AI-originated inventory changes MUST use structured proposals that the backend validates before
applying. Photo recognition MUST present detected ingredients separately from confirmed quantities.
Barcode recognition MAY identify a product, and the user MUST confirm the quantity they own.
Ambiguous ingredient or quantity information in natural-language input MUST trigger clarification
before the affected change is applied. Every applied pantry change MUST record an inventory event
in the same transaction with its source, actor, timestamp, and quantity change.

### III. Commercial Independence

Retailer and affiliate integrations MUST be replaceable through defined interfaces. Retailer and
affiliate data MUST NOT affect recipe eligibility or ranking, including through AI ranking inputs.

### IV. Privacy and Security by Design

Feature plans that handle user data MUST identify access controls, data sent to external providers,
and retention requirements. Implementations MUST enforce pantry access authorization, minimize
personal data shared with providers, and exclude raw photos and prompts from inventory events.

### V. Incremental, Maintainable Delivery

Deliver working end-to-end slices. Favor the simplest design that meets current requirements.
Record an architectural decision when a change materially affects future development. Use explicit
module boundaries and dependency injection so domain logic can be tested independently.

## Technology and Architecture

GiveMeAMeal is a mobile-first pantry and kitchen assistant. Use Kotlin Multiplatform with Compose
Multiplatform for mobile, Java with Spring Boot and Spring AI for the backend, PostgreSQL for
persistence, and the OpenAI API as the initial AI provider. The MVP MUST use a modular monolith and
justify any added infrastructure against a concrete requirement. Keep provider-specific code at
the integration boundary and domain rules independent of provider APIs. Introduce shared abstractions
when a concrete need warrants them.

## Testing and Completion Gates

- **Unit tests.** Cover backend business logic with fast, deterministic tests independent of external
  services. Include meaningful edge cases, errors, and boundaries. CI MUST enforce at least 85%
  aggregate line coverage across backend domain and application logic. Review branch coverage to
  identify missing behavioral cases. Tests written solely to raise coverage are prohibited.
- **Integration tests.** Verify persistence, transactions, REST APIs, and application-module
  interactions. Use PostgreSQL through Testcontainers for database integration tests and mock
  external AI and third-party APIs at their integration boundaries.
- **Acceptance tests.** Express important business scenarios in Gherkin Given/When/Then and link them
  to feature specification requirements. Scenarios MUST describe observable behavior. Prefer
  Cucumber JVM for executable backend scenarios and avoid duplicating unit-level cases.
- **Completion.** Each feature MUST add or update tests at the layers affected. Review MUST record
  why any layer is inapplicable. CI MUST run unit, integration, and executable acceptance tests
  automatically. All tests and the coverage gate MUST pass before a feature is complete. Tests
  MUST NOT be weakened or deleted solely to pass CI.

## Governance

This constitution governs feature specifications, plans, and implementation reviews. Review each
specification, plan, and pull request against the applicable principles and quality gates.
Amendments require project maintainer approval and a record of the rationale, affected workflows,
and any migration needed. Use MAJOR for incompatible rule changes or removals, MINOR for new
principles or substantial additions, and PATCH for wording changes that preserve meaning.

**Version**: 1.0.0 | **Ratified**: TODO(RATIFICATION_DATE) | **Last Amended**: 2026-11-22

# Implementation Plan — Pantry Management MVP

**Workspace branch** — `master` (unborn)  
**Date** — 2026-11-22  
**Input** — [Feature specification](spec.md) and [Constitution 1.0.0](../../.specify/memory/constitution.md)

## Summary

Deliver manual inventory first, including exact balances, corrections, merges and history. Add natural-language review and explicit batch confirmation over the same domain commands. Run one Spring Boot deployment backed by PostgreSQL and deliver an Android/iOS client with shared Compose screens and networking.

## Technical context

Java 21 baseline, Spring Boot, Spring Security, Spring JDBC (see ADR-006), Flyway, PostgreSQL, Spring AI with OpenAI, and Kotlin Multiplatform with Compose Multiplatform. Pin compatible framework and plugin releases in foundation work. Use PostgreSQL 15 or newer for null-safe uniqueness. Use one private pantry per authenticated subject. There is no numeric performance SLA in the specification. Keep reads paginated and keep provider calls outside write transactions. The first release is online-first.

## Module responsibilities and dependency direction

| Backend module | Responsibilities |
| --- | --- |
| Identity | Adapt the authenticated principal to an internal stable account ID and provision one pantry per account. Expose a small authenticated actor interface. |
| Ingredients | Shared catalog and alias lookup, deterministic resolution and owner-only ingredient creation. Expose ingredient IDs and resolution results. |
| Pantry | Exact quantities, match keys, stock state transitions, corrections, merge rules, event construction and history queries. Own stock and event persistence. |
| Proposals | Review state, revisions, candidate validation, explicit confirmation and cancellation. Invoke Pantry's application commands inside the confirmation transaction. |
| Interpretation | Implement the Proposals interpretation port with Spring AI, bounded structured output and error handling. |
| Bootstrap | Spring wiring, REST configuration, security, migrations and observability. |

Within each business module, inbound REST adapters call application use cases. Use cases coordinate domain objects and outbound ports. JDBC and provider adapters implement those ports. Keep Spring, JPA and model SDK types outside domain logic. Pantry depends on the Ingredients application interface. Proposals depends on Pantry and Ingredients application interfaces. Interpretation depends on the Proposals port. Enforce allowed package dependencies in CI.

## Proposed source layout

`backend/src/main/java` contains module packages with domain, application and adapter packages where applicable. Flyway migrations live in `backend/src/main/resources/db/migration`. Backend unit, integration and acceptance suites use distinct Gradle tasks, with Gherkin features under `backend/src/acceptanceTest/resources/features`. `mobile/composeApp/src/commonMain` holds pantry screens, shared view models and API DTOs, with platform entry points and secure credential storage adapters. `.github/workflows/ci.yml` runs the build and test gates. These are proposed paths for a repository that currently contains planning material.

## Delivery slices and foundation dependencies

1. **Foundation** — Add Gradle wrappers and build conventions, compatible dependency pins, API token issuer/audience configuration and stable actor mapping, pantry provisioning, Flyway setup, deterministic shared ingredient fixtures, Testcontainers and GitHub Actions. Set up Android and iOS application shells, platform credential storage and a development API URL. Decide deployment configuration, OpenAI project settings and environment secret injection before enabling real interpretation.
2. **Manual add and view** — Deliver ingredient resolution and private creation, exact stock addition, location grouping, expiry and empty states from PostgreSQL through REST to mobile.
3. **Adjust and trace** — Deliver set, consumption, disposal, direct correction, merge and history. Verify ownership and concurrent operations with PostgreSQL before expanding write workflows.
4. **Review and confirm** — Deliver the provider adapter, editable proposal review, cancellation and all-or-nothing confirmation, including retry and stale-state handling.

## Mobile integration

Use a shared API client and repository with decimal strings end to end. Parse ISO dates as calendar dates and render the server's expiry flag. Show separate groups for the three named locations and unspecified stock. Use a resolution sheet for ambiguous names and an explicit creation action for unknown names. Deduction UI carries the selected stock ID. Correction UI distinguishes clearing optional fields from leaving them unchanged and requests a replacement amount on unit changes. After a merge, navigate to the returned surviving entry and its history.

Use server responses as the source of truth. Keep draft form input and selected proposal revision in view-model state. Disable duplicate submissions in flight and reuse the same command ID on transport retry. Refresh on stale conflicts, preserving editable input. Display per-item proposal issues and enable confirmation only for a reviewed, resolved revision. Keep device credentials in platform-protected storage.

## Natural-language workflow

Authenticate and resolve the owner before calling the provider. Send the user's instruction and generic extraction schema, with no pantry snapshot, account IDs, history or private catalogue export. The adapter produces candidate operations and missing-field signals, treating the instruction and output as untrusted. The application resolves names against the owner's accessible catalog, checks quantities and units and presents same-pantry candidate entries. It never accepts model-supplied IDs. A bare number with a clear count noun, such as “2 avocados,” supplies `count`. Ambiguous quantities or targets remain unresolved. Store structured review fields and issues, excluding the raw instruction and provider response. See [REST contract](contracts/rest.md) for edit, conflict and retry behavior.

## Constitution gates

| Principle | Before research | After design |
| --- | --- | --- |
| I. Catalogue integrity | Pass for pantry scope | Canonical resolution is deterministic. Recipe eligibility and recommendations are outside the slice. |
| II. Inventory integrity | Pass | Explicit confirmation, transactional events and merge lineage cover changes. Photo and barcode workflows are outside the slice. |
| III. Commercial independence | Pass | This slice has no retailer or affiliate inputs. |
| IV. Privacy and security | Pass | Owner-derived access, minimal provider payload and retention rules in the supporting design. |
| V. Maintainability | Pass | End-to-end slices, explicit ports and one deployable. ADRs record material tradeoffs. |
| Testing and completion | Planned | CI and scenario mapping defined in [quickstart](quickstart.md). Implementation must demonstrate the gates. |

## Design artifacts

- [Research and proposed ADRs](research.md)
- [Data model and transaction design](data-model.md)
- [REST contract](contracts/rest.md)
- [Validation and requirements traceability](quickstart.md)

## Pre-task design review

Preserve the modular monolith and per-pantry transaction lock. Set and correction commands guard against stale absolute writes using revisions. Deductions compare the reviewed match key and apply deltas to the current balance. Retired stock is read through the surviving lineage and requires a new user choice for a mutation. Owner-scoped command receipts support response-loss recovery, with draft retention exceptions detailed in the REST contract.

Verify the design against PostgreSQL Testcontainers using the actual Flyway migrations and controlled overlapping transactions. Exercise unit, integration and executable Gherkin suites in CI. Enforce the constitution's 85% aggregate backend domain/application line coverage and review branch coverage. The [validation guide](quickstart.md) assigns each case to the smallest layer that can demonstrate it.

FR-006 specifies the approved quantity ceiling and exact precision. FR-005 specifies the approved 30-day proposal expiry and retention policy. See the [confirmed decisions](research.md#confirmed-product-decisions).


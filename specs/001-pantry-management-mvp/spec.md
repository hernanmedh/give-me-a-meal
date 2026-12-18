# Feature Specification: Pantry Management MVP

**Feature Branch** — Current workspace. No feature branch was created.

**Created** — 2026-11-22

**Status** — Implemented with external verification pending (T041 and T042). Automated backend and Android checks pass; see quickstart.md.

**Input** — GiveMeAMeal users need an accurate view of the ingredients they have in their pantry, refrigerator, and freezer.

## Clarifications

### Session 2026-11-23

- Q: What maximum quantity should the MVP allow per stock entry? A: Cap each entry at 999,999,999,999.999 in its recorded unit. Reject any input or resulting balance above that limit.
- Q: When should an unconfirmed inventory proposal expire? A: Expire pending proposals 30 days after creation or the last successful edit. Remove expired draft contents and remove cancelled proposal contents 30 days after cancellation. Keep only the minimal retry record until pantry deletion.

### Session 2026-11-22

- Q: What should happen when a user enters an ingredient name that matches no known ingredient? A: Let the user explicitly create a canonical ingredient for their own pantry.
- Q: When should two additions of the same ingredient combine into one stock entry? A: Combine only when the unit, location, and expiry date all match. Two blank values for the same optional field count as a match.
- Q: Which units and conversions should the MVP support when users add or deduct stock? A: Support count, g, kg, mL, and L. Require quantity changes to use the entry's unit without conversion.
- Q: Where should users see stock after its recorded expiry date passes? A: Keep positive stock visible at its location and flag it as expired.
- Q: How should users correct and confirm several inventory changes proposed from one instruction? A: Let users edit proposed changes during review and confirm the whole batch only when every change is resolved and valid.
- Q: How should users fix an inventory entry saved with the wrong ingredient or unit? A: Allow direct corrections. Require an explicit replacement quantity for a unit correction and preserve before and after values in history.
- Q: What should happen when a correction makes two stock entries share the same ingredient, unit, location, and expiry date? A: Combine the quantities on save and preserve both entries' history.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Add and view ingredients (Priority P1)

As a home cook, I want to record what I have and see where it is so I can find it when I need it.

**Why this priority** — Manual entry and a current stock view make the pantry usable on their own.

**Independent Test** — Start with an empty pantry, add ingredients with and without optional details, and check the stock view.

**Acceptance Scenarios**

1. **Given** an empty pantry, **when** I add 500 g of chicken to the freezer with an expiry date, **then** the stock view shows the ingredient, quantity, unit, freezer location, and expiry date. (FR-001, FR-003)
2. **Given** a valid ingredient and quantity, **when** I omit the location and expiry date, **then** the entry appears in the full stock view with both fields unspecified. (FR-001, FR-003)
3. **Given** ingredients in the pantry, refrigerator, freezer, and with no location, **when** I view stock by location, **then** I can distinguish each location and find entries with an unspecified location. (FR-003)
4. **Given** two recognized names for the same ingredient, **when** I use each name, **then** both resolve to the same canonical ingredient identity. (FR-002)
5. **Given** an ambiguous ingredient name, missing quantity, or missing unit, **when** I submit an entry, **then** I am told what needs clarification and stock and history stay as they were. (FR-002, FR-006, FR-007)
6. **Given** a name with no shared or pantry-specific match, **when** I explicitly create the ingredient for my pantry and submit valid stock details, **then** the ingredient is available for reuse in my pantry and is absent from another pantry. (FR-002, FR-008)
7. **Given** 500 g of chicken in the freezer, **when** I add 250 g with the same location and expiry date, **then** the entry shows 750 g. Additions with a different location, expiry date, or unit appear separately. Two unspecified values count as a match. (FR-001, FR-003)
8. **Given** positive stock in the refrigerator, **when** its expiry date has passed, **then** it stays visible in the refrigerator with an expired indicator and the same quantity. No inventory event is created. (FR-003, FR-007)

### User Story 2 - Update stock, correct mistakes, and review history (Priority P1)

As a home cook, I want to record what I used or threw away, correct mistaken entries, and see how stock changed.

**Why this priority** — Stock needs to stay accurate after the initial entry, and history helps the user understand discrepancies.

**Independent Test** — Start with stock on hand, record consumption and disposal, set a new quantity, correct an entry, and compare the resulting stock with history.

**Acceptance Scenarios**

1. **Given** 500 g of chicken, **when** I record consuming 100 g and then discarding 50 g, **then** 350 g remains and history distinguishes the two changes. (FR-004, FR-007)
2. **Given** an entry with the wrong quantity, location, or expiry date, **when** I save valid corrections, **then** the stock view reflects the corrected values and history shows the correction and preserves the earlier changes. (FR-004, FR-007)
3. **Given** 350 g of chicken, **when** I set the quantity to 200 g, **then** the stock view shows 200 g and history records the update and its quantity change. (FR-004, FR-007)
4. **Given** 200 g on hand, **when** I try to remove 201 g, **then** I see why the change cannot be applied and no inventory event is recorded. When I remove exactly 200 g, the entry leaves the available stock view and its history stays visible. (FR-003, FR-006, FR-007)
5. **Given** another user's pantry, **when** I attempt to view its stock or history or change an entry without authorization, **then** access is denied and no change is applied. (FR-008)
6. **Given** an entry recorded as 1 kg, **when** I try to deduct 500 g from it, **then** I am asked to use kg and stock and history remain unchanged. When I deduct 0.5 kg, the remaining stock is 0.5 kg. (FR-004, FR-006, FR-007)
7. **Given** an entry recorded as 1 kg of chicken that should be 500 g of turkey, **when** I select turkey and explicitly enter 500 g in a correction, **then** the corrected stock appears and history shows both sets of values and preserves the original event. If I omit the replacement quantity, stock and history remain unchanged. (FR-002, FR-004, FR-006, FR-007)
8. **Given** 500 g of turkey in the freezer and 200 g of chicken with the same location and expiry date, **when** I correct the chicken entry to turkey, **then** I see one 700 g turkey entry, can identify the correction in history, and can still see both original additions. (FR-004, FR-007)

### User Story 3 - Review and confirm changes from natural language (Priority P2)

As a home cook, I want to describe what changed in my own words and review the proposed changes before updating my pantry.

**Why this priority** — Natural-language entry reduces manual effort while preserving the same controls over stock accuracy.

**Independent Test** — Submit an instruction with two ingredients, inspect the proposal, confirm it, and compare stock and history before and after confirmation.

**Acceptance Scenarios**

1. **Given** the instruction “I bought 2 avocados and 500g of chicken,” **when** the system interprets it, **then** I see proposed additions of two avocados in a count unit and 500 g of chicken, with stock and history still unchanged. (FR-002, FR-005)
2. **Given** the reviewed proposal, **when** I confirm it and both additions are valid, **then** stock reflects both additions and each change is visible in history with its natural-language source. If I cancel the proposal before confirmation, stock and history stay as they were. (FR-005, FR-007)
3. **Given** “I bought chicken” or “I bought some peppers,” **when** I enter the instruction, **then** the system asks for the missing quantity or unit and any unresolved ingredient identity before the proposal can be confirmed. (FR-002, FR-005, FR-006)
4. **Given** a proposal with a valid addition and a deduction that would leave negative stock at confirmation, **when** I confirm it, **then** the system explains why confirmation failed and applies none of the proposed changes or their inventory events. (FR-005, FR-006, FR-007)
5. **Given** a proposal containing two changes and one incorrect value, **when** I edit that value during review, **then** I see the updated proposal with stock and history still unchanged. Once both changes are valid and I confirm, both apply together. (FR-005, FR-007)

### Domain Acceptance Scenarios

These scenarios exercise observable behavior. For concurrent submissions, verify the final stock, request outcomes, and history after both requests finish, regardless of completion order.

```gherkin
Feature: Pantry stock integrity

  @FR-004 @FR-005 @FR-007
  Scenario Outline: A deduction requires a specific stock entry
    Given I own a pantry with 500 g of chicken in the freezer and 300 g in the refrigerator
    When I request to <action> 100 g of chicken through <channel> without selecting an entry
    Then I am asked which entry to use
    And both quantities and their histories remain unchanged
    When I select the refrigerator entry and confirm the change
    Then the refrigerator entry contains 200 g and the freezer entry contains 500 g
    And only the refrigerator entry has a new <event> event

    Examples:
      | action | channel         | event       |
      | use    | manual entry    | consumption |
      | throw away | manual entry | disposal    |
      | use    | natural language | consumption |
      | throw away | natural language | disposal |

  @FR-006 @FR-007 @FR-009
  Scenario: Two concurrent deductions cannot overdraw one entry
    Given my pantry has one chicken entry containing 500 g
    When I concurrently submit a consumption of 300 g and a disposal of 300 g against that entry
    Then exactly one request succeeds and the other is rejected for insufficient stock
    And the entry contains 200 g
    And history shows exactly one new deduction event for the successful request

  @FR-006 @FR-007 @FR-009
  Scenario: Concurrent additions preserve both changes
    Given my pantry has one chicken entry containing 500 g
    When I concurrently submit additions of 100 g and 200 g that both match the entry
    Then both requests succeed
    And the entry contains 800 g
    And history shows two new addition events, one for 100 g and one for 200 g

  @FR-005 @FR-007 @FR-009
  Scenario: Concurrent proposal confirmations cannot partially apply a batch
    Given my pantry contains one chicken entry with 500 g and contains neither avocados nor apples
    And I have reviewed a proposal to consume 300 g from that entry and add 2 avocados
    And I have reviewed a separate proposal to discard 300 g from that entry and add 3 apples
    When I submit both confirmations concurrently
    Then exactly one proposal succeeds and the other is rejected for insufficient stock
    And the chicken entry contains 200 g
    And only the successful proposal's fruit and its specified quantity appear in stock
    And history shows both changes from the successful proposal and no changes from the rejected proposal

  @FR-004 @FR-007
  Scenario: The merged entry exposes the complete history of both original entries
    Given a freezer turkey entry T was added with 600 g and reduced by 100 g through consumption
    And a freezer chicken entry C with the same expiry date was added with 250 g and reduced by 50 g through disposal
    When I correct entry C to turkey
    Then there is one 700 g turkey stock entry
    When I open history from that stock entry
    Then I see both additions, the consumption, the disposal, and the correction and merge
    And each original event retains its original entry identity and recorded values
    And the merge history identifies entries T and C and the resulting stock entry

  @FR-006 @FR-007
  Scenario Outline: Decimal quantities stay exact in every supported unit
    Given my pantry has one entry containing 0.100 <unit>
    When I add 0.200 <unit> to the matching entry
    Then the entry contains exactly 0.300 <unit>
    When I try to consume 0.0001 <unit> from that entry
    Then the request is rejected for exceeding the supported precision
    And the entry still contains 0.300 <unit> with no new deduction event

    Examples:
      | unit  |
      | count |
      | g     |
      | kg    |
      | mL    |
      | L     |

  @FR-008
  Scenario Outline: Only the pantry owner can access private pantry data
    Given Alice and Bob each own a private pantry with stock, a proposal, and inventory history
    When <actor> attempts to <action> Alice's pantry
    Then access is denied
    And no private data is returned and neither pantry changes

    Examples:
      | actor             | action                     |
      | Bob               | read stock from            |
      | Bob               | change stock in            |
      | Bob               | review a proposal for      |
      | Bob               | confirm a proposal for     |
      | Bob               | view entry history from    |
      | an anonymous user | read stock from            |
```

### Edge Cases

- At exactly 30 days after the last successful draft edit, confirmation is rejected without any stock or history change. Retrying creation with the original command key must not create another draft.
- A balance of 999,999,999,999.999 is valid. Adding 0.001 to that balance must leave the entry and its history unchanged.

- An empty pantry shows that no ingredients are currently available. A depleted ingredient stays traceable through history.
- The expiry indicator appears after the recorded date passes. Reaching or passing the date never changes quantity or creates an inventory event.
- If the unit cannot be determined from the entry, ask for clarification. A count expressed by “2 avocados” supplies a quantity and unit without further clarification.
- If stock changes while a proposal is under review, validate the proposed change against stock at confirmation.
- If an instruction cannot be interpreted, tell the user what is missing or unclear and leave stock and history as they were.

## Requirements *(mandatory)*

### Functional Requirements

| ID | Requirement |
| --- | --- |
| FR-001 | Users MUST be able to manually add an ingredient by name with a positive quantity and an explicit unit. Storage location and expiry date MUST be optional. An addition MUST increase an existing entry only when canonical ingredient, unit, location, and expiry date all match. Two unspecified values for the same optional field count as a match. Otherwise, the addition MUST create a separate entry. |
| FR-002 | Each entry MUST refer to a canonical ingredient identity. Recognized naming variations MUST resolve to the same identity. The system MUST ask for clarification when multiple identities plausibly match and MUST NOT silently choose one. When no known identity matches, the user MAY explicitly create a canonical ingredient scoped to their pantry. The system MUST check both shared and pantry-specific identities before offering creation. |
| FR-003 | Users MUST be able to view current stock with ingredient name, quantity, unit, location, and expiry date where entered. Users MUST be able to distinguish pantry, refrigerator, freezer, and unspecified location through grouping or filtering. Entries at zero MUST be excluded from available stock. Positive stock past its expiry date MUST remain visible at its recorded location and show an expired indicator. |
| FR-004 | Users MUST be able to set a quantity, record a positive amount consumed or discarded, and directly correct an incorrect ingredient, quantity, unit, location, or expiry date. Ingredient corrections MUST resolve to a canonical identity. Unit corrections MUST require the user to explicitly enter the correct quantity in the new supported unit. If a correction makes an entry match an existing entry's canonical ingredient, unit, location, and expiry date, the entries MUST combine on save by adding the corrected quantity to the matching entry's quantity. The same matching rules as for additions apply. When more than one stock entry exists for an ingredient, each consumption or disposal MUST target an entry explicitly selected by the user. If the target is unspecified, the system MUST ask the user to choose before applying a change and MUST NOT infer a target from location, expiry date, or another attribute. The correction and any merge MUST take effect together, and both entries' prior history MUST remain visible. |
| FR-005 | Natural-language entry MUST present structured proposals for review, showing the ingredient, change, quantity, and unit, plus any supplied location or expiry date. Users MUST be able to edit proposed changes during review or cancel the entire proposal before confirmation. Pending proposals expire 30 days after creation or the last successful review edit. At expiry, the owner is told the draft has expired and cannot edit, confirm, or cancel it. Remove expired draft contents and remove cancelled draft contents 30 days after cancellation. Keep only the minimal record needed to prevent duplicate requests until pantry deletion. For consumption or disposal with multiple entries for an ingredient, review MUST show the selected entry or ask the user to select one before confirmation. Explicit confirmation MUST apply the same validation as manual entry against current stock. The entire proposal MUST apply together only when every change is resolved and valid. If any change fails, no stock or history change from that proposal may be applied. |
| FR-006 | The system MUST reject invalid quantities, changes that would result in negative stock, and changes that cannot be applied using a valid unit. Supported units are count, g, kg, mL, and L. All five accept positive decimals in increments of 0.001, including fractional counts. The maximum input quantity and resulting stock balance in any supported unit is 999,999,999,999.999, inclusive. Reject any operation above that limit, including an addition, correction, merge, or proposal confirmation that would exceed it. Zero is valid as a resulting balance or an explicitly set balance. Values that are not exact multiples of 0.001 MUST be rejected without rounding. Input, arithmetic, stored quantities, and history MUST preserve the exact decimal value. Ordinary quantity changes MUST use the entry's unit without conversion. A unit correction uses the explicitly entered replacement quantity. Missing or ambiguous quantities or units MUST trigger clarification before the affected change is applied. |
| FR-007 | Each applied pantry change and its inventory event MUST take effect together. Users MUST be able to see the affected ingredient, change type, actor, timestamp, source, and quantity change with its unit. Correction events MUST show the before and after values of the fields changed. For a unit correction, history MUST show both quantities and their respective units. Pending proposals, cancelled proposals, and rejected changes MUST NOT appear as applied events. History MUST exclude raw instructions. Merging MUST preserve the original identities and complete, unmodified historical events of both entries, including any entries previously merged into either one. The merge record MUST identify the participating entries and the resulting stock entry. From that stock entry, users MUST be able to open history and see all contributing events, their original entry identities, and the merge record. |
| FR-008 | The MVP MUST provide one private pantry per authenticated user. Only its authenticated owner may view or change its stock, review or confirm its proposals, or view its history, including merged entry history. Unauthorized and unauthenticated requests MUST be denied without revealing private pantry data or applying changes. |
| FR-009 | Stock validation, modification, and corresponding events MUST take effect atomically against current stock. Concurrent requests MUST produce an outcome equivalent to applying successful requests one at a time, with no negative stock or lost updates. A proposal confirmation MUST apply all of its stock changes and events together or apply none, including when it competes with another stock change. |

### Key Entities

- **Canonical ingredient** — The shared identity for an ingredient and its recognized naming variations.
- **Inventory entry** — A pantry's recorded stock for a canonical ingredient, expressed as a quantity and unit with optional location and expiry date. Its identity remains traceable after a merge.
- **Proposed change** — A structured interpretation of an instruction for the user to review before confirmation.
- **Inventory event** — The record of an applied change, including who made it, when, its source, and what changed.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001** — A user can enter and retrieve stock in all three named locations and register an entry with neither optional field. Reported balances match the exact expected quantities and retain the recorded units.
- **SC-002** — Every applied change in the acceptance scenarios has a corresponding history event. Zero events or stock changes result from pending, cancelled, or rejected actions.
- **SC-003** — The sample two-ingredient instruction produces two reviewable additions with the stated amounts. Both become visible in stock only after confirmation.
- **SC-004** — Every tested ambiguous ingredient, missing quantity or unit, and insufficient-stock case leaves the affected stock unchanged until the issue is resolved.

- **SC-005** - All domain acceptance scenarios pass, including zero lost additions, zero partial proposal batches, and complete history from the resulting stock entry after a merge.

## Testing and Completion Gates

- Unit tests MUST cover domain behavior and boundaries, including exact decimal arithmetic, unit validation, explicit entry selection, and merge rules. Follow the constitution's 85% aggregate backend domain and application line coverage minimum and review branch coverage.
- Integration tests MUST verify access control, persisted stock and event consistency, and concurrent changes against the real test database as required by the constitution. Use controlled overlapping submissions and assert on results after both finish.
- Run unit, integration, and executable Gherkin acceptance tests in CI. Trace acceptance scenarios to the relevant requirements. All required tests and the coverage gate MUST pass before the feature is complete.

## Assumptions

- Each authenticated user has one private pantry. Account registration, login UX, and pantry sharing are out of scope.
- Photo recognition, barcode scanning, recipe recommendations, shopping lists, retailer integrations, and notifications are out of scope.


@integrity
Feature: Pantry changes remain exact, private and atomic

  @FR-006 @FR-007
  Scenario Outline: Every supported unit preserves exact decimals
    Given a pantry integrity test session
    When I add 0.100 and 0.200 in "<unit>"
    Then the balance is exactly 0.300 and overprecision cannot change it
    Examples:
      | unit  |
      | count |
      | g     |
      | kg    |
      | mL    |
      | L     |

  @FR-001 @FR-007 @FR-009
  Scenario: Concurrent additions to a previously absent key preserve both changes
    Given a pantry integrity test session
    When I submit overlapping additions of 100 g and 200 g
    Then the balance is 300 g with two addition events

  @FR-004 @FR-006 @FR-007 @FR-009
  Scenario: Concurrent deductions cannot overdraw an entry
    Given a pantry integrity test session
    When I submit overlapping deductions of 300 g against 500 g
    Then exactly one deduction succeeds and 200 g remains

  @FR-005 @FR-007 @FR-009
  Scenario: Competing proposal batches never partially apply
    Given a pantry integrity test session
    When I confirm overlapping batches that each deduct 300 g from 500 g and add different fruit
    Then only the successful batch changes stock and history

  @FR-002 @FR-004 @FR-005
  Scenario: Multiple batches require explicit entry selection
    Given a pantry integrity test session
    When I propose consuming chicken that exists in the freezer and refrigerator
    Then confirmation requires a selected stock entry
    When I select the refrigerator entry and save the review
    Then confirmation deducts only from the refrigerator

  @FR-005 @FR-007
  Scenario: Missing fields can be edited before confirmation
    Given a pantry integrity test session
    When I describe chicken without a quantity or unit
    Then inventory and history stay empty during review
    When I supply 0.500 kg and save the review
    Then confirming applies exactly the edited amount

  @FR-008
  Scenario: Anonymous and foreign users cannot read private stock
    Given a pantry integrity test session
    When I add private stock and another user requests it
    Then the other user receives not found and an anonymous user is denied

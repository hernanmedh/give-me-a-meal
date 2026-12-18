

@FR-004 @FR-007 @FR-008
Feature: History after successive pantry merges

  Background:
    Given Alice owns freezer entries A for chicken with 200 g, B for turkey with 500 g, and C for duck with 300 g
    And all three entries have the same expiry date
    And Alice has recorded the IDs and snapshots of the three original addition events
    When Alice corrects A to turkey
    And Alice corrects B to duck

  Scenario Outline: An owner can read the complete lineage from any original entry
    Then Alice sees only C with 1000.000 g of duck in available stock
    When Alice opens history for "<entry>" with a page size of 2 and follows every cursor
    Then the history resolves to C on every page
    And the events appear once each in this order:
      | action  | original entry |
      | MERGE   | B              |
      | CORRECT | B              |
      | MERGE   | A              |
      | CORRECT | A              |
      | ADD     | C              |
      | ADD     | B              |
      | ADD     | A              |
    And the earlier merge still records A as source and B as target and result
    And the later merge records B as source and C as target and result
    And the three addition events retain their original event IDs, entry IDs, and snapshots

    Examples:
      | entry |
      | A     |
      | B     |
      | C     |

  Scenario: A retired entry cannot be silently used for a deduction
    When Alice submits a deduction against A
    Then the response is ENTRY_MERGED with C as the resolved stock ID
    And C still has 1000.000 g
    And no deduction event is recorded

  Scenario: A retired entry does not reveal another owner's history
    When Bob opens history for A
    Then the response is identical to opening history for an unknown entry
    And no stock or event details are returned

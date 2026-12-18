@proposal-review @FR-005 @FR-007 @FR-009
Feature: Review before applying natural-language inventory changes

  Scenario: Confirming a reviewed batch applies its two changes
    Given an empty authenticated pantry for proposal review
    When I describe buying two avocados and 500 g of chicken
    Then the draft contains two resolved items and stock and history are empty
    When I confirm the draft twice
    Then the two additions appear once in stock and history

  Scenario: Cancelling a draft leaves inventory unchanged
    Given an empty authenticated pantry for proposal review
    When I describe buying two avocados and 500 g of chicken
    And I cancel the draft
    Then stock and history are empty

  Scenario: A rejected later deduction rolls back the whole batch
    Given an empty authenticated pantry for proposal review
    When I add 1 g of chicken and propose buying two avocados and discarding 2 g of chicken
    And I try to confirm the invalid draft
    Then only the original chicken and its manual addition remain

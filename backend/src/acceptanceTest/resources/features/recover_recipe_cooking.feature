Feature: Recover a cooking action
  Scenario: Retry a confirmed cooking action after a lost response
    Given a cooking recipe requiring 500 grams of chicken and 300 grams in the pantry
    When the cook taps Made it
    And the cook confirms the cooking preview
    And the cook retries the same confirmation
    Then the recipe is recorded with 300 grams deducted

  Scenario: Stock changes while the cook is reviewing a preview
    Given a cooking recipe requiring 500 grams of chicken and 300 grams in the pantry
    When the cook taps Made it
    And another session adds 50 grams of chicken
    And the cook confirms the cooking preview
    Then a fresh preview offers to deduct 350 grams and no cooking event is written

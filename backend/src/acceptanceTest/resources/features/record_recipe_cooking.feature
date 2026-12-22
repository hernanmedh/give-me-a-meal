Feature: Record recipe cooking
  Scenario: Confirm a known shortage
    Given a cooking recipe requiring 500 grams of chicken and 300 grams in the pantry
    When the cook taps Made it
    Then the recipe shows a shortage and leaves the pantry intact
    When the cook confirms the cooking preview
    Then the recipe is recorded with 300 grams deducted

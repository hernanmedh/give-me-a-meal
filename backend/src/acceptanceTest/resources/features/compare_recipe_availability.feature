Feature: Compare a recipe with my pantry
  Scenario: Partial coverage reflects only the signed-in cook's stock
    Given a published recipe requiring 500 grams of chicken
    And the cook has 300 grams of chicken while a second cook has none
    When each cook compares the recipe with their pantry
    Then the first cook needs 200 grams and the second cook needs 500 grams
    And comparison leaves the inventory history intact

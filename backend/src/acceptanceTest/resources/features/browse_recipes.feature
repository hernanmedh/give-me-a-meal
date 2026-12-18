Feature: Browse curated recipes
  Scenario: A signed-in cook opens a published recipe without stocking the pantry
    Given a published recipe for two servings
    When the cook browses and opens the recipe
    Then the recipe lists the curated ingredients and instructions

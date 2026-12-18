@FR-008 @pantry-provisioning
Feature: A private pantry for each authenticated owner

  Scenario: Returning to the app opens the same private pantry
    When Alice provisions her pantry twice
    And Bob provisions his pantry
    Then Alice receives the same pantry both times
    And Bob receives a different pantry

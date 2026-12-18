@stock-add-and-view @FR-001 @FR-003 @FR-006 @FR-007
Feature: Add and view exact pantry stock

  Scenario: Matching additions accumulate exactly and expired stock stays visible
    Given an empty authenticated pantry for stock entry
    When I add 0.001 g and then 0.009 g of chicken with no location or expiry
    And I add 500 g of chicken in the freezer with an elapsed expiry
    Then the unspecified balance is 0.010 g and the freezer balance is 500.000 g and expired
    When I attempt an addition smaller than 0.001 g
    Then the stock and history from the three successful additions are unchanged

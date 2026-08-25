Feature: Data Table Enrich and Save As

  Scenario: Enrich a data table and save it under a reference name
    Given a base data table is loaded
    When the table is enriched with additional columns
    Then the enriched table is saved as a new reference

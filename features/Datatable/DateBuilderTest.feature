Feature: Date Builder Test

  Scenario: Build a date using date profiles
    Given a date profile "TODAY"
    When the date is built
    Then the resulting date should be valid

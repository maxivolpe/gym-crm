@integration @scaling
Feature: The workload service can run in more than one copy
  Two copies of the workload service can read from the same queue and write to the same database. ActiveMQ message
  groups send all the announcements of one trainer to the same copy, in order, so the hours stay exact no matter how
  many copies there are, and the platform keeps working if one of them disappears.

  Background:
    Given a trainee "Ana Lopez" is registered
    And a second instance of the workload service is running

  @positive
  Scenario: With two copies running every trainer ends with exactly their hours
    Given 6 coaches are registered
    When "Ana Lopez" books a training of 10 minutes with each coach on "2026-03-10"
    And "Ana Lopez" books a training of 10 minutes with each coach on "2026-03-11"
    And "Ana Lopez" books a training of 10 minutes with each coach on "2026-03-12"
    Then every coach has 30 minutes in the year 2026 and month 3
    And the workload service has processed everything announced

  @positive
  Scenario: Both copies show the same hours because they share the database
    Given a trainer "Lucia Garcia" is registered
    When "Ana Lopez" books 4 trainings with "Lucia Garcia" lasting 15 minutes each on "2026-03-10"
    Then both instances of the workload service report 60 minutes for "Lucia Garcia" in the year 2026 and month 3

  @positive @edge
  Scenario: A copy that is down does not stop the platform, the other one takes over
    Given a trainer "Lucia Garcia" is registered
    And the workload service is down
    When "Ana Lopez" books a training with "Lucia Garcia" lasting 45 minutes on "2026-03-10"
    Then the response status is 200
    And the second instance of the workload service reports 45 minutes for "Lucia Garcia" in the year 2026 and month 3

  @positive @edge
  Scenario: Cancellations are applied in order even with two copies
    Given 4 coaches are registered
    And "Ana Lopez" books a training of 20 minutes with each coach on "2026-03-10"
    And every coach has 20 minutes in the year 2026 and month 3
    When "Ana Lopez" deletes their profile
    Then every coach has 0 minutes in the year 2026 and month 3

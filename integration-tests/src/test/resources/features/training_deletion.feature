@integration @deletion
Feature: Deleting a trainee takes their trainings back from the trainer workload
  Deleting a trainee in gym-crm also deletes their trainings, and for every one of them gym-crm announces a
  cancellation on the queue so that the workload service subtracts those minutes from the trainer. The hours of the
  trainer have to stay exact: only what the deleted trainee had scheduled goes away.

  Background:
    Given a trainee "Ana Lopez" is registered
    And a trainee "Beto Perez" is registered
    And a trainer "Lucia Garcia" is registered

  @positive
  Scenario: Deleting a trainee subtracts all of their trainings
    Given "Ana Lopez" has booked a training with "Lucia Garcia" lasting 45 minutes on "2026-03-10"
    And "Ana Lopez" has booked a training with "Lucia Garcia" lasting 30 minutes on "2026-04-02"
    And the workload service reports 45 minutes for "Lucia Garcia" in the year 2026 and month 3
    And the workload service reports 30 minutes for "Lucia Garcia" in the year 2026 and month 4
    When "Ana Lopez" deletes their profile
    Then the response status is 200
    And the workload service reports 0 minutes for "Lucia Garcia" in the year 2026 and month 3
    And the workload service reports 0 minutes for "Lucia Garcia" in the year 2026 and month 4

  @positive
  Scenario: Only the trainings of the deleted trainee are subtracted
    Given "Ana Lopez" has booked a training with "Lucia Garcia" lasting 45 minutes on "2026-03-10"
    And "Beto Perez" has booked a training with "Lucia Garcia" lasting 20 minutes on "2026-03-11"
    And the workload service reports 65 minutes for "Lucia Garcia" in the year 2026 and month 3
    When "Ana Lopez" deletes their profile
    Then the response status is 200
    And the workload service reports 20 minutes for "Lucia Garcia" in the year 2026 and month 3

  @positive @edge
  Scenario: Deleting a trainee who never trained changes nothing
    Given "Ana Lopez" has booked a training with "Lucia Garcia" lasting 45 minutes on "2026-03-10"
    And the workload service reports 45 minutes for "Lucia Garcia" in the year 2026 and month 3
    When "Beto Perez" deletes their profile
    Then the response status is 200
    And the workload service has processed everything announced
    And the workload service reports 45 minutes for "Lucia Garcia" in the year 2026 and month 3

  @positive @edge
  Scenario: The trainer stays known, with no hours, once all of their trainings are gone
    Given "Ana Lopez" has booked a training with "Lucia Garcia" lasting 45 minutes on "2026-03-10"
    And the workload service reports 45 minutes for "Lucia Garcia" in the year 2026 and month 3
    When "Ana Lopez" deletes their profile
    And the workload service reports 0 minutes for "Lucia Garcia" in the year 2026 and month 3
    And a reader asks the workload service for the workload of "Lucia Garcia"
    Then the response status is 200
    And the workload summary belongs to the active trainer "Lucia Garcia"

  @positive @edge
  Scenario: A trainee who deletes their profile and whose trainings were many leaves the exact total
    Given "Beto Perez" has booked a training with "Lucia Garcia" lasting 20 minutes on "2026-03-11"
    And "Ana Lopez" has booked 10 trainings with "Lucia Garcia" lasting 6 minutes each on "2026-03-10"
    And the workload service reports 80 minutes for "Lucia Garcia" in the year 2026 and month 3
    When "Ana Lopez" deletes their profile
    Then the workload service reports 20 minutes for "Lucia Garcia" in the year 2026 and month 3

  # ------------------------------------------------------------------ what must not be taken back

  @negative
  Scenario: Nobody can delete the profile of someone else, and their hours stay
    Given "Beto Perez" has booked a training with "Lucia Garcia" lasting 20 minutes on "2026-03-11"
    And the workload service reports 20 minutes for "Lucia Garcia" in the year 2026 and month 3
    When "Ana Lopez" deletes the profile of "Beto Perez"
    Then the response is a problem with status 403
    And the workload service has processed everything announced
    And the workload service reports 20 minutes for "Lucia Garcia" in the year 2026 and month 3

  @negative @edge
  Scenario: Deleting the same profile twice does not subtract the hours twice
    Given "Ana Lopez" has booked a training with "Lucia Garcia" lasting 45 minutes on "2026-03-10"
    And "Beto Perez" has booked a training with "Lucia Garcia" lasting 20 minutes on "2026-03-11"
    And the workload service reports 65 minutes for "Lucia Garcia" in the year 2026 and month 3
    When "Ana Lopez" deletes their profile
    And the workload service reports 20 minutes for "Lucia Garcia" in the year 2026 and month 3
    And "Ana Lopez" deletes their profile
    Then the response is a problem with status 404
    And the workload service has processed everything announced
    And the workload service reports 20 minutes for "Lucia Garcia" in the year 2026 and month 3

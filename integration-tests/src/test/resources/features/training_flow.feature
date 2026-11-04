@integration @flow
Feature: A training scheduled in gym-crm reaches the trainer workload service
  gym-crm and trainer-workload-service are two separate applications that only talk through a message queue. When a
  training is scheduled in gym-crm, its minutes are announced on the queue and the workload service adds them to the
  hours of the trainer. Everything here goes through the public doors of the running applications: the REST API of
  gym-crm to schedule, the REST API of the workload service to read the result.

  Background:
    Given a trainee "Ana Lopez" is registered
    And a trainer "Lucia Garcia" is registered

  # ------------------------------------------------------------------ the basic path

  @positive @smoke
  Scenario: Scheduling a training adds its minutes to the workload of the trainer
    When "Ana Lopez" books a training with "Lucia Garcia" lasting 45 minutes on "2026-03-10"
    Then the response status is 200
    And the workload service reports 45 minutes for "Lucia Garcia" in the year 2026 and month 3

  @positive
  Scenario: The summary of the trainer carries the data that gym-crm registered
    Given "Ana Lopez" has booked a training with "Lucia Garcia" lasting 45 minutes on "2026-03-10"
    And the workload service has processed everything announced
    When a reader asks the workload service for the workload of "Lucia Garcia"
    Then the response status is 200
    And the workload summary belongs to the active trainer "Lucia Garcia"
    And the response list "$.years" has 1 item
    And the response field "$.years[0].year" is "2026"
    And the response field "$.years[0].months[0].month" is "3"
    And the response field "$.years[0].months[0].trainingSummaryDuration" is "45"

  @positive
  Scenario: The trainer can schedule the training too and it counts the same
    When "Lucia Garcia" books a training between "Ana Lopez" and "Lucia Garcia" lasting 20 minutes on "2026-03-10"
    Then the response status is 200
    And the workload service reports 20 minutes for "Lucia Garcia" in the year 2026 and month 3

  # ------------------------------------------------------------------ adding up

  @positive
  Scenario: Trainings of the same month are added up
    Given "Ana Lopez" has booked a training with "Lucia Garcia" lasting 45 minutes on "2026-03-10"
    And "Ana Lopez" has booked a training with "Lucia Garcia" lasting 30 minutes on "2026-03-24"
    Then the workload service reports 75 minutes for "Lucia Garcia" in the year 2026 and month 3

  @positive
  Scenario Outline: Trainings of different months or years are kept apart
    Given "Ana Lopez" has booked a training with "Lucia Garcia" lasting 45 minutes on "2026-03-10"
    And "Ana Lopez" has booked a training with "Lucia Garcia" lasting 30 minutes on "<date>"
    Then the workload service reports 45 minutes for "Lucia Garcia" in the year 2026 and month 3
    And the workload service reports 30 minutes for "Lucia Garcia" in the year <year> and month <month>

    Examples: the next month, the same month a year later, the month before
      | date       | year | month |
      | 2026-04-10 | 2026 | 4     |
      | 2027-03-10 | 2027 | 3     |
      | 2026-02-10 | 2026 | 2     |

  @positive @edge
  Scenario: Two trainers never share their hours
    Given a trainer "Pablo Ruiz" is registered
    And "Ana Lopez" has booked a training with "Lucia Garcia" lasting 45 minutes on "2026-03-10"
    And "Ana Lopez" has booked a training with "Pablo Ruiz" lasting 15 minutes on "2026-03-11"
    Then the workload service reports 45 minutes for "Lucia Garcia" in the year 2026 and month 3
    And the workload service reports 15 minutes for "Pablo Ruiz" in the year 2026 and month 3

  @positive
  Scenario: Two trainees with the same trainer add up to the hours of that trainer
    Given a trainee "Beto Perez" is registered
    And "Ana Lopez" has booked a training with "Lucia Garcia" lasting 45 minutes on "2026-03-10"
    And "Beto Perez" has booked a training with "Lucia Garcia" lasting 20 minutes on "2026-03-11"
    Then the workload service reports 65 minutes for "Lucia Garcia" in the year 2026 and month 3

  # ------------------------------------------------------------------ the edges

  @positive @edge
  Scenario Outline: The shortest and the longest training a day can hold are both counted
    When "Ana Lopez" books a training with "Lucia Garcia" lasting <minutes> minutes on "2026-03-10"
    Then the response status is 200
    And the workload service reports <minutes> minutes for "Lucia Garcia" in the year 2026 and month 3

    Examples:
      | minutes |
      | 1       |
      | 1440    |

  @positive @edge
  Scenario Outline: The last and the first day of a month fall in the right month
    When "Ana Lopez" books a training with "Lucia Garcia" lasting 30 minutes on "<date>"
    Then the workload service reports 30 minutes for "Lucia Garcia" in the year <year> and month <month>
    And the workload service reports 0 minutes for "Lucia Garcia" in the year <otherYear> and month <otherMonth>

    Examples: the turn of the year and a leap day
      | date       | year | month | otherYear | otherMonth |
      | 2026-12-31 | 2026 | 12    | 2027      | 1          |
      | 2027-01-01 | 2027 | 1     | 2026      | 12         |
      | 2028-02-29 | 2028 | 2     | 2028      | 3          |

  @positive @edge
  Scenario: A quick burst of trainings is counted exactly, none lost and none twice
    When "Ana Lopez" books 12 trainings with "Lucia Garcia" lasting 5 minutes each on "2026-03-10"
    Then the workload service reports 60 minutes for "Lucia Garcia" in the year 2026 and month 3
    And the workload service has processed everything announced

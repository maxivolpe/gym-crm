@integration @negative-flows
Feature: What gym-crm rejects never reaches the trainer workload service
  gym-crm validates and authorizes every request before it touches anything. A request that is refused must leave
  no trace on the other side of the queue: no announcement is published, so the workload service never even hears of
  the trainer. Every refusal also has to be a clear error, not a crash.

  Background:
    Given a trainee "Ana Lopez" is registered
    And a trainer "Lucia Garcia" is registered

  @negative
  Scenario Outline: A training with invalid data is refused and nothing is announced
    When "Ana Lopez" books a training with "Lucia Garcia" lasting <minutes> minutes on "<date>"
    Then the response is a problem with status 400
    And the response carries a transaction id
    And the workload service has no record of "Lucia Garcia"

    Examples: durations outside 1 to 1440 minutes
      | minutes | date       |
      | 0       | 2026-03-10 |
      | -5      | 2026-03-10 |
      | 1441    | 2026-03-10 |

    Examples: a date that is not a date
      | minutes | date       |
      | 30      | not-a-date |
      | 30      | 2026-02-30 |
      | 30      | 2026-13-01 |

  @negative
  Scenario: A training with a trainer that does not exist is not found and nothing is announced
    When "Ana Lopez" books a training with a trainer that does not exist
    Then the response is a problem with status 404
    And the response carries a transaction id
    And the workload service has no record of "Lucia Garcia"

  @negative @security
  Scenario: Someone who takes no part in the training cannot schedule it
    Given a trainee "Beto Perez" is registered
    When "Beto Perez" books a training between "Ana Lopez" and "Lucia Garcia" lasting 30 minutes on "2026-03-10"
    Then the response is a problem with status 403
    And the response carries a transaction id
    And the workload service has no record of "Lucia Garcia"

  @negative @security
  Scenario: A request without a token is refused and nothing is announced
    When someone without a token books a training between "Ana Lopez" and "Lucia Garcia" lasting 30 minutes on "2026-03-10"
    Then the response status is 401
    And the response carries a transaction id
    And the workload service has no record of "Lucia Garcia"

  @negative
  Scenario: A refused training is not left behind in gym-crm either
    When "Ana Lopez" books a training with "Lucia Garcia" lasting 0 minutes on "2026-03-10"
    And "Ana Lopez" lists their trainings
    Then the response status is 200
    And the response list "$" has 0 items

  @negative @edge
  Scenario: A refused training does not disturb the ones that were accepted
    Given "Ana Lopez" has booked a training with "Lucia Garcia" lasting 45 minutes on "2026-03-10"
    When "Ana Lopez" books a training with "Lucia Garcia" lasting 1441 minutes on "2026-03-10"
    Then the response is a problem with status 400
    And the workload service reports 45 minutes for "Lucia Garcia" in the year 2026 and month 3
    And the workload service has processed everything announced

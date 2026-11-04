@messaging
Feature: Notifying the trainer workload service
  Every training that is scheduled or deleted is announced to trainer-workload-service through a queue. The
  announcement and the change in the database go together: if the broker does not confirm the message, the
  change is rolled back and the caller is told why.

  Background:
    Given a trainee "Ana Lopez" is registered
    And a trainer "Lucia Garcia" is registered with specialization "YOGA"

  # ------------------------------------------------------------------ what gets published

  @positive
  Scenario: Scheduling a training announces it with everything the workload service needs
    When "Ana Lopez" schedules a training "Morning flow" on "2026-03-10" with "Lucia Garcia" lasting 60 minutes
    Then the response status is 200
    And 1 workload message is published for "Lucia Garcia"
    And the workload messages published for "Lucia Garcia" are, in order:
      | actionType | trainerFirstName | trainingDate | trainingDuration |
      | ADD        | Lucia            | 2026-03-10   | 60               |

  @positive
  Scenario: The message is tied to the trainer and to the request that caused it
    When "Ana Lopez" schedules a training "Morning flow" on "2026-03-10" with "Lucia Garcia" lasting 60 minutes
    Then the workload messages published for "Lucia Garcia" are grouped by that trainer
    And the workload messages published for "Lucia Garcia" have the type "workloadUpdate"
    And the workload message published for "Lucia Garcia" carries the transaction id of the response

  @positive
  Scenario: Deleting a trainee takes back every one of their trainings, in order
    Given "Ana Lopez" has scheduled a training "Flow one" on "2026-03-05" with "Lucia Garcia" lasting 60 minutes
    And "Ana Lopez" has scheduled a training "Flow two" on "2026-03-06" with "Lucia Garcia" lasting 30 minutes
    When "Ana Lopez" deletes their own profile
    Then the response status is 200
    And the workload messages published for "Lucia Garcia" are, in order:
      | actionType | trainingDate | trainingDuration |
      | ADD        | 2026-03-05   | 60               |
      | ADD        | 2026-03-06   | 30               |
      | DELETE     | 2026-03-05   | 60               |
      | DELETE     | 2026-03-06   | 30               |

  @positive
  Scenario: Deleting a trainee without trainings announces nothing
    When "Ana Lopez" deletes their own profile
    Then the response status is 200
    And 0 workload messages are published for "Lucia Garcia"

  # ------------------------------------------------------------------ nothing is announced when nothing happens

  @negative
  Scenario Outline: A request that is rejected announces nothing
    When "<caller>" schedules a training "Rejected" on "2026-03-10" between trainee "<trainee>" and trainer "<trainer>" lasting <minutes> minutes
    Then the response status is <status>
    And 0 workload messages are published for "Lucia Garcia"

    Examples:
      | caller    | trainee   | trainer      | minutes | status |
      | Ana Lopez | Ana Lopez | Lucia Garcia | 0       | 400    |
      | Ana Lopez | Ana Lopez | Lucia Garcia | 1441    | 400    |
      | Ana Lopez | Ana Lopez | Nadie Existe | 30      | 404    |
      | Ana Lopez | Nadie Existe | Lucia Garcia | 30   | 404    |

  @negative @security
  Scenario: A request that is forbidden announces nothing
    Given a trainee "Bea Soto" is registered
    When "Bea Soto" schedules a training "Not mine" on "2026-03-10" between trainee "Ana Lopez" and trainer "Lucia Garcia" lasting 30 minutes
    Then the response is a problem with status 403
    And 0 workload messages are published for "Lucia Garcia"

  # ------------------------------------------------------------------ the broker misbehaves

  @negative @resilience
  Scenario: With the broker down the training is not created and the caller is told so
    Given the message broker is down
    When "Ana Lopez" schedules a training "Morning flow" on "2026-03-10" with "Lucia Garcia" lasting 60 minutes
    Then the response is a problem with status 503
    When the message broker comes back
    And "Ana Lopez" lists their trainings
    Then the response list "$" has 0 items

  @positive @resilience
  Scenario: The service recovers by itself when the broker comes back
    Given the message broker is down
    And "Ana Lopez" schedules a training "Morning flow" on "2026-03-10" with "Lucia Garcia" lasting 60 minutes
    And the response is a problem with status 503
    When the message broker comes back
    And "Ana Lopez" schedules a training "Morning flow" on "2026-03-10" with "Lucia Garcia" lasting 60 minutes
    Then the response status is 200
    And 1 workload message is published for "Lucia Garcia"

  @negative @resilience
  Scenario: A broker too slow to confirm makes the request fail and the training is not kept
    Given the message broker is too slow to confirm messages
    When "Ana Lopez" schedules a training "Morning flow" on "2026-03-10" with "Lucia Garcia" lasting 60 minutes
    Then the response is a problem with status 504
    When "Ana Lopez" lists their trainings
    Then the response list "$" has 0 items

  @negative @resilience
  Scenario: A trainee is not deleted if the workload service cannot be told about it
    Given "Ana Lopez" has scheduled a training "Morning flow" on "2026-03-10" with "Lucia Garcia" lasting 60 minutes
    And the message broker is down
    When "Ana Lopez" deletes their own profile
    Then the response is a problem with status 503
    When the message broker comes back
    And "Ana Lopez" lists their trainings
    Then the response status is 200
    And the response list "$" has 1 item

  @positive @resilience
  Scenario: Profiles and logins keep working with the broker down, only trainings need it
    Given the message broker is down
    When "Ana Lopez" logs in with the generated password
    Then the response status is 200
    When "Ana Lopez" views their own profile
    Then the response status is 200
    When a trainee registers with first name "Bea" and last name "Soto"
    Then the response status is 201

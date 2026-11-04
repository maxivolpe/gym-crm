@integration @resilience
Feature: The platform survives the loss of any one of its parts
  Each part runs as its own process: the message broker, the workload service, its database and gym-crm. When one of
  them disappears the others must answer clearly (never crash, never lose an announcement that was accepted) and, when it
  comes back, everything catches up by itself. Here the parts are really switched off and on.

  Background:
    Given a trainee "Ana Lopez" is registered
    And a trainer "Lucia Garcia" is registered

  # ------------------------------------------------------------------ the workload service is down

  @positive
  Scenario: gym-crm keeps scheduling trainings while the workload service is down, and the hours catch up later
    Given the workload service is down
    When "Ana Lopez" books a training with "Lucia Garcia" lasting 45 minutes on "2026-03-10"
    And "Ana Lopez" books a training with "Lucia Garcia" lasting 30 minutes on "2026-03-11"
    Then the response status is 200
    When the workload service comes back
    Then the workload service reports 75 minutes for "Lucia Garcia" in the year 2026 and month 3

  @positive
  Scenario: The cancellations announced while the workload service is down are applied when it comes back
    Given "Ana Lopez" has booked a training with "Lucia Garcia" lasting 45 minutes on "2026-03-10"
    And the workload service reports 45 minutes for "Lucia Garcia" in the year 2026 and month 3
    And the workload service is down
    When "Ana Lopez" deletes their profile
    Then the response status is 200
    When the workload service comes back
    Then the workload service reports 0 minutes for "Lucia Garcia" in the year 2026 and month 3

  @positive @edge
  Scenario: Restarting the workload service loses no hours, they live in its database
    Given "Ana Lopez" has booked a training with "Lucia Garcia" lasting 45 minutes on "2026-03-10"
    And the workload service reports 45 minutes for "Lucia Garcia" in the year 2026 and month 3
    When the workload service restarts
    Then the workload service reports 45 minutes for "Lucia Garcia" in the year 2026 and month 3

  # ------------------------------------------------------------------ the broker is down

  # 503 when gym-crm cannot even open a connection, 504 when a connection it already had dies while sending (it cannot
  # know whether the broker got the announcement). Either way nothing was done and the caller is told to retry.
  @negative
  Scenario: With the broker down the training is refused and not created
    Given the broker is down
    When "Ana Lopez" books a training with "Lucia Garcia" lasting 45 minutes on "2026-03-10"
    Then the response is a problem with status 503 or 504
    And the response carries a transaction id
    When "Ana Lopez" lists their trainings
    Then the response list "$" has 0 items

  @positive
  Scenario: Everything works again as soon as the broker comes back, with nothing left over from the failure
    Given the broker is down
    And "Ana Lopez" books a training with "Lucia Garcia" lasting 45 minutes on "2026-03-10"
    When the broker comes back
    Then the workload service has no record of "Lucia Garcia"
    When "Ana Lopez" books a training with "Lucia Garcia" lasting 30 minutes on "2026-03-11"
    Then the response status is 200
    And the workload service reports 30 minutes for "Lucia Garcia" in the year 2026 and month 3

  @positive @edge
  Scenario: The announcements waiting in the queue survive a restart of the broker
    Given the workload service is down
    And "Ana Lopez" has booked a training with "Lucia Garcia" lasting 45 minutes on "2026-03-10"
    And "Ana Lopez" has booked a training with "Lucia Garcia" lasting 30 minutes on "2026-03-11"
    When the broker restarts
    And the workload service comes back
    Then the workload service reports 75 minutes for "Lucia Garcia" in the year 2026 and month 3

  @positive
  Scenario: Registering and logging in do not need the broker, only trainings do
    Given the broker is down
    When "Ana Lopez" logs in with their password
    Then the response status is 200
    When a trainee "Beto Perez" is registered
    Then the response status is 201

  # ------------------------------------------------------------------ the database of the workload service is down

  @negative
  Scenario: While the database is down the queries say so and ask to retry
    Given the database of the workload service is down
    When a reader asks the workload service for the workload of "Lucia Garcia"
    Then the response is a problem with status 503
    And the response header "Retry-After" is "1"
    And the response carries a transaction id

  @positive
  Scenario: An announcement that arrives while the database is down is applied when it comes back
    Given the database of the workload service is down
    When "Ana Lopez" books a training with "Lucia Garcia" lasting 45 minutes on "2026-03-10"
    Then the response status is 200
    When the database comes back
    Then the workload service reports 45 minutes for "Lucia Garcia" in the year 2026 and month 3

  # ------------------------------------------------------------------ what the health checks say

  @positive
  Scenario: The health of each service follows the real state of what it depends on
    Given the broker is down
    Then the health of "gym-crm" eventually is DOWN
    And the health of "trainer-workload-service" eventually is DOWN
    When the broker comes back
    Then the health of "gym-crm" eventually is UP
    And the health of "trainer-workload-service" eventually is UP

  @positive
  Scenario: The workload service reports DOWN while its database is gone and UP when it returns
    Given the database of the workload service is down
    Then the health of "trainer-workload-service" eventually is DOWN
    When the database comes back
    Then the health of "trainer-workload-service" eventually is UP

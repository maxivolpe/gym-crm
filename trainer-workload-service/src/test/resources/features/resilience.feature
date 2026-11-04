@resilience @nfr
Feature: Surviving the failure of its dependencies
  The service depends on a database (MongoDB) and a message broker (ActiveMQ). Both are real servers inside the
  test that are switched off and on again on the same port while the service keeps running: a failure must turn into
  a clear answer (503 with Retry-After), never into a crash or a lost announcement, and the service must recover by
  itself, without a restart, when the dependency returns.

  # ------------------------------------------------------------------ the database

  @negative
  Scenario: While the database is down, queries answer 503 with a hint to retry and the service reports DOWN
    Given the database is down
    When a reader asks for the workload of "Carlos Diaz"
    Then the response is a problem with status 503
    And the response header "Retry-After" is "1"
    And the response body does not contain "mongo"
    And the health of the service becomes DOWN

  @positive
  Scenario: The service recovers by itself when the database comes back
    Given the database is down
    And the health of the service becomes DOWN
    When the database comes back
    Then the health of the service becomes UP
    When gym-crm announces that "Carlos Diaz" trained for 60 minutes on "2026-10-16"
    And a reader asks for the workload of "Carlos Diaz" in the year 2026 and month 10
    Then the response status is 200
    And the response field "$.trainingSummaryDuration" is "60"

  @positive @messaging
  Scenario: An announcement that arrives while the database is down is retried and applied once, when the database is back
    Given the database is down
    And gym-crm leaves an announcement that "Carlos Diaz" trained for 60 minutes on "2026-10-16"
    And the service has failed to apply an announcement at least once
    When the database comes back
    Then the announcements have been processed
    And 0 messages from this scenario are in the dead letter queue
    When a reader asks for the workload of "Carlos Diaz" in the year 2026 and month 10
    Then the response field "$.trainingSummaryDuration" is "60"

  @negative @messaging @slow
  Scenario: If the database stays down, the announcement is not lost: after the last retry it is kept in the dead letter queue
    Given the database is down
    When gym-crm leaves an announcement that "Carlos Diaz" trained for 60 minutes on "2026-10-16"
    Then 1 message from this scenario is in the dead letter queue
    And the dead letter message is about "Carlos Diaz"
    And the application logs contain a WARN line with the text "No se pudo procesar un aviso"

  # ------------------------------------------------------------------ the message broker

  @positive
  Scenario: Queries keep working while the message broker is down
    Given gym-crm announces that "Carlos Diaz" trained for 60 minutes on "2026-10-16"
    And the message broker is down
    When a reader asks for the workload of "Carlos Diaz" in the year 2026 and month 10
    Then the response status is 200
    And the response field "$.trainingSummaryDuration" is "60"

  @negative
  Scenario: The health of the service shows that the broker is gone and that it is back
    Given the message broker is down
    Then the health of the service becomes DOWN
    When the message broker comes back
    Then the health of the service becomes UP

  @positive @messaging
  Scenario: The service consumes again, by itself, when the broker comes back
    Given the message broker is down
    When the message broker comes back
    And gym-crm announces that "Carlos Diaz" trained for 60 minutes on "2026-10-16"
    And a reader asks for the workload of "Carlos Diaz" in the year 2026 and month 10
    Then the response field "$.trainingSummaryDuration" is "60"

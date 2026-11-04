@integration @logging
Feature: What happened can be followed across services, without leaking secrets
  Every request gets a transaction id. gym-crm hands it to the workload service inside the announcement, so one
  search for that id finds the whole story in the logs of both applications. And whatever the logs say, they must
  never contain a password, a token or a key.

  Background:
    Given a trainee "Ana Lopez" is registered
    And a trainer "Lucia Garcia" is registered

  # ------------------------------------------------------------------ one id across two applications

  @positive
  Scenario: The id of a request is found in the log of gym-crm and in the log of the workload service
    When "Ana Lopez" books a training with "Lucia Garcia" lasting 45 minutes on "2026-03-10"
    And the transaction id is noted
    Then the response carries a transaction id
    And the transaction id noted appears in the log of "gym-crm"
    And the transaction id noted appears in the log of "trainer-workload-service"

  @positive
  Scenario: The id is on the line that tells what each service did with the announcement
    When "Ana Lopez" books a training with "Lucia Garcia" lasting 45 minutes on "2026-03-10"
    And the transaction id is noted
    Then the log of "gym-crm" has a line with the transaction id noted and the text "Aviso publicado"
    And the log of "trainer-workload-service" has a line with the transaction id noted and the text "Aviso recibido"

  @positive @edge
  Scenario: Two requests are told apart by their ids
    When "Ana Lopez" books a training with "Lucia Garcia" lasting 45 minutes on "2026-03-10"
    And the transaction id is noted
    And "Ana Lopez" books a training with "Lucia Garcia" lasting 30 minutes on "2026-03-11"
    Then the transaction id differs from the one noted
    And the transaction id noted appears in the log of "trainer-workload-service"

  @positive
  Scenario: The cancellations carry the id of the request that caused them
    Given "Ana Lopez" has booked a training with "Lucia Garcia" lasting 45 minutes on "2026-03-10"
    When "Ana Lopez" deletes their profile
    And the transaction id is noted
    Then the log of "trainer-workload-service" has a line with the transaction id noted and the text "Aviso recibido"

  @negative
  Scenario: A refused request is traceable too
    When "Ana Lopez" books a training with "Lucia Garcia" lasting 0 minutes on "2026-03-10"
    And the transaction id is noted
    Then the response is a problem with status 400
    And the problem reports the transaction id of the response
    And the transaction id noted appears in the log of "gym-crm"

  # ------------------------------------------------------------------ no secrets in the logs

  @positive @security
  Scenario: No log shows the password or the token of a user, however much they did
    Given "Ana Lopez" logs in with their password
    And "Ana Lopez" has booked a training with "Lucia Garcia" lasting 45 minutes on "2026-03-10"
    And the workload service has processed everything announced
    When "Ana Lopez" deletes their profile
    Then the response status is 200
    And no log contains the password of "Ana Lopez"
    And no log contains the token of "Ana Lopez"
    And no log contains the password of "Lucia Garcia"
    And no log contains the token of "Lucia Garcia"

  @positive @security
  Scenario: No log shows the password of the broker or the keys that sign the tokens
    Given "Ana Lopez" has booked a training with "Lucia Garcia" lasting 45 minutes on "2026-03-10"
    And the workload service has processed everything announced
    When a client presenting "a token signed with another key" asks the workload service for the workload of "Lucia Garcia"
    Then the response status is 401
    And no log contains the secrets of the platform

@integration @dead-letters
Feature: A message that is not an announcement cannot block the platform
  The queue between gym-crm and the workload service is shared by everything that gym-crm publishes. If something
  else puts a broken message on it, the workload service must set that message aside in the dead letter queue (with its
  original text and the reason) and keep serving real announcements, instead of retrying it forever and blocking the line.

  Background:
    Given a trainee "Ana Lopez" is registered
    And a trainer "Lucia Garcia" is registered

  @negative
  Scenario Outline: A message that is not a valid announcement ends in the dead letter queue with the reason
    When a message of type "<type>" with the text "<text>" is placed straight on the workload queue
    Then 1 message from this scenario is in the dead letter queue
    And the dead letter message says "<reason>"
    And the dead letter message keeps the text "<text>"
    And the dead letter message came from the queue "trainer-workload.updates"

    Examples: text that is not JSON, an announcement with nothing in it, no type at all and a type nobody knows
      | type              | text                    | reason                      |
      | workloadUpdate    | this is not json at all | No se pudo leer el mensaje  |
      | workloadUpdate    | {}                      | Falta informacion requerida |
      | none              | just some text          | no trae la propiedad _type  |
      | java.lang.Runtime | {}                      | Tipo de mensaje no soportado |

  @positive @edge
  Scenario: A broken message in front of real announcements does not stop them
    When a message of type "workloadUpdate" with the text "this is not json at all" is placed straight on the workload queue
    And "Ana Lopez" books a training with "Lucia Garcia" lasting 45 minutes on "2026-03-10"
    Then the response status is 200
    And the workload service reports 45 minutes for "Lucia Garcia" in the year 2026 and month 3
    And 1 message from this scenario is in the dead letter queue

  @positive @edge
  Scenario: Several broken messages in a row do not stop the real announcements that follow
    When a message of type "workloadUpdate" with the text "broken one" is placed straight on the workload queue
    And a message of type "workloadUpdate" with the text "broken two" is placed straight on the workload queue
    And a message of type "none" with the text "broken three" is placed straight on the workload queue
    And "Ana Lopez" books 3 trainings with "Lucia Garcia" lasting 10 minutes each on "2026-03-10"
    Then the workload service reports 30 minutes for "Lucia Garcia" in the year 2026 and month 3
    And 3 messages from this scenario are in the dead letter queue

  @negative
  Scenario: Nothing from a broken message is applied to anybody
    When a message of type "workloadUpdate" with the text "this is not json at all" is placed straight on the workload queue
    Then 1 message from this scenario is in the dead letter queue
    And the workload service has no record of "Lucia Garcia"

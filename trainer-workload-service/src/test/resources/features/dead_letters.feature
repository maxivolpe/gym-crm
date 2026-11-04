@dead-letters @messaging
Feature: Messages that cannot be applied go to the dead letter queue
  Retrying a broken message never fixes it, so a message that is not a valid announcement (unreadable, of an unknown
  type, or missing required information) is moved to the dead letter queue with its original text and the reason, and
  the original is confirmed: nothing is lost and the queue does not get stuck on it. Valid announcements keep flowing.

  # ------------------------------------------------------------------ required information

  @negative
  Scenario Outline: An announcement without a required field is dead-lettered and names the field
    When gym-crm sends an announcement for "Carlos Diaz" without the field "<field>"
    Then 1 message from this scenario is in the dead letter queue
    And the dead letter message says "<field>"
    And the dead letter message says "Falta informacion requerida"
    And the dead letter message came from the queue "trainer-workload.updates"

    Examples:
      | field            |
      | trainerUsername  |
      | trainerFirstName |
      | trainerLastName  |
      | isActive         |
      | trainingDate     |
      | trainingDuration |
      | actionType       |

  @negative
  Scenario: The dead-lettered message keeps its original content so it can be fixed and sent again
    When gym-crm sends an announcement for "Carlos Diaz" without the field "trainingDate"
    Then 1 message from this scenario is in the dead letter queue
    And the dead letter message is about "Carlos Diaz"

  @negative
  Scenario: Nothing of a rejected announcement is applied
    When gym-crm sends an announcement for "Carlos Diaz" without the field "actionType"
    And a reader asks for the workload of "Carlos Diaz"
    Then the response is a problem with status 404

  # ------------------------------------------------------------------ values that are not valid

  @negative @edge
  Scenario Outline: An announcement with an invalid value is dead-lettered with the reason
    When gym-crm sends an announcement for "Carlos Diaz" with the field "<field>" set to "<value>"
    Then 1 message from this scenario is in the dead letter queue
    And the dead letter message says "<reason>"

    Examples: durations outside the range 1 to 1440
      | field            | value | reason                               |
      | trainingDuration | 0     | trainingDuration                     |
      | trainingDuration | -5    | trainingDuration                     |
      | trainingDuration | 1441  | trainingDuration                     |
      | trainingDuration | null  | trainingDuration                     |

    Examples: values that cannot even be read
      | field            | value       | reason                          |
      | trainingDuration | abc         | No se pudo leer el mensaje      |
      | trainingDuration | 99999999999 | No se pudo leer el mensaje      |
      | actionType       | BOGUS       | No se pudo leer el mensaje      |
      | trainingDate     | not-a-date  | No se pudo leer el mensaje      |
      | trainingDate     | 2026-02-30  | No se pudo leer el mensaje      |
      | isActive         | maybe       | No se pudo leer el mensaje      |

    Examples: explicit nulls and empty names
      | field            | value | reason                               |
      | actionType       | null  | actionType                           |
      | trainingDate     | null  | trainingDate                         |
      | isActive         | null  | isActive                             |
      | trainerFirstName |       | trainerFirstName                     |
      | trainerLastName  |       | trainerLastName                      |
      | trainerUsername  |       | trainerUsername                      |

  @negative @security
  Scenario Outline: The reason names the field but never repeats the value that was received
    When gym-crm sends an announcement for "Carlos Diaz" with the field "<field>" set to "<value>"
    Then 1 message from this scenario is in the dead letter queue
    And the dead letter message says "No se pudo leer el mensaje"
    And the dead letter message says "<field>"
    And the dead letter message does not mention "<value>"
    And the application logs do not contain the text "<value>"

    Examples: a value could be a secret, so it stays in the original message and nowhere else
      | field            | value      |
      | trainingDuration | hunter2    |
      | trainingDate     | 2026-02-30 |
      | actionType       | BOGUS      |
      | isActive         | maybe      |

  @negative @security
  Scenario: A text that is not even JSON is reported by where it breaks, not by what it says
    When gym-crm sends a message of type "workloadUpdate" with the text "hunter2"
    Then 1 message from this scenario is in the dead letter queue
    And the dead letter message says "JSON mal formado"
    And the dead letter message does not mention "hunter2"
    And the application logs do not contain the text "hunter2"

  # ------------------------------------------------------------------ messages that are not announcements

  @negative
  Scenario: A message with no type is dead-lettered and its text is kept as it came
    When gym-crm sends a message of type "none" with the text "just some text"
    Then 1 message from this scenario is in the dead letter queue
    And the dead letter message says "no trae la propiedad _type"
    And the dead letter message keeps the text "just some text"

  @negative @security
  Scenario: A message of an unknown type is refused before anything is read, so nobody can choose what gets built
    When gym-crm sends a message of type "java.lang.Runtime" with the text "{}"
    Then 1 message from this scenario is in the dead letter queue
    And the dead letter message says "Tipo de mensaje no soportado"
    And the dead letter message keeps the text "{}"

  @negative
  Scenario Outline: A message of the right type whose text is not a valid announcement is dead-lettered
    When gym-crm sends a message of type "workloadUpdate" with the text "<text>"
    Then 1 message from this scenario is in the dead letter queue
    And the dead letter message says "<reason>"
    And the dead letter message keeps the text "<text>"

    Examples:
      | text                 | reason                           |
      | this is not json     | No se pudo leer el mensaje       |
      | {broken json         | No se pudo leer el mensaje       |
      | [1, 2, 3]            | No se pudo leer el mensaje       |
      | {}                   | Falta informacion requerida      |
      | null                 | El mensaje no trae un aviso      |

  # ------------------------------------------------------------------ the queue keeps flowing

  @positive
  Scenario: A broken message does not block the announcements that come after it
    Given gym-crm sends a message of type "workloadUpdate" with the text "this is not json"
    When gym-crm announces that "Carlos Diaz" trained for 60 minutes on "2026-10-16"
    And a reader asks for the workload of "Carlos Diaz" in the year 2026 and month 10
    Then the response field "$.trainingSummaryDuration" is "60"
    And 1 message from this scenario is in the dead letter queue

  @positive
  Scenario: A valid announcement never reaches the dead letter queue
    When gym-crm announces that "Carlos Diaz" trained for 60 minutes on "2026-10-16"
    Then 0 messages from this scenario are in the dead letter queue

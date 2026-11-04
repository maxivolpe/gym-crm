@observability @nfr
Feature: Logging and monitoring
  What operators see of the running service: every answer carries an id that ties it to its log lines (and the id
  a caller or gym-crm sends is the one that is used), the logs say what happened with the right level but never
  contain a token or the value of a rejected field, and the health endpoint tells the truth without details.

  # ------------------------------------------------------------------ transaction id

  @positive
  Scenario Outline: Every answer carries a transaction id, whatever its status
    Given gym-crm announces that "Carlos Diaz" trained for 60 minutes on "2026-10-16"
    When a client with a "<token>" token sends a <method> request to "<path>"
    Then the response status is <status>
    And the response carries a transaction id

    Examples: successful and failed answers
      | token                            | method | path                                 | status |
      | reader                           | GET    | /api/trainer-workloads/{Carlos Diaz} | 200    |
      | reader                           | GET    | /api/trainer-workloads/{Ana Lopez}   | 404    |
      | reader                           | GET    | /api/trainer-workloads?firstName=Carlos | 400 |
      | reader                           | POST   | /api/trainer-workloads               | 405    |
      | valid but without the read scope | GET    | /api/trainer-workloads/{Carlos Diaz} | 403    |
      | expired                          | GET    | /api/trainer-workloads/{Carlos Diaz} | 401    |

  @positive
  Scenario: The public health endpoint carries one too
    When the client sends a GET request to "/actuator/health"
    Then the response status is 200
    And the response carries a transaction id

  @positive
  Scenario Outline: An error also carries the id in its body, so a report can quote it
    When a client with a "<token>" token sends a GET request to "<path>"
    Then the response is a problem with status <status>
    And the problem reports the transaction id of the response

    Examples:
      | token                            | path                                  | status |
      | reader                           | /api/trainer-workloads/{Ana Lopez}    | 404    |
      | reader                           | /api/trainer-workloads?firstName=Ana  | 400    |
      | valid but without the read scope | /api/trainer-workloads/{Ana Lopez}    | 403    |
      | malformed                        | /api/trainer-workloads/{Ana Lopez}    | 401    |

  @positive
  Scenario: Two requests never share a transaction id
    When a reader asks for the workload of "Ana Lopez"
    And the transaction id is noted
    And a reader asks for the workload of "Ana Lopez"
    Then the transaction id differs from the one noted

  @positive
  Scenario: The id the caller sends is the one the service uses, so the caller can follow its own request in the logs
    When a reader asks for the workload of "Ana Lopez" quoting the transaction id "client-trace-0001"
    Then the response header "X-Transaction-Id" is "client-trace-0001"
    And the application logs carry the transaction id "client-trace-0001"

  @negative @security
  Scenario Outline: An id that is not shaped like an identifier is replaced, so a caller cannot write what it likes in the logs
    When a reader asks for the workload of "Ana Lopez" quoting the transaction id "<id>"
    Then the response header "X-Transaction-Id" is not "<id>"
    And the response carries a transaction id
    And the application logs do not contain the text "<id>"

    Examples: too short, characters outside letters, digits and dashes
      | id                           |
      | q9                           |
      | has spaces in it!            |
      | <script>alert(1)</script>    |

  # ------------------------------------------------------------------ logs

  @positive
  Scenario: The announcement is logged with its outcome and under the transaction id gym-crm gave it
    When gym-crm announces that "Carlos Diaz" trained for 60 minutes on "2026-10-16"
    Then the application logs contain a INFO line with the text "Aviso procesado"
    And the application logs mention the username of "Carlos Diaz"
    And the application logs carry the transaction id of the announcements

  @positive
  Scenario: Each request is logged at INFO level, and the token it carried is not in the log
    Given gym-crm announces that "Carlos Diaz" trained for 60 minutes on "2026-10-16"
    When a reader asks for the workload of "Carlos Diaz"
    Then the application logs contain a INFO line with the text "HTTP GET"
    And the application logs do not contain the token that was used

  @negative @security
  Scenario Outline: A refused token is a WARN line, and the token itself is never written to the log
    When a client with a "<kind>" token sends a GET request to "/api/trainer-workloads/some.one"
    Then the response is a problem with status 401
    And the application logs contain a WARN line with the text "Request no autenticado"
    And the application logs do not contain the token that was used

    Examples:
      | kind                    |
      | expired                 |
      | signed with another key |
      | unsigned                |
      | malformed               |

  @negative
  Scenario: A rejected announcement is a WARN line that names the reason
    When gym-crm sends an announcement for "Carlos Diaz" without the field "trainingDate"
    Then the application logs contain a WARN line with the text "Mensaje invalido enviado a la cola de mensajes muertos"

  # ------------------------------------------------------------------ health

  @positive
  Scenario: The health endpoint says UP and nothing else, so it is safe to leave it public
    When the client sends a GET request to "/actuator/health"
    Then the response status is 200
    And the response field "$.status" is "UP"
    And the response body does not contain "components"
    And the response body does not contain "localhost"

  @negative
  Scenario: Actuator endpoints that are not meant to be exposed do not exist
    When a client with a "reader" token sends a GET request to "/actuator/metrics"
    Then the response is a problem with status 404
    When a client with a "reader" token sends a GET request to "/actuator/env"
    Then the response is a problem with status 404

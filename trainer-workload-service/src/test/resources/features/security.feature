@security @nfr
Feature: Service-to-service security
  Only a service holding a genuine token, issued for this service and carrying the workload:read scope, may read
  workloads. Every defect a token can have is refused with the same 401, a genuine token without the scope gets a 403,
  and the service answers with the strict browser and error rules whatever the outcome.

  # ------------------------------------------------------------------ who needs a token

  @negative
  Scenario Outline: A protected endpoint without a token answers 401 and says how to authenticate
    When the client sends a <method> request to "<path>"
    Then the response is a problem with status 401
    And the response header "WWW-Authenticate" contains "Bearer"

    Examples:
      | method | path                                                    |
      | GET    | /api/trainer-workloads/some.one                         |
      | GET    | /api/trainer-workloads/some.one/years/2026/months/10    |
      | GET    | /api/trainer-workloads?firstName=Carlos&lastName=Diaz   |
      | POST   | /api/trainer-workloads                                  |
      | DELETE | /api/trainer-workloads/some.one                         |
      | GET    | /actuator/metrics                                       |
      | GET    | /api/this-does-not-exist                                |

  @positive
  Scenario Outline: The public endpoints answer without a token
    When the client sends a <method> request to "<path>"
    Then the request is not blocked by authentication

    Examples:
      | method | path             |
      | GET    | /actuator/health |
      | GET    | /actuator/info   |
      | GET    | /swagger-ui.html |
      | GET    | /v3/api-docs     |

  # ------------------------------------------------------------------ tokens that are not genuine

  @negative
  Scenario Outline: A token with any defect is refused with a 401, whatever the defect
    Given gym-crm announces that "Carlos Diaz" trained for 60 minutes on "2026-10-16"
    When a client with a "<kind>" token sends a GET request to "/api/trainer-workloads/{Carlos Diaz}"
    Then the response is a problem with status 401
    And the response header "WWW-Authenticate" contains "Bearer"
    And the response body does not contain "Carlos"

    Examples: tokens that are not what this service issued or expects
      | kind                         |
      | expired                      |
      | issued by someone else       |
      | meant for another service    |
      | without audience             |
      | without expiration           |
      | without subject              |
      | signed with another key      |
      | signed with another algorithm |
      | unsigned                     |
      | malformed                    |

  @negative
  Scenario: Every defect gets the same answer, so a caller learns nothing about why a token was refused
    When a client with a "expired" token sends a GET request to "/api/trainer-workloads/some.one"
    Then the response is a problem with status 401
    And the response body does not contain "expired"
    And the response body does not contain "signature"

  @positive
  Scenario: A genuine token with the read scope is accepted
    Given gym-crm announces that "Carlos Diaz" trained for 60 minutes on "2026-10-16"
    When a client with a "reader" token sends a GET request to "/api/trainer-workloads/{Carlos Diaz}"
    Then the response status is 200

  # ------------------------------------------------------------------ permissions

  @negative
  Scenario Outline: A genuine token without the read scope is forbidden, not unauthenticated
    Given gym-crm announces that "Carlos Diaz" trained for 60 minutes on "2026-10-16"
    When a client with a "valid but without the read scope" token sends a GET request to "<path>"
    Then the response is a problem with status 403
    And the response body does not contain "Carlos"

    Examples:
      | path                                                       |
      | /api/trainer-workloads/{Carlos Diaz}                       |
      | /api/trainer-workloads/{Carlos Diaz}/years/2026/months/10  |
      | /api/trainer-workloads?firstName=Carlos&lastName=Diaz      |

  # ------------------------------------------------------------------ browser and error rules

  @positive
  Scenario: Answers are never cached and never sniffed, and the service keeps no session
    Given gym-crm announces that "Carlos Diaz" trained for 60 minutes on "2026-10-16"
    When a client with a "reader" token sends a GET request to "/api/trainer-workloads/{Carlos Diaz}"
    Then the response status is 200
    And the response header "Cache-Control" contains "no-store"
    And the response header "X-Content-Type-Options" is "nosniff"
    And the response has no header "Set-Cookie"

  @negative
  Scenario: A refusal carries the same protective headers as a success
    When the client sends a GET request to "/api/trainer-workloads/some.one"
    Then the response status is 401
    And the response header "X-Content-Type-Options" is "nosniff"
    And the response header "Cache-Control" contains "no-store"

  @negative
  Scenario Outline: An error never exposes internals of the service or its database
    When a client with a "reader" token sends a GET request to "<path>"
    Then the response is a problem with status <status>
    And the response body does not contain "com.gymcrm"
    And the response body does not contain "Exception"
    And the response body does not contain "mongo"

    Examples:
      | path                                                       | status |
      | /api/trainer-workloads/{Carlos Diaz}                       | 404    |
      | /api/trainer-workloads/{Carlos Diaz}/years/abc/months/5    | 400    |
      | /api/trainer-workloads?firstName=Carlos                    | 400    |
      | /api/something-else                                        | 404    |

  # ------------------------------------------------------------------ injection into the database queries

  @negative
  Scenario Outline: Characters with a meaning for the database are only text in a search
    Given gym-crm announces that "Carlos Diaz" trained for 60 minutes on "2026-10-16"
    When a reader searches for the trainers with the first name "<first name>" and the last name "<last name>"
    Then the response status is 200
    And the response list "$" has 0 items

    Examples: a regular expression and a query operator are not interpreted
      | first name | last name |
      | .*         | .*        |
      | Carl.*     | Diaz      |
      | $ne        | Diaz      |

  @negative
  Scenario: A query operator smuggled in the name of a parameter does not replace the parameter
    Given gym-crm announces that "Carlos Diaz" trained for 60 minutes on "2026-10-16"
    When a client with a "reader" token sends a GET request to "/api/trainer-workloads?firstName%5B%24ne%5D=x&lastName=Diaz"
    Then the response is a problem with status 400

  @negative
  Scenario: A JSON query in the place of a username is just a username nobody has
    Given gym-crm announces that "Carlos Diaz" trained for 60 minutes on "2026-10-16"
    When a client with a "reader" token sends a GET request to "/api/trainer-workloads/%7B%22%24ne%22%3Anull%7D"
    Then the response is a problem with status 404

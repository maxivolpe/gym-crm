@queries @rest
Feature: Querying the workload of trainers
  The REST API is read-only: it answers how many minutes a trainer worked each month, either for one trainer (all
  of their months, or one month) or for every trainer with a given first and last name. Every call carries a service
  token with the workload:read scope.

  # ------------------------------------------------------------------ the summary of one trainer

  @get-workload
  Rule: GET /api/trainer-workloads/{username} - the summary of one trainer

  @positive
  Scenario: A reader gets the complete summary of a trainer
    Given gym-crm announces that "Carlos Diaz" trained for 60 minutes on "2026-10-16"
    When a reader asks for the workload of "Carlos Diaz"
    Then the response status is 200
    And the response header "Content-Type" contains "application/json"
    And the response field "$.trainerUsername" is the username of "Carlos Diaz"
    And the response list "$.years" has 1 item

  @negative
  Scenario: A trainer that was never announced is not found
    When a reader asks for the workload of "Carlos Diaz"
    Then the response is a problem with status 404
    And the response header "Content-Type" contains "problem+json"
    And the problem reports the transaction id of the response

  # ------------------------------------------------------------------ one month

  @get-workload-month
  Rule: GET /api/trainer-workloads/{username}/years/{year}/months/{month} - the minutes of one month

  @positive
  Scenario: A reader gets the minutes of one month
    Given gym-crm announces that "Carlos Diaz" trained for 60 minutes on "2026-10-16"
    When a reader asks for the workload of "Carlos Diaz" in the year 2026 and month 10
    Then the response status is 200
    And the response field "$.trainerUsername" is the username of "Carlos Diaz"
    And the response field "$.year" is "2026"
    And the response field "$.month" is "10"
    And the response field "$.trainingSummaryDuration" is "60"

  @positive @edge
  Scenario Outline: A valid month in which the trainer did not train has zero minutes, not an error
    Given gym-crm announces that "Carlos Diaz" trained for 60 minutes on "2026-10-16"
    When a reader asks for the workload of "Carlos Diaz" in the year <year> and month <month>
    Then the response status is 200
    And the response field "$.trainingSummaryDuration" is "0"

    Examples: other months, the first and the last month of the year, other years, the first and the last year Java can hold
      | year | month |
      | 2026 | 9     |
      | 2026 | 1     |
      | 2026 | 12    |
      | 2025 | 10    |
      | 1    | 1     |
      | 999999999 | 12 |

  @negative
  Scenario: The month of a trainer that was never announced is not found
    When a reader asks for the workload of "Carlos Diaz" in the year 2026 and month 10
    Then the response is a problem with status 404

  @negative @edge
  Scenario Outline: A month outside the calendar or a year that is not positive is a bad request
    When a reader asks for the workload of "Carlos Diaz" in the year <year> and month <month>
    Then the response is a problem with status 400
    And the problem reports the transaction id of the response

    Examples: months outside 1 to 12
      | year | month |
      | 2026 | 0     |
      | 2026 | 13    |
      | 2026 | -1    |

    Examples: years that are not positive
      | year  | month |
      | 0     | 5     |
      | -2026 | 5     |

  @negative @edge
  Scenario Outline: A period that is not a number, or does not fit one, is a bad request
    Given gym-crm announces that "Carlos Diaz" trained for 60 minutes on "2026-10-16"
    When a client with a "reader" token sends a GET request to "/api/trainer-workloads/{Carlos Diaz}/years/<year>/months/<month>"
    Then the response is a problem with status 400

    Examples:
      | year        | month |
      | abc         | 5     |
      | 2026        | abc   |
      | 2026.5      | 5     |
      | 2026        | 1.5   |
      | 99999999999 | 5     |
      | 2026        | 99999999999 |

  @negative @edge
  Scenario: A year too large to be a date is a bad request, not a server error
    Given gym-crm announces that "Carlos Diaz" trained for 60 minutes on "2026-10-16"
    When a reader asks for the workload of "Carlos Diaz" in the year 1000000000 and month 5
    Then the response is a problem with status 400

  # ------------------------------------------------------------------ search by name

  @search-workload
  Rule: GET /api/trainer-workloads?firstName=&lastName= - search trainers by name

  @positive
  Scenario: Searching by first and last name finds the trainer with their summary
    Given gym-crm announces that "Carlos Diaz" trained for 60 minutes on "2026-10-16"
    And gym-crm announces that "Ana Lopez" trained for 90 minutes on "2026-10-16"
    When a reader searches for the trainers named "Carlos Diaz"
    Then the response status is 200
    And the response list "$" has 1 item
    And the response field "$[0].trainerUsername" is the username of "Carlos Diaz"
    And the response field "$[0].years[0].months[0].trainingSummaryDuration" is "60"

  @positive
  Scenario: Two different trainers with the same name are both found, ordered by username
    Given gym-crm announces that "Carlos Diaz (homonimo)" trained for 30 minutes on "2026-10-16"
    And gym-crm announces that "Carlos Diaz" trained for 60 minutes on "2026-10-16"
    When a reader searches for the trainers named "Carlos Diaz"
    Then the response list "$" has 2 items
    And the response usernames in "$[*].trainerUsername" are, in order, those of "Carlos Diaz, Carlos Diaz (homonimo)"

  @positive @edge
  Scenario: Nobody has that name, so the list is empty but the answer is still a success
    When a reader searches for the trainers with the first name "Nadie" and the last name "Existe"
    Then the response status is 200
    And the response list "$" has 0 items

  @positive @edge
  Scenario Outline: The search is exact: a different letter case or half a name finds nobody
    Given gym-crm announces that "Carlos Diaz" trained for 60 minutes on "2026-10-16"
    When a reader searches for the trainers with the first name "<first name>" and the last name "<last name>"
    Then the response status is 200
    And the response list "$" has 0 items

    Examples:
      | first name | last name |
      | carlos     | Diaz      |
      | CARLOS     | Diaz      |
      | Carl       | Diaz      |
      | Carlos     | Dia       |

  @negative @edge
  Scenario Outline: A search without both names, or with a blank one, is a bad request
    When a client with a "reader" token sends a GET request to "<path>"
    Then the response is a problem with status 400
    And the problem reports the transaction id of the response

    Examples:
      | path                                         |
      | /api/trainer-workloads                       |
      | /api/trainer-workloads?firstName=Carlos      |
      | /api/trainer-workloads?lastName=Diaz         |
      | /api/trainer-workloads?firstName=&lastName=Diaz |
      | /api/trainer-workloads?firstName=Carlos&lastName= |
      | /api/trainer-workloads?firstName=%20%20&lastName=Diaz |

  # ------------------------------------------------------------------ what the API does not offer

  @not-offered
  Rule: The API is read-only - every write is refused

  @negative
  Scenario Outline: The API only reads: any other verb is refused and nothing changes
    Given gym-crm announces that "Carlos Diaz" trained for 60 minutes on "2026-10-16"
    When a client with a "reader" token sends a <method> request to "<path>"
    Then the response is a problem with status 405
    And the response header "Allow" contains "GET"
    When a reader asks for the workload of "Carlos Diaz" in the year 2026 and month 10
    Then the response field "$.trainingSummaryDuration" is "60"

    Examples: announcements now travel by queue, so there is no way to write over HTTP
      | method | path                                                           |
      | POST   | /api/trainer-workloads                                         |
      | PUT    | /api/trainer-workloads/{Carlos Diaz}                           |
      | PATCH  | /api/trainer-workloads/{Carlos Diaz}                           |
      | DELETE | /api/trainer-workloads/{Carlos Diaz}                           |
      | POST   | /api/trainer-workloads/{Carlos Diaz}/years/2026/months/10      |

  @negative
  Scenario: A path that does not exist is not found, even with a valid token
    When a client with a "reader" token sends a GET request to "/api/trainer-workloads/{Carlos Diaz}/years/2026"
    Then the response is a problem with status 404
    When a client with a "reader" token sends a GET request to "/api/something-else"
    Then the response is a problem with status 404

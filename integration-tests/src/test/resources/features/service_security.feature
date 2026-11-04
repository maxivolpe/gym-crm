@integration @security
Feature: The platform only trusts the right credentials at each door
  Three doors, three kinds of credentials: users of gym-crm carry a user token, whoever queries the workload service
  carries a service token with the workload:read scope, and the message broker only accepts gym-crm and the workload
  service with their password. A credential that is valid for one door must not open another.

  Background:
    Given a trainee "Ana Lopez" is registered
    And a trainer "Lucia Garcia" is registered

  # ------------------------------------------------------------------ the REST door of the workload service

  @positive
  Scenario: A service token with the workload:read scope can read the workload
    Given "Ana Lopez" has booked a training with "Lucia Garcia" lasting 45 minutes on "2026-03-10"
    And the workload service has processed everything announced
    When a reader asks the workload service for the workload of "Lucia Garcia"
    Then the response status is 200

  @negative
  Scenario Outline: The workload service refuses a credential that is not a valid service token
    Given "Ana Lopez" has booked a training with "Lucia Garcia" lasting 45 minutes on "2026-03-10"
    And the workload service has processed everything announced
    When a client presenting "<credentials>" asks the workload service for the workload of "Lucia Garcia"
    Then the response is a problem with status <status>
    And the response carries a transaction id
    And the response body does not contain "trainingSummaryDuration"

    Examples: not authenticated
      | credentials                     | status |
      | no token                        | 401    |
      | an expired token                | 401    |
      | a token signed with another key | 401    |
      | a token for another service     | 401    |
      | a gym-crm user token            | 401    |

    Examples: authenticated but not allowed
      | credentials                        | status |
      | a token without the workload scope | 403    |

  # ------------------------------------------------------------------ the REST door of gym-crm

  @negative
  Scenario: A service token does not open gym-crm
    When a client presents a workload service token to gym-crm asking for the profile of "Ana Lopez"
    Then the response is a problem with status 401
    And the response carries a transaction id

  @negative
  Scenario: A profile cannot be read without a token
    When the client sends a GET request to "/api/trainees/{Ana Lopez}"
    Then the response is a problem with status 401

  # ------------------------------------------------------------------ the broker door

  @negative
  Scenario Outline: The broker refuses a client that is not one of the platform's services
    When a client connecting as "<user>" with the password "<password>" tries to open a connection to the broker
    Then the broker refuses the connection with a security error

    Examples: the right user with the wrong password, an unknown user, and an empty password
      | user     | password         |
      | gymcrm   | not-the-password |
      | intruder | whatever         |
      | gymcrm   |                  |

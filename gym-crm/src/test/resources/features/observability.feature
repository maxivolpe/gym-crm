@observability @nfr
Feature: Logging and monitoring
  What operators see of the running service: every response carries an id that ties it to its log lines,
  the logs say who did what but never contain a password or a token, and the health and metric endpoints
  expose what they should and only to who they should.

  Background:
    Given a trainee "Ana Lopez" is registered

  # ------------------------------------------------------------------ transaction id

  @positive
  Scenario Outline: Every answer carries a transaction id, whatever its status
    When "<caller>" sends a <method> request to "<path>"
    Then the response status is <status>
    And the response carries a transaction id

    Examples: successful and failed answers
      | caller    | method | path                                  | status |
      | Ana Lopez | GET    | /api/trainees/{Ana Lopez}             | 200    |
      | Ana Lopez | GET    | /api/trainees/{Ana Lopez}/trainings?periodFrom=never | 400 |
      | Ana Lopez | GET    | /api/trainees/some.one.else           | 403    |
      | Ana Lopez | GET    | /api/trainers/{Ana Lopez}             | 404    |

  @positive
  Scenario: The id is there on a created profile and on a refused login
    When a trainee registers with first name "Bea" and last name "Soto"
    Then the response status is 201
    And the response carries a transaction id
    When someone logs in as "Nadie" with the password "wrong"
    Then the response status is 401
    And the response carries a transaction id

  @positive
  Scenario: The id is there on a blocked login too
    Given "Ana Lopez" has failed to log in 3 times
    When "Ana Lopez" logs in with the generated password
    Then the response is a problem with status 429
    And the response carries a transaction id

  @positive
  Scenario: An error also carries the id in its body, so a report can quote it
    When the client sends a GET request to "/api/trainees/some.one"
    Then the response is a problem with status 401
    And the problem reports the transaction id of the response

  @positive
  Scenario: Two requests never share a transaction id
    When "Ana Lopez" views their own profile
    And the transaction id is noted
    And "Ana Lopez" views their own profile
    Then the transaction id differs from the one noted

  # ------------------------------------------------------------------ logs

  @positive @security
  Scenario: The logs say who logged in but never show the password or the token
    When "Ana Lopez" logs in with the generated password
    Then the response status is 200
    And the application logs mention the username of "Ana Lopez"
    And the application logs do not contain the password of "Ana Lopez"
    And the application logs do not contain the token of "Ana Lopez"

  @negative @security
  Scenario: A refused login is logged without the password that was tried
    When "Ana Lopez" logs in with the password "Guess-That-Is-Wrong-1"
    Then the response is a problem with status 401
    And the application logs mention the username of "Ana Lopez"
    And the application logs do not contain the text "Guess-That-Is-Wrong-1"

  @negative @security
  Scenario: A rejected token is logged as a warning without showing the token
    When someone reads the profile of "Ana Lopez" with a "malformed" token
    Then the response is a problem with status 401
    And the application logs contain the text "Token JWT rechazado"
    And the application logs do not contain the text "esto.no-es.un-jwt"

  # ------------------------------------------------------------------ actuator

  @positive
  Scenario: The health endpoint is public and reports the service as up
    When the client sends a GET request to "/actuator/health"
    Then the response status is 200
    And the response field "$.status" is "UP"

  @positive
  Scenario: The Prometheus endpoint is public and carries the business metrics
    Given "Ana Lopez" logs in with the generated password
    When the client sends a GET request to "/actuator/prometheus"
    Then the response status is 200
    And the response body contains "gymcrm_registrations"
    And the response body contains "gymcrm_logins"

  @negative @security
  Scenario: The rest of the actuator needs a token
    When the client sends a GET request to "/actuator/metrics"
    Then the response is a problem with status 401
    When "Ana Lopez" sends a GET request to "/actuator/metrics"
    Then the response status is 200

  @negative @security
  Scenario Outline: The endpoints that show internal configuration are not exposed at all
    When "Ana Lopez" sends a GET request to "<path>"
    Then the response is a problem with status 404

    Examples:
      | path                  |
      | /actuator/env         |
      | /actuator/beans       |
      | /actuator/configprops |
      | /actuator/heapdump    |

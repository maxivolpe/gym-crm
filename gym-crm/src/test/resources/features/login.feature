@login
Feature: Login
  A registered user logs in with username and password (sent in the body, never in the URL)
  and receives a Bearer JWT. Credentials are never revealed by the error, and three failed
  attempts lock the account for five minutes.

  Background:
    Given a trainee "Ana Lopez" is registered

  # ----------------------------------------------------------------- success

  @positive
  Scenario: Valid credentials return a Bearer token
    When "Ana Lopez" logs in with the generated password
    Then the response status is 200
    And the response contains a login token
    And the response carries a transaction id
    And the token can be used to read the profile of "Ana Lopez"

  @positive
  Scenario: A trainer can log in too
    Given a trainer "Carlos Diaz" is registered with specialization "YOGA"
    When "Carlos Diaz" logs in with the generated password
    Then the response status is 200
    And the response contains a login token

  # ----------------------------------------------------------------- rejection

  @negative
  Scenario: A wrong password is rejected
    When "Ana Lopez" logs in with the password "not-the-password"
    Then the response is a problem with status 401
    And the response contains no token
    And the response carries a transaction id

  @negative
  Scenario: An unknown username is rejected
    When someone logs in as "nobody.here" with the password "whatever"
    Then the response is a problem with status 401
    And the response contains no token

  @negative @security
  Scenario: The error does not reveal whether the username exists
    When "Ana Lopez" logs in with the password "wrong-password"
    And the error detail is noted
    And someone logs in as "nobody.here" with the password "wrong-password"
    Then the response is a problem with status 401
    And the error detail is the same as the one noted

  @negative
  Scenario Outline: A login request with missing or blank credentials is rejected
    When the client sends a POST request to "/api/auth/login" with the JSON body:
      """
      <body>
      """
    Then the response is a problem with status 400

    Examples:
      | body                              |
      | {}                                |
      | {"username":"Ana.Lopez"}          |
      | {"password":"secret"}             |
      | {"username":"","password":""}     |
      | {"username":"Ana.Lopez","password":"   "} |
      | this is not json                  |

  @negative @security
  Scenario: Credentials in the URL are not accepted
    When the client sends a GET request to "/api/auth/login?username=Ana.Lopez&password=secret"
    Then the response status is 401

  # ----------------------------------------------------------------- brute force

  @negative @security @brute-force
  Scenario: Three failed attempts lock the account, even for the right password
    Given "Ana Lopez" has failed to log in 3 times
    When "Ana Lopez" logs in with the generated password
    Then the response is a problem with status 429
    And the response says when to retry
    And the response contains no token

  @negative @security @brute-force
  Scenario: The lock lasts five minutes
    Given "Ana Lopez" has failed to log in 3 times
    When 4 minutes go by
    And "Ana Lopez" logs in with the generated password
    Then the response is a problem with status 429
    When 2 minutes go by
    And "Ana Lopez" logs in with the generated password
    Then the response status is 200

  @positive @security @brute-force
  Scenario: A successful login clears the failed attempts
    Given "Ana Lopez" has failed to log in 2 times
    When "Ana Lopez" logs in with the generated password
    Then the response status is 200
    When "Ana Lopez" has failed to log in 2 times
    Then "Ana Lopez" can log in with the generated password

  @security @brute-force
  Scenario: The lock of one user does not affect the others
    Given a trainer "Carlos Diaz" is registered with specialization "YOGA"
    And "Ana Lopez" has failed to log in 3 times
    When "Carlos Diaz" logs in with the generated password
    Then the response status is 200

@password
Feature: Change password
  A logged-in user changes their own password by proving the current one. The new password
  is stored hashed, the old one stops working, and guessing the current one is rate-limited.

  Background:
    Given a trainee "Ana Lopez" is registered

  @positive
  Scenario: The new password works and the old one stops working
    When "Ana Lopez" changes their password to "N3wPassword-2026"
    Then the response status is 200
    When "Ana Lopez" logs in with the password "N3wPassword-2026"
    Then the response status is 200
    When "Ana Lopez" logs in with the generated password
    Then the response is a problem with status 401

  @positive @security
  Scenario: Neither the old nor the new password reaches the logs
    When "Ana Lopez" changes their password to "N3wPassword-2026"
    Then the response status is 200
    And the application logs do not contain the password of "Ana Lopez"
    And the application logs do not contain the text "N3wPassword-2026"

  @negative
  Scenario: A wrong current password is rejected and nothing changes
    When "Ana Lopez" changes their password from "not-my-password" to "N3wPassword-2026"
    Then the response is a problem with status 401
    When "Ana Lopez" logs in with the generated password
    Then the response status is 200

  @negative
  Scenario Outline: A request with missing or blank fields is rejected
    When "Ana Lopez" sends a PUT request to "/api/auth/password" with the JSON body:
      """
      <body>
      """
    Then the response is a problem with status 400

    Examples:
      | body                                                                   |
      | {}                                                                     |
      | {"username":"{Ana Lopez}","oldPassword":"x"}                           |
      | {"username":"{Ana Lopez}","newPassword":"y"}                           |
      | {"oldPassword":"x","newPassword":"y"}                                  |
      | {"username":"{Ana Lopez}","oldPassword":"x","newPassword":"   "}       |
      | this is not json                                                       |

  @negative @security
  Scenario: A user cannot change the password of someone else
    Given a trainee "Bea Soto" is registered
    When "Ana Lopez" sends a PUT request to "/api/auth/password" with the JSON body:
      """
      {"username":"{Bea Soto}","oldPassword":"x","newPassword":"N3wPassword-2026"}
      """
    Then the response is a problem with status 403

  @negative @security @brute-force
  Scenario: Guessing the current password is rate-limited
    Given "Ana Lopez" has failed to change their password 3 times
    When "Ana Lopez" changes their password to "N3wPassword-2026"
    Then the response is a problem with status 429
    And the response says when to retry

@activation
Feature: Activate and deactivate a profile
  Trainees and trainers can switch their own profile between active and inactive. The change
  is not idempotent on purpose: asking for the state the profile already has is a conflict.

  Background:
    Given a trainee "Ana Lopez" is registered
    And a trainer "Carlos Diaz" is registered with specialization "YOGA"

  @positive @trainee
  Scenario: A trainee deactivates and reactivates their profile
    When "Ana Lopez" sets their own active status to false
    Then the response status is 200
    When "Ana Lopez" views their own profile
    Then the response field "$.isActive" is "false"
    When "Ana Lopez" sets their own active status to true
    Then the response status is 200
    When "Ana Lopez" views their own profile
    Then the response field "$.isActive" is "true"

  @positive @trainer
  Scenario: A trainer deactivates and reactivates their profile
    When "Carlos Diaz" sets their own active status to false
    Then the response status is 200
    When "Carlos Diaz" views their own profile
    Then the response field "$.isActive" is "false"
    When "Carlos Diaz" sets their own active status to true
    Then the response status is 200

  @positive @security
  Scenario: A deactivated account can still log in, so it can reactivate itself
    Given "Ana Lopez" sets their own active status to false
    When "Ana Lopez" logs in with the generated password
    Then the response status is 200

  @negative @trainee
  Scenario: Deactivating a profile that is already inactive is a conflict
    Given "Ana Lopez" sets their own active status to false
    When "Ana Lopez" sets their own active status to false
    Then the response is a problem with status 409
    When "Ana Lopez" views their own profile
    Then the response field "$.isActive" is "false"

  @negative @trainee
  Scenario: Activating a profile that is already active is a conflict
    When "Ana Lopez" sets their own active status to true
    Then the response is a problem with status 409

  @negative @trainer
  Scenario: A trainer that is already active cannot be activated again
    When "Carlos Diaz" sets their own active status to true
    Then the response is a problem with status 409

  @negative
  Scenario Outline: A status change without a valid body is rejected
    When "Ana Lopez" sends a PATCH request to "/api/trainees/{Ana Lopez}/status" with the JSON body:
      """
      <body>
      """
    Then the response is a problem with status 400

    Examples:
      | body                    |
      | {}                      |
      | {"isActive":"maybe"}    |
      | {"isActive":null}       |
      | not json                |

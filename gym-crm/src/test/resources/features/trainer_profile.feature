@trainer-profile
Feature: Trainer profile
  A trainer can read and update their own profile. The specialization is read-only:
  it is chosen at registration and never changes.

  Background:
    Given a trainer "Carlos Diaz" is registered with specialization "YOGA"

  # ------------------------------------------------------------------ read

  @get-trainer
  Rule: GET /api/trainers/{username} - a trainer reads their own profile

  @positive
  Scenario: A trainer reads their own profile
    When "Carlos Diaz" views their own profile
    Then the response status is 200
    And the response field "$.firstName" is "Carlos"
    And the response field "$.specialization" is "YOGA"
    And the response field "$.isActive" is "true"
    And the response list "$.traineesList" has 0 items

  @negative @security
  Scenario: A trainee cannot read a trainer's profile
    Given a trainee "Ana Lopez" is registered
    When "Ana Lopez" sends a GET request to "/api/trainers/{Carlos Diaz}"
    Then the response is a problem with status 403

  # ------------------------------------------------------------------ update

  @update-trainer
  Rule: PUT /api/trainers/{username} - a trainer updates their own profile

  @positive
  Scenario: A trainer updates their own name
    When "Carlos Diaz" updates their own profile with the JSON body:
      """
      {"firstName":"Carlitos","lastName":"Diaz","isActive":true}
      """
    Then the response status is 200
    And the response field "$.username" is the username of "Carlos Diaz"
    And the response field "$.firstName" is "Carlitos"
    When "Carlos Diaz" views their own profile
    Then the response field "$.firstName" is "Carlitos"

  @positive
  Scenario: The specialization cannot be changed through the update
    When "Carlos Diaz" updates their own profile with the JSON body:
      """
      {"firstName":"Carlos","lastName":"Diaz","specialization":"ZUMBA","isActive":true}
      """
    Then the response status is 200
    When "Carlos Diaz" views their own profile
    Then the response field "$.specialization" is "YOGA"

  @negative
  Scenario Outline: An update with invalid data is rejected and changes nothing
    When "Carlos Diaz" updates their own profile with the JSON body:
      """
      <body>
      """
    Then the response is a problem with status 400
    When "Carlos Diaz" views their own profile
    Then the response field "$.firstName" is "Carlos"

    Examples:
      | body                                                |
      | {"firstName":"","lastName":"Diaz","isActive":true}  |
      | {"firstName":"Carlitos","lastName":"","isActive":true} |
      | {"lastName":"Diaz","isActive":true}                 |
      | {"firstName":"Carlitos","lastName":"Diaz"}          |
      | this is not json                                    |

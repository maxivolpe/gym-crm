@trainee-profile
Feature: Trainee profile
  A trainee can read, update and delete their own profile. A profile never
  reveals the password, and nobody else can touch it.

  Background:
    Given a trainee "Ana Lopez" is registered

  # ------------------------------------------------------------------ read

  @get-trainee
  Rule: GET /api/trainees/{username} - a trainee reads their own profile

  @positive
  Scenario: A trainee reads their own profile
    When "Ana Lopez" views their own profile
    Then the response status is 200
    And the response field "$.firstName" is "Ana"
    And the response field "$.isActive" is "true"
    And the response list "$.trainersList" has 0 items
    And the response carries a transaction id

  @positive @security
  Scenario: The profile never contains the password or its hash
    When "Ana Lopez" views their own profile
    Then the response status is 200
    And the response body does not contain "password"

  @negative @security
  Scenario: A profile that does not exist answers like one that belongs to someone else
    When "Ana Lopez" sends a GET request to "/api/trainees/nobody.here"
    Then the response is a problem with status 403

  # ------------------------------------------------------------------ update

  @update-trainee
  Rule: PUT /api/trainees/{username} - a trainee updates their own profile

  @positive
  Scenario: A trainee updates their own profile
    When "Ana Lopez" updates their own profile with the JSON body:
      """
      {"firstName":"Anita","lastName":"Lopez","dateOfBirth":"1995-04-12","address":"Calle Falsa 123","isActive":true}
      """
    Then the response status is 200
    And the response field "$.username" is the username of "Ana Lopez"
    And the response field "$.firstName" is "Anita"
    And the response field "$.address" is "Calle Falsa 123"
    When "Ana Lopez" views their own profile
    Then the response field "$.firstName" is "Anita"
    And the response field "$.dateOfBirth" is "1995-04-12"

  @negative
  Scenario Outline: An update with invalid data is rejected and changes nothing
    When "Ana Lopez" updates their own profile with the JSON body:
      """
      <body>
      """
    Then the response is a problem with status 400
    When "Ana Lopez" views their own profile
    Then the response field "$.firstName" is "Ana"

    Examples:
      | body                                                      |
      | {"firstName":"","lastName":"Lopez","isActive":true}       |
      | {"firstName":"Anita","lastName":"","isActive":true}       |
      | {"lastName":"Lopez","isActive":true}                      |
      | {"firstName":"Anita","lastName":"Lopez"}                  |
      | {"firstName":"Anita","lastName":"Lopez","isActive":true,"dateOfBirth":"yesterday"} |
      | this is not json                                          |

  # ------------------------------------------------------------------ delete

  @delete-trainee
  Rule: DELETE /api/trainees/{username} - a trainee deletes their own profile

  @positive
  Scenario: A trainee deletes their own profile and can no longer log in
    When "Ana Lopez" deletes their own profile
    Then the response status is 200
    When "Ana Lopez" logs in with the generated password
    Then the response is a problem with status 401

  # El token sigue siendo valido hasta que vence (no se consulta la base en cada request), asi que el segundo DELETE
  # llega al servicio, que ya no encuentra el perfil: es un hard delete.
  @negative
  Scenario: Deleting a profile twice reports that it no longer exists
    Given "Ana Lopez" deletes their own profile
    When "Ana Lopez" deletes their own profile
    Then the response is a problem with status 404

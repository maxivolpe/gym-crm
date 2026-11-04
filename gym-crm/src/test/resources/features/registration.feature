@registration
Feature: Profile registration
  Anyone can create a trainee or a trainer profile without being logged in.
  The service generates the username and a random password, returns them once
  together with a JWT, and rejects any data that is missing or invalid.

  # ------------------------------------------------------------------ trainee

  @trainee @positive
  Scenario: A new trainee receives generated credentials and a token
    When a trainee registers with first name "Ana" and last name "Lopez"
    Then the response status is 201
    And the username is "Ana" and "Lopez" joined by a dot
    And the generated password has 10 alphanumeric characters
    And the response contains a registration token
    And the response has the header "Location"
    And the response carries a transaction id

  @trainee @positive
  Scenario: The credentials returned by the registration really work
    When a trainee registers with first name "Ana" and last name "Lopez"
    Then "Ana Lopez" can log in with the generated password

  @trainee @positive
  Scenario: Optional data is accepted
    When a trainee registers with first name "Ana", last name "Lopez", birth date "1995-04-12" and address "Calle Falsa 123"
    Then the response status is 201

  @trainee @positive
  Scenario: Two trainees with the same name get different usernames
    Given a trainee "Ana Lopez" is registered
    When a trainee registers with first name "Ana" and last name "Lopez"
    Then the response status is 201
    And the username is the one of "Ana Lopez" followed by the serial number 1

  @trainee @positive
  Scenario: Names at the length limit are accepted
    When a trainee registers with a last name of 100 characters
    Then the response status is 201

  @trainee @negative
  Scenario Outline: A trainee registration without a valid name is rejected
    When a trainee registers with first name "<first name>" and last name "<last name>"
    Then the response is a problem with status 400
    And the problem reports the invalid field "<field>"
    And the response carries a transaction id

    Examples:
      | first name | last name | field     |
      |            | Lopez     | firstName |
      | Ana        |           | lastName  |

  @trainee @negative
  Scenario: A name made only of spaces is rejected
    When a trainee registers with first name "   " and last name "Lopez"
    Then the response is a problem with status 400
    And the problem reports the invalid field "firstName"

  @trainee @negative
  Scenario: A first name longer than 100 characters is rejected
    When a trainee registers with a first name of 101 characters
    Then the response is a problem with status 400
    And the problem reports the invalid field "firstName"

  @trainee @negative
  Scenario: A last name longer than 100 characters is rejected
    When a trainee registers with a last name of 101 characters
    Then the response is a problem with status 400
    And the problem reports the invalid field "lastName"

  @trainee @negative
  Scenario Outline: A malformed trainee registration is rejected
    When the client sends a POST request to "/api/trainees" with the JSON body:
      """
      <body>
      """
    Then the response is a problem with status 400
    And the response carries a transaction id

    Examples:
      | body                                                                 |
      | {}                                                                   |
      | {"firstName":"Ana"}                                                  |
      | {"lastName":"Lopez"}                                                 |
      | {"firstName":"Ana","lastName":"Lopez","dateOfBirth":"12/04/1995"}    |
      | {"firstName":"Ana","lastName":"Lopez" this is not json               |
      | []                                                                   |

  @trainee @negative
  Scenario: A registration that is not JSON is rejected
    When the client sends a POST request to "/api/trainees" with the plain text body "firstName=Ana&lastName=Lopez"
    Then the response is a problem with status 415

  # ------------------------------------------------------------------ trainer

  @trainer @positive
  Scenario: A new trainer receives generated credentials and a token
    When a trainer registers with first name "Carlos", last name "Diaz" and specialization "YOGA"
    Then the response status is 201
    And the username is "Carlos" and "Diaz" joined by a dot
    And the generated password has 10 alphanumeric characters
    And the response contains a registration token
    And the response has the header "Location"

  @trainer @positive
  Scenario Outline: A trainer can register with any specialization of the catalog
    When a trainer registers with first name "Carlos", last name "Diaz" and specialization "<specialization>"
    Then the response status is 201

    Examples:
      | specialization |
      | FITNESS        |
      | YOGA           |
      | ZUMBA          |
      | STRETCHING     |
      | RESISTANCE     |
      | CARDIO         |

  @trainer @positive
  Scenario: Trainees and trainers share the same username space
    Given a trainee "Ana Lopez" is registered
    When a trainer registers with first name "Ana", last name "Lopez" and specialization "YOGA"
    Then the response status is 201
    And the username is the one of "Ana Lopez" followed by the serial number 1

  @trainer @negative
  Scenario: A trainer with a specialization that is not in the catalog is rejected
    When a trainer registers with first name "Carlos", last name "Diaz" and specialization "JUGGLING"
    Then the response status is 404
    And the response carries a transaction id

  @trainer @negative
  Scenario Outline: A trainer registration with missing data is rejected
    When a trainer registers with first name "<first name>", last name "<last name>" and specialization "<specialization>"
    Then the response is a problem with status 400
    And the problem reports the invalid field "<field>"

    Examples:
      | first name | last name | specialization | field          |
      |            | Diaz      | YOGA           | firstName      |
      | Carlos     |           | YOGA           | lastName       |
      | Carlos     | Diaz      |                | specialization |

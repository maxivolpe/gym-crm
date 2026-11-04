@security @permissions
Feature: Permissions
  Being logged in is not enough: every endpoint that works on a profile only answers to the owner of that
  profile. Anyone else, trainee or trainer, gets a 403 even when the request is otherwise perfectly valid.

  Background:
    Given a trainee "Ana Lopez" is registered
    And a trainee "Bea Soto" is registered
    And a trainer "Lucia Garcia" is registered with specialization "YOGA"
    And a trainer "Marco Ruiz" is registered with specialization "ZUMBA"

  @negative
  Scenario Outline: Reading or deleting the profile of someone else is forbidden
    When "<caller>" sends a <method> request to "<path>"
    Then the response is a problem with status 403

    Examples: a trainee against other trainees and trainers
      | caller       | method | path                                       |
      | Ana Lopez    | GET    | /api/trainees/{Bea Soto}                   |
      | Ana Lopez    | DELETE | /api/trainees/{Bea Soto}                   |
      | Ana Lopez    | GET    | /api/trainees/{Bea Soto}/trainings         |
      | Ana Lopez    | GET    | /api/trainees/{Bea Soto}/unassigned-trainers |
      | Ana Lopez    | GET    | /api/trainers/{Lucia Garcia}               |
      | Ana Lopez    | GET    | /api/trainers/{Lucia Garcia}/trainings     |

    Examples: a trainer against trainees and other trainers
      | caller       | method | path                                       |
      | Lucia Garcia | GET    | /api/trainers/{Marco Ruiz}                 |
      | Lucia Garcia | GET    | /api/trainers/{Marco Ruiz}/trainings       |
      | Lucia Garcia | GET    | /api/trainees/{Ana Lopez}                  |
      | Lucia Garcia | DELETE | /api/trainees/{Ana Lopez}                  |
      | Lucia Garcia | GET    | /api/trainees/{Ana Lopez}/trainings        |
      | Lucia Garcia | GET    | /api/trainees/{Ana Lopez}/unassigned-trainers |

  @negative
  Scenario Outline: Changing the profile of someone else is forbidden
    When "<caller>" sends a <method> request to "<path>" with the JSON body '<body>'
    Then the response is a problem with status 403

    Examples: a trainee against other trainees and trainers
      | caller       | method | path                                | body                                                  |
      | Ana Lopez    | PUT    | /api/trainees/{Bea Soto}            | {"firstName":"Hacked","lastName":"Soto","isActive":true} |
      | Ana Lopez    | PATCH  | /api/trainees/{Bea Soto}/status     | {"isActive":false}                                    |
      | Ana Lopez    | PUT    | /api/trainees/{Bea Soto}/trainers   | {"trainersList":[]}                                   |
      | Ana Lopez    | PUT    | /api/trainers/{Lucia Garcia}        | {"firstName":"Hacked","lastName":"Garcia","isActive":true} |
      | Ana Lopez    | PATCH  | /api/trainers/{Lucia Garcia}/status | {"isActive":false}                                    |

    Examples: a trainer against trainees and other trainers
      | caller       | method | path                                | body                                                  |
      | Lucia Garcia | PUT    | /api/trainers/{Marco Ruiz}          | {"firstName":"Hacked","lastName":"Ruiz","isActive":true} |
      | Lucia Garcia | PATCH  | /api/trainers/{Marco Ruiz}/status   | {"isActive":false}                                    |
      | Lucia Garcia | PUT    | /api/trainees/{Ana Lopez}           | {"firstName":"Hacked","lastName":"Lopez","isActive":true} |
      | Lucia Garcia | PATCH  | /api/trainees/{Ana Lopez}/status    | {"isActive":false}                                    |
      | Lucia Garcia | PUT    | /api/trainees/{Ana Lopez}/trainers  | {"trainersList":[]}                                   |

  @negative
  Scenario: A rejected attempt leaves the profile of the other person untouched
    When "Ana Lopez" sends a PUT request to "/api/trainees/{Bea Soto}" with the JSON body:
      """
      {"firstName":"Hacked","lastName":"Soto","isActive":false}
      """
    And "Ana Lopez" sends a PATCH request to "/api/trainees/{Bea Soto}/status" with the JSON body:
      """
      {"isActive":false}
      """
    And "Ana Lopez" sends a DELETE request to "/api/trainees/{Bea Soto}"
    And "Bea Soto" views their own profile
    Then the response status is 200
    And the response field "$.firstName" is "Bea"
    And the response field "$.isActive" is "true"

  @negative
  Scenario: Nobody can schedule a training for a trainee who is not part of it
    When "Ana Lopez" schedules a training "Not allowed" on "2026-03-10" between trainee "Bea Soto" and trainer "Lucia Garcia" lasting 30 minutes
    Then the response is a problem with status 403

  @negative
  Scenario: A user cannot change the password of someone else even with the right current password
    When "Ana Lopez" sends a PUT request to "/api/auth/password" with the JSON body:
      """
      {"username":"{Bea Soto}","oldPassword":"{Bea Soto}","newPassword":"N3wPassword-2026"}
      """
    Then the response is a problem with status 403

  # Existe o no existe, la respuesta es la misma: un 404 le diria a un curioso que usernames hay registrados.
  @negative @edge
  Scenario Outline: A username that does not exist answers exactly like one that belongs to someone else
    When "Ana Lopez" sends a GET request to "<path>"
    Then the response is a problem with status 403

    Examples:
      | path                              |
      | /api/trainees/nobody.at.all       |
      | /api/trainers/nobody.at.all       |
      | /api/trainees/nobody.at.all/trainings |

  # Con su propio username, un trainee llega hasta el servicio, que no encuentra un trainer con ese username: no hay datos que
  # exponer y tampoco se le concede nada por tener un token valido.
  @negative @edge
  Scenario: A trainee gets nothing out of the trainer endpoints even under their own username
    When "Ana Lopez" sends a GET request to "/api/trainers/{Ana Lopez}"
    Then the response is a problem with status 404

@trainings
Feature: Trainings
  A training is scheduled by one of the two people who take part in it. Its type is the specialization of
  the trainer, scheduling it makes the trainer one of the trainee's trainers, and both can list their
  trainings with filters.

  Background:
    Given a trainee "Ana Lopez" is registered
    And a trainer "Lucia Garcia" is registered with specialization "YOGA"
    And a trainer "Marco Ruiz" is registered with specialization "ZUMBA"

  # ------------------------------------------------------------------ scheduling

  @add-training
  Rule: POST /api/trainings - a trainee or a trainer schedules a training

  @positive
  Scenario: A trainee schedules a training and it takes the type of the trainer
    When "Ana Lopez" schedules a training "Morning flow" on "2026-03-10" with "Lucia Garcia" lasting 60 minutes
    Then the response status is 200
    When "Ana Lopez" lists their trainings
    Then the response list "$" has 1 item
    And the response field "$[0].trainingName" is "Morning flow"
    And the response field "$[0].trainingDate" is "2026-03-10"
    And the response field "$[0].trainingType" is "YOGA"
    And the response field "$[0].trainingDuration" is "60"

  @positive
  Scenario: A trainer can schedule the training too, and both see it
    When "Lucia Garcia" schedules a training "Sunset stretch" on "2026-03-11" with "Ana Lopez" lasting 45 minutes
    Then the response status is 200
    When "Lucia Garcia" lists their trainings
    Then the response list "$" has 1 item
    And the response field "$[0].trainingName" is "Sunset stretch"
    And the response body contains "Ana Lopez"
    When "Ana Lopez" lists their trainings
    Then the response list "$" has 1 item
    And the response body contains "Lucia Garcia"

  @positive
  Scenario: Scheduling a training makes the trainer one of the trainee's trainers
    Given "Ana Lopez" lists the trainers not assigned to them
    And the response list "$[*].trainerUsername" contains the username of "Lucia Garcia"
    When "Ana Lopez" schedules a training "Morning flow" on "2026-03-10" with "Lucia Garcia" lasting 60 minutes
    And "Ana Lopez" lists the trainers not assigned to them
    Then the response list "$[*].trainerUsername" does not contain the username of "Lucia Garcia"
    And the response list "$[*].trainerUsername" contains the username of "Marco Ruiz"
    When "Ana Lopez" views their own profile
    Then the response list "$.trainersList" has 1 item

  @positive @boundary
  Scenario Outline: A duration inside the limits is accepted
    When "Ana Lopez" schedules a training "Limit case" on "2026-03-10" with "Lucia Garcia" lasting <minutes> minutes
    Then the response status is 200

    Examples: the shortest and the longest possible training
      | minutes |
      | 1       |
      | 1440    |

  @negative @boundary
  Scenario Outline: A duration outside the limits is rejected and nothing is scheduled
    When "Ana Lopez" schedules a training "Limit case" on "2026-03-10" with "Lucia Garcia" lasting <minutes> minutes
    Then the response is a problem with status 400
    When "Ana Lopez" lists their trainings
    Then the response list "$" has 0 items

    Examples: zero, negative and more than a day
      | minutes |
      | 0       |
      | -5      |
      | 1441    |

  @negative
  Scenario Outline: A request with invalid data is rejected
    When "Ana Lopez" sends a POST request to "/api/trainings" with the JSON body:
      """
      <body>
      """
    Then the response is a problem with status 400

    Examples:
      | body                                                                                                                  |
      | {"trainerUsername":"{Lucia Garcia}","trainingName":"X","trainingDate":"2026-03-10","trainingDuration":30}            |
      | {"traineeUsername":"{Ana Lopez}","trainingName":"X","trainingDate":"2026-03-10","trainingDuration":30}               |
      | {"traineeUsername":"{Ana Lopez}","trainerUsername":"{Lucia Garcia}","trainingDate":"2026-03-10","trainingDuration":30} |
      | {"traineeUsername":"{Ana Lopez}","trainerUsername":"{Lucia Garcia}","trainingName":" ","trainingDate":"2026-03-10","trainingDuration":30} |
      | {"traineeUsername":"{Ana Lopez}","trainerUsername":"{Lucia Garcia}","trainingName":"X","trainingDuration":30}         |
      | {"traineeUsername":"{Ana Lopez}","trainerUsername":"{Lucia Garcia}","trainingName":"X","trainingDate":"tomorrow","trainingDuration":30} |
      | {"traineeUsername":"{Ana Lopez}","trainerUsername":"{Lucia Garcia}","trainingName":"X","trainingDate":"2026-03-10"}  |
      | this is not json                                                                                                      |

  @negative
  Scenario: A trainer that does not exist is reported as not found
    When "Ana Lopez" schedules a training "Ghost class" on "2026-03-10" between trainee "Ana Lopez" and trainer "Nadie Existe" lasting 30 minutes
    Then the response is a problem with status 404
    When "Ana Lopez" lists their trainings
    Then the response list "$" has 0 items

  @negative
  Scenario: A trainee that does not exist is reported as not found
    When "Lucia Garcia" schedules a training "Ghost class" on "2026-03-10" between trainee "Nadie Existe" and trainer "Lucia Garcia" lasting 30 minutes
    Then the response is a problem with status 404

  @negative @security
  Scenario: Someone who takes no part in the training cannot schedule it
    Given a trainee "Bea Soto" is registered
    When "Bea Soto" schedules a training "Not mine" on "2026-03-10" between trainee "Ana Lopez" and trainer "Lucia Garcia" lasting 30 minutes
    Then the response is a problem with status 403
    When "Ana Lopez" lists their trainings
    Then the response list "$" has 0 items

  @negative @security
  Scenario: Another trainer cannot schedule a training between two other people either
    When "Marco Ruiz" schedules a training "Not mine" on "2026-03-10" between trainee "Ana Lopez" and trainer "Lucia Garcia" lasting 30 minutes
    Then the response is a problem with status 403

  # ------------------------------------------------------------------ listing

  @list-trainee-trainings
  Rule: GET /api/trainees/{username}/trainings - a trainee filters their trainings by period, trainer and type

    Background:
      Given "Ana Lopez" has scheduled a training "Flow one" on "2026-03-05" with "Lucia Garcia" lasting 60 minutes
      And "Ana Lopez" has scheduled a training "Dance one" on "2026-03-15" with "Marco Ruiz" lasting 45 minutes
      And "Ana Lopez" has scheduled a training "Flow two" on "2026-04-02" with "Lucia Garcia" lasting 30 minutes

    @positive
    Scenario Outline: The filters narrow the list down
      When "Ana Lopez" lists their trainings filtered by "<filters>"
      Then the response status is 200
      And the response list "$" has <count> items

      Examples: no filter, one filter and a combination of them
        | filters                                | count |
        |                                        | 3     |
        | periodFrom=2026-03-10                  | 2     |
        | periodTo=2026-03-10                    | 1     |
        | periodFrom=2026-03-05&periodTo=2026-03-15 | 2  |
        | trainerName=lucia%20garcia             | 2     |
        | trainerName=MARCO%20RUIZ               | 1     |
        | trainingType=ZUMBA                     | 1     |
        | trainingType=YOGA&periodFrom=2026-04-01 | 1   |

      Examples: filters that match nothing
        | filters                                | count |
        | trainerName=lucia%20garcia&trainingType=ZUMBA | 0 |
        | trainingType=PILATES                   | 0     |
        | periodFrom=2027-01-01                  | 0     |
        | periodFrom=2026-04-01&periodTo=2026-03-01 | 0  |

    @positive
    Scenario: The trainings come ordered by date
      When "Ana Lopez" lists their trainings
      Then the response field "$[0].trainingName" is "Flow one"
      And the response field "$[1].trainingName" is "Dance one"
      And the response field "$[2].trainingName" is "Flow two"

    @negative
    Scenario Outline: A date that is not in ISO format is rejected
      When "Ana Lopez" lists their trainings filtered by "<filters>"
      Then the response is a problem with status 400

      Examples:
        | filters                |
        | periodFrom=yesterday   |
        | periodTo=10/03/2026    |
        | periodFrom=2026-13-45  |

  @list-trainer-trainings
  Rule: GET /api/trainers/{username}/trainings - a trainer filters their trainings by period and trainee

    Background:
      Given a trainee "Bea Soto" is registered
      And "Lucia Garcia" has scheduled a training "Flow one" on "2026-03-05" with "Ana Lopez" lasting 60 minutes
      And "Lucia Garcia" has scheduled a training "Flow two" on "2026-03-20" with "Bea Soto" lasting 30 minutes

    @positive
    Scenario Outline: The filters narrow the list down
      When "Lucia Garcia" lists their trainings filtered by "<filters>"
      Then the response status is 200
      And the response list "$" has <count> items

      Examples:
        | filters                         | count |
        |                                 | 2     |
        | traineeName=ana%20lopez         | 1     |
        | traineeName=BEA%20SOTO          | 1     |
        | periodFrom=2026-03-10           | 1     |
        | periodTo=2026-03-10             | 1     |
        | traineeName=ana%20lopez&periodFrom=2026-03-10 | 0 |

    @negative @security
    Scenario: A trainer never sees the trainings of another trainer
      When "Marco Ruiz" lists their trainings
      Then the response list "$" has 0 items

  # Sin Background propio: los escenarios de abajo parten solo del Background del feature, no de los trainings de arriba.
  Rule: The training types and the trainers a trainee can choose from

  @positive @training-types
  Scenario: The training types are the constant catalog
    When "Ana Lopez" lists the training types
    Then the response status is 200
    And the response list "$" has 6 items
    And the response list "$[*].trainingType" contains "YOGA"
    And the response list "$[*].trainingType" contains "ZUMBA"

  @positive @unassigned-trainers
  Scenario: Inactive trainers are not offered to a trainee
    Given "Marco Ruiz" sets their own active status to false
    When "Ana Lopez" lists the trainers not assigned to them
    Then the response list "$[*].trainerUsername" contains the username of "Lucia Garcia"
    And the response list "$[*].trainerUsername" does not contain the username of "Marco Ruiz"

  @positive @update-trainee-trainers
  Scenario: The trainers of a trainee are replaced by the new list
    When "Ana Lopez" replaces their trainers with "Lucia Garcia, Marco Ruiz"
    Then the response status is 200
    And the response list "$" has 2 items
    When "Ana Lopez" replaces their trainers with "Marco Ruiz"
    Then the response list "$" has 1 item
    And the response list "$[*].trainerUsername" contains the username of "Marco Ruiz"
    When "Ana Lopez" views their own profile
    Then the response list "$.trainersList" has 1 item

  @positive @edge @update-trainee-trainers
  Scenario: A trainee can end up with no trainers at all
    Given "Ana Lopez" replaces their trainers with "Lucia Garcia"
    When "Ana Lopez" replaces their trainers with ""
    Then the response status is 200
    And the response list "$" has 0 items

  @negative @update-trainee-trainers
  Scenario: A trainer that does not exist leaves the list as it was
    Given "Ana Lopez" replaces their trainers with "Lucia Garcia"
    When "Ana Lopez" replaces their trainers with "Marco Ruiz, Nadie Existe"
    Then the response is a problem with status 404
    When "Ana Lopez" views their own profile
    Then the response list "$.trainersList" has 1 item
    And the response list "$.trainersList[*].trainerUsername" contains the username of "Lucia Garcia"

  @negative @update-trainee-trainers
  Scenario Outline: A request to replace the trainers without a valid list is rejected
    When "Ana Lopez" sends a PUT request to "/api/trainees/{Ana Lopez}/trainers" with the JSON body:
      """
      <body>
      """
    Then the response is a problem with status 400

    Examples:
      | body                              |
      | {}                                |
      | {"trainersList":null}             |
      | {"trainersList":[{}]}             |
      | {"trainersList":[null]}           |
      | this is not json                  |

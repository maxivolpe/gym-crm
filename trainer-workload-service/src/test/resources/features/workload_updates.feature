@workload-updates @messaging
Feature: Applying training announcements
  gym-crm no longer calls this service over HTTP: every time a training is scheduled (ADD) or cancelled (DELETE)
  it leaves an announcement in a queue, and this service applies it to the trainer's monthly totals. These scenarios
  publish real messages to a real broker and read the outcome through the query API, as any client would.

  # ------------------------------------------------------------------ scheduling trainings

  @positive
  Scenario: The first announcement of a trainer creates their summary
    When gym-crm announces that "Carlos Diaz" trained for 60 minutes on "2026-10-16"
    And a reader asks for the workload of "Carlos Diaz"
    Then the response status is 200
    And the response field "$.trainerUsername" is the username of "Carlos Diaz"
    And the response field "$.trainerFirstName" is "Carlos"
    And the response field "$.trainerStatus" is "true"
    And the response list "$.years" has 1 item
    And the response field "$.years[0].year" is "2026"
    And the response list "$.years[0].months" has 1 item
    And the response field "$.years[0].months[0].month" is "10"
    And the response field "$.years[0].months[0].trainingSummaryDuration" is "60"

  @positive
  Scenario: Trainings of the same month add up
    When gym-crm announces that "Carlos Diaz" trained for 60 minutes on "2026-10-16"
    And gym-crm announces that "Carlos Diaz" trained for 45 minutes on "2026-10-30"
    And a reader asks for the workload of "Carlos Diaz" in the year 2026 and month 10
    Then the response status is 200
    And the response field "$.trainingSummaryDuration" is "105"

  @positive
  Scenario: Months and years are kept apart and listed from the oldest to the newest
    When gym-crm announces for "Carlos Diaz", in order:
      | date       | minutes | action |
      | 2027-01-05 | 30      | ADD    |
      | 2026-12-20 | 45      | ADD    |
      | 2026-03-02 | 60      | ADD    |
    And a reader asks for the workload of "Carlos Diaz"
    Then the response list "$.years" has 2 items
    And the response field "$.years[0].year" is "2026"
    And the response list "$.years[0].months" has 2 items
    And the response field "$.years[0].months[0].month" is "3"
    And the response field "$.years[0].months[0].trainingSummaryDuration" is "60"
    And the response field "$.years[0].months[1].month" is "12"
    And the response field "$.years[0].months[1].trainingSummaryDuration" is "45"
    And the response field "$.years[1].year" is "2027"
    And the response field "$.years[1].months[0].month" is "1"
    And the response field "$.years[1].months[0].trainingSummaryDuration" is "30"

  @positive @edge
  Scenario: The last day of a month and the first day of the next belong to different months
    When gym-crm announces that "Carlos Diaz" trained for 30 minutes on "2026-01-31"
    And gym-crm announces that "Carlos Diaz" trained for 45 minutes on "2026-02-01"
    And a reader asks for the workload of "Carlos Diaz" in the year 2026 and month 1
    Then the response field "$.trainingSummaryDuration" is "30"
    When a reader asks for the workload of "Carlos Diaz" in the year 2026 and month 2
    Then the response field "$.trainingSummaryDuration" is "45"

  @positive @edge
  Scenario: A leap day counts for February of its year
    When gym-crm announces that "Carlos Diaz" trained for 50 minutes on "2028-02-29"
    And a reader asks for the workload of "Carlos Diaz" in the year 2028 and month 2
    Then the response field "$.trainingSummaryDuration" is "50"

  @positive @edge
  Scenario Outline: Durations at the limits of the allowed range are accepted
    When gym-crm announces that "Carlos Diaz" trained for <minutes> minutes on "2026-10-16"
    And a reader asks for the workload of "Carlos Diaz" in the year 2026 and month 10
    Then the response field "$.trainingSummaryDuration" is "<minutes>"

    Examples: one minute and a whole day
      | minutes |
      | 1       |
      | 1440    |

  @positive
  Scenario: Every announcement brings the current data of the trainer, and the latest wins
    Given gym-crm announces that "Carlos Diaz" trained for 60 minutes on "2026-10-16"
    When gym-crm announces that "Carlos Diaz", now called "Charles Diaz" and inactive, trained for 30 minutes on "2026-10-17"
    And a reader asks for the workload of "Carlos Diaz"
    Then the response field "$.trainerFirstName" is "Charles"
    And the response field "$.trainerStatus" is "false"
    And the response field "$.years[0].months[0].trainingSummaryDuration" is "90"
    When a reader searches for the trainers named "Charles Diaz"
    Then the response list "$" has 1 item
    When a reader searches for the trainers named "Carlos Diaz"
    Then the response list "$" has 0 items

  @positive
  Scenario: Each trainer has their own totals
    When gym-crm announces that "Carlos Diaz" trained for 60 minutes on "2026-10-16"
    And gym-crm announces that "Ana Lopez" trained for 90 minutes on "2026-10-16"
    And a reader asks for the workload of "Carlos Diaz" in the year 2026 and month 10
    Then the response field "$.trainingSummaryDuration" is "60"
    When a reader asks for the workload of "Ana Lopez" in the year 2026 and month 10
    Then the response field "$.trainingSummaryDuration" is "90"

  # ------------------------------------------------------------------ cancelling trainings

  @positive
  Scenario: Cancelling a training takes its minutes off the month
    Given gym-crm announces that "Carlos Diaz" trained for 90 minutes on "2026-10-16"
    When gym-crm announces that the training of "Carlos Diaz" lasting 30 minutes on "2026-10-16" was cancelled
    And a reader asks for the workload of "Carlos Diaz" in the year 2026 and month 10
    Then the response field "$.trainingSummaryDuration" is "60"

  @positive @edge
  Scenario: A month left with no minutes disappears from the summary
    Given gym-crm announces that "Carlos Diaz" trained for 60 minutes on "2026-10-16"
    When gym-crm announces that the training of "Carlos Diaz" lasting 60 minutes on "2026-10-16" was cancelled
    And a reader asks for the workload of "Carlos Diaz"
    Then the response status is 200
    And the response list "$.years" has 0 items
    When a reader asks for the workload of "Carlos Diaz" in the year 2026 and month 10
    Then the response field "$.trainingSummaryDuration" is "0"

  @edge
  Scenario: Cancelling more than the month holds leaves it at zero, never negative, and warns
    Given gym-crm announces that "Carlos Diaz" trained for 30 minutes on "2026-10-16"
    When gym-crm announces that the training of "Carlos Diaz" lasting 100 minutes on "2026-10-16" was cancelled
    And a reader asks for the workload of "Carlos Diaz" in the year 2026 and month 10
    Then the response field "$.trainingSummaryDuration" is "0"
    And the application logs contain the text "DELETE de mas"

  @edge
  Scenario: Cancelling a training of a month with no minutes changes nothing
    Given gym-crm announces that "Carlos Diaz" trained for 60 minutes on "2026-10-16"
    When gym-crm announces that the training of "Carlos Diaz" lasting 30 minutes on "2026-11-02" was cancelled
    And a reader asks for the workload of "Carlos Diaz"
    Then the response list "$.years[0].months" has 1 item
    And the response field "$.years[0].months[0].month" is "10"
    And the response field "$.years[0].months[0].trainingSummaryDuration" is "60"

  @negative @edge
  Scenario: A cancellation for a trainer that was never announced is ignored, not turned into an empty summary
    When gym-crm announces that the training of "Carlos Diaz" lasting 30 minutes on "2026-10-16" was cancelled
    And a reader asks for the workload of "Carlos Diaz"
    Then the response is a problem with status 404
    And the application logs contain the text "se ignora"

  # ------------------------------------------------------------------ order and concurrency

  @positive
  Scenario: Announcements of one trainer are applied in the order they were published
    When gym-crm announces for "Carlos Diaz", in order:
      | date       | minutes | action |
      | 2026-10-16 | 60      | ADD    |
      | 2026-10-17 | 30      | ADD    |
      | 2026-10-18 | 45      | DELETE |
    And a reader asks for the workload of "Carlos Diaz" in the year 2026 and month 10
    Then the response field "$.trainingSummaryDuration" is "45"

  @positive @concurrency
  Scenario: Many announcements for several trainers, consumed in parallel, add up exactly
    When gym-crm announces 20 trainings of 10 minutes on "2026-10-16" for each of "Carlos Diaz, Ana Lopez, Bea Soto"
    And a reader asks for the workload of "Carlos Diaz" in the year 2026 and month 10
    Then the response field "$.trainingSummaryDuration" is "200"
    When a reader asks for the workload of "Ana Lopez" in the year 2026 and month 10
    Then the response field "$.trainingSummaryDuration" is "200"
    When a reader asks for the workload of "Bea Soto" in the year 2026 and month 10
    Then the response field "$.trainingSummaryDuration" is "200"

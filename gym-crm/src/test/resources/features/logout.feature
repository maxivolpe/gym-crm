@logout
Feature: Logout
  Logging out revokes the token that was used. That token stops working immediately;
  other sessions of the same user are not affected.

  Background:
    Given a trainee "Ana Lopez" is registered

  @positive
  Scenario: After logging out the token no longer works
    Given "Ana Lopez" views their own profile
    And the response status is 200
    When "Ana Lopez" logs out
    Then the response status is 204
    When "Ana Lopez" views their own profile
    Then the response is a problem with status 401

  @positive
  Scenario: Logging out ends only that session
    Given "Ana Lopez" has logged in again as "Ana Lopez (phone)"
    When "Ana Lopez (phone)" logs out
    Then the response status is 204
    When "Ana Lopez (phone)" views their own profile
    Then the response is a problem with status 401
    When "Ana Lopez" views their own profile
    Then the response status is 200

  @negative
  Scenario: A revoked token cannot log out again
    Given "Ana Lopez" logs out
    When "Ana Lopez" logs out
    Then the response is a problem with status 401

  @negative @security
  Scenario: Logging out without a token is rejected
    When the client sends a POST request to "/api/auth/logout"
    Then the response is a problem with status 401

  @negative @security
  Scenario: Logging out with a token that is not valid is rejected
    When someone reads the profile of "Ana Lopez" with a "malformed" token
    Then the response is a problem with status 401

  @negative
  Scenario: Logout is only available through POST and a GET does not revoke the token
    When "Ana Lopez" sends a GET request to "/api/auth/logout"
    Then the response is a problem with status 404
    When "Ana Lopez" views their own profile
    Then the response status is 200

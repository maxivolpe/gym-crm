@security @nfr
Feature: Authentication and transport security
  Non-functional requirements of the API: every endpoint but registration and login demands a valid Bearer
  token, tokens that are not genuine are refused, passwords are never kept in the clear, and the browser
  rules (CORS, caching, cookies) are the strict ones.

  Background:
    Given a trainee "Ana Lopez" is registered

  # ------------------------------------------------------------------ who needs a token

  @negative
  Scenario Outline: A protected endpoint without a token answers 401 and says how to authenticate
    When the client sends a <method> request to "<path>"
    Then the response is a problem with status 401
    And the response header "WWW-Authenticate" contains "Bearer"

    Examples:
      | method | path                                  |
      | GET    | /api/trainees/some.one                |
      | PUT    | /api/trainees/some.one                |
      | DELETE | /api/trainees/some.one                |
      | GET    | /api/trainees/some.one/trainings      |
      | GET    | /api/trainees/some.one/unassigned-trainers |
      | PUT    | /api/trainees/some.one/trainers       |
      | PATCH  | /api/trainees/some.one/status         |
      | GET    | /api/trainers/some.one                |
      | PUT    | /api/trainers/some.one                |
      | GET    | /api/trainers/some.one/trainings      |
      | PATCH  | /api/trainers/some.one/status         |
      | POST   | /api/trainings                        |
      | GET    | /api/training-types                   |
      | PUT    | /api/auth/password                    |
      | POST   | /api/auth/logout                      |
      | GET    | /actuator/metrics                     |

  @positive
  Scenario Outline: The public endpoints answer without a token
    When the client sends a <method> request to "<path>"
    Then the request is not blocked by authentication

    Examples:
      | method | path               |
      | POST   | /api/trainees      |
      | POST   | /api/trainers      |
      | POST   | /api/auth/login    |
      | GET    | /actuator/health   |
      | GET    | /actuator/info     |
      | GET    | /swagger-ui.html   |
      | GET    | /v3/api-docs       |

  @negative
  Scenario: An unknown path is not a way around authentication
    When the client sends a GET request to "/api/this-does-not-exist"
    Then the response is a problem with status 401

  # ------------------------------------------------------------------ tokens that are not genuine

  @negative
  Scenario Outline: A token that was not issued by this service is refused
    When someone reads the profile of "Ana Lopez" with a "<kind>" token
    Then the response is a problem with status 401

    Examples:
      | kind                   |
      | signed with another key |
      | unsigned               |
      | tampered               |
      | malformed              |

  @negative
  Scenario Outline: A credential that is not a Bearer token is refused
    When someone reads the profile of "Ana Lopez" with the authorization scheme "<scheme>"
    Then the response is a problem with status 401

    Examples:
      | scheme |
      | Token  |
      | Digest |
      | Basic  |

  @negative
  Scenario: Basic credentials do not work even with the right username and password
    When someone reads the profile of "Ana Lopez" with Basic credentials
    Then the response is a problem with status 401

  @positive
  Scenario Outline: The name of the Bearer scheme is not case sensitive
    When someone reads the profile of "Ana Lopez" with the authorization scheme "<scheme>"
    Then the response status is 200

    Examples:
      | scheme |
      | Bearer |
      | bearer |
      | BEARER |

  @negative @security
  Scenario: An expired token is refused and a new login gives a fresh one
    Given "Ana Lopez" views their own profile
    And the response status is 200
    When 29 minutes go by
    And 59 seconds go by
    And "Ana Lopez" views their own profile
    Then the response status is 200
    When 2 seconds go by
    And "Ana Lopez" views their own profile
    Then the response is a problem with status 401
    When "Ana Lopez" logs in with the generated password
    Then the response contains a login token

  # ------------------------------------------------------------------ passwords

  @positive
  Scenario: The password is stored as a salted BCrypt hash, never in the clear
    Then the stored password of "Ana Lopez" is a BCrypt hash different from the generated one

  @positive
  Scenario: Two users with the same password get different hashes
    Given a trainee "Bea Soto" is registered
    When "Ana Lopez" changes their password to "Same-Password-2026"
    And "Bea Soto" changes their password to "Same-Password-2026"
    Then the stored password of "Ana Lopez" is a BCrypt hash different from the generated one
    And the stored password of "Bea Soto" is a BCrypt hash different from the generated one

  @positive
  Scenario: No response ever carries a password
    When "Ana Lopez" logs in with the generated password
    Then the response body does not contain "password"

  # ------------------------------------------------------------------ browser rules

  @positive
  Scenario: Authenticated responses must not be cached
    When "Ana Lopez" views their own profile
    Then the response header "Cache-Control" contains "no-store"

  @positive
  Scenario: The API is stateless and never sets a cookie
    When "Ana Lopez" logs in with the generated password
    Then the response has no header "Set-Cookie"
    When "Ana Lopez" views their own profile
    Then the response has no header "Set-Cookie"

  @positive
  Scenario: Browsers are told not to guess content types
    When "Ana Lopez" views their own profile
    Then the response header "X-Content-Type-Options" is "nosniff"

  @positive
  Scenario: A page from an allowed origin may ask which methods it can use
    When a browser page from "http://localhost:3000" asks which methods it may use on "/api/trainees/{Ana Lopez}"
    Then the response status is 200
    And the response header "Access-Control-Allow-Origin" is "http://localhost:3000"
    And the response header "Access-Control-Allow-Methods" contains "PATCH"
    And the response header "Access-Control-Allow-Headers" contains "authorization"

  @positive
  Scenario: A page from an allowed origin can read the response and the headers meant for it
    When a browser page from "http://localhost:3000" lets "Ana Lopez" read their own profile
    Then the response status is 200
    And the response header "Access-Control-Allow-Origin" is "http://localhost:3000"
    And the response header "Access-Control-Expose-Headers" contains "X-Transaction-Id"
    And the response has no header "Access-Control-Allow-Credentials"

  @negative
  Scenario: A page from any other origin is refused before the request runs
    When a browser page from "https://evil.example.com" asks which methods it may use on "/api/trainees/{Ana Lopez}"
    Then the response status is 403
    And the response has no header "Access-Control-Allow-Origin"

  @negative
  Scenario: Another origin gets no CORS permission even for a request with a valid token
    When a browser page from "https://evil.example.com" lets "Ana Lopez" read their own profile
    Then the response status is 403
    And the response has no header "Access-Control-Allow-Origin"

  @negative
  Scenario: A call from an allowed page still needs the token
    When a browser page from "http://localhost:3000" calls the profile of "Ana Lopez" without a token
    Then the response is a problem with status 401

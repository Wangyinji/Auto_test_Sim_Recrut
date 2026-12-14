Feature: Main rules of the recruitment simulator

  Scenario: A candidate confirms a CV and gets a matching score
    Given a candidate has uploaded the sample CV for the job "Java Backend Developer"
    When the candidate confirms the CV and runs the simulation
    Then the matching score is 90 and the decision is "Accept"

  Scenario: Sign-in is locked after 5 wrong passwords
    Given a registered candidate
    When the candidate enters a wrong password 5 times
    Then the correct password is refused because the sign-in is locked

  Scenario Outline: An administrator cannot publish a job whose weights do not total 100%
    Given an administrator has a draft job that requires Java
    When the administrator gives skills a weight of <weight>%
    Then the weights are <answer>
    And the job is <visibility> for candidates after a publication request

    Examples:
      | weight | answer   | visibility  |
      | 90     | refused  | not visible |
      | 100    | accepted | visible     |

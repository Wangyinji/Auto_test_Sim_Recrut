# Manual test cases, first batch

Expected results come from [Features and rules](features.md). The last column names the automated
test that covers the same case. `API` and `UI` are the JUnit classes in `course-tests`; `BDD` is the
Gherkin feature file.

## Environment and shared data

- Start the application with the command in the [repository README](../../README.md). Web page:
  `http://127.0.0.1:18088`. Mail inbox: `http://127.0.0.1:18026`.
- Accounts `test_admin` and `test_candidate` exist in the local and CI environments.
- Sample CV: [demo-resume-fictional.pdf](../demo/demo-resume-fictional.pdf). It has Java, SQL and
  Spring Boot, three years of experience, a bachelor degree in computer science, English B2 and one
  API project.
- "New account" means a candidate registered for this test only.

## Cases

| ID | Description | Preconditions | Steps | Expected result | Priority | Automated by |
| --- | --- | --- | --- | --- | --- | --- |
| TC-F1-01 | Register with the emailed code | Unused username and email | 1. Request a code. 2. Read it in the inbox. 3. Register with it. 4. Sign in. | The account is created with the candidate role. | High | `AccountApiTest` |
| TC-F1-02 | Register with a wrong code | A code was requested | 1. Enter another 6-digit code. 2. Register. 3. Try to sign in. | Registration is refused (400) and no account exists (401). | High | `AccountApiTest` |
| TC-F1-03 | Password length limits | None | 1. Register with an 11-character password. 2. Repeat with 129 characters. | Both are refused (400) with the reason. | Medium | `AccountApiTest` |
| TC-F1-04 | Username already used | A new account exists | 1. Register the same username with another email and a correct code. | Registration is refused (409). | High | `AccountApiTest` |
| TC-F1-05 | Register in the browser | Unused username and email | 1. Open "Create an account". 2. Send the code. 3. Fill in the form. 4. Accept the notices. 5. Create the account and sign in. | "Account created successfully" is shown, then the candidate's CV page. | High | `AccountUiTest` |
| TC-F2-01 | Sign in with username or email | New account | 1. Sign in with the username. 2. Sign in with the email. | Both work. | High | `AccountApiTest` |
| TC-F2-02 | Wrong password in the browser | None | 1. Open the sign-in page. 2. Enter a wrong password. | An error is shown and the page does not change. | High | `AccountUiTest` |
| TC-F2-03 | Lock after 5 wrong passwords | New account | 1. Enter a wrong password 5 times. 2. Enter the correct password. | The correct password is refused (429) for 15 minutes. | High | `AccountApiTest`, BDD |
| TC-F2-04 | Session after sign-out | New account, signed in | 1. Sign out. 2. Use the old session. | The old session is refused (401). | High | `AccountApiTest` |
| TC-F3-01 | Reset the password | New account, signed in | 1. Request a reset code. 2. Set a new password with it. 3. Use the old session, the old password and the new password. | Only the new password works. | High | `AccountApiTest` |
| TC-F3-02 | Reset for an unknown email | One known and one unknown email | 1. Request a code for each email. 2. Compare the answers. | The answers have the same status, message and fields. | Medium | `AccountApiTest` |
| TC-F4-01 | Extract the facts of a CV | Candidate signed in | 1. Start a simulation. 2. Upload the sample CV. 3. Open the review. | Java, SQL, Spring Boot, English B2 and the bachelor degree are listed. | High | `MatchingApiTest` |
| TC-F4-02 | Upload a file that is not a PDF | A simulation is waiting for a CV | 1. Upload a text file renamed to `cv.pdf`. | The file is refused (400). | High | `MatchingApiTest` |
| TC-F4-03 | Upload a file over 10 MB | A simulation is waiting for a CV | 1. Upload a file of 10 MB plus 1 byte. | The file is refused (413) with the limit in the message. | Medium | `MatchingApiTest` |
| TC-F5-01 | Change a confirmed CV | The CV is ready to review | 1. Confirm the CV. 2. Confirm or open the draft again. | Both are refused (409). | High | `MatchingApiTest` |
| TC-F5-02 | Open the case of another candidate | Two candidates, one case | 1. Sign in as the other candidate. 2. Open the case. | The case is reported as not found (404). | High | `MatchingApiTest` |
| TC-F6-01 | Drafts are hidden | An administrator created a draft | 1. Open the job list without signing in. | Published jobs are listed, the draft is not. | High | `JobApiTest` |
| TC-F6-02 | Search by keyword | Preset jobs | 1. Search for "devops". | Only "DevOps Engineer" is returned. | Medium | `JobApiTest` |
| TC-F6-03 | Search without result | Preset jobs | 1. Search for "no such job". 2. Choose "Clear Filters". | "No matching jobs found" is shown, then all jobs again. | Medium | `SimulationUiTest` |
| TC-F7-01 | Score and decision | Candidate signed in | 1. Run the sample CV for the Java, test and DevOps jobs. | 90 Accept, 70 Accept (the limit) and 30 Reject. | High | `MatchingApiTest`, BDD |
| TC-F7-02 | Strengths and gaps | A finished simulation for the Java job | 1. Open the result. | Experience is a strength; skills are partially met. | Medium | `MatchingApiTest` |
| TC-F7-03 | Result before confirmation | A new simulation | 1. Open its result. | The result is refused (409). | Medium | `MatchingApiTest` |
| TC-F7-04 | Whole simulation in the browser | Candidate account | 1. Choose the Java job. 2. Upload the sample CV. 3. Confirm it. 4. Run the simulation. 5. View the result. | The result page shows 90 and Accept. | High | `SimulationUiTest` |
| TC-F8-01 | Access to job administration | None | 1. Open the managed jobs as a visitor, a candidate and an administrator. | 401, 403 and 200. | High | `JobApiTest` |
| TC-F8-02 | Weights must total 100% | A draft that requires Java | 1. Save a weight of 90%. 2. Save 100%. | 90% is refused (400), 100% is saved. | High | `JobApiTest`, BDD |
| TC-F8-03 | Publish an incomplete job | A draft without requirements | 1. Give skills a weight of 100%. 2. Publish the draft. | Publication is refused (409) with the missing area. | High | `JobApiTest` |
| TC-F8-04 | A published version is read-only | A complete draft | 1. Publish it. 2. Open the public list. 3. Change its weights. | The job is listed; the change is refused (409). | High | `JobApiTest` |
| TC-F8-05 | Two people edit the same draft | A draft | 1. Save a change. 2. Save again with the old revision. | The second save is refused (409). | Medium | `JobApiTest` |
| TC-F8-06 | Candidate opens the administration page | Candidate signed in | 1. Open `/admin/jobs`. | "Access Denied" is shown. | High | `AccountUiTest` |
| TC-F8-07 | Create a draft in the browser | Administrator signed in | 1. Choose "Create New Job". 2. Fill in the title and description. 3. Create the draft. 4. Search for it in the list. | The job is listed once as a draft. | Medium | `SimulationUiTest` |
| TC-F9-01 | Change the interface language | None | 1. Choose French on the sign-in page. 2. Reload the page. | The page is in French before and after the reload. | Low | `AccountUiTest` |
| TC-F9-02 | Language of API errors | None | 1. Sign in with wrong data in English, then in French. | The message follows the requested language. | Low | `AccountApiTest` |

## Not covered yet

- OCR of a scanned PDF, sorting and the location filter, user and role administration
- Expiry after 10, 15 and 30 minutes, which needs a controllable clock
- Unit tests written for this campaign. The unit tests in `backend/java` and `frontend` came with the
  application and stay separate.
- The three features reserved for test-driven development

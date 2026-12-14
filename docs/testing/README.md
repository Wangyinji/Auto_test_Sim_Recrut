# ISEP II.3525 - Tests and Tests Automation: final project

The application under test is the team's own application, SimRecrut. Its source was imported from
<https://github.com/YueFanLiu/simrecrut-2026> (`develop`) and then reduced to the nine features in
[Features and rules](features.md). This repository is now maintained separately and takes no further
updates from the original one.

Unit and integration tests that came with the application belong to the baseline. Work produced for
the course is added in separate commits and listed here.

| Deliverable | Location |
| --- | --- |
| Manual test cases | [First batch](test-cases.md) |
| API tests (REST Assured) | `course-tests/src/test/java/fr/isep/coursetests/api` |
| UI tests (Playwright) | `course-tests/src/test/java/fr/isep/coursetests/ui` |
| Unit tests written for the course | to be added |
| BDD scenarios (Gherkin, Cucumber) | `course-tests/src/test/resources/features` |
| TDD records | to be added |
| CI/CD pipeline | `.github/workflows/course-tests.yml` |
| Quality metrics and final report | to be added |

## Run the course tests

The pipeline starts the application on the GitHub runner and runs every test. It starts on each push
and can be started by hand or at 02:30 UTC each night once it is on the default branch. Open a run to
see the pass rate, the duration and the coverage, and download `allure-report` for the details.

To run the tests on a computer, start the application first, then:

```shell
bash backend/java/mvnw -f course-tests/pom.xml test
```

Use `-Dtest='*ApiTest'`, `-Dtest='*UiTest'` or `-Dtest=BddTest` for one layer.

## Use of AI

| Date | Task | Files | Tool | Estimated share |
| --- | --- | --- | --- | --- |
| 2026-12-14 | Reduction of the application to the course scope | `backend`, `frontend`, `deploy`, `docs` | Claude | to be completed by the team |
| 2026-12-14 | First API, UI and BDD tests, test cases and pipeline | `course-tests`, `scripts/ci`, `docs/testing`, `.github/workflows` | Claude | to be completed by the team |

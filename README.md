# SimRecrut

SimRecrut is a recruitment simulator. A candidate uploads a CV, checks the extracted facts,
chooses a job and receives a rule-based matching score with strengths and gaps. An administrator
manages the preset jobs.

This repository is the application under test for the ISEP course II.3525, Tests and Tests
Automation. Everything runs on one machine. No paid or external service is used: CV extraction is
local, and every email goes to a local [Mailpit](https://mailpit.axllent.org) inbox.

## Features

1. Registration with an email verification code
2. Sign-in and sign-out
3. Password recovery by email
4. CV upload and local extraction
5. CV review: edit, confirm and delete
6. Browse, search and filter published jobs
7. Matching score with strengths and gaps
8. Administration of preset jobs: draft, requirements, weights, publication and versions
9. Interface language: English, French and Chinese

[Features and rules](docs/testing/features.md) lists the rule behind each feature.

## Start the whole application

Docker is the only requirement.

```powershell
docker compose -f deploy/compose.yaml --profile app up -d --build --wait
```

| Service | Address |
| --- | --- |
| Application | <http://127.0.0.1:18088> |
| API and Swagger UI | <http://127.0.0.1:18081/swagger-ui.html> |
| Mail inbox | <http://127.0.0.1:18026> |

The database starts with six published jobs and two local test accounts, `test_admin` and
`test_candidate`; their passwords are in
[R__test_accounts.sql](backend/java/src/main/resources/db/testdata/R__test_accounts.sql).
Remove everything, including the data, with
`docker compose -f deploy/compose.yaml --profile app down --volumes`.

[Local setup](docs/development/local-setup.md) explains how to develop and run the tests without
building images.

## Technology

| Part | Location | Stack |
| --- | --- | --- |
| Frontend | `frontend/` | Vue 3, Vite, Pinia, Element Plus |
| Backend | `backend/java/` | Java 17, Spring Boot 3, MyBatis, Flyway |
| Data | `deploy/compose.yaml` | MySQL 8.4, Redis 7 |
| Matching rule | `model_artifacts/rules/` | One frozen JSON file |

## Documentation

The [documentation index](docs/README.md) links the architecture, the API, the local setup and the
test documents.

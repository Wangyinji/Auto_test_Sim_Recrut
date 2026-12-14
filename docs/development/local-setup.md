# Local setup

## Requirements

- Docker Desktop
- JDK 17
- Node.js 22.12 or newer, with pnpm 11.25.0
- Optional: Tesseract with the `eng` and `fra` models, for scanned PDFs only

## Configuration

```powershell
Copy-Item .env.example .env
```

The example values start a local test environment as they are. Set `JAVA_HOME` when the system
does not already point to JDK 17. Values are literal: there is no shell expansion. Keep `.env` out
of Git, and never use the example passwords on a reachable server.

## Start and stop on Windows

Install the frontend dependencies once:

```powershell
npx -y pnpm@11.25.0 --dir frontend install --frozen-lockfile
```

Then run `start-simrecrut.cmd`. It starts MySQL, Redis and Mailpit in Docker, the backend and the
frontend, and opens the sign-in page. `stop-simrecrut.cmd` stops what the launcher started and
keeps the data. Logs are in `runtime/local-logs/`.

| Service | Address |
| --- | --- |
| Frontend | <http://127.0.0.1:5173> |
| Backend | <http://127.0.0.1:8081> |
| Mail inbox | <http://127.0.0.1:18026> |
| MySQL / Redis | `127.0.0.1:13307` / `127.0.0.1:16380` |

## Start by hand

```powershell
docker compose --env-file .env -f deploy/compose.yaml up -d --wait
```

```powershell
.\scripts\dev\java.ps1 -Action run
```

```powershell
npx -y pnpm@11.25.0 --dir frontend dev
```

## Tests and builds

| Check | Command |
| --- | --- |
| Backend tests and package | `bash backend/java/mvnw -f backend/java/pom.xml clean verify` |
| Backend tests with Redis and OCR (Windows) | `.\scripts\dev\test-local.ps1` |
| Frontend tests | `npx -y pnpm@11.25.0 --dir frontend test` |
| Frontend build | `npx -y pnpm@11.25.0 --dir frontend build` |
| Repository rules | `python scripts/maintenance/check_repository.py` |

The backend tests need no running service. Tests that need Redis or Tesseract are skipped when the
service is not configured.

## Emails

Every email is caught by Mailpit and nothing leaves the machine, so any address such as
`someone@simrecrut.test` can register. Tests can read the code from the Mailpit API:
`http://127.0.0.1:18026/api/v1/messages`.

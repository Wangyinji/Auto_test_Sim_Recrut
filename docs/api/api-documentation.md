# API documentation

With the backend running, open `/swagger-ui.html`. The generated specification is at
`/v3/api-docs` (JSON) and `/v3/api-docs.yaml`. A snapshot is stored in
[openapi.yaml](../../contracts/api/openapi.yaml). Set `API_DOCS_ENABLED=false` to turn both off.

## Routes

| Prefix | Content | Access |
| --- | --- | --- |
| `/api/v1/auth` | Registration, sign-in, sign-out, current user and password recovery | Public, except `me` and `logout` |
| `/api/v1/resumes` | CV library: import, edit, confirm, rename and delete | Candidate |
| `/api/v1/candidate/jobs` | Published jobs | Candidate |
| `/api/v1/candidate/cases` | Simulations: upload, review, run, results and delete | Candidate |
| `/api/v1/admin/jobs` | Job drafts, requirements, weights, publication and versions | Administrator |
| `/api/v1/admin/users`, `/api/v1/admin/roles` | Accounts and permissions | Administrator |

## Conventions

- Send `Authorization: Bearer <token>`, with the `accessToken` returned by
  `POST /api/v1/auth/login`.
- Responses are `{code, message, requestId, data}`; `code` is 0 on success. Lists return
  `{items, total, page, pageSize}`.
- `Accept-Language` selects English, French or Chinese messages. Error codes do not change.
- Writes that Swagger UI marks with `Idempotency-Key` need a fresh UUID. Repeat the same key to
  retry the same request.
- Edits send the `revision` they were based on. An outdated revision returns 409.
- Extraction and assessment answer 202 and continue in the background. Poll the case status.

## Update the snapshot

```powershell
bash backend/java/mvnw -f backend/java/pom.xml test -Dtest=ApiDocumentationTest "-Dsimrecrut.docs.export=$PWD/contracts/api/openapi.yaml"
```

This needs no running service. `scripts/dev/export-openapi.ps1` exports from a running backend.

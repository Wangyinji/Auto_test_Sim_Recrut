# System overview

```text
Browser -> Nginx (or Vite) -> Spring Boot API -> MySQL
                                              -> Redis
                                              -> SMTP (Mailpit)
                                              -> local case files, PDFBox and Tesseract
```

| Component | Responsibility |
| --- | --- |
| `frontend/` | Vue pages, forms, navigation and progress polling |
| `backend/java/` | API, accounts, access rules, CV extraction, matching and background tasks |
| MySQL | Accounts, jobs, cases, results and background tasks |
| Redis | Sessions, verification codes and attempt limits |
| `model_artifacts/rules/` | The frozen matching rule, checked by its SHA-256 at startup |

## Backend layers

Packages under `fr.isep.simrecrut` are organized by layer, then by business area.

| Layer | Responsibility |
| --- | --- |
| `controller`, `dto` | HTTP binding, validation and response fields |
| `application` | Steps that combine several services |
| `service` | State, ownership and access rules, with short transactions |
| `domain` | Pure calculation of the match and the score |
| `mapper`, `entity` | SQL and database rows |
| `integration`, `gateway` | PDF reading, OCR, extraction and mail |
| `worker` | Background extraction, assessment and deletion |
| `security`, `config`, `i18n` | Sessions, permissions, configuration and translated messages |
| `workspace` | Candidate CV library |

## A simulation, step by step

1. The candidate creates a case for a published job. The case keeps that job version.
2. The CV is uploaded, or a confirmed CV is reused. A background task extracts the facts.
3. The candidate corrects and confirms the facts. The facts are then locked and the PDF is removed.
4. A background task calculates the score from the facts, the requirements and the weights.
5. The result stays available for 30 days, or until the candidate deletes the case.

A task holds a lease while it runs. If the backend stops, another run takes the task over after the
lease expires, and a late result from the old run is rejected.

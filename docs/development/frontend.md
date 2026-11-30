# SimRecrut frontend

English research, reviewer and administration pages based on the first-round prototype collection dated 2026-10-10.

## Start

Install Node.js 20.19+ or 22.12+ and pnpm, then run from the frontend directory:

```sh
cd frontend
pnpm install --frozen-lockfile
pnpm dev
```

All environment settings, including SMTP and public frontend flags, now live in the repository root `.env`. Copy the root `example.env` only for initial setup; never overwrite an existing file containing credentials. Vite exposes only `VITE_` variables to the browser. Use `pnpm dev:connected` for real services or `pnpm dev:demo` for the synthetic research pages described below; stop the server before switching modes. Restart after changing settings. Production builds use `/prod-api` by default (`VITE_APP_PRODUCTION_BASE_API` overrides it). Run `pnpm build` to produce `dist`.

## Scope

R01-R06, V01-V02 and A01-A07 are implemented. Experiment creation requires seven fields and creates a draft without starting execution. Reviews require Accept/Reject, a reason and confirmation, and lock after submission. Protocols and audit details are read-only. Model release transitions and controlled retries have confirmation panels.

This is a frontend prototype. All displayed records are synthetic; edits remain in memory and reset on reload. Authentication, authorization, database persistence, execution, metric computation and server-side audit filtering must be connected to the Java 17 backend before production use. Unknown health and missing metrics are explicitly shown as unavailable.

## Source

- `src/App.vue`: application shell; pages are rendered by Vue Router.
- `src/views/research/`: R01-R06, one Vue component per page.
- `src/views/reviewer/tasks/`: V01-V02, one Vue component per page.
- `src/views/admin/`: A01-A07, one folder per page.
- `src/components/`: shared components; `components/research` holds the research record table.
- `src/router/index.js`: route definitions and navigation guards.
- `src/mock/`: explicitly synthetic demo fixtures; `src/store/modules/`: session state and demo actions.
- `src/assets/styles.css`: shared visual design and responsive layout.
- `public/resume-workspace`: existing CV workspace retained separately.

The frontend uses Vue and Vite. The backend JDK 17 requirement is unchanged.

## Team maintenance

Edit a page in its own `views` file. Modify `components` only for behavior shared across pages. Shared demo records belong in `mock` and their actions in `store/modules`; production API integration should use dedicated files under `api`, not inline network calls inside templates. Register new pages in `router/index.js`. See [page ownership guide](frontend-page-ownership.md).

The standalone resume workspace uses ordered deferred scripts, with domain files under `public/resume-workspace/views`, transport under `services` and shared DOM/state under `core`. Its root `app.js` is startup wiring. These scripts share lexical state and must load in the order specified in `index.html`. The Java launcher copies the full asset directory recursively.

## RuoYi integration

For current backend setup, see [Local setup](local-setup.md); Candidate resume API behavior is documented in [Connected resume workflow](standard-resume-workflow.md). Role layouts live in `frontend/src/layouts`; `App.vue` delegates to Vue Router.

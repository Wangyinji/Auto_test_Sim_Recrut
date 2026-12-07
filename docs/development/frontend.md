# SimRecrut frontend

English research, reviewer and administration pages based on the first-round prototype collection dated 2026-10-10.

## Start

Install Node.js 22.12+ and pnpm 11.25.0, then run from the frontend directory:

```sh
cd frontend
pnpm install --frozen-lockfile
pnpm dev
```

All environment settings, including SMTP and public frontend flags, now live in the repository root `.env`. Copy the root `.env.example` only for initial setup; never overwrite an existing file containing credentials. The example deliberately omits private AI service settings, so request the required configuration separately for the complete workflow. Vite exposes only `VITE_` variables to the browser. Use `pnpm dev:connected` for real services or `pnpm dev:demo` for synthetic pages; stop the server before switching modes. Restart after changing settings. Production builds use `/prod-api` by default (`VITE_APP_PRODUCTION_BASE_API` overrides it). Run `pnpm build` to produce `dist`.

## Scope

Connected mode supports Candidate CVs and cases, the HR job workflow, human review assignment and submission, and Admin accounts and roles. Research experiments and metrics remain demo-only. Other Admin management pages explicitly show that their backend is unavailable. Revised CV copies can be edited, downloaded and restored locally; saving a new copy remains disabled until its backend is implemented.

Demo mode uses synthetic records and in-memory edits; it does not prove that a backend operation works. Connected mode uses Java authentication, permissions and persistence. SMTP can remain disabled when testing existing accounts; this does not verify email registration or password-reset delivery. Unknown health and missing metrics remain unavailable rather than becoming synthetic results.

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

Before handing off UI changes, run `pnpm test` and `pnpm build` in `frontend`.
The Frontend checks workflow runs these same commands with the tracked pnpm lockfile.
Keep local output, notes, credentials and model packages out of commits. A Git merge
does not copy local test accounts, database changes or model files to another computer.

The standalone resume workspace uses ordered deferred scripts, with domain files under `public/resume-workspace/views`, transport under `services` and shared DOM/state under `core`. Its root `app.js` is startup wiring. These scripts share lexical state and must load in the order specified in `index.html`. The Java launcher copies the full asset directory recursively.

## RuoYi integration

For current backend setup, see [Local setup](local-setup.md); Candidate resume API behavior is documented in [Connected resume workflow](standard-resume-workflow.md). Role layouts live in `frontend/src/layouts`; `App.vue` delegates to Vue Router.

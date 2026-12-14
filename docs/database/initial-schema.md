# Database schema

Flyway creates and updates the schema when the backend starts. The migrations are in
[db/migration](../../backend/java/src/main/resources/db/migration). Never edit a migration that has
already run; add a new one.

- `B8` creates the schema of versions 1 to 8 in one step on an empty database.
- `V9` to `V11` are later changes.
- `V12` removes the tables of features outside the course scope and adds the matching rule and six
  published preset jobs.
- `db/testdata` adds the local test accounts. Only the `local` profile loads it.

| Tables | Content |
| --- | --- |
| `sim_user`, `sim_role`, `sim_permission` and their links | Accounts, roles and permissions |
| `sim_job`, `sim_job_version`, `sim_job_requirement` | Jobs, frozen versions and requirements |
| `sim_matching_rule_version`, `sim_protocol_version` | The matching rule and the acceptance limit |
| `sim_assessment_case`, `sim_case_*` | Simulations, their confirmed facts and their files |
| `sim_matching_result`, `sim_objective_result` | Category matches and scores |
| `sim_async_task` | Background tasks with leases |
| `sim_audit_event`, `sim_privacy_deletion_receipt` | Records of actions and deletions, without CV content |

References between tables are checked by the services, not by foreign keys. Times are stored in UTC.

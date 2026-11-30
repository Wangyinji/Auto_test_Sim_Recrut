# Page ownership and maintenance

Each feature page has its own file. Coordinate shared component or session-state changes with the other contributors.

| Page | File in src/views |
| --- | --- |
| R01 | research/ExperimentList.vue |
| R02 | research/ExperimentCreate.vue |
| R03 | research/ExperimentDetails.vue |
| R04 | research/ResearchSubjects.vue |
| R05 | research/ResearchModels.vue |
| R06 | research/ResearchMetrics.vue |
| V01 | reviewer/tasks/index.vue |
| V02 | reviewer/tasks/detail.vue |
| A01 | admin/users/index.vue |
| A02 | admin/roles/index.vue |
| A03 | admin/models/index.vue |
| A04 | admin/protocols/index.vue |
| A05 | admin/system-health/index.vue |
| A06 | admin/failures/index.vue |
| A07 | admin/audit/index.vue |

## Shared boundaries

Routes are declared in `router/index.js`. Research pages share `components/research/RecordTable.vue` and the `composables/useResearchWorkspace.js` provider; demo records live under `mock` and their session state under `store/modules`.

## Standalone CV workspace

| Responsibility | File under public/resume-workspace |
| --- | --- |
| DOM helpers, labels and local state | core/dom.js |
| Java API requests and action error handling | services/client.js |
| Database connection form | views/settings.js |
| Existing CV list and search | views/library.js |
| C03 upload and file validation | views/upload.js |
| C04 extraction status, evidence and confirmation | views/review.js |
| Professional fact form editor | views/factEditor.js |
| Initialization and upload-summary wiring | app.js |
| Page markup and script order | index.html |
| Existing shared styles | style.css |
| Prototype design styles | prototype.css |

The standalone adapter remains separate from the Vue application. It requires the Java 17 server on port 8765; Vite serves the research application on port 5173. Do not open the standalone asset HTML through Vite because its API routes and local token are supplied by Java.

<script setup>
import { t } from '../../../i18n/index.js'
import { jobDetail, publicRequirementLabel } from '../../../api/jobs.js'
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElAlert, ElButton, ElEmpty, ElSkeleton } from 'element-plus'
import CandidateLayout from '../../../layouts/CandidateLayout.vue'
import { formatPublishedDate } from '../../../utils/job-list.js'
import { useCasesStore } from '../../../store/modules/cases.js'
import { useAuthStore } from '../../../store/modules/auth.js'
import { cvContext, resumeQuery } from '../../../utils/cv-workflow.js'
import { authPageRoute } from '../../../utils/auth-navigation.js'

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()
const cases = useCasesStore()
const resumeId = computed(() => cvContext(route.query).resumeId)
const creatingCase = ref(false)
const creationError = ref('')
const job = ref(null)
const loading = ref(true)
const loadError = ref('')
let loadSequence = 0
let pageActive = true

const keyInformation = computed(() => job.value ? [
  ['Location', job.value.location || t('Not specified')], ['Published Version', job.value.version],
] : [])

async function loadDetails() {
  const sequence = ++loadSequence
  loading.value = true
  loadError.value = ''
  job.value = null
  creationError.value = ''
  try {
    const result = await jobDetail(route.params.jobId)
    if (sequence === loadSequence) job.value = result
  } catch (error) {
    if (sequence === loadSequence) {
      loadError.value = error.message || 'Unable to load job details. Please try again.'
    }
  } finally {
    if (sequence === loadSequence) loading.value = false
  }
}

// Ignore late responses after a different job is selected or this page is left.
watch(() => route.params.jobId, loadDetails, { immediate: true })
onBeforeUnmount(() => { loadSequence += 1; pageActive = false })

async function startSimulation() {
  if (creatingCase.value || !job.value) return
  // Visitors can read the job; a simulation needs a Candidate account and returns here after sign-in.
  if (!auth.isSignedIn) { await router.push(authPageRoute('Login', route.fullPath)); return }
  if (!auth.hasRole('Candidate')) { creationError.value = 'Only Candidate accounts can start a simulation.'; return }
  creatingCase.value = true
  creationError.value = ''
  const displayedJob = job.value
  const displayedResumeId = resumeId.value
  try {
    const caseId = await cases.createCase(displayedJob)
    if (pageActive && route.name === 'JobDetail' && route.params.jobId === displayedJob.jobId) {
      await router.push({ name: 'CvUpload', params: { caseId }, query: resumeQuery(displayedResumeId) })
    }
  } catch (error) {
    creationError.value = error.message || 'Unable to create the case. Please try again.'
  } finally {
    creatingCase.value = false
  }
}
</script>

<template>
  <CandidateLayout>
    <section :aria-busy="loading" :aria-label="$t(&quot;Job details&quot;)">
      <nav class="breadcrumb" :aria-label="$t(&quot;Breadcrumb&quot;)">
        <RouterLink :to="{ name: 'PublishedJobs', query: resumeQuery(resumeId) }">{{ $t("Jobs") }}</RouterLink>
        <span aria-hidden="true">/</span>
        <span aria-current="page">{{ $t(job?.title || 'Job Details') }}</span>
      </nav>

      <div v-if="loading" class="state-panel loading-state" role="status">
        <p>{{ $t("Loading job details...") }}</p>
        <ElSkeleton :rows="8" animated />
      </div>
      <div v-else-if="loadError" class="state-panel" role="alert">
        <h1>{{ $t("Job details could not be loaded") }}</h1>
        <p>{{ $t(loadError) }}</p>
        <div class="state-actions">
          <ElButton type="primary" @click="loadDetails">{{ $t("Try again") }}</ElButton>
          <RouterLink class="back-link" :to="{ name: 'PublishedJobs' }">{{ $t("Back to Jobs") }}</RouterLink>
        </div>
      </div>
      <div v-else-if="!job" class="state-panel">
        <ElEmpty :description="$t(&quot;Job Not Available&quot;)" />
        <h1>{{ $t("Job Not Available") }}</h1>
        <p>{{ $t("This job posting is no longer available, has been unpublished or does not exist.") }}</p>
        <RouterLink class="back-link" :to="{ name: 'PublishedJobs' }">{{ $t("Back to Jobs") }}</RouterLink>
      </div>
      <template v-else>
        <ElAlert v-if="resumeId" class="page-notice" type="info" :closable="false" :title="$t('Your library CV will be preselected in the next step. You can choose a different CV before continuing.')" />
        <div class="detail-heading">
          <div>
            <h1>{{ job.title }}</h1>
            <div class="job-meta">
              <span v-if="job.location">{{ job.location }}</span>
              <span>{{ $t("Published on") }} <time :datetime="job.publishedAt">{{ formatPublishedDate(job.publishedAt) }}</time></span>
            </div>
          </div>
          <ElButton type="primary" size="large" :loading="creatingCase" :disabled="creatingCase"
            @click="startSimulation">{{ $t(creatingCase ? 'Creating Case...' : auth.isSignedIn ? 'Start Simulation' : 'Sign in to start a simulation') }}</ElButton>
        </div>
        <ElAlert v-if="creationError" class="page-notice" type="error" :closable="false" :title="$t(creationError)" />
        <div class="detail-grid">
          <div class="panel-column">
            <section class="detail-panel" aria-labelledby="description-title">
              <h2 id="description-title">{{ $t("Job Description") }}</h2>
              <p>{{ job.description }}</p>
            </section>
            <section class="detail-panel" aria-labelledby="requirements-title">
              <h2 id="requirements-title">{{ $t("Requirements") }}</h2>
              <ul><li v-for="item in job.requirements" :key="item.requirementCode">{{ $t(publicRequirementLabel(item)) }}</li></ul>
            </section>
          </div>
          <div class="panel-column">
            <section class="detail-panel" aria-labelledby="information-title">
              <h2 id="information-title">{{ $t("Key Information") }}</h2>
              <dl><div v-for="[label, value] in keyInformation" :key="label"><dt>{{ $t(label) }}</dt><dd>{{ value }}</dd></div></dl>
            </section>
          </div>
        </div>
        <RouterLink class="back-link bottom-back" :to="{ name: 'PublishedJobs', query: resumeQuery(resumeId) }">{{ $t("Back to Jobs") }}</RouterLink>
      </template>
    </section>
  </CandidateLayout>
</template>

<style scoped>
.breadcrumb { display: flex; flex-wrap: wrap; gap: 10px; margin-bottom: 24px; color: var(--sr-text-muted); font-size: 13px; line-height: 1.7; }
.breadcrumb a { color: var(--sr-primary); text-decoration: none; }
.breadcrumb a:hover { text-decoration: underline; }
.detail-heading { display: flex; justify-content: space-between; align-items: flex-start; gap: 24px; margin-bottom: 22px; }
.detail-heading > div { min-width: 0; }
h1 { margin: 0; color: var(--sr-ink); font-size: 28px; line-height: 1.4; letter-spacing: -0.7px; overflow-wrap: anywhere; }
.job-meta { display: flex; flex-wrap: wrap; align-items: center; gap: 12px 22px; margin-top: 16px; color: var(--sr-text-muted); font-size: 13px; line-height: 1.7; }
.page-notice { margin-bottom: 22px; }
.detail-grid { display: grid; grid-template-columns: 1.2fr 1fr; gap: 20px; }
.panel-column { display: flex; flex-direction: column; gap: 20px; min-width: 0; }
.detail-panel, .state-panel { padding: 24px; border: 1px solid var(--sr-border); border-radius: 10px; background: white; }
h2 { margin: 0 0 16px; color: var(--sr-text); font-size: 17px; }
h3 { margin: 22px 0 10px; color: var(--sr-text-secondary); font-size: 14px; }
.detail-panel p, .detail-panel li { color: var(--sr-text-muted); font-size: 14px; line-height: 1.9; }
.detail-panel p { margin: 0; }
ul { margin: 0; padding-left: 20px; }
li + li { margin-top: 6px; }
dl { margin: 0; font-size: 13px; line-height: 1.7; }
dl > div { display: grid; grid-template-columns: 1fr 1.1fr; gap: 16px; padding: 9px 0; border-bottom: 1px solid var(--sr-surface-sunken); }
dl > div:last-child { border-bottom: 0; padding-bottom: 0; }
dt { color: var(--sr-text-muted); }
dd { margin: 0; color: var(--sr-text-secondary); overflow-wrap: anywhere; }
.back-link { display: inline-block; padding: 10px 16px; color: var(--sr-primary); border: 1px solid var(--sr-primary-200); border-radius: 6px; text-decoration: none; font-size: 14px; line-height: 1.5; background: white; }
.back-link:hover { background: var(--sr-primary-50); }
.back-link:focus-visible, .breadcrumb a:focus-visible { outline: 2px solid var(--sr-primary); outline-offset: 3px; }
.bottom-back { margin-top: 24px; }
.state-panel { padding: 40px 24px; text-align: center; }
.state-panel h1 { font-size: 24px; }
.state-panel p { color: var(--sr-text-muted); font-size: 14px; line-height: 1.8; margin: 16px 0 24px; }
.state-actions { display: flex; justify-content: center; align-items: center; flex-wrap: wrap; gap: 12px; }
.state-panel :deep(.el-empty) { padding: 0 0 16px; }
.state-panel :deep(.el-empty__description) { display: none; }
.loading-state { text-align: left; }
.loading-state p { margin-top: 0; }
@media (max-width: 700px) {
  .detail-grid { grid-template-columns: 1fr; }
  .detail-heading { flex-direction: column; gap: 18px; }
  .detail-heading .el-button { width: 100%; }
  h1 { font-size: 25px; }
  .detail-panel { padding: 20px; }
  dl > div { grid-template-columns: 1fr 1fr; gap: 12px; }
}
</style>

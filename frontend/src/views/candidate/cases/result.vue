<script setup>
import { dateLocale, t } from '../../../i18n/index.js'

import { ElMessage } from 'element-plus'
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElAlert, ElButton, ElSkeleton } from 'element-plus'
import CandidateLayout from '../../../layouts/CandidateLayout.vue'
import CaseProgressStepper from '../../../components/simrecrut/CaseProgressStepper.vue'
import OriginalPdfStatus from '../../../components/simrecrut/OriginalPdfStatus.vue'
import ResultCard from '../../../components/simrecrut/ResultCard.vue'
import SimulationDeleteDialog from '../../../components/simrecrut/SimulationDeleteDialog.vue'
import { useCasesStore } from '../../../store/modules/cases.js'

const route = useRoute()
const router = useRouter()
const cases = useCasesStore()
const clock = ref(Date.now())
const timer = setInterval(() => { clock.value = Date.now() }, 1000)
const entry = computed(() => cases.getOwnedCase(route.params.caseId, clock.value))
const ready = computed(() => Boolean(entry.value?.confirmedAt))
const results = ref(null)
const loading = ref(false)
const busy = ref('')
const error = ref('')
const confirmDelete = ref(false)
let sequence = 0
let pageActive = true
const formatDate = (time) => new Intl.DateTimeFormat(dateLocale.value, {
  dateStyle: 'medium', timeStyle: 'short', timeZone: 'Europe/Paris',
}).format(new Date(time))

async function loadResults(background = false) {
  if (!pageActive || !ready.value || busy.value || loading.value) return
  const request = ++sequence
  const caseId = route.params.caseId
  error.value = ''
  if (background) busy.value = 'poll'
  else { loading.value = true; results.value = null }
  try {
    const data = await cases.loadResults(caseId)
    if (pageActive && request === sequence && route.params.caseId === caseId) {
      results.value = data
    }
  } catch (failure) {
    if (pageActive && request === sequence) error.value = failure.message
  } finally {
    if (pageActive && request === sequence) { loading.value = false; busy.value = '' }
  }
}

async function deleteSimulation() {
  if (busy.value || !entry.value) return
  const caseId = route.params.caseId
  busy.value = 'delete'
  error.value = ''
  confirmDelete.value = false
  try {
    await cases.deleteCase(caseId)
    if (pageActive && route.params.caseId === caseId) router.replace({ name: 'MySimulations' })
  } catch (failure) {
    if (pageActive && route.params.caseId === caseId) error.value = failure.message
  } finally { if (pageActive && route.params.caseId === caseId) busy.value = '' }
}

watch([() => route.params.caseId, () => entry.value?.processingStatus], ([caseId], previous) => {
  if (previous && (previous[0] !== caseId || busy.value === 'poll')) busy.value = ''
  sequence += 1
  results.value = null
  error.value = ''
  confirmDelete.value = false
  loading.value = false
  if (ready.value) loadResults()
}, { immediate: true })
onBeforeUnmount(() => { pageActive = false; sequence += 1; results.value = null; clearInterval(timer) })

// Direct navigation must load the case from the server.
let statusRequest = 0, statusActive = true, loadingCaseId
const statusLoading = ref(false), statusError = ref(false)
async function refreshCase() {
  const id = String(route.params.caseId)
  if (statusLoading.value && loadingCaseId === id) return
  const request = ++statusRequest
  loadingCaseId = id
  statusLoading.value = true; statusError.value = false
  try {
    const row = await cases.loadCase(id)
    if (statusActive && request === statusRequest && route.params.caseId === id) cases.cases[id] = row
  } catch (error) {
    if (statusActive && request === statusRequest) {
      statusError.value = true
      if ([401, 403, 404, 410].includes(error.status)) { delete cases.cases[id]; ElMessage.error(t(error.message)) }
    }
  } finally { if (request === statusRequest) statusLoading.value = false }
}
watch(() => route.params.caseId, refreshCase)
refreshCase()
const statusTimer = setInterval(async () => {
  if (!ready.value || busy.value || loading.value || statusLoading.value
    || entry.value?.processingStatus !== 'AUTOMATED_RUNNING') return
  await refreshCase()
  if (statusActive && entry.value?.processingStatus === 'AUTOMATED_RUNNING') await loadResults(true)
}, 2000)
onBeforeUnmount(() => { statusActive = false; statusRequest++; clearInterval(statusTimer) })

const resultStatus = computed(() => results.value?.objective ? 'Complete'
  : entry.value?.processingStatus === 'AUTOMATED_RUNNING' ? 'Pending' : 'Unavailable')
</script>

<template>
  <CandidateLayout>
    <section v-if="busy === 'delete'" class="panel state-panel" role="status"><h1>{{ $t("Deleting Case...") }}</h1><p>{{ $t("Revoking access and requesting removal of case data.") }}</p></section>
    <section v-else-if="!entry" class="panel state-panel">
      <h1>{{ $t("Case Not Available") }}</h1><p>{{ $t("This case was removed, has expired or is not available to your account.") }}</p>
      <ElButton :loading="statusLoading" @click="refreshCase">{{ $t('Try Again') }}</ElButton>
      <ElButton type="primary" @click="router.replace({ name: 'PublishedJobs' })">{{ $t("Back to Jobs") }}</ElButton>
    </section>
    <section v-else-if="!ready" class="panel state-panel"><h1>{{ $t("Results Not Ready") }}</h1>
      <p>{{ $t('Confirm your professional facts to view results.') }}</p>
      <ElButton type="primary" @click="router.replace({ name: 'SimulationProgress', params: { caseId: entry.caseId } })">{{ $t("Back to Progress") }}</ElButton>
    </section>
    <section v-else aria-labelledby="results-title">
      <nav class="breadcrumb" :aria-label="$t(&quot;Breadcrumb&quot;)"><RouterLink :to="{ name: 'PublishedJobs' }">{{ $t("Jobs") }}</RouterLink><span>/</span>
        <RouterLink :to="{ name: 'SimulationProgress', params: { caseId: entry.caseId } }">{{ entry.caseId }}</RouterLink><span>/</span><span aria-current="page">{{ $t("Results") }}</span></nav>
      <h1 id="results-title">{{ $t("Simulation Results") }}</h1><p class="subtitle">{{ $t("How your confirmed facts match the job requirements.") }}</p>
      <CaseProgressStepper :current-step="3" review-confirmed :simulation-complete="entry.processingStatus === 'AUTOMATED_COMPLETE'" />
      <OriginalPdfStatus :record="entry" source="case" refreshable auto-refresh
        :refreshing="statusLoading" :error="statusError" :disabled="Boolean(busy)" @refresh="refreshCase" />
      <div v-if="loading" class="panel" role="status"><p>{{ $t("Loading results...") }}</p><ElSkeleton :rows="8" animated /></div>
      <div v-else-if="!results" class="panel state-panel" role="alert"><h2>{{ $t("Results Could Not Be Loaded") }}</h2><p>{{ $t(error) }}</p>
        <ElButton type="primary" @click="loadResults()">{{ $t("Try Again") }}</ElButton></div>
      <template v-else>
        <ElAlert v-if="error" class="feedback" type="error" :title="$t(error)" :closable="false" />
        <div class="results-grid">
          <aside class="case-column">
            <section class="panel"><h2>{{ $t("Case Information") }}</h2><dl>
              <div><dt>{{ $t("Job") }}</dt><dd>{{ results.job.title }}</dd></div>
              <div><dt>{{ $t("Job version") }}</dt><dd>{{ results.job.version }}</dd></div><div><dt>{{ $t("Case ID") }}</dt><dd>{{ results.caseId }}</dd></div>
              <div><dt>{{ $t("Deletion deadline") }}</dt><dd>{{ formatDate(results.expiresAt) }} {{ $t("(Paris)") }}</dd></div>
            </dl><p class="small">{{ $t("The score uses your confirmed facts and this job version. Results are read-only.") }}</p></section>
            <ElButton @click="router.push({ name: 'SimulationProgress', params: { caseId: entry.caseId } })">{{ $t("Back to Progress") }}</ElButton>
            <ElButton @click="router.push({ name: 'PublishedJobs' })">{{ $t("Choose Another Job") }}</ElButton>
            <ElButton @click="router.push({ name: 'MySimulations' })">{{ $t("My simulations") }}</ElButton>
            <ElButton type="danger" plain :disabled="Boolean(busy) || results.canDeleteNow === false" @click="confirmDelete = true">{{ $t("Delete My Simulation Data") }}</ElButton>
          </aside>
          <div class="result-column">
            <ResultCard :title="$t(&quot;Matching score&quot;)" :status="resultStatus" :score="results.objective?.displayScore"
              scale="0–100" :decision="results.objective?.decision" note="Fit under the published matching rule." />
            <section class="panel explanation" aria-labelledby="strengths-title"><h2 id="strengths-title">{{ $t("Strengths") }}</h2>
              <ul><li v-for="strength in results.objective?.strengths" :key="strength">{{ $t(strength) }}</li></ul>
              <p v-if="!results.objective?.strengths?.length">{{ $t('No assessed strengths are available for this result.') }}</p></section>
            <section class="panel explanation" aria-labelledby="gaps-title"><h2 id="gaps-title">{{ $t("Gaps") }}</h2>
              <ul><li v-for="gap in results.objective?.gaps" :key="gap">{{ $t(gap) }}</li></ul>
              <p v-if="!results.objective?.gaps?.length">{{ $t('No assessed gaps are available for this result.') }}</p></section>
            <section class="panel explanation"><h2>{{ $t("How to Read This Result") }}</h2>
              <p>{{ $t("The score compares your confirmed facts with the requirements and weights of the job. Accept and Reject are outcomes of this rule, not a hiring recommendation.") }}</p></section>
          </div>
        </div>
      </template>
    </section>
    <SimulationDeleteDialog v-model="confirmDelete" :case-id="String(route.params.caseId)" @confirm="deleteSimulation" />
  </CandidateLayout>
</template>

<style scoped>
h1 { margin: 0; color: var(--sr-ink); font-size: 28px; letter-spacing: -0.7px; }
h2 { margin: 0 0 16px; color: var(--sr-ink); font-size: 18px; line-height: 1.6; }
p, li { color: var(--sr-text-muted); font-size: 14px; line-height: 1.8; }
.subtitle { margin: 10px 0 20px; }
.breadcrumb { display: flex; flex-wrap: wrap; gap: 10px; margin-bottom: 24px; font-size: 13px; color: var(--sr-text-muted); overflow-wrap: anywhere; }
.breadcrumb a { color: var(--sr-primary); text-decoration: none; }
.breadcrumb a:hover { text-decoration: underline; }
.results-grid { display: grid; grid-template-columns: minmax(0, 250px) minmax(0, 1fr); gap: 22px; }
.case-column, .result-column { min-width: 0; }
.case-column { display: flex; flex-direction: column; gap: 14px; }
.case-column > .el-button { margin: 0; }
.panel { padding: 22px; background: white; border: 1px solid var(--sr-border); border-radius: 12px; overflow-wrap: anywhere; }
.state-panel { text-align: center; padding: 50px 24px; }
dl { margin: 0; font-size: 13px; line-height: 1.8; }
dl div { padding: 12px 0; border-bottom: 1px solid var(--sr-surface-sunken); }
dt { color: var(--sr-text-muted); } dd { margin: 2px 0 0; color: var(--sr-ink); }
.small { font-size: 12px; }
.explanation { margin-top: 20px; }
.feedback { margin: 16px 0; }
@media (max-width: 1100px) { .results-grid { grid-template-columns: minmax(0, 1fr); } .case-column { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); } .case-column .panel { grid-column: 1 / -1; } }
@media (max-width: 700px) { .panel { padding: 18px; } h1 { font-size: 25px; } }
@media (max-width: 420px) { .case-column { display: flex; } }
</style>

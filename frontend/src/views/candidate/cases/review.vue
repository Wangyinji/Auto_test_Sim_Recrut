<script setup>
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { onBeforeRouteLeave, onBeforeRouteUpdate, useRoute, useRouter } from 'vue-router'
import { ElAlert, ElButton, ElCheckbox, ElRadioGroup, ElRadioButton, ElMessageBox } from 'element-plus'
import { t } from '../../../i18n/index.js'
import CandidateLayout from '../../../layouts/CandidateLayout.vue'
import CvFactsEditor from '../../../components/simrecrut/CvFactsEditor.vue'
import CvProfileView from '../../../components/simrecrut/CvProfileView.vue'
import { caseAction, caseReview, saveCaseDraft } from '../../../api/cases.js'
import { useCasesStore } from '../../../store/modules/cases.js'
import { getCaseDestination } from '../../../utils/case-history.js'
import { createCaseReviewFlow } from '../../../utils/case-review-flow.js'

const route = useRoute()
const router = useRouter()
const cases = useCasesStore()
const entry = ref(null)
const draft = ref(null)
const reviewed = ref(false)
const editorPending = ref(false)
const loading = ref(true)
const busy = ref(false)
const error = ref('')
const feedback = ref('')
const retryPending = ref(false)
const viewMode = ref('edit')
const locked = computed(() => busy.value || retryPending.value)
let flow
let loadSequence = 0
let savedDraft = ''
const destination = computed(() => entry.value && getCaseDestination(entry.value))
const draftPayload = () => ({
  professional: draft.value.professional,
  confirmedAbsent: draft.value.confirmedAbsent.filter(group => !draft.value.professional[group.toLowerCase()].length),
})

function applyDraft(value) {
  draft.value = value
  savedDraft = JSON.stringify(draftPayload())
}

async function load() {
  const sequence = ++loadSequence
  const caseId = route.params.caseId
  const current = () => sequence === loadSequence
  loading.value = true
  error.value = ''
  feedback.value = ''
  entry.value = null
  draft.value = null
  reviewed.value = false
  editorPending.value = false
  retryPending.value = false
  viewMode.value = 'edit'
  flow = createCaseReviewFlow({
    saveDraft: (body, key) => saveCaseDraft(caseId, body, key),
    readDraft: () => caseReview(caseId),
    confirm: (body, key) => caseAction(caseId, 'confirm', body, key),
  })
  try {
    const row = await cases.loadCase(caseId)
    if (!current()) return
    entry.value = row
    if (row.processingStatus !== 'REVIEW_REQUIRED') return
    const facts = await caseReview(caseId)
    if (current()) applyDraft(facts)
  } catch (failure) {
    if (current()) error.value = failure.message
  } finally {
    if (current()) loading.value = false
  }
}

async function perform(action) {
  if (busy.value || editorPending.value || !draft.value) return
  if (action === 'confirm' && !reviewed.value) return
  const id = route.params.caseId
  const sequence = loadSequence
  const current = () => sequence === loadSequence
  const operation = flow
  busy.value = true
  feedback.value = ''
  error.value = ''
  try {
    const facts = draftPayload()
    const result = await operation.run({
      revision: draft.value.revision, facts,
      factsChanged: JSON.stringify(facts) !== savedDraft,
      confirm: action === 'confirm',
    }, (state, stage) => {
      if (!current()) return
      draft.value.revision = state.revision
      if (stage === 'saveDraft') savedDraft = JSON.stringify(state.facts)
      if (stage === 'readDraft') applyDraft(state.draft)
    })
    if (!current()) return
    retryPending.value = false
    if (result.confirm) {
      entry.value = { ...entry.value, processingStatus: 'CONFIRMED', confirmedAt: new Date().toISOString() }
      draft.value = null
      await router.push({ name: 'SimulationProgress', params: { caseId: id } })
    } else feedback.value = 'All review changes saved.'
  } catch (failure) {
    if (current()) {
      error.value = failure.message
      retryPending.value = operation.hasPending
    }
  } finally {
    if (current()) busy.value = false
  }
}

function hasUnsavedChanges() {
  return draft.value && (editorPending.value || retryPending.value || JSON.stringify(draftPayload()) !== savedDraft)
}
async function mayDiscard() {
  if (busy.value && draft.value) return false
  if (!hasUnsavedChanges()) return true
  try {
    await ElMessageBox.confirm(t('Leave this review? Unsaved changes will be lost. A save with an uncertain result may already have reached the server.'),
      t('Leave Review'), { type: 'warning', confirmButtonText: t('Leave'), cancelButtonText: t('Keep Editing') })
    return true
  } catch { return false }
}
async function reloadDraft() { if (await mayDiscard()) await load() }
function beforeUnload(event) {
  if (busy.value || hasUnsavedChanges()) { event.preventDefault(); event.returnValue = '' }
}
globalThis.window?.addEventListener('beforeunload', beforeUnload)
onBeforeRouteLeave(mayDiscard)
onBeforeRouteUpdate((to, from) => to.params.caseId === from.params.caseId || mayDiscard())
watch(() => route.params.caseId, load, { immediate: true })
watch(() => [draft.value?.professional, draft.value?.confirmedAbsent],
  () => { if (!busy.value) reviewed.value = false }, { deep: true, flush: 'sync' })
watch(editorPending, value => { if (value) reviewed.value = false }, { flush: 'sync' })
onBeforeUnmount(() => { loadSequence++; globalThis.window?.removeEventListener('beforeunload', beforeUnload) })
</script>

<template>
  <CandidateLayout>
    <h1>{{ $t('Review your CV') }}</h1>
    <p>{{ $t("Case") }} {{ route.params.caseId }}</p>
    <p v-if="loading" role="status">{{ $t("Loading case…") }}</p>
    <ElAlert v-if="error && !draft" :title="$t(error)" type="error" :closable="false" />
    <ElButton v-if="error && !draft" :disabled="busy || loading" @click="load">{{ $t("Reload Case") }}</ElButton>
    <ElButton v-if="error && draft && !retryPending" :disabled="busy" @click="reloadDraft">{{ $t("Reload Saved Draft") }}</ElButton>
    <template v-if="draft">
      <p>{{ $t('Check each CV section, correct any details and review empty sections before confirming.') }}</p>
      <ElAlert v-for="warning in draft.extractionWarnings ?? []" :key="warning"
        type="warning" :closable="false" :title="warning" />
      <ElAlert v-if="draft.unresolvedRequiredFields.length" type="warning" :closable="false"
        :title="$t('Unresolved requirements from the last saved draft:') + ' ' + draft.unresolvedRequiredFields.map(field => $t(field)).join(', ')" />
      <div class="view-switch" role="group" :aria-label="$t('CV view')">
        <ElRadioGroup v-model="viewMode" :disabled="editorPending">
          <ElRadioButton value="edit">{{ $t('Edit information') }}</ElRadioButton>
          <ElRadioButton value="profile">{{ $t('Profile preview') }}</ElRadioButton>
        </ElRadioGroup>
      </div>
      <CvProfileView v-if="viewMode === 'profile'" :professional="draft.professional" status="Draft preview" />
      <CvFactsEditor v-show="viewMode === 'edit'" v-model="draft.professional" v-model:confirmed-absent="draft.confirmedAbsent" require-absence :locked="locked" @pending-change="editorPending = $event" />

      <section class="confirmation-panel">
      <h2>{{ $t('Confirm your CV information') }}</h2>
      <p>{{ $t("Confirm and Continue saves your review, locks the facts and opens simulation progress.") }}</p>
      <p>{{ $t("After confirmation, the server requests deletion of any original PDF. Check its status on simulation progress.") }}</p>
      <ElCheckbox v-model="reviewed" :disabled="locked || editorPending">{{ $t('I have reviewed my CV information.') }}</ElCheckbox>
      <p v-if="retryPending" role="status">{{ $t("The previous save result is uncertain. Retry it before making further changes.") }}</p>
      <ElAlert v-if="error" :title="$t(error)" type="error" :closable="false" />
      <p v-if="feedback" role="status">{{ $t(feedback) }}</p>
      <div class="review-actions">
        <ElButton v-if="retryPending" :loading="busy" @click="perform('retry')">{{ $t("Retry Previous Save") }}</ElButton>
        <template v-else>
          <ElButton :disabled="locked || editorPending" :loading="busy" @click="perform('save')">{{ $t("Save All Changes") }}</ElButton>
          <ElButton type="primary" :disabled="locked || editorPending || !reviewed" :loading="busy" @click="perform('confirm')">{{ $t("Confirm and Continue") }}</ElButton>
        </template>
      </div>
      </section>
    </template>
    <template v-else-if="destination && !loading && destination.name !== 'CvReview'">
      <p>{{ $t(entry.confirmedAt ? 'Professional facts are confirmed and locked.' : 'The draft is not ready to review.') }}</p>
      <ElButton type="primary" @click="router.replace(destination)">{{ $t("Continue Case") }}</ElButton>
    </template>
  </CandidateLayout>
</template>

<style scoped>
.view-switch { margin:18px 0; }
.confirmation-panel { padding:20px; margin:24px 0; border:1px solid var(--sr-border); border-radius:10px; }
.review-actions { display:flex; flex-wrap:wrap; gap:12px; margin-top:16px; }
.review-actions .el-button { margin:0; white-space:normal; height:auto; min-height:34px; max-width:100%; line-height:1.5; }
</style>

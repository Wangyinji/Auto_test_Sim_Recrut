import test from 'node:test'
import assert from 'node:assert/strict'
import { fileURLToPath } from 'node:url'
import { createPinia } from 'pinia'
import { createServer } from 'vite'
import { getCaseDestination, selectCaseSummary, sortCaseSummaries } from '../src/utils/case-history.js'

const fixture = (status = 'AWAITING_UPLOAD', confirmed = false) => ({
  caseId: 'CASE', jobTitle: 'Software Engineer', version: 2, processingStatus: status,
  createdAt: '2026-10-10T08:00:00Z', uploadedAt: null,
  expiresAt: new Date(Date.now() + 100000).toISOString(), confirmedAt: confirmed ? new Date().toISOString() : null,
})

test('continue uses each retained state and distinguishes extraction from assessment failures', () => {
  const routes = {
    AWAITING_UPLOAD: 'CvUpload', UPLOADED: 'CvUpload', EXTRACTING: 'CvUpload',
    REVIEW_REQUIRED: 'CvReview', CONFIRMED: 'SimulationProgress',
    AUTOMATED_RUNNING: 'SimulationProgress', AUTOMATED_COMPLETE: 'SimulationResults',
    FAILED_RETRYABLE: 'CvUpload', FAILED_FINAL: 'CvUpload',
  }
  for (const [status, name] of Object.entries(routes)) assert.equal(getCaseDestination(fixture(status)).name, name)
  assert.equal(getCaseDestination(fixture('FAILED_RETRYABLE', true)).name, 'SimulationProgress')
  assert.equal(getCaseDestination(fixture('FAILED_FINAL', true)).name, 'SimulationProgress')
  assert.equal(getCaseDestination(fixture('PURGING')), null)
  assert.equal(getCaseDestination(fixture('UNKNOWN')), null)
})

test('a score appears only for a completed case and no private field enters the list', () => {
  const entry = { ...fixture('AUTOMATED_COMPLETE', true),
    resultSummary: { objective: 90, reason: 'private' }, file: { name: 'private.pdf' }, reviewDraft: { private: true } }
  const summary = selectCaseSummary(entry)
  assert.equal(summary.score, 90)
  assert.equal(summary.actionLabel, 'View Results')
  assert.equal(JSON.stringify(summary).includes('private'), false)
  for (const objective of [NaN, -1, 101, '90', undefined]) {
    assert.equal(selectCaseSummary({ ...entry, resultSummary: { objective } }).score, null)
  }
  assert.equal(selectCaseSummary({ ...entry, resultSummary: { objective: 0 } }).score, 0)
  assert.equal(selectCaseSummary({ ...entry, processingStatus: 'AUTOMATED_RUNNING' }).score, null)
})

test('newest upload sorting falls back to creation time without changing source order', () => {
  const rows = [
    { caseId: 'case-1', createdAt: '2026-10-10T08:00:00Z', uploadedAt: '2026-10-10T10:00:00Z' },
    { caseId: 'case-2', createdAt: '2026-10-10T11:00:00Z', uploadedAt: null },
    { caseId: 'case-3', createdAt: '2026-10-09T08:00:00Z', uploadedAt: '2026-10-10T09:00:00Z' },
  ]
  assert.deepEqual(sortCaseSummaries(rows).map((row) => row.caseId), ['case-2', 'case-1', 'case-3'])
  assert.equal(rows[0].caseId, 'case-1')
})

test('the store hides expired cases, drops a deleted case and clears everything on sign-out', async () => {
  const server = await createServer({ root: fileURLToPath(new URL('../', import.meta.url)),
    server: { middlewareMode: true, hmr: false }, appType: 'custom' })
  try {
    const { default: request } = await server.ssrLoadModule('/src/utils/request.js')
    const { useCasesStore } = await server.ssrLoadModule('/src/store/modules/cases.js')
    const { useAuthStore } = await server.ssrLoadModule('/src/store/modules/auth.js')
    const pinia = createPinia(), cases = useCasesStore(pinia), auth = useAuthStore(pinia)
    const row = { jobTitle: 'Engineer', version: 1, processingStatus: 'CONFIRMED', createdAt: '2026-10-10T08:00:00' }
    request.defaults.adapter = async config => ({ config, status: 200, data: { code: 0, data: config.method === 'delete' ? null : { total: 2, items: [
      { ...row, caseId: 'VISIBLE', purgeAt: new Date(Date.now() + 100000).toISOString() },
      { ...row, caseId: 'EXPIRED', purgeAt: '2020-01-01T00:00:00Z' }] } } })
    await cases.loadHistory()
    assert.deepEqual(cases.listOwnedCases().map(entry => entry.caseId), ['VISIBLE'])
    await cases.deleteCase('VISIBLE')
    assert.deepEqual(cases.listOwnedCases(), [])
    await cases.loadHistory()
    auth.currentUser = { username: 'candidate', roles: ['candidate'] }
    await auth.logout()
    assert.equal(auth.isSignedIn, false)
    assert.deepEqual(cases.cases, {})
  } finally { await server.close() }
})

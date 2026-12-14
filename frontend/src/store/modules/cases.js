import { defineStore } from 'pinia'
import { caseAction, caseDetail, caseExpiry, caseList, caseResults, createCase, deleteCase, uploadCaseCv } from '../../api/cases.js'
import { selectCaseSummary, sortCaseSummaries } from '../../utils/case-history.js'

const operations = new Map()
let uploadOperations = new WeakMap()
async function caseMutation(operation, send) {
  const signature = JSON.stringify(operation)
  const key = operations.get(signature) || crypto.randomUUID()
  operations.set(signature, key)
  try {
    const result = await send(key)
    operations.delete(signature)
    return result
  } catch (error) {
    // A request timeout does not establish whether the server committed it.
    if (error.status >= 400 && error.status < 500 && error.status !== 408) operations.delete(signature)
    throw error
  }
}

export const useCasesStore = defineStore('cases', {
  state: () => ({ cases: {} }),
  actions: {
    getOwnedCase(caseId, now = Date.now()) {
      const entry = this.cases[caseId]
      return entry && (!entry.expiresAt || Date.parse(entry.expiresAt) > now) ? entry : null
    },
    async createCase(job) {
      const row = await caseMutation(['create', job.jobVersionId], key => createCase(job.jobVersionId, key))
      this.cases[row.caseId] = {
        ...row, jobId: job.jobId, jobTitle: job.title, version: job.version,
        jobVersionId: job.jobVersionId, expiresAt: caseExpiry(row.expiresAt),
      }
      return row.caseId
    },
    async uploadCv(caseId, { file }) {
      if (!file) throw new Error('Select a PDF before uploading.')
      const keys = uploadOperations.get(file) || new Map()
      if (!keys.has(caseId)) keys.set(caseId, crypto.randomUUID())
      uploadOperations.set(file, keys)
      const row = await uploadCaseCv(caseId, file, keys.get(caseId))
      keys.delete(caseId)
      this.cases[caseId] = { ...this.cases[caseId], ...row, expiresAt: caseExpiry(row.expiresAt) }
    },
    async runSimulation(caseId, retry = false) {
      const action = retry ? 'retry' : 'run'
      const row = await caseMutation([action, caseId], key => caseAction(caseId, action, {}, key))
      this.cases[caseId] = { ...this.cases[caseId], ...row, expiresAt: caseExpiry(row.expiresAt) }
    },
    retryCase(caseId) { return this.runSimulation(caseId, true) },
    loadResults(caseId) { return caseResults(caseId) },
    listOwnedCases(now = Date.now()) {
      return sortCaseSummaries(Object.values(this.cases)
        .filter(entry => this.getOwnedCase(entry.caseId, now)).map(selectCaseSummary))
    },
    async loadHistory() {
      this.cases = {}
      const rows = await caseList()
      this.cases = Object.fromEntries(rows.map(row => [row.caseId, row]))
    },
    async deleteCase(caseId) {
      await caseMutation(['delete', caseId], key => deleteCase(caseId, key))
      delete this.cases[caseId]
    },
    async loadCase(caseId) {
      const row = await caseDetail(caseId)
      return { ...this.cases[caseId], ...row, cleanupStatus: row.cleanupStatus ?? null, failure: row.message }
    },
    clearCases() {
      this.cases = {}
      operations.clear()
      uploadOperations = new WeakMap()
    },
  },
})

export function isCaseProcessing(entry) {
  return Boolean(entry && ['UPLOADED', 'EXTRACTING'].includes(entry.processingStatus))
}

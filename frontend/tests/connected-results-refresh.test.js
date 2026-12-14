import test from 'node:test'
import assert from 'node:assert/strict'
import { createRenderer, h, ssrContextKey } from 'vue'
import { createMemoryHistory, createRouter, RouterView } from 'vue-router'
import { createPinia } from 'pinia'
import { createServer } from 'vite'
import { fileURLToPath } from 'node:url'

const renderer = createRenderer({ createComment: () => ({}), createText: () => ({}), createElement: () => ({}),
  insert() {}, remove() {}, parentNode: () => null, nextSibling: () => null, setText() {}, setElementText() {}, patchProp() {} })
async function settle(condition) {
  for (let i = 0; i < 100 && !condition(); i++) await new Promise(resolve => setImmediate(resolve))
  assert.ok(condition(), 'results did not reach the expected state')
}

test('connected result page updates partial ML results, survives an outage and stops polling after completion', async t => {
  const server = await createServer({ mode: 'connected', root: fileURLToPath(new URL('../', import.meta.url)),
    server: { middlewareMode: true, hmr: false }, appType: 'custom' })
  let app
  try {
    const component = { ...(await server.ssrLoadModule('/src/views/candidate/cases/result.vue')).default, render: () => null }
    const { useCasesStore } = await server.ssrLoadModule('/src/store/modules/cases.js')
    const pinia = createPinia(), cases = useCasesStore(pinia)
    let status = 'AUTOMATED_RUNNING', reads = 0, outage = false
    cases.loadConnectedCase = async caseId => ({ caseId, processingStatus: status, confirmedAt: new Date().toISOString() })
    cases.loadResults = async caseId => {
      reads++
      if (outage) throw new Error('Temporary results outage')
      return { caseId, automatedStatus: status, objective: { displayScore: 100 },
        neutral: status === 'AUTOMATED_COMPLETE' ? { acceptanceScore: 0.8 } : null,
        biased: status === 'AUTOMATED_COMPLETE' ? { acceptanceScore: 0.7 } : null,
        humans: { standard: { status: 'Not assigned' }, instructedBias: { status: 'Not assigned' } } }
    }
    const router = createRouter({ history: createMemoryHistory(), routes: [{ path: '/cases/:caseId/result', component }] })
    await router.push('/cases/CASE/result')
    t.mock.timers.enable({ apis: ['setInterval'] })
    app = renderer.createApp({ render: () => h(RouterView) })
    app.use(pinia); app.use(router); app.provide(ssrContextKey, { modules: new Set() }); app.mount({})
    let vnode = app._instance.subTree
    while (vnode?.component && vnode.type !== component) vnode = vnode.component.subTree
    const state = vnode.component.setupState
    await settle(() => state.results && !state.loading)
    assert.equal(state.results.objective.displayScore, 100)
    assert.equal(state.automatedStatus(null), 'Pending')
    const initialReads = reads
    outage = true
    t.mock.timers.tick(2000)
    await settle(() => reads > initialReads && !state.busy)
    assert.equal(state.results.objective.displayScore, 100, 'an outage must preserve the completed rule result')
    assert.equal(state.error, 'Temporary results outage')
    outage = false
    status = 'AUTOMATED_COMPLETE'
    t.mock.timers.tick(2000)
    await settle(() => state.results?.biased?.acceptanceScore === 0.7 && !state.loading)
    assert.equal(state.results.neutral.acceptanceScore, 0.8)
    assert.equal(state.automatedStatus(state.results.biased), 'Complete')
    const completedReads = reads
    t.mock.timers.tick(6000)
    await new Promise(resolve => setImmediate(resolve))
    assert.equal(reads, completedReads, 'completed assessments must stop polling')
    app.unmount(); app = null
    t.mock.timers.tick(6000)
    assert.equal(reads, completedReads)
  } finally { app?.unmount(); t.mock.timers.reset(); await server.close() }
})

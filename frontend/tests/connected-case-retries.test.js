import test from 'node:test'
import assert from 'node:assert/strict'
import { createServer } from 'vite'
import { createPinia } from 'pinia'
import { fileURLToPath } from 'node:url'

test('connected case operations retain their keys after HTTP 408 and release them after a definite result', async t => {
  const server = await createServer({ mode: 'connected', root: fileURLToPath(new URL('../', import.meta.url)),
    server: { middlewareMode: true, hmr: false }, appType: 'custom' })
  try {
    const { default: request } = await server.ssrLoadModule('/src/utils/request.js')
    const { useCasesStore } = await server.ssrLoadModule('/src/store/modules/cases.js')
    const store = useCasesStore(createPinia())
    let failure = 0
    const calls = []
    request.defaults.adapter = async config => {
      calls.push({ url: config.url, body: config.data, key: config.headers['Idempotency-Key'] })
      if (failure) {
        const status = failure; failure = 0
        throw Object.assign(new Error('Synthetic request failure'), { config, response: { status, data: {} } })
      }
      return { config, status: 200, data: { code: 0, data: { caseId: 'CASE', processingStatus: 'AWAITING_UPLOAD' } } }
    }
    const operations = {
      create: () => store.createCase({ jobVersionId: 'VERSION' }),
      run: () => store.runSimulation('CASE'),
      retry: () => store.retryCase('CASE'),
      delete: () => store.deleteCase('CASE'),
    }
    for (const [name, run] of Object.entries(operations)) {
      await t.test(name, async () => {
        store.clearCases(); calls.length = 0; failure = 408
        await assert.rejects(run(), error => error.status === 408)
        await run()
        assert.deepEqual(calls[0], calls[1])
        await run()
        assert.notEqual(calls[1].key, calls[2].key, 'a successful operation releases its key')
        failure = 422
        await assert.rejects(run(), error => error.status === 422)
        await run()
        assert.notEqual(calls[3].key, calls[4].key, 'a definite rejection allows a corrected operation')
      })
    }
  } finally { await server.close() }
})

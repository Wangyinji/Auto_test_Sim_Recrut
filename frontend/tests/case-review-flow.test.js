import test from 'node:test'
import assert from 'node:assert/strict'
import { createCaseReviewFlow } from '../src/utils/case-review-flow.js'

function fixture(overrides = {}) {
  const calls = []
  let revision = 3, keys = 0
  const facts = { professional: { skills: [{ skillCode: 'JAVA' }] }, confirmedAbsent: ['PROJECTS'] }
  const api = Object.fromEntries(['saveDraft', 'confirm'].map(action => [action, async (body, key) => {
    calls.push({ action, body: structuredClone(body), key })
    assert.equal(body.revision, revision)
    revision++
    return { revision }
  }]))
  api.readDraft = async () => {
    calls.push({ action: 'readDraft' })
    return { ...structuredClone(facts), revision, unresolvedRequiredFields: [] }
  }
  Object.assign(api, overrides)
  const input = { revision, facts, factsChanged: true, confirm: true }
  return { calls, api, input, flow: createCaseReviewFlow(api, () => `operation-${++keys}`) }
}

test('one confirmation saves the corrected facts first and then confirms that revision', async () => {
  const { flow, input, calls } = fixture()
  const before = structuredClone(input), updates = []
  const result = await flow.run(input, (state, action) => updates.push([action, state.revision]))
  assert.deepEqual(calls.map(call => call.action), ['saveDraft', 'readDraft', 'confirm'])
  assert.deepEqual(calls.filter(call => call.body).map(call => call.body.revision), [3, 4])
  assert.deepEqual(calls[0].body, { ...input.facts, revision: 3 })
  assert.deepEqual(calls[2].body, { revision: 4, confirmed: true })
  assert.deepEqual(input, before)
  assert.equal(result.revision, 5)
  assert.equal(updates.length, 3)
  assert.equal(flow.hasPending, false)
})

test('unchanged facts are confirmed directly; saving a draft never confirms', async () => {
  const confirming = fixture()
  await confirming.flow.run({ ...confirming.input, factsChanged: false })
  assert.deepEqual(confirming.calls.map(call => call.action), ['confirm'])
  const saving = fixture()
  await saving.flow.run({ ...saving.input, confirm: false })
  assert.deepEqual(saving.calls.map(call => call.action), ['saveDraft', 'readDraft'])
})

test('a lost save response freezes its original request and resumes without replaying it under a new key', async () => {
  const { flow, input, calls, api } = fixture()
  const save = api.saveDraft, attempts = []
  api.saveDraft = async (body, key) => {
    attempts.push({ body: structuredClone(body), key })
    if (attempts.length === 1) throw new Error('Connection lost')
    return save(body, key)
  }
  await assert.rejects(flow.run(input), /Connection lost/)
  assert.equal(flow.hasPending, true)
  input.facts.professional.skills[0].skillCode = 'PYTHON'; input.confirm = false
  const result = await flow.run(input)
  assert.deepEqual(attempts[0], attempts[1])
  assert.equal(result.confirm, true)
  assert.equal(calls.at(-1).action, 'confirm')
})

test('a failed refresh retries the read without saving facts twice', async () => {
  const { flow, input, calls, api } = fixture()
  const read = api.readDraft
  let attempts = 0
  api.readDraft = async () => { if (++attempts === 1) throw new Error('Read unavailable'); return read() }
  await assert.rejects(flow.run(input), /Read unavailable/)
  await flow.run(input)
  assert.equal(calls.filter(call => call.action === 'saveDraft').length, 1)
  assert.equal(attempts, 2)
})

test('a lost confirmation response can retry after the case has already been locked', async () => {
  const { flow, input, api, calls } = fixture()
  const confirm = api.confirm, attempts = []
  let receipt
  api.confirm = async (body, key) => {
    attempts.push({ body: structuredClone(body), key })
    if (!receipt) { receipt = await confirm(body, key); throw new Error('Response lost after confirmation') }
    return receipt
  }
  await assert.rejects(flow.run(input), /Response lost/)
  const result = await flow.run(input)
  assert.deepEqual(attempts[0], attempts[1])
  assert.equal(result.confirm, true)
  assert.equal(calls.filter(call => call.action === 'confirm').length, 1)
})

test('definitive validation failure allows correction and prevents confirmation', async () => {
  const { flow, input, api, calls } = fixture()
  api.saveDraft = async () => { throw Object.assign(new Error('Remove contact details'), { status: 400 }) }
  await assert.rejects(flow.run(input), /Remove contact details/)
  assert.equal(flow.hasPending, false)
  assert.equal(calls.some(call => call.action === 'confirm'), false)
})

test('a concurrent revision change blocks later writes and confirmation', async () => {
  const { flow, input, api, calls } = fixture()
  api.readDraft = async () => ({ ...input.facts, revision: 100 })
  await assert.rejects(flow.run(input), error => error.status === 409)
  assert.equal(flow.hasPending, false)
  assert.deepEqual(calls.map(call => call.action), ['saveDraft'])
})


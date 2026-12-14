import test from 'node:test'
import assert from 'node:assert/strict'
import { createJobForm, validateWeights, weightUnits } from '../src/utils/job-form.js'

const form = (percentages, activeCriteria = ['Skills', 'Experience']) => ({ ...createJobForm(), percentages, activeCriteria })

test('a new job form starts empty with five equal weights that total 100%', () => {
  const created = createJobForm()
  assert.deepEqual(created.requirements, [])
  assert.deepEqual(validateWeights(created), [])
  created.activeCriteria.pop()
  assert.equal(createJobForm().activeCriteria.length, 5, 'forms must not share state')
})

test('weights accept at most five decimals and stay between 0 and 100', () => {
  assert.equal(weightUnits('12.34567'), 1234567)
  for (const value of ['', '-1', '100.00001', '1.123456', 'abc', '1e2']) assert.equal(weightUnits(value), null, value)
})

test('weights must total exactly 100% and an inactive category must be zero', () => {
  assert.deepEqual(validateWeights(form(['60', '40', '0', '0', '0'])), [])
  assert.match(validateWeights(form(['60', '39.99999', '0', '0', '0'])).join(' '), /exactly 100%/)
  assert.match(validateWeights(form(['60', '30', '10', '0', '0'])).join(' '), /Education: an inactive category/)
  assert.match(validateWeights(form(['x', '40', '0', '0', '0'])).join(' '), /from 0 to 100/)
  assert.match(validateWeights(form(['0', '0', '0', '0', '0'], [])).join(' '), /at least one active/)
})

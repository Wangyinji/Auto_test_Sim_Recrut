import test from 'node:test'
import assert from 'node:assert/strict'
import { validateIdentifier, validatePassword } from '../src/utils/login-validation.js'
import { readRememberedIdentifier, saveRememberedIdentifier } from '../src/utils/remembered-account.js'

function validationError(validator, value) {
  let result
  validator({}, value, (error) => { result = error?.message })
  return result
}

test('login input validation handles empty fields and malformed emails', () => {
  assert.match(validationError(validateIdentifier, '  '), /enter your username/)
  assert.match(validationError(validateIdentifier, 'user@example'), /valid email/)
  assert.match(validationError(validateIdentifier, 'sample user'), /spaces/)
  assert.match(validationError(validateIdentifier, 'a'.repeat(255)), /254 characters/)
  assert.equal(validationError(validateIdentifier, 'sample'), undefined)
  assert.equal(validationError(validateIdentifier, ' sample@simrecrut.test '), undefined)
  assert.match(validationError(validatePassword, ''), /enter your password/)
})

test('Remember Me saves only an identifier and handles unavailable storage', () => {
  const entries = new Map()
  globalThis.localStorage = {
    getItem: (key) => entries.get(key) ?? null,
    setItem: (key, value) => entries.set(key, value),
    removeItem: (key) => entries.delete(key),
  }
  try {
    assert.equal(saveRememberedIdentifier(' sample ', true), true)
    assert.equal(readRememberedIdentifier(), 'sample')
    assert.deepEqual([...entries.values()], ['sample'])
    assert.equal(saveRememberedIdentifier('sample', false), true)
    assert.equal(readRememberedIdentifier(), '')
    globalThis.localStorage = {
      getItem: () => { throw new Error('Storage unavailable') },
      setItem: () => { throw new Error('Storage unavailable') },
    }
    assert.equal(readRememberedIdentifier(), '')
    assert.equal(saveRememberedIdentifier('sample', true), false)
  } finally {
    delete globalThis.localStorage
  }
})

import test from 'node:test'
import assert from 'node:assert/strict'
import {
  validateUsername, validateEmail, validateNewPassword, validatePasswordConfirmation, validateAgreement,
} from '../src/utils/registration-validation.js'

function errorMessage(validator, value) {
  let message
  validator({}, value, (error) => { message = error?.message })
  return message
}

test('registration follows backend password code points and email limits', () => {
  for (const value of ['', 'a'.repeat(11)]) {
    assert.match(errorMessage(validateNewPassword, value), /at least 12/)
  }
  assert.match(errorMessage(validateNewPassword, 'a'.repeat(129)), /too long/)
  for (const value of ['a'.repeat(12), 'a'.repeat(128), 'a long passphrase', '\u{1f600}'.repeat(12)]) {
    assert.equal(errorMessage(validateNewPassword, value), undefined)
  }
  assert.match(errorMessage(validateNewPassword, '\u{1f600}'.repeat(11)), /at least 12/)
  assert.equal(errorMessage(validateEmail, 'user@' + 'a'.repeat(120) + '.test'), undefined)
  assert.match(errorMessage(validateEmail, 'user@' + 'a'.repeat(250) + '.test'), /254/)
})

test('registration rules reject missing fields and malformed values', () => {
  assert.match(errorMessage(validateUsername, ''), /enter a username/)
  for (const value of ['ab', 'a'.repeat(21), 'user name', 'user@name']) {
    assert.match(errorMessage(validateUsername, value), /3-20/)
  }
  assert.equal(errorMessage(validateUsername, 'Student_01'), undefined)
  assert.match(errorMessage(validateEmail, ''), /valid email/)
  assert.match(errorMessage(validateEmail, 'user@example'), /valid email/)
  assert.equal(errorMessage(validateEmail, ' student@example.test '), undefined)
  assert.match(validatePasswordConfirmation('Student123!', ''), /confirm/)
  assert.match(validatePasswordConfirmation('Student123!', 'Student124!'), /do not match/)
  assert.equal(validatePasswordConfirmation('Student123!', 'Student123!'), '')
  assert.match(errorMessage(validateAgreement, false), /read/)
  assert.equal(errorMessage(validateAgreement, true), undefined)
})

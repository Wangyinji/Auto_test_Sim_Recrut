import { t } from '../i18n/index.js'
export function validateUsername(_rule, value, callback) {
  const username = value.trim()
  if (!username) {
    callback(new Error(t('Please enter a username.')))
  } else if (!/^[A-Za-z0-9_]{3,20}$/.test(username)) {
    callback(new Error(t('Use 3-20 characters: letters, numbers or underscores.')))
  } else {
    callback()
  }
}

export function validatePasswordConfirmation(password, confirmation) {
  if (!confirmation) return t('Please confirm your password.')
  if (confirmation !== password) return t('Passwords do not match.')
  return ''
}

export function validateNewPassword(_rule, value, callback) {
  const length = [...value].length
  if (length < 12) return callback(new Error(t('Use at least 12 characters.')))
  callback(length <= 128 ? undefined : new Error(t('This password is too long.')))
}

export function validateEmail(_rule, value, callback) {
  const email = value.trim()
  callback(email.length <= 254 && /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email) ? undefined
    : new Error(t('Please enter a valid email address of up to 254 characters.')))
}

export function validateAgreement(_rule, value, callback) {
  callback(value ? undefined : new Error(t('Please read the registration and privacy notices.')))
}

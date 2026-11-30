import assert from 'node:assert/strict'
import test from 'node:test'
import { fileURLToPath } from 'node:url'
import { normalizePath, resolveConfig } from 'vite'

const root = fileURLToPath(new URL('../', import.meta.url))

test('shared root configuration keeps private service variables out of frontend env', async () => {
  const config = await resolveConfig({ root }, 'serve', 'connected')
  assert.equal(normalizePath(config.envDir), normalizePath(fileURLToPath(new URL('../../', import.meta.url))).replace(/\/$/, ''))
  assert.equal(config.define['import.meta.env.VITE_APP_DEMO_MODE'], '"false"')
  for (const key of Object.keys(config.env)) {
    assert.ok(key.startsWith('VITE_') || ['BASE_URL', 'MODE', 'DEV', 'PROD', 'SSR'].includes(key), key)
  }
  assert.equal(config.env.SMTP_PASSWORD, undefined)
  assert.equal(config.env.DB_PASSWORD, undefined)
  assert.equal(config.env.DEEPSEEK_API_KEY, undefined)
})

test('explicit demo mode and production API prefix survive removal of frontend env files', async () => {
  const demo = await resolveConfig({ root }, 'serve', 'demo')
  assert.equal(demo.define['import.meta.env.VITE_APP_DEMO_MODE'], '"true"')
  const production = await resolveConfig({ root }, 'build', 'production')
  assert.equal(production.define['import.meta.env.VITE_APP_BASE_API'], '"/prod-api"')
})

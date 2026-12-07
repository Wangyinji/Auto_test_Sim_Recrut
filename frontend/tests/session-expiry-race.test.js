import test from 'node:test'
import assert from 'node:assert/strict'
import { createServer } from 'vite'
import { fileURLToPath } from 'node:url'

test('a late 401 from an earlier session cannot revoke a newer sign-in', async () => {
  const previousDocument = globalThis.document, previousLocation = globalThis.location
  const cookies = new Map(), redirects = []
  const cookieDocument = {
    get cookie() { return [...cookies].map(([key, value]) => `${key}=${value}`).join('; ') },
    set cookie(value) {
      const [pair, ...attributes] = value.split(';'), split = pair.indexOf('=')
      const key = pair.slice(0, split), expiry = attributes.find(value => /^\s*expires=/i.test(value))
      if (expiry && Date.parse(expiry.split('=').slice(1).join('=')) <= Date.now()) cookies.delete(key)
      else cookies.set(key, pair.slice(split + 1))
    },
  }
  globalThis.location = { protocol: 'http:', pathname: '/candidate/cases', search: '', assign: value => redirects.push(value) }
  const server = await createServer({ mode: 'connected', root: fileURLToPath(new URL('../', import.meta.url)),
    server: { middlewareMode: true, hmr: false }, appType: 'custom' })
  try {
    const { default: request } = await server.ssrLoadModule('/src/utils/request.js')
    const { getToken, setToken } = await server.ssrLoadModule('/src/utils/auth.js')
    globalThis.document = cookieDocument
    for (const envelope of [false, true]) {
      let finish, entered
      const ready = new Promise(resolve => { entered = resolve })
      request.defaults.adapter = config => new Promise((resolve, reject) => {
        finish = () => envelope
          ? resolve({ config, status: 200, data: { code: 401, message: 'Session expired.' } })
          : reject(Object.assign(new Error('Unauthorized'), { config, response: { status: 401, data: {} } }))
        entered()
      })
      setToken('earlier-test-session')
      const pending = request({ url: '/api/v1/auth/me', silent: true })
      const rejected = assert.rejects(pending)
      await ready
      setToken('newer-test-session')
      finish(); await rejected
      assert.equal(getToken(), 'newer-test-session')
      assert.equal(redirects.length, 0)
    }
    request.defaults.adapter = async config => {
      throw Object.assign(new Error('Unauthorized'), { config, response: { status: 401, data: {} } })
    }
    await assert.rejects(request({ url: '/api/v1/auth/me', silent: true }))
    assert.equal(getToken(), undefined, 'an actual current-session expiry still revokes the token')
    assert.equal(redirects.length, 1)
  } finally {
    await server.close()
    if (previousDocument === undefined) delete globalThis.document; else globalThis.document = previousDocument
    if (previousLocation === undefined) delete globalThis.location; else globalThis.location = previousLocation
  }
})

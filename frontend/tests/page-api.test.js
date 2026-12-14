// Exercise the real transport adapter without writing to a shared database.
import assert from 'node:assert/strict'
import { test } from 'node:test'
import { createServer } from 'vite'
import { fileURLToPath } from 'node:url'

test('connected page adapters use the Java contracts and preserve access errors', async () => {
  const server = await createServer({ root: fileURLToPath(new URL('../', import.meta.url)),
    server: { middlewareMode: true, hmr: false }, appType: 'custom' })
  try {
    const { default: request } = await server.ssrLoadModule('/src/utils/request.js')
    const admin = await server.ssrLoadModule('/src/api/administration.js')
    const jobs = await server.ssrLoadModule('/src/api/jobs.js')
    const cases = await server.ssrLoadModule('/src/api/cases.js')
    const seen = []
    const professional = { skills: [{ skillCode: 'JAVA' }], experience: [], education: [], languages: [], projects: [] }
    const user = { userId: 'USER', username: 'candidate', roles: ['CANDIDATE'], revision: 3 }
    request.defaults.adapter = async config => {
      seen.push(config)
      const url = new URL(config.url, 'http://local')
      const reply = data => ({ config, status: 200, data: { code: 0, data } })
      const { pathname } = url
      if (pathname === '/api/v1/admin/users' && config.method === 'get') {
        const page = Number(url.searchParams.get('page'))
        return reply({ items: [{ ...user, userId: String(page) }], total: 2, page, pageSize: 100 })
      }
      if (pathname.startsWith('/api/v1/admin/') && !pathname.startsWith('/api/v1/admin/jobs')) return reply(user)
      if (pathname === '/api/v1/candidate/jobs') return reply({ items: [{ jobVersionId: 'VERSION' }], total: 1 })
      if (pathname === '/api/v1/candidate/cases/CASE/status') return reply({ processingStatus: 'EXTRACTING',
        expiresAt: '2026-12-03T01:27:00', confirmedAt: null, updatedAt: '2026-12-02T01:27:00' })
      if (pathname === '/api/v1/candidate/cases/CASE/resume') return reply({ caseId: 'CASE', revision: 4,
        processingStatus: 'REVIEW_REQUIRED', expiresAt: '2026-12-03T01:27:00' })
      if (pathname === '/api/v1/candidate/cases/CASE/results') return reply({
        job: { title: 'Engineer' }, objective: { displayScore: 0 }, privacy: { purgeAt: '2026-11-10T14:00:00', canDeleteNow: true },
      })
      if (pathname.startsWith('/api/v1/candidate/cases')) return reply({ caseId: 'CASE', revision: 4 })
      const error = new Error('Missing resource')
      error.config = config
      error.response = { status: 404, data: pathname === '/api/v1/admin/jobs/UNKNOWN' ? { message: 'Job is unavailable.' } : {} }
      throw error
    }

    const last = () => seen.at(-1)
    const payload = () => JSON.parse(last().data)
    assert.deepEqual((await admin.users()).map(row => row.userId), ['1', '2'])
    assert.deepEqual(seen.map(config => new URL(config.url, 'http://local').searchParams.get('page')), ['1', '2'])
    await admin.createUser({ ...user, email: 'test@example.test' })
    assert.deepEqual(payload(), { username: 'candidate', email: 'test@example.test', roles: ['CANDIDATE'] })
    await admin.assignRole(user.userId, user.revision, ['CANDIDATE', 'ADMIN'])
    assert.equal(last().url, '/api/v1/admin/users/USER/roles')
    assert.deepEqual(payload(), { roles: ['CANDIDATE', 'ADMIN'], revision: 3 })
    await admin.changeUserStatus('USER', 'DISABLED', 4)
    assert.deepEqual(payload(), { status: 'DISABLED', revision: 4 })
    await admin.rolePermissions({ roleCode: 'CANDIDATE', revision: 2, permissions: ['simrecrut:job:browse'] })
    assert.equal(last().url, '/api/v1/admin/roles/CANDIDATE/permissions')
    assert.deepEqual(payload(), { permissions: ['simrecrut:job:browse'], revision: 2 })

    assert.equal((await jobs.publishedJobs())[0].jobVersionId, 'VERSION')
    const key = 'one-logical-operation'
    await cases.createCase('VERSION', key)
    assert.equal(last().headers.get('Idempotency-Key'), key)
    assert.deepEqual(payload(), { jobVersionId: 'VERSION' })
    await cases.uploadCaseCv('CASE', new File(['test PDF'], 'cv.pdf'))
    assert.equal(last().url, '/api/v1/candidate/cases/CASE/cv')
    assert.equal(last().data.get('file').name, 'cv.pdf')
    const status = await cases.caseDetail('CASE')
    assert.equal(status.processingStatus, 'EXTRACTING')
    assert.equal(status.expiresAt, '2026-12-03T01:27:00Z')
    assert.equal(status.confirmedAt, null)
    assert.equal(status.updatedAt, '2026-12-02T01:27:00Z')
    const attached = await cases.useLibraryResume('CASE', 'a'.repeat(32), key)
    assert.equal(attached.expiresAt, status.expiresAt)
    assert.equal(Date.parse(attached.expiresAt), Date.UTC(2026, 11, 3, 1, 27))
    assert.equal(last().headers.get('Idempotency-Key'), key)
    await cases.saveCaseDraft('CASE', { professional, revision: 3, confirmedAbsent: ['PROJECTS'] })
    assert.equal(last().method, 'put')
    assert.deepEqual(payload(), { professional, revision: 3, confirmedAbsent: ['PROJECTS'] })
    const partial = await cases.caseResults('CASE')
    assert.equal(partial.objective.displayScore, 0)
    assert.equal(partial.canDeleteNow, true)
    assert.equal(Object.hasOwn(partial, 'privacy'), false)
    assert.equal(partial.expiresAt, '2026-11-10T14:00:00Z')
    await assert.rejects(jobs.jobDraft('UNKNOWN'), /Job is unavailable/)
    assert.ok(seen.every(config => config.silent === true))
    request.defaults.adapter = async config => ({ config, status: 200,
      data: { code: 500, msg: 'No static resource api/v1/admin/jobs.' } })
    await assert.rejects(jobs.managedJobs(), /has not implemented/)
  } finally { await server.close() }
})

test('administrator job writes follow Java revisions and publish a candidate-visible version', async () => {
  const server = await createServer({ root: fileURLToPath(new URL('../', import.meta.url)),
    server: { middlewareMode: true, hmr: false }, appType: 'custom' })
  try {
    const { default: request } = await server.ssrLoadModule('/src/utils/request.js')
    const jobs = await server.ssrLoadModule('/src/api/jobs.js')
    const base = '/api/v1/admin/jobs'
    const path = `${base}/JOB`
    const writes = []
    let row = { jobId: 'JOB', jobVersionId: 'VERSION', status: 'DRAFT', version: 1, revision: 1,
      createdAt: '2026-11-04T12:00:00Z', requirements: [], activeCriteria: [],
      weights: { skills: 0, experience: 0, education: 0, languages: 0, projects: 0 } }
    request.defaults.adapter = async config => {
      const body = config.data ? JSON.parse(config.data) : undefined
      const { pathname } = new URL(config.url, 'http://local')
      const reply = data => ({ config, status: 200, data: { code: 0, data: structuredClone(data) } })
      if (config.method !== 'get') assert.match(config.headers.get('Idempotency-Key'), /^[\w-]{16,128}$/)
      if (pathname === base && config.method === 'post') {
        assert.deepEqual(body, { title: 'Engineer', description: 'Build Java services.' })
        row = { ...row, ...body }
        return reply(row)
      }
      if (pathname === path && config.method === 'get') return reply(row)
      if (config.method === 'put' || pathname === `${path}/publish`) {
        assert.equal(body.revision, row.revision)
        writes.push([pathname, body.revision])
        row = { ...row, ...body, revision: row.revision + 1 }
        if (pathname.endsWith('/publish')) row.status = 'PUBLISHED'
        return reply(row)
      }
      if (pathname === `${path}/validate`) return reply({ valid: true, errors: [], warnings: [] })
      if (pathname === `${path}/versions`) return reply([row])
      if (pathname === `${path}/drafts`) {
        assert.deepEqual(body, { sourceJobVersionId: 'VERSION' })
        return reply({ ...row, status: 'DRAFT', version: 2 })
      }
      if (pathname === base) return reply({ items: [row], total: 1 })
      assert.equal(pathname, '/api/v1/candidate/jobs')
      return reply({ items: row.status === 'PUBLISHED' ? [row] : [], total: 1 })
    }
    await jobs.createJob({ title: 'Engineer', description: 'Build Java services.' })
    assert.equal((await jobs.managedJobs())[0].createdAt, '2026-11-04T12:00:00Z', 'sorting needs the time, not only the date')
    const draft = await jobs.jobDraft('JOB')
    Object.assign(draft.form, { title: 'Backend Engineer', activeCriteria: ['Skills'], percentages: ['100', '0', '0', '0', '0'] })
    draft.form.requirements.push({ id: 'java', category: 'Skills', payloadText: '{"assessedSkillCodes":["JAVA"]}',
      assessmentIncluded: true, mandatory: false, publicVisible: true, reviewed: true, warnings: [] })
    const saved = await jobs.saveJob('JOB', draft.form, draft.revision)
    assert.deepEqual(writes, [[path, 1], [`${path}/requirements`, 2], [`${path}/weights`, 3]])
    assert.equal(saved.revision, 4)
    assert.deepEqual(row.requirements[0].payload, { assessedSkillCodes: ['JAVA'] })
    assert.equal(row.weights.skills, 1)
    assert.equal((await jobs.validateJob('JOB')).valid, true)
    await jobs.publishJob('JOB', saved.revision)
    assert.equal((await jobs.publishedJobs())[0].title, 'Backend Engineer')
    assert.equal((await jobs.jobVersions('JOB')).versions[0].versionId, 'VERSION')
    assert.equal((await jobs.cloneJob('JOB', 'VERSION')).version, 2)
  } finally { await server.close() }
})

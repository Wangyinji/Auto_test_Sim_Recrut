import test from 'node:test'
import assert from 'node:assert/strict'
import { filterManagedJobs, filterPublishedJobs, formatPublishedDate } from '../src/utils/job-list.js'

const published = [
  { jobId: '1', title: 'Java Developer', location: 'Paris, France', summary: 'Spring services', publishedAt: '2026-11-01T00:00:00Z' },
  { jobId: '2', title: 'Data Analyst', location: 'Remote', summary: 'SQL reports', publishedAt: '2026-11-03T00:00:00Z' },
  { jobId: '3', title: 'Frontend Developer', location: 'Paris, France', summary: 'Vue pages', publishedAt: '2026-11-02T00:00:00Z' },
]
const ids = rows => rows.map(row => row.jobId)
const all = { keyword: '', location: '', sort: 'latest' }

test('candidates can search by keyword, filter by location and combine both', () => {
  assert.deepEqual(ids(filterPublishedJobs(published, all)), ['2', '3', '1'])
  assert.deepEqual(ids(filterPublishedJobs(published, { ...all, keyword: '  developer ' })), ['3', '1'])
  assert.deepEqual(ids(filterPublishedJobs(published, { ...all, keyword: 'sql' })), ['2'])
  assert.deepEqual(ids(filterPublishedJobs(published, { ...all, location: 'Paris, France' })), ['3', '1'])
  assert.deepEqual(ids(filterPublishedJobs(published, { ...all, keyword: 'java', location: 'Remote' })), [])
})

test('sorting never changes the source list', () => {
  assert.deepEqual(ids(filterPublishedJobs(published, { ...all, sort: 'oldest' })), ['1', '3', '2'])
  assert.deepEqual(ids(filterPublishedJobs(published, { ...all, sort: 'title' })), ['2', '3', '1'])
  assert.deepEqual(ids(published), ['1', '2', '3'])
})

test('administrators filter drafts and published jobs, including jobs without a summary', () => {
  const managed = [
    { jobId: 'A', title: 'Java Developer', status: 'Published', createdAt: '2026-11-02T08:00:00Z' },
    { jobId: 'B', title: 'Data Analyst', summary: 'SQL', status: 'Draft', createdAt: '2026-11-02T09:00:00Z' },
  ]
  assert.deepEqual(ids(filterManagedJobs(managed, {})), ['B', 'A'])
  assert.deepEqual(ids(filterManagedJobs(managed, { status: 'Draft' })), ['B'])
  assert.deepEqual(ids(filterManagedJobs(managed, { keyword: 'java' })), ['A'])
  assert.deepEqual(ids(filterManagedJobs(managed, { sort: 'oldest' })), ['A', 'B'])
})

test('publication dates use UTC and tolerate a missing value', () => {
  assert.equal(formatPublishedDate('2026-11-03T23:30:00Z'), '3 Nov 2026')
  assert.equal(formatPublishedDate(null), '—')
})

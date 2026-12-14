import { dateLocale } from '../i18n/index.js'

/** Apply the public list filters and return a new, sorted array. */
export function filterPublishedJobs(jobs, filters) {
  const keyword = filters.keyword.trim().toLowerCase()
  const filtered = jobs.filter((job) => {
    const searchableText = [job.title, job.location, job.summary].join(' ').toLowerCase()
    return (!keyword || searchableText.includes(keyword)) &&
      (!filters.location || job.location === filters.location)
  })

  return filtered.sort((first, second) => {
    if (filters.sort === 'title') return first.title.localeCompare(second.title, 'en')
    const dates = first.publishedAt.localeCompare(second.publishedAt)
    return (filters.sort === 'oldest' ? dates : -dates) || first.title.localeCompare(second.title, 'en')
  })
}

/** The administrator's list also contains drafts, so it filters by status. */
export function filterManagedJobs(jobs, { keyword = '', status = '', sort = 'latest' }) {
  const query = keyword.trim().toLowerCase()
  const filtered = jobs.filter((job) => (!status || job.status === status)
    && (!query || [job.title, job.summary].some((value) => (value || '').toLowerCase().includes(query))))
  return filtered.sort((a, b) => (sort === 'oldest'
    ? a.createdAt.localeCompare(b.createdAt) : b.createdAt.localeCompare(a.createdAt))
    || a.jobId.localeCompare(b.jobId, 'en'))
}

export function formatPublishedDate(value) {
  if (!value) return '—'
  return new Intl.DateTimeFormat(dateLocale.value, {
    day: 'numeric', month: 'short', year: 'numeric', timeZone: 'UTC',
  }).format(new Date(value))
}

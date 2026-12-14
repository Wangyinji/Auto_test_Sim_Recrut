import { pageItems, pageRequest, resourceId as id, utcTimestamp } from './page-request.js'

export { utcTimestamp as caseExpiry }

const candidateCases = '/api/v1/candidate/cases'
const candidateCase = value => `${candidateCases}/${id(value)}`
const caseTimes = row => {
  const result = { ...row }
  for (const field of ['expiresAt', 'confirmedAt', 'updatedAt']) {
    if (result[field]) result[field] = utcTimestamp(result[field])
  }
  return result
}

export const caseList = async () => (await pageItems(candidateCases)).map(row => ({
  ...row, createdAt: utcTimestamp(row.createdAt), uploadedAt: utcTimestamp(row.uploadedAt), expiresAt: utcTimestamp(row.purgeAt),
}))
export const caseDetail = async value => caseTimes(await pageRequest(`${candidateCase(value)}/status`))
export const caseReview = value => pageRequest(`${candidateCase(value)}/draft`)
export const saveCaseDraft = (value, data, key) => pageRequest(`${candidateCase(value)}/draft`, 'put', data, false, key)
export const createCase = (jobVersionId, key) => pageRequest(candidateCases, 'post', { jobVersionId }, false, key)
export function uploadCaseCv(value, file, key) {
  const data = new FormData()
  data.append('file', file)
  return pageRequest(`${candidateCase(value)}/cv`, 'post', data, false, key)
}
// Reuse the confirmed facts of a library CV instead of uploading the same PDF again.
export const useLibraryResume = async (value, resumeId, key) =>
  caseTimes(await pageRequest(`${candidateCase(value)}/resume`, 'post', { resumeId }, false, key))
export const caseAction = (value, action, data = {}, key) => pageRequest(`${candidateCase(value)}/${action}`, 'post', data, false, key)
export const deleteCase = (value, key) => pageRequest(candidateCase(value), 'delete', undefined, false, key)

export async function caseResults(value) {
  const { privacy, ...result } = await pageRequest(`${candidateCase(value)}/results`)
  return { ...result, expiresAt: utcTimestamp(privacy.purgeAt), canDeleteNow: privacy.canDeleteNow }
}
